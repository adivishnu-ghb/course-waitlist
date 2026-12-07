package com.example.waitlist.web;

import com.example.waitlist.domain.DropResult;
import com.example.waitlist.domain.EnrollResult;
import com.example.waitlist.domain.OfferingSnapshot;
import com.example.waitlist.service.WaitlistService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter layer for enrollment/drop/snapshot operations; maps service outcomes to HTTP status codes.
 * All business logic and rules live in {@link WaitlistService}; this layer is a thin HTTP-to-domain translator.
 */
@RestController
@RequestMapping("/api/v1/offering")
public class EnrollmentController {

    private final WaitlistService service;

    public EnrollmentController(WaitlistService service) {
        this.service = service;
    }

    @PostMapping("/enrollments")
    public ResponseEntity<EnrollResult> enroll(@RequestBody EnrollRequest request) {
        EnrollResult result = service.enroll(request.learnerId());
        HttpStatus status = switch (result.outcome()) {
            case ENROLLED -> HttpStatus.CREATED;                       // 201
            case WAITLISTED -> HttpStatus.ACCEPTED;                    // 202
            case ALREADY_ENROLLED, ALREADY_WAITLISTED -> HttpStatus.OK; // 200, idempotent retry
            case INELIGIBLE -> HttpStatus.UNPROCESSABLE_ENTITY;        // 422
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;            // 400
        };
        return ResponseEntity.status(status).body(result);
    }

    @DeleteMapping("/enrollments/{learnerId}")
    public ResponseEntity<DropResult> drop(@PathVariable String learnerId) {
        DropResult result = service.drop(learnerId);
        HttpStatus status = switch (result.outcome()) {
            case DROPPED_ENROLLMENT, REMOVED_FROM_WAITLIST -> HttpStatus.OK;
            case NOT_REGISTERED -> HttpStatus.NOT_FOUND;               // 404 (repeat drops land here)
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(result);
    }

    @GetMapping
    public OfferingSnapshot snapshot() {
        return service.snapshot();
    }
}
