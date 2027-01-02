package com.homeification.service.sales;

import com.homeification.model.sales.Home;
import com.homeification.model.sales.Requirements;
import com.homeification.model.sales.Room;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.RequirementsRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * A customer's requirements, put together from where each answer is kept: the home, its rooms,
 * the request, and the requirements themselves. The record and the customer's own page read the same.
 */
@Service
public class RequirementsService {

    private final RequirementsRepository requirements;
    private final HomeRepository homes;

    public RequirementsService(RequirementsRepository requirements, HomeRepository homes) {
        this.requirements = requirements;
        this.homes = homes;
    }

    /** The confirmed requirements of a request, or nothing before the customer said yes. */
    public Optional<Requirements> of(long requestId) {
        return requirements.ofRequest(requestId).map(saved -> {
            Home home = homes.byId(saved.homeId()).orElseThrow();
            List<Room> rooms = homes.roomsOf(saved.homeId());
            return new Requirements(home.ownsOrRents(), home.address(), saved.ownWords(), saved.whatElse(),
                    saved.plugsOff(), saved.neverOff(), home.kind(),
                    rooms.stream().filter(room -> !room.outside()).map(Room::name).toList(),
                    rooms.stream().filter(Room::outside).map(Room::name).toList(),
                    saved.counts(), saved.firstCheck(), saved.heardFrom(), requirements.wantsOf(requestId),
                    saved.confirmedBy(), saved.confirmedAt());
        });
    }
}
