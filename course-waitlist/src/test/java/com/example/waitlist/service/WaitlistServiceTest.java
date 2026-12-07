package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.DropOutcome;
import com.example.waitlist.domain.DropResult;
import com.example.waitlist.domain.EnrollOutcome;
import com.example.waitlist.domain.EnrollResult;
import com.example.waitlist.domain.OfferingSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaitlistServiceTest {

    private static final String PREREQ = "CS101";

    private InMemoryLearnerRecords records;
    private WaitlistService service;

    @BeforeEach
    void setUp() {
        records = new InMemoryLearnerRecords();
        service = newService(2, Set.of(PREREQ));
    }

    private WaitlistService newService(int capacity, Set<String> prerequisites) {
        return new WaitlistService(new CourseOffering("CS201", capacity, prerequisites),
                new InMemoryEnrollmentStore(), records);
    }

    /** Learner who has completed the prerequisite. */
    private String eligible(String id) {
        records.markCompleted(id, PREREQ);
        return id;
    }

    /** Asserts the structural invariants documented on WaitlistService. */
    private void assertInvariants() {
        OfferingSnapshot s = service.snapshot();
        assertTrue(s.enrolled().size() <= s.capacity(), "enrolled must not exceed capacity");
        assertEquals(s.enrolled().size(), new HashSet<>(s.enrolled()).size(), "no duplicate enrollments");
        assertEquals(s.waitlist().size(), new HashSet<>(s.waitlist()).size(), "no duplicate waitlist entries");
        Set<String> overlap = new HashSet<>(s.enrolled());
        overlap.retainAll(s.waitlist());
        assertTrue(overlap.isEmpty(), "learner must not be enrolled and waitlisted: " + overlap);
        if (s.enrolled().size() < s.capacity()) {
            for (String waiting : s.waitlist()) {
                assertFalse(records.completedCourses(waiting).containsAll(Set.of(PREREQ)),
                        "free seat while eligible learner waits: " + waiting);
            }
        }
    }

    // ---- 1. available capacity -------------------------------------------------

    @Test
    @DisplayName("enrolls an eligible learner when capacity remains")
    void enrollsWhenCapacityRemains() {
        EnrollResult r = service.enroll(eligible("adi"));

        assertEquals(EnrollOutcome.ENROLLED, r.outcome());
        assertNull(r.waitlistPosition());
        assertEquals(List.of("adi"), service.snapshot().enrolled());
        assertTrue(service.snapshot().waitlist().isEmpty());
        assertInvariants();
    }

    @Test
    @DisplayName("fills every seat up to capacity")
    void fillsToCapacity() {
        assertEquals(EnrollOutcome.ENROLLED, service.enroll(eligible("a")).outcome());
        assertEquals(EnrollOutcome.ENROLLED, service.enroll(eligible("b")).outcome());
        assertEquals(List.of("a", "b"), service.snapshot().enrolled());
        assertInvariants();
    }

    @Test
    @DisplayName("trims whitespace so ' adi ' and 'adi' are the same learner")
    void normalisesLearnerId() {
        service.enroll(eligible("adi"));
        EnrollResult r = service.enroll("  adi  ");

        assertEquals(EnrollOutcome.ALREADY_ENROLLED, r.outcome());
        assertEquals(List.of("adi"), service.snapshot().enrolled());
    }

    // ---- 2. full capacity ------------------------------------------------------

    @Test
    @DisplayName("waitlists eligible learners once the course is full, in arrival order")
    void waitlistsWhenFull() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));

        EnrollResult c = service.enroll(eligible("c"));
        EnrollResult d = service.enroll(eligible("d"));

        assertEquals(EnrollOutcome.WAITLISTED, c.outcome());
        assertEquals(Integer.valueOf(1), c.waitlistPosition());
        assertEquals(EnrollOutcome.WAITLISTED, d.outcome());
        assertEquals(Integer.valueOf(2), d.waitlistPosition());
        assertEquals(List.of("a", "b"), service.snapshot().enrolled());
        assertEquals(List.of("c", "d"), service.snapshot().waitlist());
        assertInvariants();
    }

    // ---- 3. duplicate requests -------------------------------------------------

    @Test
    @DisplayName("duplicate enroll of an enrolled learner creates no second record")
    void duplicateEnrollmentIsIdempotent() {
        service.enroll(eligible("a"));
        EnrollResult again = service.enroll("a");

        assertEquals(EnrollOutcome.ALREADY_ENROLLED, again.outcome());
        assertEquals(List.of("a"), service.snapshot().enrolled());
        assertInvariants();
    }

    @Test
    @DisplayName("duplicate enroll of a waitlisted learner keeps one entry and original position")
    void duplicateWaitlistRequestIsIdempotent() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));

        EnrollResult again = service.enroll("c");

        assertEquals(EnrollOutcome.ALREADY_WAITLISTED, again.outcome());
        assertEquals(Integer.valueOf(1), again.waitlistPosition());
        assertEquals(List.of("c", "d"), service.snapshot().waitlist());
        assertInvariants();
    }

    // ---- 4. FIFO promotion -----------------------------------------------------

    @Test
    @DisplayName("drop promotes the earliest waitlisted learner (FIFO), one seat at a time")
    void fifoPromotion() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));
        service.enroll(eligible("e"));

        DropResult first = service.drop("a");
        assertEquals(DropOutcome.DROPPED_ENROLLMENT, first.outcome());
        assertEquals(List.of("c"), first.promoted());
        assertEquals(List.of("b", "c"), service.snapshot().enrolled());
        assertEquals(List.of("d", "e"), service.snapshot().waitlist());

        DropResult second = service.drop("b");
        assertEquals(List.of("d"), second.promoted());
        assertEquals(List.of("c", "d"), service.snapshot().enrolled());
        assertEquals(List.of("e"), service.snapshot().waitlist());
        assertInvariants();
    }

    @Test
    @DisplayName("drop with an empty waitlist just frees the seat")
    void dropWithEmptyWaitlist() {
        service.enroll(eligible("a"));
        DropResult r = service.drop("a");

        assertEquals(DropOutcome.DROPPED_ENROLLMENT, r.outcome());
        assertTrue(r.promoted().isEmpty());
        assertTrue(service.snapshot().enrolled().isEmpty());
        assertInvariants();
    }

    @Test
    @DisplayName("a dropped learner may rejoin and is queued at the back when full")
    void droppedLearnerCanRejoinAtTheBack() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.drop("a"); // c promoted

        EnrollResult r = service.enroll("a");

        assertEquals(EnrollOutcome.WAITLISTED, r.outcome());
        assertEquals(Integer.valueOf(1), r.waitlistPosition());
        assertInvariants();
    }

    // ---- 5. prerequisite failure ----------------------------------------------

    @Test
    @DisplayName("ineligible learner is neither enrolled nor waitlisted when seats are free")
    void ineligibleRejectedWithFreeSeats() {
        EnrollResult r = service.enroll("nobody");

        assertEquals(EnrollOutcome.INELIGIBLE, r.outcome());
        assertTrue(service.snapshot().enrolled().isEmpty());
        assertTrue(service.snapshot().waitlist().isEmpty());
    }

    @Test
    @DisplayName("ineligible learner is not waitlisted when the course is full")
    void ineligibleRejectedWhenFull() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));

        EnrollResult r = service.enroll("nobody");

        assertEquals(EnrollOutcome.INELIGIBLE, r.outcome());
        assertTrue(service.snapshot().waitlist().isEmpty());
        assertInvariants();
    }

    @Test
    @DisplayName("all prerequisites are required; a partial set is ineligible")
    void allPrerequisitesRequired() {
        service = newService(2, Set.of("CS101", "MATH100"));
        records.markCompleted("half", "CS101");
        records.setCompleted("full", Set.of("CS101", "MATH100", "EXTRA"));

        assertEquals(EnrollOutcome.INELIGIBLE, service.enroll("half").outcome());
        assertEquals(EnrollOutcome.ENROLLED, service.enroll("full").outcome());
    }

    @Test
    @DisplayName("an offering with no prerequisites admits everyone")
    void noPrerequisites() {
        service = newService(1, Set.of());
        assertEquals(EnrollOutcome.ENROLLED, service.enroll("anyone").outcome());
    }

    // ---- 6. skip-and-retain policy --------------------------------------------

    @Test
    @DisplayName("ineligible learner at the queue front is skipped, keeps their place, next eligible is promoted")
    void ineligibleAtFrontIsSkippedAndRetained() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));
        records.revoke("c", PREREQ); // c's record changed while waiting

        DropResult r = service.drop("a");

        assertEquals(List.of("d"), r.promoted());
        assertEquals(List.of("c"), r.skippedIneligible());
        assertEquals(List.of("b", "d"), service.snapshot().enrolled());
        assertEquals(List.of("c"), service.snapshot().waitlist());
        assertInvariants();
    }

    @Test
    @DisplayName("a retained learner who regains eligibility is promoted ahead of later arrivals")
    void retainedLearnerKeepsPriority() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));
        records.revoke("c", PREREQ);
        service.drop("a");                 // d promoted, c retained
        records.markCompleted("c", PREREQ); // c eligible again

        DropResult r = service.drop("b");

        assertEquals(List.of("c"), r.promoted());
        assertEquals(List.of("d", "c"), service.snapshot().enrolled());
        assertInvariants();
    }

    @Test
    @DisplayName("if every waiter is ineligible the seat stays free and nobody ineligible is promoted")
    void allWaitersIneligibleLeavesSeatFree() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        records.revoke("c", PREREQ);

        DropResult r = service.drop("a");

        assertTrue(r.promoted().isEmpty());
        assertEquals(List.of("c"), r.skippedIneligible());
        assertEquals(List.of("b"), service.snapshot().enrolled());
        assertEquals(List.of("c"), service.snapshot().waitlist());
        assertInvariants();
    }

    @Test
    @DisplayName("a newcomer cannot overtake a waiter who has become eligible again")
    void newcomerDoesNotOvertakeWaiter() {
        service = newService(1, Set.of(PREREQ));
        service.enroll(eligible("a"));
        service.enroll(eligible("c"));
        records.revoke("c", PREREQ);
        service.drop("a");                  // seat free, c skipped
        records.markCompleted("c", PREREQ); // c eligible again

        EnrollResult e = service.enroll(eligible("e"));

        assertEquals(EnrollOutcome.WAITLISTED, e.outcome());
        assertEquals(List.of("c"), service.snapshot().enrolled());
        assertEquals(List.of("e"), service.snapshot().waitlist());
        assertInvariants();
    }

    @Test
    @DisplayName("an already-enrolled learner whose record later changes still reports ALREADY_ENROLLED")
    void enrolledLearnerNotReevaluated() {
        service.enroll(eligible("a"));
        records.revoke("a", PREREQ);

        assertEquals(EnrollOutcome.ALREADY_ENROLLED, service.enroll("a").outcome());
    }

    // ---- 7. invalid / repeated drops ------------------------------------------

    @Test
    @DisplayName("null and blank learner ids are rejected for enroll and drop without touching state")
    void invalidRequests() {
        service.enroll(eligible("a"));
        OfferingSnapshot before = service.snapshot();

        for (String bad : new String[]{null, "", "   ", "\t\n"}) {
            assertEquals(EnrollOutcome.INVALID_REQUEST, service.enroll(bad).outcome());
            assertEquals(DropOutcome.INVALID_REQUEST, service.drop(bad).outcome());
        }
        assertEquals(before, service.snapshot());
    }

    @Test
    @DisplayName("dropping an unknown learner returns NOT_REGISTERED and changes nothing")
    void dropUnknownLearner() {
        service.enroll(eligible("a"));
        OfferingSnapshot before = service.snapshot();

        DropResult r = service.drop("ghost");

        assertEquals(DropOutcome.NOT_REGISTERED, r.outcome());
        assertEquals(before, service.snapshot());
    }

    @Test
    @DisplayName("repeating a drop is harmless: no second seat opens and nobody extra is promoted")
    void repeatedDropDoesNotPromoteTwice() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));

        service.drop("a");                   // c promoted
        OfferingSnapshot afterFirst = service.snapshot();
        DropResult second = service.drop("a");

        assertEquals(DropOutcome.NOT_REGISTERED, second.outcome());
        assertTrue(second.promoted().isEmpty());
        assertEquals(afterFirst, service.snapshot());
        assertEquals(List.of("b", "c"), service.snapshot().enrolled());
        assertEquals(List.of("d"), service.snapshot().waitlist());
        assertInvariants();
    }

    @Test
    @DisplayName("a waitlisted learner can leave the queue without affecting capacity or enrolled learners")
    void dropFromWaitlist() {
        service.enroll(eligible("a"));
        service.enroll(eligible("b"));
        service.enroll(eligible("c"));
        service.enroll(eligible("d"));

        DropResult r = service.drop("c");

        assertEquals(DropOutcome.REMOVED_FROM_WAITLIST, r.outcome());
        assertTrue(r.promoted().isEmpty());
        assertEquals(List.of("a", "b"), service.snapshot().enrolled());
        assertEquals(List.of("d"), service.snapshot().waitlist());

        // and the departed learner is never promoted later
        DropResult next = service.drop("a");
        assertEquals(List.of("d"), next.promoted());
        assertInvariants();
    }

    // ---- model guards ----------------------------------------------------------

    @Test
    @DisplayName("offering rejects non-positive capacity and blank code")
    void offeringValidation() {
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering("CS201", 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering(" ", 5, Set.of()));
    }

    @Test
    @DisplayName("store refuses duplicate inserts as a last line of defence")
    void storeRejectsDuplicates() {
        InMemoryEnrollmentStore store = new InMemoryEnrollmentStore();
        store.addEnrolled("a");
        store.addToWaitlist("b");

        assertThrows(IllegalStateException.class, () -> store.addEnrolled("a"));
        assertThrows(IllegalStateException.class, () -> store.addToWaitlist("b"));
    }
}
