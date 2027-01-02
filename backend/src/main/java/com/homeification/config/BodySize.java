package com.homeification.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuses a request whose body is far too big, before anything reads it.
 * The two addresses that take photos and documents have their own, larger limits (see
 * application.properties); everything else the website sends is a small piece of JSON.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class BodySize extends OncePerRequestFilter {

    /** A customer sends their photos, and an employee the photos of a visit. */
    private static final Pattern TAKES_FILES = Pattern.compile("/api/(my/requests|operations/visits)/[^/]+/photos");

    static final String TOO_BIG = "That is too much to send at once.";

    /** Thrown while reading a body that has no length in its headers, and turns out too long. */
    public static class TooBig extends IOException {
        public TooBig() {
            super(TOO_BIG);
        }
    }

    private final long most;

    public BodySize(@Value("${homeification.max-body-bytes}") long most) {
        this.most = most;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String type = request.getContentType();
        boolean form = type != null && type.toLowerCase().startsWith(MediaType.MULTIPART_FORM_DATA_VALUE);
        if (form && TAKES_FILES.matcher(request.getRequestURI()).matches()) {
            chain.doFilter(request, response);
            return;
        }
        long length = request.getContentLengthLong();
        // The server reads a form with files by itself, past the count below. So one that doesn't say
        // its length is refused too: no other address takes files.
        if (length > most || (form && length < 0)) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"" + TOO_BIG + "\"}");
            return;
        }
        // A body sent in pieces says no length: count it while it is read.
        chain.doFilter(length < 0 ? new Counted(request, most) : request, response);
    }

    private static final class Counted extends HttpServletRequestWrapper {

        private final long most;

        Counted(HttpServletRequest request, long most) {
            super(request);
            this.most = most;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            ServletInputStream in = super.getInputStream();
            return new ServletInputStream() {
                private long read;

                @Override
                public int read() throws IOException {
                    int b = in.read();
                    if (b >= 0 && ++read > most) {
                        throw new TooBig();
                    }
                    return b;
                }

                @Override
                public int read(byte[] bytes, int off, int len) throws IOException {
                    int n = in.read(bytes, off, len);
                    if (n > 0 && (read += n) > most) {
                        throw new TooBig();
                    }
                    return n;
                }

                @Override
                public boolean isFinished() {
                    return in.isFinished();
                }

                @Override
                public boolean isReady() {
                    return in.isReady();
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    in.setReadListener(listener);
                }
            };
        }
    }
}
