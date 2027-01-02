package com.homeification.controller.finance;

import com.homeification.model.finance.SupplierBill;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.finance.SupplierBillService;
import com.homeification.service.security.AccessService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Finance's supplier bills: the ones to pay, and the ones we paid. Only an accounting role pays one. */
@RestController
@RequestMapping("/api/finance/supplier-bills")
public class SupplierBillController {

    private final SupplierBillService bills;
    private final AccessService access;

    public SupplierBillController(SupplierBillService bills, AccessService access) {
        this.bills = bills;
        this.access = access;
    }

    @GetMapping
    List<SupplierBill> bills(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PaymentController.SEE, "see the supplier's bills", null);
        return bills.rows(user);
    }

    @PostMapping("/{id}/pay")
    List<SupplierBill> pay(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SupplierBillService.PAY, "pay a supplier's bill", "Supplier bill " + id);
        bills.pay(user, id);
        return bills.rows(user);
    }
}
