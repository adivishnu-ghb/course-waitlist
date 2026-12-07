package com.example.waitlist.domain;

import java.util.Set;

/**
 * Immutable domain model for a single course offering with capacity and prerequisite constraints.
 * Validates non-blank code and capacity >= 1; prerequisite-eligibility requires learner completion of ALL specified course codes.
 */
public record CourseOffering(String code, int capacity, Set<String> prerequisites) {

    public CourseOffering {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Offering code must not be blank");
        }
        if (capacity < 1) {
            throw new IllegalArgumentException("Capacity must be at least 1 but was " + capacity);
        }
        prerequisites = prerequisites == null ? Set.of() : Set.copyOf(prerequisites);
    }
}
