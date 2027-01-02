package com.homeification.service.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.sales.HomeCheck;
import com.homeification.model.sales.HomeCheck.CheckPhoto;
import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.SalesRequests.ElectricianRoom;
import com.homeification.model.sales.SalesRequests.RoomEntry;
import com.homeification.model.sales.Seen;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.PhotoRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.repository.shared.StatusRepository;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.FileKind;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The home check: the customer's list of rooms, with their outlets and lights, and their photos.
 * The customer fills it in on their own page, or the person of ours who went to the home does it on
 * their behalf. Then a sales specialist goes through it: asks for one thing again, calls at once
 * when an outlet is burnt or broken, and marks the outlets a licensed electrician must change first.
 */
@Service
public class HomeCheckService {

    public static final String OUTLET = "Outlet";
    public static final String LIGHT_SOCKET = "Light socket";
    public static final String DOCUMENT = "Document";

    /** While a request has one of these, the list and photos can still be asked for again. */
    private static final List<String> LIST_IS_HERE = List.of(StatusService.WAITING_FOR_PHOTOS,
            StatusService.PHOTOS_RECEIVED);

    private static final int MOST_ROOMS = 40;
    private static final int MOST_IN_A_ROOM = 200;
    private static final int MOST_FILES_AT_ONCE = 6;
    private static final int MOST_FILES = 40;

    /** One file as it arrived: the name it was given, and its bytes. */
    public record Sent(String name, byte[] content) {
    }

    private final RequestRepository requests;
    private final HomeRepository homes;
    private final PhotoRepository photos;
    private final NoteRepository notes;
    private final CallRepository calls;
    private final StatusRepository statusRows;
    private final StatusService statuses;
    private final CallingService calling;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public HomeCheckService(RequestRepository requests, HomeRepository homes, PhotoRepository photos,
            NoteRepository notes, CallRepository calls, StatusRepository statusRows, StatusService statuses,
            CallingService calling, EmailService emails, CustomerAccountService accounts, HistoryService history,
            CompanyClock clock) {
        this.requests = requests;
        this.homes = homes;
        this.photos = photos;
        this.notes = notes;
        this.calls = calls;
        this.statusRows = statusRows;
        this.statuses = statuses;
        this.calling = calling;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reading the list

    /** Where a customer's own files are served to them, and where staff read them. */
    public static String mine(long photoId) {
        return "/api/my/files/" + photoId;
    }

    public static LongFunction<String> forStaff(long customerId) {
        return photoId -> "/api/customers/" + customerId + "/files/" + photoId;
    }

    /**
     * The list and photos of a request, from the moment the private link was emailed. Before that
     * there is nothing to show. `address` says where each file is served to whoever reads this.
     */
    public Optional<HomeCheck> of(long requestId, LongFunction<String> address) {
        boolean linkSent = statusRows.ofRequest(requestId).stream().anyMatch(row ->
                StatusService.WAITING_FOR_PHOTOS.equals(row.status()) || StatusService.VISIT_REQUESTED.equals(row.status()));
        if (!linkSent) {
            return Optional.empty();
        }
        return requests.byId(requestId).map(request -> list(request, address));
    }

    private HomeCheck list(RequestRow request, LongFunction<String> address) {
        List<CheckRoom> rooms = homes.listOf(request.homeId());
        List<CheckPhoto> sent = photos.ofRequest(request.id()).stream()
                .map(photo -> photo.at(address.apply(photo.id()))).toList();
        boolean rents = homes.byId(request.homeId()).map(home -> "Rents".equals(home.ownsOrRents())).orElse(false);
        int inside = 0;
        int outside = 0;
        int lights = 0;
        int toControl = 0;
        for (CheckRoom room : rooms) {
            int outlets = room.outlets() == null ? 0 : room.outlets();
            if (room.outside()) {
                outside += outlets;
            } else {
                inside += outlets;
            }
            lights += room.lights() == null ? 0 : room.lights();
            toControl += things(room.toControl()).size();
        }
        RequestRepository.ListCheck checked = requests.listCheck(request.id()).orElse(null);
        return new HomeCheck(rooms, sent, rents, inside, outside, lights, toControl,
                checked == null ? null : checked.by(), checked == null ? null : checked.at());
    }

    /** The things in a box, where a comma or a new line comes between two things. */
    public static List<String> things(String text) {
        List<String> things = new ArrayList<>();
        for (String thing : (text == null ? "" : text).split("[,\\n]")) {
            if (!thing.isBlank()) {
                things.add(thing.strip());
            }
        }
        return things;
    }

    // ------------------------------------------------------------------ the customer's own page

    /** A customer's own request, held until this piece of work is saved. Someone else's is not found. */
    public RequestRow own(SignedInUser customer, long requestId) {
        Long customerId = customer.customerId();
        if (customerId == null || requests.customerOf(requestId).filter(owner -> owner.equals(customerId)).isEmpty()
                || !requests.hold(requestId)) {
            throw new NotFound("You have no request with this number.");
        }
        return requests.byId(requestId).orElseThrow();
    }

    private static void waitingForPhotos(RequestRow request) {
        if (!StatusService.WAITING_FOR_PHOTOS.equals(request.status())) {
            throw new Refused("We aren't waiting for your list and photos right now.");
        }
    }

    @Transactional
    public void saveMyRooms(SignedInUser customer, long requestId, List<RoomEntry> rooms) {
        RequestRow request = own(customer, requestId);
        waitingForPhotos(request);
        saveRooms(request, rooms, false);
    }

    @Transactional
    public void addMyPhotos(SignedInUser customer, long requestId, String kind, Long roomId, List<Sent> files) {
        RequestRow request = own(customer, requestId);
        waitingForPhotos(request);
        addPhotos(request, kind, roomId, files, null);
        history.record(customer, "Sent " + files.size() + (files.size() == 1 ? " file" : " files") + " for the home check",
                record(requestId));
    }

    @Transactional
    public void removeMyPhoto(SignedInUser customer, long requestId, long photoId) {
        RequestRow request = own(customer, requestId);
        waitingForPhotos(request);
        removePhoto(request, photoId);
    }

    /** "Send my list and photos": the counts of every room, and at least one photo. The request then waits for us. */
    @Transactional
    public void sendMyList(SignedInUser customer, long requestId, List<RoomEntry> rooms) {
        RequestRow request = own(customer, requestId);
        waitingForPhotos(request);
        saveRooms(request, rooms, true);
        HomeCheck list = complete(request);
        statuses.set(requestId, StatusService.PHOTOS_RECEIVED, StatusService.SALES);
        notes.addFromCustomer(request.customerId(), "Sent the list and the photos: " + inWords(list) + ".", clock.now());
        history.record(customer, "Sent the list and photos", record(requestId));
    }

    /** "Maya finds the check too much work: she can switch to the $199 visit." */
    @Transactional
    public void wantVisit(SignedInUser customer, long requestId) {
        RequestRow request = own(customer, requestId);
        waitingForPhotos(request);
        statuses.set(requestId, StatusService.VISIT_REQUESTED, StatusService.CUSTOMER);
        notes.addFromCustomer(request.customerId(), "Would like our visit, and not to check the home themselves.",
                clock.now());
        history.record(customer, "Switched to the visit", record(requestId));
    }

    /** Back to the free check, as long as no visit is booked. */
    @Transactional
    public void checkMyself(SignedInUser customer, long requestId) {
        RequestRow request = own(customer, requestId);
        if (!StatusService.VISIT_REQUESTED.equals(request.status())) {
            throw new Refused(StatusService.VISIT_BOOKED.equals(request.status())
                    ? "Your visit is booked and paid. Please call us if you'd like to change it."
                    : "You can't switch to checking your home yourself right now.");
        }
        statuses.set(requestId, StatusService.WAITING_FOR_PHOTOS, StatusService.CUSTOMER);
        notes.addFromCustomer(request.customerId(), "Would like to check the home themselves after all.", clock.now());
        history.record(customer, "Switched to checking the home themselves", record(requestId));
    }

    // ------------------------------------------------------------------ the list itself, whoever fills it in

    /**
     * Saves the rooms. Every room from the first call stays on the list; a room added later can be
     * taken off again by leaving it out. With `complete`, every room needs its two numbers.
     */
    public void saveRooms(RequestRow request, List<RoomEntry> typed, boolean complete) {
        List<RoomEntry> entries = typed == null ? List.of() : typed;
        List<CheckRoom> known = homes.listOf(request.homeId());
        Map<Long, CheckRoom> byId = new HashMap<>();
        Set<String> names = new HashSet<>();
        for (CheckRoom room : known) {
            byId.put(room.id(), room);
        }
        Set<Long> kept = new HashSet<>();
        List<RoomEntry> added = new ArrayList<>();
        for (RoomEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            if (entry.id() == null) {
                added.add(entry);
            } else if (!byId.containsKey(entry.id()) || !kept.add(entry.id())) {
                throw new Refused("One of the rooms isn't on your list. Open the page again, then try once more.");
            }
        }
        for (CheckRoom room : known) {
            if (kept.contains(room.id())) {
                names.add(room.name().toLowerCase(Locale.ROOT));
            } else if (!room.added()) {
                throw new Refused("Please fill in every room. \"" + room.name() + "\" is missing.");
            }
        }
        if (kept.size() + added.size() > MOST_ROOMS) {
            throw new Refused("That is more than " + MOST_ROOMS + " rooms. Please call us.");
        }
        // Everything is checked before anything is saved.
        List<String> newNames = new ArrayList<>();
        for (RoomEntry entry : added) {
            String name = entry.name() == null ? "" : String.join(" ", entry.name().strip().split("\\s+"));
            if (name.isEmpty()) {
                throw new Refused("What is the new room called? Type its name.");
            }
            if (name.length() > 80) {
                throw new Refused("Please keep the name of each room under 80 letters.");
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new Refused("\"" + name + "\" is on the list already. Give each room its own name, such as Bedroom 2.");
            }
            newNames.add(name);
            check(entry, name, complete);
        }
        for (RoomEntry entry : entries) {
            if (entry != null && entry.id() != null) {
                check(entry, byId.get(entry.id()).name(), complete);
            }
        }

        for (CheckRoom room : known) {
            if (room.added() && !kept.contains(room.id())) {
                homes.removeAddedRoom(room.id());
            }
        }
        for (RoomEntry entry : entries) {
            if (entry != null && entry.id() != null) {
                homes.count(entry.id(), entry.outlets(), entry.lights(), Words.tidy(entry.pluggedIn()),
                        Words.tidy(entry.toControl()));
            }
        }
        for (int i = 0; i < added.size(); i++) {
            RoomEntry entry = added.get(i);
            homes.addRoom(request.homeId(), newNames.get(i), Boolean.TRUE.equals(entry.outside()), entry.outlets(),
                    entry.lights(), Words.tidy(entry.pluggedIn()), Words.tidy(entry.toControl()));
        }
    }

    private static void check(RoomEntry entry, String room, boolean complete) {
        if (complete && (entry.outlets() == null || entry.lights() == null)) {
            throw new Refused("How many outlets and lights are in: " + room + "? Type 0 for none.");
        }
        for (Integer number : new Integer[] {entry.outlets(), entry.lights()}) {
            if (number != null && (number < 0 || number > MOST_IN_A_ROOM)) {
                throw new Refused("Please check the numbers of outlets and lights in: " + room + ".");
            }
        }
        for (String text : new String[] {entry.pluggedIn(), entry.toControl()}) {
            if (text != null && text.strip().length() > 500) {
                throw new Refused("Please keep what is plugged in, and what to control, under 500 letters for each room.");
            }
        }
    }

    /** The list as it must be before it goes to Sales and Marketing: counted, and with at least one photo. */
    public HomeCheck complete(RequestRow request) {
        HomeCheck list = list(request, HomeCheckService::mine);
        if (list.outletsInside() + list.outletsOutside() + list.lights() == 0) {
            throw new Refused("Count the outlets and the lights first.");
        }
        if (photos.countGood(request.id(), OUTLET) + photos.countGood(request.id(), LIGHT_SOCKET) == 0) {
            throw new Refused("Send at least one photo first: one of each kind of wall outlet, and one of each kind "
                    + "of light socket.");
        }
        // The list is sent: what we asked for again about a room is answered.
        homes.answeredAll(request.homeId());
        return list;
    }

    /** "50 outlets (45 inside and 5 outside), 40 lights, 3 photos" */
    public static String inWords(HomeCheck list) {
        int outlets = list.outletsInside() + list.outletsOutside();
        int sent = list.photos().size();
        return outlets + (outlets == 1 ? " outlet" : " outlets") + " (" + list.outletsInside() + " inside and "
                + list.outletsOutside() + " outside), " + list.lights() + (list.lights() == 1 ? " light" : " lights")
                + ", " + sent + (sent == 1 ? " file" : " files");
    }

    /**
     * Saves photos, or a document such as a lease. Each file is at most 5 MB, and is a JPEG, PNG or
     * WebP photo (a document may also be a PDF): that is read from its first bytes, whatever its
     * name says. `sentBy` is the person of ours who took them on a visit, or nobody for the customer.
     */
    public void addPhotos(RequestRow request, String kind, Long roomId, List<Sent> files, Long sentBy) {
        if (!OUTLET.equals(kind) && !LIGHT_SOCKET.equals(kind) && !DOCUMENT.equals(kind)) {
            throw new Refused("Say what the photo shows: a wall outlet, a light socket, or a document.");
        }
        if (files == null || files.isEmpty()) {
            throw new Refused(DOCUMENT.equals(kind) ? "Choose the document first." : "Choose a photo first.");
        }
        if (files.size() > MOST_FILES_AT_ONCE) {
            throw new Refused("Send at most " + MOST_FILES_AT_ONCE + " files at a time.");
        }
        if (photos.count(request.id()) + files.size() > MOST_FILES) {
            throw new Refused("That is more than " + MOST_FILES + " files. Please take out the ones you don't need, or call us.");
        }
        if (roomId != null && homes.listOf(request.homeId()).stream().noneMatch(room -> room.id() == roomId)) {
            throw new Refused("Choose one of the rooms on the list.");
        }
        // Every file is checked before any of them is saved.
        List<String> types = new ArrayList<>();
        List<String> fileNames = new ArrayList<>();
        for (Sent file : files) {
            String name = fileName(file.name());
            byte[] content = file.content() == null ? new byte[0] : file.content();
            if (content.length == 0) {
                throw new Refused("\"" + name + "\" is empty. Please choose it again.");
            }
            if (content.length > FileKind.LARGEST_BYTES) {
                throw new Refused("\"" + name + "\" is too big. A photo or a document can be 5 MB at most.");
            }
            String type = FileKind.of(content);
            boolean fits = DOCUMENT.equals(kind) ? type != null : FileKind.isPhoto(type);
            if (!fits) {
                throw new Refused(DOCUMENT.equals(kind)
                        ? "\"" + name + "\" isn't a document we can open. Send a PDF, or a JPEG, PNG or WebP photo of it."
                        : "\"" + name + "\" isn't a photo we can open. Send a JPEG, PNG or WebP photo.");
            }
            types.add(type);
            fileNames.add(name);
        }
        OffsetDateTime now = clock.now();
        for (int i = 0; i < files.size(); i++) {
            photos.add(request.id(), roomId, kind, fileNames.get(i), types.get(i), files.get(i).content(), now, sentBy);
        }
    }

    public void removePhoto(RequestRow request, long photoId) {
        if (!photos.remove(request.id(), photoId)) {
            throw new NotFound("There is no such photo on this list.");
        }
    }

    /** The name a file was given, without any folder, and without signs that don't belong in a name. */
    private static String fileName(String given) {
        String name = given == null ? "" : given.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>|:*?]", "").strip();
        if (name.isEmpty()) {
            return "photo";
        }
        return name.length() <= 120 ? name : name.substring(name.length() - 120);
    }

    /** The file itself. Whoever serves it checks first that the reader may have it. */
    public Optional<PhotoRepository.Stored> file(long photoId) {
        return photos.file(photoId);
    }

    // ------------------------------------------------------------------ a sales specialist goes through it

    /**
     * "A photo is blurry, or a room is missing: Priya asks for only that one again." The request
     * waits for photos again, and everything else stays saved.
     */
    @Transactional
    public void askAgain(SignedInUser by, long requestId, Seen seen, Long photoId, Long roomId, String typed) {
        RequestRow request = calling.mine(by, requestId, seen, LIST_IS_HERE);
        String what = Words.tidy(typed);
        if (what == null) {
            throw new Refused("Write what the customer should do, such as \"Please take this photo again: it is blurry.\"");
        }
        if (what.length() > 300) {
            throw new Refused("Please keep it under 300 letters.");
        }
        if (photoId != null && roomId != null) {
            throw new Refused("Ask for one thing at a time: one photo, or one room.");
        }
        String which;
        if (photoId != null) {
            CheckPhoto photo = photos.ofRequest(requestId).stream().filter(each -> each.id() == photoId).findFirst()
                    .orElseThrow(() -> new Refused("This photo is no longer on the list."));
            which = "The photo " + photo.fileName() + (photo.room() == null ? "" : " (" + photo.room() + ")");
        } else if (roomId != null) {
            CheckRoom room = homes.listOf(request.homeId()).stream().filter(each -> each.id() == roomId).findFirst()
                    .orElseThrow(() -> new Refused("This room is no longer on the list."));
            which = room.name();
        } else {
            which = "A room is missing";
        }
        String asked = which + ": " + what;
        // The same thing is asked for only once while the request has this status.
        boolean sent = emails.send(request.customerId(), requestId, "one-more-photo",
                "status " + request.statusId() + " " + Integer.toHexString(asked.toLowerCase(Locale.ROOT).hashCode()),
                request.email(), request.firstName(), "One more thing, please",
                "Thank you for your list and photos. We need only this again: " + asked
                        + (asked.endsWith(".") || asked.endsWith("!") || asked.endsWith("?") ? "" : ".")
                        + " Everything else is saved.",
                accounts.pageOf(request.customerId()).orElse(null));
        if (!sent) {
            throw new Refused("You asked for this already.");
        }
        if (photoId != null) {
            photos.askAgain(photoId, what);
        } else if (roomId != null) {
            homes.askAgain(roomId, what);
        }
        if (StatusService.PHOTOS_RECEIVED.equals(request.status())) {
            statuses.set(requestId, StatusService.WAITING_FOR_PHOTOS, StatusService.CUSTOMER);
        }
        notes.add(request.customerId(), "We asked again for: " + asked, by.personId(), clock.now());
        history.record(by, "Asked for one thing again: " + which, record(requestId));
    }

    /**
     * "A photo shows a burnt or broken outlet: Priya calls at once: stop using it, and have a
     * licensed electrician look at it." The call and a note are saved, and the request waits again.
     */
    @Transactional
    public void unsafeOutlet(SignedInUser by, long requestId, Seen seen, Long photoId, String typed) {
        RequestRow request = calling.mine(by, requestId, seen, LIST_IS_HERE);
        String where = Words.tidy(typed);
        if (where == null) {
            throw new Refused("Write which outlet it is, such as \"the outlet behind the dryer in the garage\".");
        }
        if (where.length() > 200) {
            throw new Refused("Please keep it under 200 letters.");
        }
        if (photoId != null) {
            if (photos.requestOf(photoId).filter(owner -> owner == requestId).isEmpty()) {
                throw new Refused("This photo is no longer on the list.");
            }
            photos.unsafe(photoId);
        }
        OffsetDateTime now = clock.now();
        calls.add(requestId, by.personId(), now, true, "Unsafe outlet: " + where);
        if (StatusService.PHOTOS_RECEIVED.equals(request.status())) {
            statuses.set(requestId, StatusService.WAITING_FOR_PHOTOS, StatusService.CUSTOMER);
        }
        notes.add(request.customerId(), "Unsafe outlet: " + where + ". We called at once: stop using it, and have a "
                + "licensed electrician look at it.", by.personId(), now);
        emails.send(request.customerId(), requestId, "unsafe-outlet", null, request.email(), request.firstName(),
                "Please stop using this outlet",
                "As we said on the phone, please stop using this outlet: " + where + ". A licensed electrician has to "
                        + "look at it. We don't work on wiring. If you see smoke or fire, call 911. When it is safe, "
                        + "open your page and send us your list again.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Called about an unsafe outlet", record(requestId));
    }

    /** Which outlets a licensed electrician must change first, such as outlets with only two holes. */
    @Transactional
    public void forElectrician(SignedInUser by, long requestId, Seen seen, List<ElectricianRoom> marks) {
        RequestRow request = calling.mine(by, requestId, seen, List.of(StatusService.PHOTOS_RECEIVED));
        Map<Long, CheckRoom> rooms = new HashMap<>();
        for (CheckRoom room : homes.listOf(request.homeId())) {
            rooms.put(room.id(), room);
        }
        if (marks == null || marks.isEmpty()) {
            throw new Refused("Say for at least one room how many outlets need an electrician. Type 0 for none.");
        }
        List<String> whys = new ArrayList<>();
        for (ElectricianRoom mark : marks) {
            CheckRoom room = mark == null || mark.roomId() == null ? null : rooms.get(mark.roomId());
            if (room == null) {
                throw new Refused("One of the rooms is no longer on the list. Look at the record again.");
            }
            int outlets = mark.outlets() == null ? 0 : mark.outlets();
            int has = room.outlets() == null ? 0 : room.outlets();
            if (outlets < 0 || outlets > has) {
                throw new Refused(room.name() + " has " + has + (has == 1 ? " outlet" : " outlets")
                        + ". Type a number from 0 to " + has + ".");
            }
            String why = Words.tidy(mark.why());
            if (outlets > 0 && why == null) {
                throw new Refused("Why do the outlets in " + room.name() + " need an electrician? Such as: only two holes.");
            }
            if (why != null && why.length() > 120) {
                throw new Refused("Please keep the reason under 120 letters.");
            }
            whys.add(why);
        }
        int all = 0;
        for (int i = 0; i < marks.size(); i++) {
            int outlets = marks.get(i).outlets() == null ? 0 : marks.get(i).outlets();
            homes.forElectrician(marks.get(i).roomId(), outlets, whys.get(i));
            all += outlets;
        }
        history.record(by, "Marked the outlets that need an electrician first: " + all, record(requestId));
    }

    /** The list and photos are complete: nothing is blurry or missing, and the quote can be written. */
    @Transactional
    public void listComplete(SignedInUser by, long requestId, Seen seen) {
        RequestRow request = calling.mine(by, requestId, seen, List.of(StatusService.PHOTOS_RECEIVED));
        if (request.listChecked()) {
            throw new Refused("The list and photos are marked as complete already.");
        }
        needsDocument(request);
        requests.listChecked(requestId, by.personId(), clock.now());
        history.record(by, "Found the list and photos complete", record(requestId));
    }

    /** "She rents her home: Priya asks for a valid document, like her lease, and saves it on her record." */
    public void needsDocument(RequestRow request) {
        boolean rents = homes.byId(request.homeId()).map(home -> "Rents".equals(home.ownsOrRents())).orElse(false);
        if (rents && photos.countGood(request.id(), DOCUMENT) == 0) {
            throw new Refused("They rent their home. We need a valid document, such as a lease, first. Ask for it again.");
        }
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
