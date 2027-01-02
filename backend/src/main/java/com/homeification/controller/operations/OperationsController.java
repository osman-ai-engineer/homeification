package com.homeification.controller.operations;

import com.homeification.controller.shared.Files;
import com.homeification.model.operations.OpenDay;
import com.homeification.model.operations.OperationsRequests.DayRequest;
import com.homeification.model.operations.OperationsRequests.WhoGoes;
import com.homeification.model.operations.Visit;
import com.homeification.model.sales.SalesRequests.RoomList;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.operations.OpenDayService;
import com.homeification.service.operations.VisitService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Operations' open days and visits. The installation team sees them, the installation manager
 * plans them, and the person who went to a home enters its counts and photos.
 */
@RestController
@RequestMapping("/api/operations")
public class OperationsController {

    public static final String SEE = "operations.visits.see";
    public static final String PLAN = VisitService.PLAN;
    public static final String DO = VisitService.DO;

    private final OpenDayService openDays;
    private final VisitService visits;
    private final AccessService access;

    public OperationsController(OpenDayService openDays, VisitService visits, AccessService access) {
        this.openDays = openDays;
        this.visits = visits;
        this.access = access;
    }

    @GetMapping("/open-days")
    List<OpenDay> openDays(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the open days", null);
        return openDays.ahead();
    }

    @PostMapping("/open-days/{day}")
    List<OpenDay> change(@PathVariable String day, @Valid @RequestBody DayRequest body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PLAN, "change an open day", day);
        openDays.change(user, day, body.installations(), body.visits());
        return openDays.ahead();
    }

    @GetMapping("/visits")
    List<Visit.Row> visits(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the visits", null);
        return visits.rows(user);
    }

    @PostMapping("/visits/{id}/who-goes")
    List<Visit.Row> whoGoes(@PathVariable long id, @Valid @RequestBody WhoGoes body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PLAN, "choose who goes to a visit", record(id));
        visits.whoGoes(user, id, body.personId());
        return visits.rows(user);
    }

    @GetMapping("/visits/{id}")
    Visit.Check check(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DO, "open the check of a visit", record(id));
        return visits.check(user, id);
    }

    @PostMapping("/visits/{id}/rooms")
    Visit.Check rooms(@PathVariable long id, @Valid @RequestBody RoomList body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DO, "enter the counts of a visit", record(id));
        visits.saveRooms(user, id, body.rooms());
        return visits.check(user, id);
    }

    @PostMapping(path = "/visits/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Visit.Check photos(@PathVariable long id, @RequestParam(name = "kind", required = false) String kind,
            @RequestParam(name = "roomId", required = false) String roomId,
            @RequestParam(name = "files", required = false) List<MultipartFile> files,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DO, "save the photos of a visit", record(id));
        visits.addPhotos(user, id, kind, Files.room(roomId), Files.sent(files));
        return visits.check(user, id);
    }

    @DeleteMapping("/visits/{id}/photos/{photoId}")
    Visit.Check removePhoto(@PathVariable long id, @PathVariable long photoId,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DO, "take out a photo of a visit", record(id));
        visits.removePhoto(user, id, photoId);
        return visits.check(user, id);
    }

    @PostMapping("/visits/{id}/done")
    List<Visit.Row> done(@PathVariable long id, @Valid @RequestBody RoomList body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DO, "finish a visit", record(id));
        visits.done(user, id, body.rooms());
        return visits.rows(user);
    }

    private static String record(long visitId) {
        return "Visit " + visitId;
    }
}
