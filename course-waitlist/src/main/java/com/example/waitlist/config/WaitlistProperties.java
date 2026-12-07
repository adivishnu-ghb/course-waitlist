package com.example.waitlist.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "waitlist")
public record WaitlistProperties(Offering offering, Map<String, List<String>> learnerRecords) {

    public record Offering(String code, int capacity, List<String> prerequisites) {
    }
}
