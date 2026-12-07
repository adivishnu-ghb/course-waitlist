package com.example.waitlist.service;

import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * Test decorator: parks the calling thread for a few microseconds before every store call.
 * This widens the window between a check ("is there a free seat?") and the write that follows,
 * so a missing or broken lock in WaitlistService fails the concurrency tests reliably even on
 * machines with few cores. With correct locking it only makes the tests slightly slower.
 */
class RaceWideningStore implements EnrollmentStore {

    private final EnrollmentStore delegate = new InMemoryEnrollmentStore();

    private static void pause() {
        LockSupport.parkNanos(20_000);
    }

    @Override public boolean isEnrolled(String id) { pause(); return delegate.isEnrolled(id); }
    @Override public boolean isWaitlisted(String id) { pause(); return delegate.isWaitlisted(id); }
    @Override public int enrolledCount() { pause(); return delegate.enrolledCount(); }
    @Override public void addEnrolled(String id) { pause(); delegate.addEnrolled(id); }
    @Override public boolean removeEnrolled(String id) { pause(); return delegate.removeEnrolled(id); }
    @Override public void addToWaitlist(String id) { pause(); delegate.addToWaitlist(id); }
    @Override public boolean removeFromWaitlist(String id) { pause(); return delegate.removeFromWaitlist(id); }
    @Override public int waitlistPosition(String id) { pause(); return delegate.waitlistPosition(id); }
    @Override public List<String> enrolledSnapshot() { pause(); return delegate.enrolledSnapshot(); }
    @Override public List<String> waitlistSnapshot() { pause(); return delegate.waitlistSnapshot(); }
}
