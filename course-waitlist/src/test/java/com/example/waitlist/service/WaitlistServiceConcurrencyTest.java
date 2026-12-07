package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.DropOutcome;
import com.example.waitlist.domain.EnrollOutcome;
import com.example.waitlist.domain.OfferingSnapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hammers the service from many threads released at the same instant, then checks the invariants. */
class WaitlistServiceConcurrencyTest {

    private static final int CAPACITY = 10;

    private final InMemoryLearnerRecords records = new InMemoryLearnerRecords();
    private final WaitlistService service = new WaitlistService(
            new CourseOffering("CS201", CAPACITY, Set.of("CS101")), new RaceWideningStore(), records);

    private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        // One virtual thread per task so ALL tasks can wait on the start gate and be released together
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "workers did not start");
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("200 simultaneous enrolls never exceed capacity; the rest queue exactly once")
    void capacityNeverExceededUnderContention() throws Exception {
        List<Callable<EnrollOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            String id = "learner" + i;
            records.markCompleted(id, "CS101");
            tasks.add(() -> service.enroll(id).outcome());
        }

        List<EnrollOutcome> outcomes = runConcurrently(tasks);

        assertEquals(CAPACITY, outcomes.stream().filter(o -> o == EnrollOutcome.ENROLLED).count());
        assertEquals(190, outcomes.stream().filter(o -> o == EnrollOutcome.WAITLISTED).count());
        OfferingSnapshot s = service.snapshot();
        assertEquals(CAPACITY, s.enrolled().size());
        assertEquals(190, s.waitlist().size());
        assertEquals(200, new HashSet<>(concat(s.enrolled(), s.waitlist())).size(), "no learner lost or duplicated");
    }

    @Test
    @DisplayName("the same learner submitted from 64 threads produces exactly one record")
    void duplicateStormCreatesOneRecord() throws Exception {
        records.markCompleted("adi", "CS101");
        List<Callable<EnrollOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            tasks.add(() -> service.enroll("adi").outcome());
        }

        List<EnrollOutcome> outcomes = runConcurrently(tasks);

        assertEquals(1, outcomes.stream().filter(o -> o == EnrollOutcome.ENROLLED).count());
        assertEquals(63, outcomes.stream().filter(o -> o == EnrollOutcome.ALREADY_ENROLLED).count());
        assertEquals(List.of("adi"), service.snapshot().enrolled());
    }

    @Test
    @DisplayName("concurrent drops (including repeats) promote each waiter exactly once, in FIFO order")
    void concurrentDropsPromoteExactlyOnce() throws Exception {
        for (int i = 0; i < 40; i++) {
            records.markCompleted("learner" + i, "CS101");
            service.enroll("learner" + i);          // 0-9 enrolled, 10-39 waitlisted
        }
        List<Callable<DropOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < CAPACITY; i++) {
            String id = "learner" + i;
            tasks.add(() -> service.drop(id).outcome());
            tasks.add(() -> service.drop(id).outcome()); // deliberate duplicate drop
        }

        List<DropOutcome> outcomes = runConcurrently(tasks);

        assertEquals(CAPACITY, outcomes.stream().filter(o -> o == DropOutcome.DROPPED_ENROLLMENT).count());
        assertEquals(CAPACITY, outcomes.stream().filter(o -> o == DropOutcome.NOT_REGISTERED).count());
        OfferingSnapshot s = service.snapshot();
        assertEquals(CAPACITY, s.enrolled().size());
        Set<String> expectedPromoted = new HashSet<>();
        for (int i = 10; i < 20; i++) {
            expectedPromoted.add("learner" + i);
        }
        assertEquals(expectedPromoted, new HashSet<>(s.enrolled()), "earliest ten waiters must be promoted");
        assertEquals(20, s.waitlist().size());
        assertEquals("learner20", s.waitlist().get(0));
    }

    @Test
    @DisplayName("mixed concurrent enrolls and drops always leave a consistent state")
    void mixedWorkloadKeepsInvariants() throws Exception {
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            String id = "learner" + i;
            records.markCompleted(id, "CS101");
            tasks.add(() -> service.enroll(id));
            if (i % 3 == 0) {
                tasks.add(() -> service.drop(id));
            }
        }

        runConcurrently(tasks);

        OfferingSnapshot s = service.snapshot();
        assertTrue(s.enrolled().size() <= CAPACITY);
        Set<String> all = new HashSet<>(s.enrolled());
        all.addAll(s.waitlist());
        assertEquals(s.enrolled().size() + s.waitlist().size(), all.size(), "no overlap or duplicates");
        if (s.enrolled().size() < CAPACITY) {
            assertTrue(s.waitlist().isEmpty(), "free seat while eligible learners wait");
        }
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }
}
