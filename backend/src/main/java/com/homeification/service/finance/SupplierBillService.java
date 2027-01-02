package com.homeification.service.finance;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.finance.SupplierBill;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.finance.SupplierBillRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finance's supplier bills. Supply Chain places an order, and the supplier's bill for it waits here
 * until an accounting role pays it, once. Like every payment here it is pretend: no money moves.
 */
@Service
public class SupplierBillService {

    public static final String PAY = "finance.supplier-bills.pay";

    private final SupplierBillRepository bills;
    private final HistoryService history;
    private final CompanyClock clock;

    public SupplierBillService(SupplierBillRepository bills, HistoryService history, CompanyClock clock) {
        this.bills = bills;
        this.history = history;
        this.clock = clock;
    }

    /** The bills as this reader sees them: those still to pay first, then the ones we paid. */
    public List<SupplierBill> rows(SignedInUser reader) {
        return bills.all().stream().map(bill -> bill.forReader(bill.paidAt() == null && reader.may(PAY))).toList();
    }

    /**
     * "Mark as paid". The bill is held first, so two people who press at the same moment go one after
     * the other, and the second is told it is paid already.
     */
    @Transactional
    public void pay(SignedInUser by, long billId) {
        SupplierBill bill = bills.hold(billId).orElseThrow(() -> new NotFound("There is no bill with this number."));
        if (bill.paidAt() != null) {
            throw new Refused("This bill is paid already.");
        }
        if (by.personId() == null) {
            throw new Refused("Only someone who works here pays a bill.");
        }
        bills.pay(billId, by.personId(), clock.now());
        history.record(by, "Paid the supplier's bill of " + PriceGuideService.dollars(bill.amountCents()),
                "Request " + bill.requestId());
    }
}
