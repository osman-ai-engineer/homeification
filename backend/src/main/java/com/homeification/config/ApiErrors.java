package com.homeification.config;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns the backend's refusals into short answers the website can show. */
@RestControllerAdvice
public class ApiErrors {

    /** Something asked for doesn't exist. */
    public static class NotFound extends RuntimeException {
        public NotFound(String message) {
            super(message);
        }
    }

    /** One of the company's rules says no. The message is shown to whoever asked. */
    public static class Refused extends RuntimeException {
        public Refused(String message) {
            super(message);
        }
    }

    /** Someone asks too often. The public pages have a limit for each address. */
    public static class TooMany extends RuntimeException {
        public TooMany(String message) {
            super(message);
        }
    }

    @ExceptionHandler(Refused.class)
    ResponseEntity<Map<String, String>> refused(Refused e) {
        return answer(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(TooMany.class)
    ResponseEntity<Map<String, String>> tooMany(TooMany e) {
        return answer(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    @ExceptionHandler(NotFound.class)
    ResponseEntity<Map<String, String>> notFound(NotFound e) {
        return answer(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<Map<String, String>> wrongPassword(BadCredentialsException e) {
        return answer(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> notValid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .findFirst().orElse("Something in the form isn't right.");
        return answer(HttpStatus.BAD_REQUEST, message);
    }

    /** An upload that is far too big is stopped before any rule sees it. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> tooBig(MaxUploadSizeExceededException e) {
        return answer(HttpStatus.BAD_REQUEST, "That is too big. A photo or a document can be 5 MB at most, "
                + "and at most 6 files at a time.");
    }

    /** A form that should carry files, and doesn't. */
    @ExceptionHandler({MultipartException.class, HttpMediaTypeNotSupportedException.class})
    ResponseEntity<Map<String, String>> noFiles(Exception e) {
        return answer(HttpStatus.BAD_REQUEST, "The request couldn't be read.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> notReadable(HttpMessageNotReadableException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof BodySize.TooBig) {
                return answer(HttpStatus.CONTENT_TOO_LARGE, BodySize.TOO_BIG);
            }
        }
        return answer(HttpStatus.BAD_REQUEST, "The request couldn't be read.");
    }

    /** A number in the address that isn't a number, for example. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, String>> wrongKind(MethodArgumentTypeMismatchException e) {
        return answer(HttpStatus.BAD_REQUEST, "The request couldn't be read.");
    }

    /**
     * Anything nobody expected. The visitor gets one plain sentence and the number of the request,
     * never the error itself. The error goes into the log with the same number.
     */
    @ExceptionHandler(Exception.class)
    Object unexpected(Exception e, HttpServletRequest request) throws Exception {
        // Spring Security answers these itself: "Sign in first." and "Your role can't do this."
        if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
            throw e;
        }
        // What Spring already knows how to refuse: an address that doesn't exist, a method that isn't allowed.
        if (e instanceof ErrorResponse known && !known.getStatusCode().is5xxServerError()) {
            HttpStatus status = HttpStatus.valueOf(known.getStatusCode().value());
            if (status == HttpStatus.NOT_FOUND && isAPageSomeoneOpened(request)) {
                // The website has its own "This page doesn't exist", with the way back.
                return new ModelAndView("forward:/index.html");
            }
            return answer(status, status == HttpStatus.NOT_FOUND ? "That address doesn't exist." : "The request couldn't be read.");
        }
        if (hasACharacterNobodyCanType(e)) {
            return answer(HttpStatus.BAD_REQUEST, "The request couldn't be read.");
        }
        log.error("{} {} failed", request.getMethod(), request.getRequestURI(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "message", WENT_WRONG, "requestId", RequestId.current()));
    }

    /**
     * PostgreSQL keeps every character in a text except number zero, and refuses it with this code.
     * No keyboard types it, so it is the sender's mistake and not ours.
     */
    private static boolean hasACharacterNobodyCanType(Exception e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException refused && "22021".equals(refused.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAPageSomeoneOpened(HttpServletRequest request) {
        String address = request.getRequestURI();
        String accepts = request.getHeader("Accept");
        return "GET".equals(request.getMethod()) && accepts != null && accepts.contains("text/html")
                && !address.startsWith("/api/") && !address.startsWith("/actuator") && !address.contains(".");
    }

    public static final String WENT_WRONG = "Something went wrong on our side. Please try again in a moment.";

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    private static ResponseEntity<Map<String, String>> answer(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
