package com.example.waitlist.service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Simple mutable record book, used by the demo app and by tests to grant/revoke completions. */
public class InMemoryLearnerRecords implements LearnerRecords {

    private final ConcurrentHashMap<String, Set<String>> completed = new ConcurrentHashMap<>();

    public void setCompleted(String learnerId, Set<String> courseCodes) {
        completed.put(learnerId, Set.copyOf(courseCodes));
    }

    public void markCompleted(String learnerId, String courseCode) {
        completed.merge(learnerId, Set.of(courseCode), (a, b) -> {
            var merged = new java.util.HashSet<>(a);
            merged.addAll(b);
            return Set.copyOf(merged);
        });
    }

    public void revoke(String learnerId, String courseCode) {
        completed.computeIfPresent(learnerId, (k, v) -> {
            var copy = new java.util.HashSet<>(v);
            copy.remove(courseCode);
            return Set.copyOf(copy);
        });
    }

    @Override
    public Set<String> completedCourses(String learnerId) {
        return completed.getOrDefault(learnerId, Set.of());
    }
}
