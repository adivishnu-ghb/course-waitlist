package com.example.waitlist.web;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;

/**
 * Request body for POST /enrollments. {@code learnerId} must be a JSON string (or null/absent, which the
 * service reports as INVALID_REQUEST). Numbers, booleans, arrays and objects are rejected rather than
 * silently coerced, so {@code {"learnerId":123}} is a 400, not an attempt to enroll learner "123".
 */
public record EnrollRequest(@JsonDeserialize(using = EnrollRequest.StrictString.class) String learnerId) {

    static final class StrictString extends StdDeserializer<String> {
        StrictString() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() != JsonToken.VALUE_STRING) {
                return (String) ctxt.handleUnexpectedToken(String.class, p);
            }
            return p.getText();
        }
    }
}
