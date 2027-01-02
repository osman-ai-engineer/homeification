package com.homeification.service.customerservice;

import com.homeification.model.customerservice.Help;
import com.homeification.model.operations.Testing;
import com.homeification.repository.customerservice.HappyRepository;
import com.homeification.repository.operations.TestingRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.technology.CompanyClock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Help part of the customer's own page, once a home is finished: each finished home with its
 * free help and its warranty, their tickets, their package, and "Are you happy with your home?".
 */
@Service
public class MyHelpService {

    private final HappyRepository homes;
    private final TestingRepository testing;
    private final RequestRepository requests;
    private final TicketService tickets;
    private final PackageService packages;
    private final HappyService happy;
    private final CompanyClock clock;

    public MyHelpService(HappyRepository homes, TestingRepository testing, RequestRepository requests,
            TicketService tickets, PackageService packages, HappyService happy, CompanyClock clock) {
        this.homes = homes;
        this.testing = testing;
        this.requests = requests;
        this.tickets = tickets;
        this.packages = packages;
        this.happy = happy;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Help.Mine of(long customerId) {
        LocalDate today = clock.today();
        boolean hasPackage = packages.active(customerId).isPresent();
        List<Help.Home> finished = new ArrayList<>();
        for (long requestId : homes.finishedOf(customerId)) {
            Testing.Signed signed = testing.signed(requestId).orElseThrow();
            boolean freeHelp = !today.isAfter(signed.freeHelpUntil());
            finished.add(new Help.Home(requestId, requests.addressOf(requestId), signed.freeHelpUntil(),
                    signed.warrantyUntil(), freeHelp, !today.isAfter(signed.warrantyUntil()), freeHelp || hasPackage,
                    happy.of(requestId)));
        }
        return new Help.Mine(finished, packages.mine(customerId), packages.offers(), tickets.mine(customerId),
                TicketService.SAFETY, null);
    }
}
