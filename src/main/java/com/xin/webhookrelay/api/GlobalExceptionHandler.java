package com.xin.webhookrelay.api;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

// Catches exceptions thrown by any controller and turns them into the same clean JSON.
// Without this, each kind of error comes back in a slightly different shape.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Our own code: new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"), etc.
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> handleStatus(ResponseStatusException e, HttpServletRequest request) {
        return build(e.getStatusCode(), e.getReason(), request);
    }

    // @Valid failed, e.g. a blank name or a bad targetUrl. Lists every bad field.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e, HttpServletRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        ApiError body = new ApiError(Instant.now(), 400, "Bad Request",
                "Validation failed", request.getRequestURI(), fields);
        return ResponseEntity.badRequest().body(body);
    }

    // /api/events/abc when a number was expected (your EVENT_ID mistake from Day 4).
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        String message = "'" + e.getValue() + "' is not a valid value for " + e.getName();
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    // Broken JSON in the request body.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "Request body is missing or is not valid JSON", request);
    }

    // A path that matches no controller, like /api/events/1/reply.
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> handleNotFound(NoResourceFoundException e, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "No such endpoint", request);
    }

    // Everything else. Spring's own errors (wrong HTTP method, wrong Content-Type...) carry
    // their status, so keep it. Anything left is a bug: log it for you, show callers no stack trace.
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handleOther(Exception e, HttpServletRequest request) {
        if (e instanceof ErrorResponse springError) {
            return build(springError.getStatusCode(), springError.getBody().getDetail(), request);
        }
        log.error("Unexpected error on {}", request.getRequestURI(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong", request);
    }

    private static ResponseEntity<ApiError> build(HttpStatusCode code, String message, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(code.value());
        String error = status != null ? status.getReasonPhrase() : "Error";
        return ResponseEntity.status(code).body(ApiError.of(code.value(), error, message, request.getRequestURI()));
    }
}