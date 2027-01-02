package com.homeification.model.finance;

import java.time.OffsetDateTime;

/** The supplier's bill for an order. `youMayPay` is true when the person reading may pay it now. */
public record SupplierBill(long id, long orderId, long requestId, long customerId, String customer, long amountCents,
        OffsetDateTime createdAt, OffsetDateTime paidAt, String paidBy, boolean youMayPay) {

    public SupplierBill forReader(boolean mayPay) {
        return new SupplierBill(id, orderId, requestId, customerId, customer, amountCents, createdAt, paidAt, paidBy,
                mayPay);
    }
}
