package com.homeification.model.product;

import java.util.List;

/** The price guide: every smart device we sell, with its unit and its price in cents. */
public record PriceGuide(List<Piece> pieces) {

    /** A smart device we stopped selling stays in the guide, with `sold` false, because old quotes point to it. */
    public record Piece(int id, String key, String name, String unit, long priceCents, boolean sold) {
    }
}
