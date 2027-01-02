package com.homeification.model.operations;

import com.homeification.model.sales.Seen;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** An order to our supplier, as each reader needs it. */
public final class Order {

    public static final String TO_PLACE = "To place";
    public static final String WAITING = "Waiting for the supplier";
    public static final String ARRIVED = "Arrived";

    /** The switch covers come with the installation, one for each room with a sensor. They are ordered, never sold. */
    public static final String SWITCH_COVER = "switch-cover";
    public static final String SWITCH_COVER_NAME = "Switch covers with a button";

    private Order() {
    }

    /** One kind of smart device: how many we order, and how many arrived. Before the order is placed, `id` is empty. */
    public record Line(Long id, String pieceKey, String piece, int howMany, int arrived) {
    }

    /** As the rules need it. */
    public record Saved(long id, long requestId, OffsetDateTime orderedAt, String placedBy, OffsetDateTime arrivedAt) {
    }

    /** The order on the project page, the customer's record and the customer's own page. */
    public record OnRecord(long id, OffsetDateTime orderedAt, String placedBy, OffsetDateTime arrivedAt,
            List<Line> lines, Long billCents, OffsetDateTime billPaidAt) {
    }

    /**
     * A row of Supply Chain's page. `state` is "To place", "Waiting for the supplier" or "Arrived".
     * An order to place shows the lines it will have. `seen` goes back when it is placed.
     */
    public record Row(long requestId, long customerId, String customer, LocalDate day, String state,
            OffsetDateTime askedAt, String askedBy, Long orderId, OffsetDateTime orderedAt, OffsetDateTime arrivedAt,
            List<Line> lines, Long billCents, OffsetDateTime billPaidAt, Seen seen, boolean youMayWork) {
    }
}
