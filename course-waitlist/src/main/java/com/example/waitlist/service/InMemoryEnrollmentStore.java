package com.example.waitlist.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Insertion-ordered sets: O(1) membership, FIFO order preserved, duplicates impossible by construction. */
public class InMemoryEnrollmentStore implements EnrollmentStore {

    private final Set<String> enrolled = new LinkedHashSet<>();
    private final Set<String> waitlist = new LinkedHashSet<>();

    @Override
    public boolean isEnrolled(String learnerId) {
        return enrolled.contains(learnerId);
    }

    @Override
    public boolean isWaitlisted(String learnerId) {
        return waitlist.contains(learnerId);
    }

    @Override
    public int enrolledCount() {
        return enrolled.size();
    }

    @Override
    public void addEnrolled(String learnerId) {
        if (!enrolled.add(learnerId)) {
            throw new IllegalStateException("Learner already enrolled: " + learnerId);
        }
    }

    @Override
    public boolean removeEnrolled(String learnerId) {
        return enrolled.remove(learnerId);
    }

    @Override
    public void addToWaitlist(String learnerId) {
        if (!waitlist.add(learnerId)) {
            throw new IllegalStateException("Learner already waitlisted: " + learnerId);
        }
    }

    @Override
    public boolean removeFromWaitlist(String learnerId) {
        return waitlist.remove(learnerId);
    }

    @Override
    public int waitlistPosition(String learnerId) {
        int position = 1;
        for (String id : waitlist) {
            if (id.equals(learnerId)) {
                return position;
            }
            position++;
        }
        return 0;
    }

    @Override
    public List<String> enrolledSnapshot() {
        return new ArrayList<>(enrolled);
    }

    @Override
    public List<String> waitlistSnapshot() {
        return new ArrayList<>(waitlist);
    }
}
