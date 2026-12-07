# Course Waitlist – Enrollment, Drop & FIFO Promotion (Single Offering)

**Engineer:** Adi Vishnu  
**Tech Stack:** Java 21 · Spring Boot 3.3 · Maven 3.9+ · ReentrantLock (Virtual Threads)  
**Build Tool:** Maven | **Language:** Java 21 LTS | **Framework:** Spring Boot  
**Assessment:** AI-Assisted Engineering - Full Stack Implementation with Independent Review & Verification

## Run

```bash
# prerequisites: JDK 21, Maven 3.9+
mvn test                    # 31 tests (24 unit + 4 concurrency + 3 HTTP end-to-end)
mvn spring-boot:run         # http://localhost:8080
```

Demo config (`src/main/resources/application.properties`): offering `CS201`, capacity **2**, prerequisite **CS101`.
Learners `adi, vishnu, happy, honey` have completed CS101; `ginger` has not.

```bash
curl -i -XPOST localhost:8080/api/v1/offering/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"adi"}'    # 201 ENROLLED
curl -i -XPOST localhost:8080/api/v1/offering/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"vishnu"}'  # 201 ENROLLED
curl -i -XPOST localhost:8080/api/v1/offering/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"happy"}'   # 202 WAITLISTED pos 1
curl -i -XPOST localhost:8080/api/v1/offering/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"happy"}'   # 200 ALREADY_WAITLISTED
curl -i -XPOST localhost:8080/api/v1/offering/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"ginger"}'  # 422 INELIGIBLE
curl -i -XDELETE localhost:8080/api/v1/offering/enrollments/adi      # 200, promoted: ["happy"]
curl -i -XDELETE localhost:8080/api/v1/offering/enrollments/adi      # 404 NOT_REGISTERED (repeat drop, no state change)
curl -s localhost:8080/api/v1/offering                                # snapshot
```

| Outcome | HTTP |
|---|---|
| ENROLLED | 201 |
| WAITLISTED | 202 |
| ALREADY_ENROLLED / ALREADY_WAITLISTED | 200 (idempotent retry) |
| INELIGIBLE | 422 |
| INVALID_REQUEST (null/blank id, malformed or non-string JSON) | 400 |
| INVALID_REQUEST (Content-Type not application/json) | 415 |
| DROPPED_ENROLLMENT / REMOVED_FROM_WAITLIST | 200 |
| NOT_REGISTERED (unknown or repeated drop) | 404 |