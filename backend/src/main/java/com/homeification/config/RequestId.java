package com.homeification.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request a number of its own. The number is in every log line the request writes, and
 * in the answer's `X-Request-Id` header, so an error someone reports can be found in the logs.
 * A request that ends in an error of ours (500 or above) also gets a log line of its own.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestId extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String KEY = "requestId";

    private static final Logger log = LoggerFactory.getLogger(RequestId.class);

    /** The number of the request this thread is answering, or "none" outside a request. */
    public static String current() {
        String id = MDC.get(KEY);
        return id == null ? "none" : id;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Always our own number: a visitor can't choose what is written in our logs.
        String id = UUID.randomUUID().toString().substring(0, 13);
        MDC.put(KEY, id);
        response.setHeader(HEADER, id);
        try {
            chain.doFilter(request, response);
        } finally {
            // The health check answers 503 while the backend starts: that is its answer, not an error of ours.
            if (response.getStatus() >= 500 && !request.getRequestURI().startsWith("/actuator/")) {
                // The address without its question mark: a private link never goes into the logs.
                log.error("{} {} ended with {}", request.getMethod(), request.getRequestURI(), response.getStatus());
            }
            MDC.remove(KEY);
        }
    }
}
