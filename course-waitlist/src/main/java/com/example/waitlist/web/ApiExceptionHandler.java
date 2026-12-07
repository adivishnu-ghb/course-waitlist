package com.example.waitlist.web;

import com.example.waitlist.domain.EnrollOutcome;
import com.example.waitlist.domain.EnrollResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Requests rejected by Spring before they reach the controller (unparseable JSON, missing body,
 * learnerId of the wrong JSON type, wrong Content-Type) get the same result shape as every other
 * outcome, instead of Spring's generic error page. The service is never called, so state is untouched.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final String EXPECTED = "Expected a JSON body like {\"learnerId\":\"alice\"}";

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<EnrollResult> unreadableBody(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(invalid("Malformed request body. " + EXPECTED));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<EnrollResult> unsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(invalid("Content-Type must be application/json. " + EXPECTED));
    }

    private static EnrollResult invalid(String message) {
        return new EnrollResult(EnrollOutcome.INVALID_REQUEST, null, null, message);
    }
}
