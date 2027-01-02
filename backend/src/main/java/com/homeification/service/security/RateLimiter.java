package com.homeification.service.security;

import com.homeification.config.ApiErrors;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stops one address from using a public page too often.
 * It counts in the computer's own time, not the company's: moving the company to the next day
 * must not give anyone a fresh start.
 */
@Component
public class RateLimiter {

    /** How many times one address may do something within a stretch of time. */
    public record Limit(String name, int times, Duration within) {
    }

    public static final Limit CHATS = new Limit("chats", 30, Duration.ofMinutes(10));
    public static final Limit ZIP_CODES = new Limit("zip codes", 30, Duration.ofMinutes(10));
    public static final Limit DETAILS = new Limit("details", 10, Duration.ofMinutes(10));
    public static final Limit QUESTIONS = new Limit("questions", 5, Duration.ofMinutes(10));
    public static final Limit HELP = new Limit("help", 120, Duration.ofMinutes(1));
    public static final Limit LINKS = new Limit("links", 30, Duration.ofMinutes(10));
    public static final Limit NEW_LINKS = new Limit("new links", 5, Duration.ofMinutes(10));

    /** Wrong sign-ins from one address, whatever the account. One account's own pause is in SessionService. */
    public static final Limit WRONG_SIGN_INS = new Limit("wrong sign-ins", 20, Duration.ofMinutes(10));
    /** The buttons of the sign-in page need no password, and each press starts a session. */
    public static final Limit DEMO_SIGN_INS = new Limit("demo sign-ins", 300, Duration.ofMinutes(10));

    private static final int MOST_ADDRESSES = 20_000;

    private record Count(long startedAt, int times) {
    }

    private final Map<String, Count> counts = new ConcurrentHashMap<>();
    private final double factor;

    /**
     * `factor` makes every limit wider or narrower at once: 1 is as written here, 10 is ten times as
     * many (a class behind one address), and 0 switches the limits off.
     */
    public RateLimiter(@Value("${homeification.rate-limits}") double factor) {
        this.factor = factor;
    }

    /** Counts this request, and refuses it if this address has reached the limit. */
    public void check(HttpServletRequest request, Limit limit) {
        if (count(request, limit) > most(limit)) {
            throw new ApiErrors.TooMany(TOO_MANY);
        }
    }

    /** Refuses when this address has already reached the limit, without counting this request. */
    public void checkOnly(HttpServletRequest request, Limit limit) {
        Count count = counts.get(key(request, limit));
        if (count != null && System.currentTimeMillis() - count.startedAt() < limit.within().toMillis()
                && count.times() >= most(limit)) {
            throw new ApiErrors.TooMany(TOO_MANY);
        }
    }

    /** Counts something that went wrong for this address, such as a wrong password. */
    public void note(HttpServletRequest request, Limit limit) {
        count(request, limit);
    }

    public static final String TOO_MANY = "That's too many tries. Please wait a few minutes, and try again.";

    private long most(Limit limit) {
        return factor <= 0 ? Long.MAX_VALUE : Math.max(1, Math.round(limit.times() * factor));
    }

    /**
     * The visitor's address. Behind a load balancer it is the address the balancer passes on, but only
     * when the setting says we trust one (see `server.forward-headers-strategy`). Without it a visitor
     * could write any address in a header and never reach a limit.
     */
    private static String key(HttpServletRequest request, Limit limit) {
        return limit.name() + "|" + request.getRemoteAddr();
    }

    private int count(HttpServletRequest request, Limit limit) {
        long now = System.currentTimeMillis();
        long length = limit.within().toMillis();
        if (counts.size() > MOST_ADDRESSES) {
            counts.values().removeIf(count -> now - count.startedAt() >= Duration.ofMinutes(10).toMillis());
        }
        return counts.compute(key(request, limit), (key, old) ->
                old == null || now - old.startedAt() >= length ? new Count(now, 1) : new Count(old.startedAt(), old.times() + 1))
                .times();
    }

    /** Everyone starts counting again. Used when the demo starts over. */
    public void forgetEveryone() {
        counts.clear();
    }
}
