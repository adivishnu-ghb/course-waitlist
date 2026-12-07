package com.example.waitlist.domain;

/** @param waitlistPosition 1-based position when the learner is on the waitlist, otherwise null */
public record EnrollResult(EnrollOutcome outcome, String learnerId, Integer waitlistPosition, String message) {
}
