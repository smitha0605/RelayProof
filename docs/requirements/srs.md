# RelayProof — Software Requirements Specification

**Version:** 1.0 | **Status:** MVP baseline | **Date:** 14 December 2026

## 1. Purpose
RelayProof is a web application that helps small software engineering teams preserve technical investigation context when responsibility moves from one engineer to another. It provides structured incident records, investigation notes, evidence, a handoff review workflow, completeness guidance, a timeline and an audit trail.

## 2. Problem and goals
Informal handoffs can omit findings, hypotheses, attempted fixes, evidence and next steps. The receiving engineer may repeat work or misunderstand the investigation.

Goals:
- Keep investigation context in one structured incident workspace.
- Make handoff readiness visible before submission.
- Let the designated receiving engineer accept or return a handoff.
- Preserve decisions and activity history.
- Protect team investigation data through authentication and server-side authorisation.

Success means a user can complete the end-to-end workflow in the acceptance criteria and automated tests pass.

## 3. Users and permissions
MVP has two account roles:
- **ENGINEER:** create and work on incidents, add investigation entries and evidence, submit a handoff, and review handoffs addressed to them.
- **ADMIN:** all ENGINEER capabilities plus create/deactivate users and administer the team.

The receiving engineer is not a separate account role. It is an ENGINEER selected for a particular handoff. The submitting engineer cannot be the receiving engineer for the same handoff.

MVP account model: each user belongs to one team. Incidents and related records are team-scoped. There is no public self-registration; the initial administrator is seeded securely and administrators create other accounts.

## 4. MVP scope
### In scope
1. Login/logout and user administration.
2. Team-scoped incident create, list, view and update.
3. Structured investigation entries: finding, hypothesis, attempted solution/result, next step.
4. Evidence upload, listing and authorised download.
5. Deterministic handoff completeness score and missing-item explanation.
6. Handoff draft, submit, accept and return-with-reason.
7. Incident activity timeline.
8. Audit events for security- and workflow-relevant actions.
9. Dashboard for assigned/pending work.
10. Automated tests, setup instructions and local deployment instructions.

### Out of scope
AI summaries, similarity detection, Slack/Teams/email integration, notifications, analytics, SSO, mobile app, multi-tenant SaaS billing, team-lead override, cloud object storage, and production compliance certification.

## 5. Functional requirements
### Authentication and users
- **FR-01:** Unauthenticated users shall be able to log in with username/email and password.
- **FR-02:** Authenticated users shall be able to log out; the server session shall be invalidated.
- **FR-03:** The application shall restrict protected APIs to authenticated users.
- **FR-04:** ADMIN shall create, list, deactivate and reactivate team users, and assign ENGINEER or ADMIN role.
- **FR-05:** The application shall not expose public self-registration in the MVP.
- **FR-06:** Deactivated users shall not be able to log in. Existing historical records shall retain their user attribution.

### Incidents
- **FR-07:** ENGINEER and ADMIN shall create an incident with title, description, severity and initial status.
- **FR-08:** The system shall assign a unique incident identifier and created/updated timestamps.
- **FR-09:** Team members shall list and view incidents belonging to their team.
- **FR-10:** Authorised team members shall update incident title, description, severity and status.
- **FR-11:** Incident status shall be one of OPEN, INVESTIGATING, RESOLVED or CLOSED.
- **FR-12:** Incident records shall not be hard-deleted through the MVP UI/API.

### Investigation
- **FR-13:** An authorised team member shall add an investigation entry to an incident.
- **FR-14:** Each entry shall have a type (FINDING, HYPOTHESIS, ATTEMPT, NEXT_STEP), content, author and timestamp.
- **FR-15:** ATTEMPT entries shall capture the attempted action and its outcome.
- **FR-16:** Investigation entries shall be listed chronologically and attributed to their author.
- **FR-17:** Entries shall not be silently overwritten; corrections shall be represented by an explicit edit event or a new entry. MVP choice: entries are append-only after creation; users add a correction entry if needed.

### Evidence
- **FR-18:** An authorised team member shall upload evidence against an incident.
- **FR-19:** The system shall enforce an allowlist of file extensions and detected content types, a configurable size limit (initial default 10 MB), and generated storage names.
- **FR-20:** Evidence shall be stored outside the publicly served frontend directory and downloaded only through an authorised API.
- **FR-21:** Evidence metadata shall include original display filename, generated storage key, media type, size, uploader and timestamp.
- **FR-22:** Users shall not be able to access evidence belonging to another team.

### Completeness scoring
- **FR-23:** The system shall calculate a score from 0 to 100 using the documented weighted presence rules.
- **FR-24:** The score response shall include each criterion's achieved points, maximum points and missing-information message.
- **FR-25:** The score shall be advisory. A low score shall show a warning but shall not block submission in the MVP.
- **FR-26:** The score shall be recalculated when relevant incident/investigation/evidence data changes and when the handoff is prepared for submission.

### Handoff
- **FR-27:** An ENGINEER or ADMIN shall create a handoff draft for an incident and select a different active team member as receiver.
- **FR-28:** A handoff shall be submitted for review by the selected receiver.
- **FR-29:** Only the selected receiver shall accept or return that submitted handoff.
- **FR-30:** Returning a handoff shall require a non-empty reason.
- **FR-31:** A returned handoff shall be editable and resubmittable; each submission/decision shall remain in history.
- **FR-32:** Acceptance shall record the receiver, timestamp and decision, and signify acceptance of responsibility—not incident resolution.
- **FR-33:** The submitting user shall not accept their own handoff.
- **FR-34:** An incident shall have at most one handoff in SUBMITTED state at a time. Once accepted, a later handoff may be created for a subsequent transfer.
- **FR-35:** Handoff state changes shall be validated on the server and executed transactionally.

### Timeline and audit
- **FR-36:** The incident timeline shall show relevant events in chronological order.
- **FR-37:** The system shall create audit events for login success/failure where appropriate, user administration, incident changes, evidence upload, handoff submission, acceptance and return.
- **FR-38:** Audit records shall be append-only through normal application operations and visible only to ADMIN in the MVP.
- **FR-39:** Audit records shall include actor, action, entity type/id, timestamp and safe metadata; passwords, tokens and secret values shall never be logged.

### Dashboard
- **FR-40:** The dashboard shall show team incidents and handoffs awaiting the current user's decision.
- **FR-41:** The dashboard shall distinguish incident status from handoff status.

## 6. Business rules
- **BR-01:** Every incident has a unique ID.
- **BR-02:** Every investigation entry and evidence record belongs to exactly one incident.
- **BR-03:** Every handoff belongs to exactly one incident and identifies a submitter and receiver.
- **BR-04:** Submitter and receiver must be different active users in the same team.
- **BR-05:** Only the designated receiver may accept or return a submitted handoff.
- **BR-06:** Return reason is mandatory.
- **BR-07:** Acceptance transfers investigation responsibility; it does not resolve or close the incident.
- **BR-08:** Completeness is advisory and does not indicate correctness.
- **BR-09:** A returned handoff may be updated and resubmitted.
- **BR-10:** A handoff in SUBMITTED state prevents another active submitted handoff for that incident.
- **BR-11:** Team boundaries apply to every incident, investigation, evidence, handoff, timeline and audit query.
- **BR-12:** Deactivating a user must not delete historical records.

## 7. Non-functional requirements
- **NFR-01 Security:** Passwords are hashed with BCrypt or an equivalent Spring Security-supported adaptive password hash. No plaintext passwords.
- **NFR-02 Authorisation:** Every protected operation is authorised server-side; hiding a frontend button is not security.
- **NFR-03 Session:** Browser authentication uses server-side sessions and secure cookie settings; CSRF protection remains enabled.
- **NFR-04 Privacy:** Development uses synthetic data only. Do not upload company/customer secrets, credentials or production logs.
- **NFR-05 File safety:** Validate extension, detected media type and size; generate storage keys; prevent path traversal; never serve uploads as public static files.
- **NFR-06 Reliability:** Handoff transitions and their audit/timeline records are committed atomically.
- **NFR-07 Performance:** Under a small-team local/demo workload, common list/detail operations should target a p95 response time below 2 seconds, excluding upload/download time. This is a target to measure, not a guarantee.
- **NFR-08 Maintainability:** Modular monolith, clear module boundaries, constructor injection, DTOs, validation and consistent error responses.
- **NFR-09 Testability:** Unit tests for business rules; integration tests for persistence, APIs, authorisation and handoff transactions; frontend component tests for key flows.
- **NFR-10 Accessibility/usability:** Clear labels, keyboard-usable forms, understandable validation errors and visible workflow status.
- **NFR-11 Portability:** Local development on Windows and deployment using Docker Compose when deployment phase begins.
- **NFR-12 Observability:** Structured application logs with correlation/request IDs where practical; never log secrets.

## 8. Constraints and assumptions
- Initial development is local and uses free/open-source tooling.
- Java 21, Spring Boot, React/JavaScript, PostgreSQL, Maven and GitHub are the selected baseline.
- Docker installation is postponed until containerisation/deployment work.
- PostgreSQL CLI availability does not prove that the database server is installed/running; verify before implementation.
- Real-world demand has not yet been validated through interviews.
- This is an educational MVP, not a claim of legal or security certification.

## 9. Acceptance criteria
The MVP is acceptable when:
1. An administrator can create an engineer account and that engineer can log in.
2. An unauthenticated request to a protected endpoint is rejected.
3. A team member can create and view an incident.
4. Another authorised member of the same team can view it; a different team's user cannot.
5. An engineer can add findings, hypotheses, attempts with outcomes and next steps.
6. An authorised user can upload and download an allowed evidence file; disallowed/oversized files are rejected.
7. Completeness score matches the documented scoring rules and lists missing items.
8. A submitter can submit a handoff to a different active team member.
9. Only that receiver can accept or return it.
10. Return without a reason is rejected; return with a reason is recorded.
11. A returned handoff can be corrected and resubmitted without losing previous decisions.
12. Acceptance records responsibility transfer without changing incident status to RESOLVED.
13. A second SUBMITTED handoff for the same incident is rejected.
14. Timeline and audit records show the relevant actions.
15. Automated tests pass and setup instructions allow another developer to run the application locally.
