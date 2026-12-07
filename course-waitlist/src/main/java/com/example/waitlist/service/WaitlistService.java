package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.DropOutcome;
import com.example.waitlist.domain.DropResult;
import com.example.waitlist.domain.EnrollOutcome;
import com.example.waitlist.domain.EnrollResult;
import com.example.waitlist.domain.OfferingSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages enrollment, drop, and FIFO waitlist promotion for a single course offering with prerequisite eligibility.
 * Ineligible learners at enrollment time are rejected; if ineligible while waiting, they are skipped but retain their position.
 * All operations are serialized under a single {@link ReentrantLock} to maintain invariants: enrolled &le; capacity, no duplicates, and earliest eligible waiter gets promoted.
 */
public class WaitlistService {

    private final CourseOffering offering;
    private final EnrollmentStore store;
    private final LearnerRecords records;
    private final ReentrantLock lock = new ReentrantLock();

    public WaitlistService(CourseOffering offering, EnrollmentStore store, LearnerRecords records) {
        this.offering = offering;
        this.store = store;
        this.records = records;
    }

    public EnrollResult enroll(String rawLearnerId) {
        String learnerId = normalize(rawLearnerId);
        if (learnerId == null) {
            return new EnrollResult(EnrollOutcome.INVALID_REQUEST, null, null,
                    "learnerId must not be null or blank");
        }
        lock.lock();
        try {
            if (store.isEnrolled(learnerId)) {
                return new EnrollResult(EnrollOutcome.ALREADY_ENROLLED, learnerId, null,
                        "Learner is already enrolled");
            }
            if (store.isWaitlisted(learnerId)) {
                int position = store.waitlistPosition(learnerId);
                return new EnrollResult(EnrollOutcome.ALREADY_WAITLISTED, learnerId, position,
                        "Learner is already on the waitlist at position " + position);
            }
            if (!isEligible(learnerId)) {
                return new EnrollResult(EnrollOutcome.INELIGIBLE, learnerId, null,
                        "Learner has not completed the prerequisites " + offering.prerequisites());
            }
            // Fill any free seats from the queue first so a newcomer can never overtake a waiter
            // (only matters if a skipped learner has since become eligible).
            promoteFromWaitlist(new ArrayList<>(), new ArrayList<>());

            if (store.enrolledCount() < offering.capacity()) {
                store.addEnrolled(learnerId);
                return new EnrollResult(EnrollOutcome.ENROLLED, learnerId, null, "Enrolled");
            }
            store.addToWaitlist(learnerId);
            int position = store.waitlistPosition(learnerId);
            return new EnrollResult(EnrollOutcome.WAITLISTED, learnerId, position,
                    "Course is full; added to waitlist at position " + position);
        } finally {
            lock.unlock();
        }
    }

    public DropResult drop(String rawLearnerId) {
        String learnerId = normalize(rawLearnerId);
        if (learnerId == null) {
            return new DropResult(DropOutcome.INVALID_REQUEST, null, List.of(), List.of(),
                    "learnerId must not be null or blank");
        }
        lock.lock();
        try {
            if (store.removeEnrolled(learnerId)) {
                List<String> promoted = new ArrayList<>();
                List<String> skipped = new ArrayList<>();
                promoteFromWaitlist(promoted, skipped);
                return new DropResult(DropOutcome.DROPPED_ENROLLMENT, learnerId,
                        List.copyOf(promoted), List.copyOf(skipped), "Enrollment dropped");
            }
            if (store.removeFromWaitlist(learnerId)) {
                return new DropResult(DropOutcome.REMOVED_FROM_WAITLIST, learnerId, List.of(), List.of(),
                        "Removed from waitlist");
            }
            return new DropResult(DropOutcome.NOT_REGISTERED, learnerId, List.of(), List.of(),
                    "Learner is neither enrolled nor waitlisted");
        } finally {
            lock.unlock();
        }
    }

    public OfferingSnapshot snapshot() {
        lock.lock();
        try {
            return new OfferingSnapshot(offering.code(), offering.capacity(),
                    store.enrolledSnapshot(), store.waitlistSnapshot());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Walks the queue head-to-tail once, promoting eligible learners while seats are free.
     * Ineligible learners passed over are reported in {@code skipped} and left in place.
     * Caller MUST hold the lock.
     */
    private void promoteFromWaitlist(List<String> promoted, List<String> skipped) {
        for (String candidate : store.waitlistSnapshot()) {
            if (store.enrolledCount() >= offering.capacity()) {
                return;
            }
            if (isEligible(candidate)) {
                store.removeFromWaitlist(candidate);
                store.addEnrolled(candidate);
                promoted.add(candidate);
            } else {
                skipped.add(candidate);
            }
        }
    }

    private boolean isEligible(String learnerId) {
        return records.completedCourses(learnerId).containsAll(offering.prerequisites());
    }

    private static String normalize(String learnerId) {
        if (learnerId == null) {
            return null;
        }
        String trimmed = learnerId.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
