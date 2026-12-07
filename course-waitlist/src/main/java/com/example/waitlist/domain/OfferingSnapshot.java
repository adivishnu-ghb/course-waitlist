package com.example.waitlist.domain;

import java.util.List;

/** Immutable, consistent point-in-time view of the offering. Lists are in enrollment / FIFO order. */
public record OfferingSnapshot(String code, int capacity, List<String> enrolled, List<String> waitlist) {
}
