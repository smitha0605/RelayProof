# RelayProof — UI and Test Design

The browser application uses React, TypeScript and Vite. Local Vite development proxies `/api` to Spring Boot; deployments should serve the UI and API under one HTTPS origin so the session cookie and CSRF strategy remain same-origin.

## 1. Navigation
Authenticated application:
- Dashboard
- Incidents
- My Pending Handoffs
- User Management (ADMIN only)
- Audit Log (ADMIN only)
- Profile / Logout

## 2. MVP screens
1. Login
2. Dashboard: open/investigating incident counts, recently updated incidents, pending handoffs assigned to current user.
3. Incident list: search and filters for status/severity.
4. Create incident form.
5. Incident detail with tabs/sections:
   - Overview
   - Investigation
   - Evidence
   - Handoffs
   - Activity timeline
6. Handoff preparation: receiver selector, completeness score, criteria and missing-item warnings, submit action.
7. Handoff review: incident context snapshot, findings, hypotheses, attempts/results, evidence links, next steps, accept and return actions.
8. User administration (ADMIN).
9. Audit log (ADMIN).

## 3. UX rules
- Always show incident status and handoff status separately.
- Show who currently owns the handoff decision.
- Confirm irreversible workflow decisions.
- Return requires a reason form.
- Display server validation errors next to relevant fields.
- Provide loading, empty, success and failure states.
- Use accessible labels and keyboard navigation.
- Do not show actions the current user cannot perform, but still enforce permissions on the server.

## 4. Test strategy
### Backend unit tests
- Completeness scoring: each criterion absent/present, score boundaries, total 100.
- Completeness rubric: incident description 20, finding 20, hypothesis 10, attempt with outcome 20, evidence 15, and next step 15. Each criterion is presence-based; the score is advisory and never blocks submission.
- Handoff state machine: DRAFT→SUBMITTED, SUBMITTED→ACCEPTED, SUBMITTED→RETURNED, RETURNED→SUBMITTED.
- Invalid transitions rejected.
- Submitter cannot equal receiver.
- Return reason required.
- Incident status unchanged on handoff acceptance.

### Backend integration tests
- Repository persistence and migrations.
- Login/logout and session security.
- Team isolation: team A cannot access team B incident/evidence/handoff.
- Role checks: ENGINEER cannot administer users or view admin audit.
- Receiver-only accept/return.
- Duplicate active submitted handoff conflict.
- Transaction creates handoff event, activity and audit together.
- Upload allowlist, size limit, download authorisation.

### Frontend tests
- Login form validation.
- Incident list and create form.
- Investigation entry forms, including attempt outcome.
- Completeness display and warning.
- Receiver sees pending handoff.
- Accept and return flows.
- Empty/error/loading states.

### End-to-end manual smoke test
1. Log in as admin.
2. Create engineer A and engineer B.
3. Log in as A; create incident.
4. Add finding, hypothesis, attempt/outcome, evidence and next step.
5. Create handoff to B and submit.
6. Log in as B; review and return with reason.
7. Log in as A; revise and resubmit.
8. Log in as B; accept.
9. Verify timeline and audit history.
10. Verify incident remains INVESTIGATING (or its existing status), not RESOLVED.

## 5. Visual and responsive conventions
- Use a restrained neutral palette with consistent brand, success, warning, error, and information tokens.
- Keep status labels visible as text; color is supplementary, never the only status cue.
- Provide persistent account controls on desktop and mobile, with role-aware navigation that collapses behind an accessible menu on narrow screens.
- Reflow data tables into labeled records on small screens; preserve keyboard access and readable content without horizontal page scrolling.
- Maintain visible keyboard focus, readable contrast, and reduced-motion support across shared components.

## 6. Interaction feedback
- Show loading, empty, error, and successful-action feedback at the point of work.
- Present server field-validation errors beside the associated controls when available.
- Use an accessible confirmation dialog for handoff decisions and account deactivation.
- Keep irreversible decisions explicit and preserve return-reason entry before confirming a handoff return.
