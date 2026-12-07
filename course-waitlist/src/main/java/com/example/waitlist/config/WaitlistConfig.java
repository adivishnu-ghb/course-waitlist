package com.example.waitlist.config;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.service.EnrollmentStore;
import com.example.waitlist.service.InMemoryEnrollmentStore;
import com.example.waitlist.service.InMemoryLearnerRecords;
import com.example.waitlist.service.LearnerRecords;
import com.example.waitlist.service.WaitlistService;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

@Configuration
@EnableConfigurationProperties(WaitlistProperties.class)
public class WaitlistConfig {

    @Bean
    CourseOffering courseOffering(WaitlistProperties props) {
        WaitlistProperties.Offering o = props.offering();
        return new CourseOffering(o.code(), o.capacity(),
                o.prerequisites() == null ? java.util.Set.of() : new HashSet<>(o.prerequisites()));
    }

    @Bean
    LearnerRecords learnerRecords(WaitlistProperties props) {
        InMemoryLearnerRecords records = new InMemoryLearnerRecords();
        Map<String, List<String>> seed = props.learnerRecords() == null ? Map.of() : props.learnerRecords();
        seed.forEach((learner, courses) -> records.setCompleted(learner, new HashSet<>(courses)));
        return records;
    }

    @Bean
    EnrollmentStore enrollmentStore() {
        return new InMemoryEnrollmentStore();
    }

    @Bean
    WaitlistService waitlistService(CourseOffering offering, EnrollmentStore store, LearnerRecords records) {
        return new WaitlistService(offering, store, records);
    }
}
