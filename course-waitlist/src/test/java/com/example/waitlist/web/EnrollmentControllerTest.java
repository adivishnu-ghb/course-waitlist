package com.example.waitlist.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end HTTP checks against the real Spring context and the demo config in application.properties
 * (CS201, capacity 2, prerequisite CS101; adi/vishnu/happy/honey eligible, ginger not).
 * The context is rebuilt after each test so every test starts from an empty offering.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class EnrollmentControllerTest {

    private static final String BASE = "/api/v1/offering";

    @Autowired
    private MockMvc mvc;

    private ResultActions enrollJson(String body) throws Exception {
        return mvc.perform(post(BASE + "/enrollments").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions enroll(String learnerId) throws Exception {
        return enrollJson("{\"learnerId\":\"" + learnerId + "\"}");
    }

    @Test
    @DisplayName("README walkthrough: status codes and bodies match the documented contract")
    void documentedFlow() throws Exception {
        enroll("adi").andExpect(status().isCreated()).andExpect(jsonPath("$.outcome").value("ENROLLED"));
        enroll("vishnu").andExpect(status().isCreated());
        enroll("happy").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.outcome").value("WAITLISTED"))
                .andExpect(jsonPath("$.waitlistPosition").value(1));
        enroll("happy").andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("ALREADY_WAITLISTED"));
        enroll("adi").andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("ALREADY_ENROLLED"));
        enroll("ginger").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.outcome").value("INELIGIBLE"));

        mvc.perform(delete(BASE + "/enrollments/adi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DROPPED_ENROLLMENT"))
                .andExpect(jsonPath("$.promoted[0]").value("happy"));
        mvc.perform(delete(BASE + "/enrollments/adi"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.outcome").value("NOT_REGISTERED"))
                .andExpect(jsonPath("$.promoted").isEmpty());

        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled[0]").value("vishnu"))
                .andExpect(jsonPath("$.enrolled[1]").value("happy"))
                .andExpect(jsonPath("$.waitlist").isEmpty());
    }

    @Test
    @DisplayName("dropping a waitlisted learner returns 200 REMOVED_FROM_WAITLIST")
    void dropFromWaitlist() throws Exception {
        enroll("adi");
        enroll("vishnu");
        enroll("happy");
        mvc.perform(delete(BASE + "/enrollments/happy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REMOVED_FROM_WAITLIST"));
        mvc.perform(get(BASE)).andExpect(jsonPath("$.waitlist").isEmpty());
    }

    @Test
    @DisplayName("malformed, empty, wrongly typed or non-JSON requests get a clear 400/415 and change nothing")
    void malformedRequestsAreRejectedClearly() throws Exception {
        enroll("adi");

        for (String body : new String[]{"not json", "", "{\"learnerId\":123}", "{\"learnerId\":[\"x\"]}"}) {
            enrollJson(body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.outcome").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.message").value(containsString("learnerId")));
        }
        for (String body : new String[]{"{}", "{\"learnerId\":null}", "{\"learnerId\":\"   \"}"}) {
            enrollJson(body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.outcome").value("INVALID_REQUEST"));
        }
        mvc.perform(post(BASE + "/enrollments").contentType(MediaType.TEXT_PLAIN).content("adi"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.outcome").value("INVALID_REQUEST"));
        mvc.perform(delete(BASE + "/enrollments/   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.outcome").value("INVALID_REQUEST"));

        mvc.perform(get(BASE))
                .andExpect(jsonPath("$.enrolled.length()").value(1))
                .andExpect(jsonPath("$.enrolled[0]").value("adi"))
                .andExpect(jsonPath("$.waitlist").isEmpty());
    }
}
