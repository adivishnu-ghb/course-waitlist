package com.example.waitlist.domain;

import java.util.List;

/**
 * @param promoted           learners moved from the waitlist to enrolled by this drop (in promotion order)
 * @param skippedIneligible  waitlisted learners passed over because they were ineligible; they KEEP their place
 */
public record DropResult(DropOutcome outcome,
                         String learnerId,
                         List<String> promoted,
                         List<String> skippedIneligible,
                         String message) {
}
