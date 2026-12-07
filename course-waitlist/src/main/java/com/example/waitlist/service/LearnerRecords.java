package com.example.waitlist.service;

import java.util.Set;

/** Read-only port onto the learner's academic record (completed course codes). */
public interface LearnerRecords {

    Set<String> completedCourses(String learnerId);
}
