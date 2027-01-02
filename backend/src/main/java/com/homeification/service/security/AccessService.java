package com.homeification.service.security;

import com.homeification.model.security.SignedInUser;
import com.homeification.service.technology.HistoryService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/** Checks that a role may do something. A refusal is written in the history. */
@Service
public class AccessService {

    private final HistoryService history;

    public AccessService(HistoryService history) {
        this.history = history;
    }

    /**
     * Lets the request go on only if one of this person's roles has the permission.
     * `tried` finishes the sentence "Tried to …", such as "see the customers waiting".
     */
    public void need(SignedInUser user, String permission, String tried, String record) {
        if (!user.may(permission)) {
            history.record(user, "Tried to " + tried + ", and was refused", record);
            throw new AccessDeniedException("This belongs to another role.");
        }
    }
}
