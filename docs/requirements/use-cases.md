# Use Case Specifications

## UC-01 — Log in
**Primary actor:** User  
**Precondition:** User account exists and is active.  
**Main flow:** User opens login page → enters email and password → server validates credentials → server creates session → dashboard is shown.  
**Alternatives:** Invalid credentials produce a generic error; inactive account is denied; repeated failures are handled with safe rate limiting where implemented.  
**Postcondition:** Authenticated session exists.

## UC-02 — Create user
**Primary actor:** ADMIN  
**Precondition:** Admin is authenticated.  
**Main flow:** Admin opens user management → enters name, email and role → server validates unique email and role → creates account with a securely generated temporary password or setup flow → user is listed.  
**Alternative:** Non-admin receives 403; duplicate email receives 409/validation error.  
**Note:** For the first local milestone, seed one admin from environment variables and provide an admin-only create-user endpoint. Do not hardcode a production password.

## UC-03 — Create incident
**Primary actor:** ENGINEER or ADMIN  
**Precondition:** Authenticated user belongs to a team.  
**Main flow:** Open incidents → choose create → enter title, description, severity → submit → server creates incident with OPEN status, creator and timestamps → detail page appears.  
**Alternative:** Invalid fields produce 400; unauthenticated request produces 401.  
**Postcondition:** Incident exists and timeline/audit event is recorded.

## UC-04 — Add investigation entry
**Primary actor:** ENGINEER or ADMIN  
**Precondition:** User can access the incident.  
**Main flow:** Open incident → choose entry type → enter content (and attempt outcome when type is ATTEMPT) → submit → server stores author and timestamp → entry appears in timeline.  
**Alternative:** Invalid type or missing required outcome is rejected.  
**Postcondition:** Append-only investigation entry exists.

## UC-05 — Upload evidence
**Primary actor:** ENGINEER or ADMIN  
**Precondition:** User can access incident.  
**Main flow:** Select file → frontend displays filename/size → upload → server validates extension, detected media type and size → stores file under generated key outside web root → saves metadata → returns evidence ID.  
**Alternative:** Unsupported, empty or oversized file is rejected; storage failure leaves no orphan metadata.  
**Postcondition:** Evidence metadata and file are stored.

## UC-06 — Prepare and submit handoff
**Primary actor:** ENGINEER or ADMIN (submitter)  
**Secondary actor:** selected ENGINEER receiver  
**Preconditions:** Incident exists; receiver is active and in same team; receiver differs from submitter; no other SUBMITTED handoff exists for incident.  
**Main flow:** Open incident → create/select draft → choose receiver → review current investigation and evidence → view completeness score and missing items → submit → server validates state and receiver → transaction stores submission snapshot, changes state to SUBMITTED and writes timeline/audit events → receiver sees pending handoff.  
**Alternative:** Low score displays warning but does not block; invalid receiver or concurrent active handoff is rejected.  
**Postcondition:** Handoff is SUBMITTED and awaits the selected receiver.

## UC-07 — Accept handoff
**Primary actor:** Selected receiving engineer  
**Precondition:** Handoff is SUBMITTED and current user is its receiver.  
**Main flow:** Open pending handoff → review snapshot/context → choose Accept → server checks receiver and state → transaction changes state to ACCEPTED and writes decision, timeline and audit events → confirmation appears.  
**Alternative:** Other users receive 403; already-decided handoff receives 409.  
**Postcondition:** Receiver has accepted responsibility. Incident status is unchanged.

## UC-08 — Return handoff
**Primary actor:** Selected receiving engineer  
**Precondition:** Handoff is SUBMITTED and current user is its receiver.  
**Main flow:** Open handoff → choose Return → enter reason → submit → server validates non-empty reason → transaction changes state to RETURNED and records reason/event → submitter can revise and resubmit.  
**Alternative:** Empty reason is rejected; non-receiver receives 403; already-decided handoff receives 409.  
**Postcondition:** Handoff is RETURNED and history is preserved.

## UC-09 — View incident timeline
**Primary actor:** Team member  
**Precondition:** User can access incident.  
**Main flow:** Open incident → select Activity → server returns relevant events ordered by timestamp → user reviews event, actor and time.  
**Postcondition:** No data is changed.

## UC-10 — Administer users
**Primary actor:** ADMIN  
**Precondition:** Authenticated administrator.  
**Main flow:** Open user list → create/deactivate/reactivate account or update role → server enforces ADMIN permission → audit event is recorded.  
**Alternative:** Admin cannot deactivate their own account if that would leave the team without an administrator (enforce at least one active admin).
