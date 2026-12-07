package com.example.waitlist.service;

import java.util.List;

/**
 * Persistence port for one offering's enrollment and waitlist state.
 * Implementations are NOT required to be thread-safe: {@link WaitlistService} serialises all access.
 * A durable implementation (JPA/DynamoDB) must make each service operation one atomic unit.
 */
public interface EnrollmentStore {

    boolean isEnrolled(String learnerId);

    boolean isWaitlisted(String learnerId);

    int enrolledCount();

    /** @throws IllegalStateException if the learner is already enrolled (invariant guard) */
    void addEnrolled(String learnerId);

    /** @return true if the learner was enrolled and has been removed */
    boolean removeEnrolled(String learnerId);

    /** Appends at the tail. @throws IllegalStateException if already waitlisted (invariant guard) */
    void addToWaitlist(String learnerId);

    /** @return true if the learner was waitlisted and has been removed */
    boolean removeFromWaitlist(String learnerId);

    /** 1-based position, or 0 if not waitlisted. */
    int waitlistPosition(String learnerId);

    List<String> enrolledSnapshot();

    /** Copy of the waitlist in FIFO order (safe to iterate while mutating the store). */
    List<String> waitlistSnapshot();
}
