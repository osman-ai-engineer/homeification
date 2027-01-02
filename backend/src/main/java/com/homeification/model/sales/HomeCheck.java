package com.homeification.model.sales;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * The customer's list and photos: every room with its counts, and every photo and document.
 * The four numbers are counted from the rooms, so they are always what the list says.
 */
public record HomeCheck(List<CheckRoom> rooms, List<CheckPhoto> photos, boolean rents, int outletsInside,
        int outletsOutside, int lights, int toControl, String listCheckedBy, OffsetDateTime listCheckedAt) {

    /**
     * A room on the list. `added` is true for a room added after the first call. `askedAgain` is what
     * a sales specialist asked for again, and `forElectrician` how many outlets need an electrician first.
     */
    public record CheckRoom(long id, String name, boolean outside, Integer outlets, Integer lights, String pluggedIn,
            String toControl, boolean added, String askedAgain, int forElectrician, String forElectricianWhy) {
    }

    /** A photo or a document, without its file. `address` is where the file is served to whoever reads this. */
    public record CheckPhoto(long id, String kind, Long roomId, String room, String fileName, String contentType,
            long sizeBytes, OffsetDateTime sentAt, String sentBy, String askedAgain, boolean unsafe, String address) {

        public CheckPhoto at(String where) {
            return new CheckPhoto(id, kind, roomId, room, fileName, contentType, sizeBytes, sentAt, sentBy, askedAgain,
                    unsafe, where);
        }
    }
}
