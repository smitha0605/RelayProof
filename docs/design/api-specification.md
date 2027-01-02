# RelayProof — REST API Specification (MVP)

Base path: `/api/v1`  
Authentication: Spring Security session cookie + CSRF token.  
All resources are scoped to the authenticated user's team. Do not accept client-supplied team IDs as authority.

## Common conventions
- JSON request/response except multipart evidence upload.
- UUID identifiers.
- ISO-8601 timestamps in UTC.
- Paginate collection endpoints (`page`, `size`, `sort`).
- Error body should contain `type`, `title`, `status`, `detail`, and optional field errors.
- 401 unauthenticated; 403 authenticated but forbidden; 404 not found/not visible; 409 invalid state/concurrency conflict; 429 too many failed sign-ins.

## Authentication
| Method | Path | Purpose |
|---|---|---|
| GET | `/auth/csrf` | Obtain CSRF token for browser requests |
| GET | `/auth/me` | Current user and role |
| POST | `/auth/login` | Authenticate and create session |
| POST | `/auth/logout` | Invalidate session |
| POST | `/auth/password` | Change the authenticated user's password |

Login request: `{ "email": "engineer@example.test", "password": "..." }`  
Password change request: `{ "currentPassword": "...", "newPassword": "..." }`. The new password must be 12–72 characters.
Never return password hash.
After five failed sign-ins for one email from one address, login returns 429 for 15 minutes.

## Users (ADMIN)
| Method | Path | Purpose |
|---|---|---|
| GET | `/users` | List team users |
| POST | `/users` | Create team user |
| GET | `/users/{userId}` | User details |
| PATCH | `/users/{userId}` | Update name/role/active state |
| GET | `/team-members` | List active same-team receiver choices |

Create user request: `{ "fullName": "...", "email": "...", "role": "ENGINEER" }`. An optional `temporaryPassword` may be supplied; otherwise the server generates one. The creation response returns that temporary credential once, and the account must change it at first login. Do not email passwords or log them.

## Incidents
| Method | Path | Purpose |
|---|---|---|
| GET | `/incidents` | Paginated team incident list; filters `status`, `severity`, `q` |
| POST | `/incidents` | Create incident |
| GET | `/incidents/{incidentId}` | Incident details |
| PATCH | `/incidents/{incidentId}` | Update incident |

Create request: `{ "title": "...", "description": "...", "severity": "HIGH" }`. Server sets ID, creator, OPEN status and timestamps.

Allowed status changes: OPEN to INVESTIGATING, INVESTIGATING to RESOLVED, RESOLVED to CLOSED or INVESTIGATING, CLOSED to INVESTIGATING. Any other change returns 409.

Incident responses include `ownerId` and `ownerName`. The creator is the first owner; accepting a handoff makes the receiver the owner.

## Investigation
| Method | Path | Purpose |
|---|---|---|
| GET | `/incidents/{incidentId}/investigation-entries` | List entries |
| POST | `/incidents/{incidentId}/investigation-entries` | Add entry |

Request: `{ "type": "ATTEMPT", "content": "Restarted worker process", "outcome": "Error returned after 3 minutes" }`. `outcome` required for ATTEMPT. Author/time are server-derived.

## Evidence
| Method | Path | Purpose |
|---|---|---|
| GET | `/incidents/{incidentId}/evidence` | List metadata |
| POST | `/incidents/{incidentId}/evidence` | Multipart upload (`file` part) |
| GET | `/evidence/{evidenceId}/download` | Authorised download |

Do not expose filesystem path or storage key in public response.
Metadata includes `sha256` (null for files uploaded before checksums were added). Download returns 409 if the stored file no longer matches it.
Uploading to a CLOSED incident returns 409, as do adding investigation entries and creating or submitting handoffs.

## Handoffs
| Method | Path | Purpose |
|---|---|---|
| GET | `/incidents/{incidentId}/handoffs` | Handoff history for incident |
| POST | `/incidents/{incidentId}/handoffs` | Create draft |
| GET | `/handoffs/{handoffId}` | Handoff details and snapshot |
| PATCH | `/handoffs/{handoffId}` | Update draft/returned handoff receiver if permitted |
| GET | `/handoffs/{handoffId}/completeness` | Score and missing items |
| POST | `/handoffs/{handoffId}/submit` | Submit for review |
| POST | `/handoffs/{handoffId}/accept` | Receiver accepts |
| POST | `/handoffs/{handoffId}/return` | Receiver returns with reason |

Create draft request: `{ "receiverId": "uuid" }`  
Return request: `{ "reason": "Please include the result of the database connectivity check." }`  
Accept request: optional `{ "comment": "Reviewed and accepted." }`.

## Timeline, audit and dashboard
| Method | Path | Purpose |
|---|---|---|
| GET | `/incidents/{incidentId}/timeline` | Chronological activity |
| GET | `/admin/audit-events` | Admin-only paginated audit |
| GET | `/dashboard` | Current user's dashboard summary |
| GET | `/dashboard/pending-handoffs` | Handoffs awaiting current user |

## Important API behaviour
- Receiver must be active, same-team and different from submitter.
- Only receiver may accept/return.
- Return reason is mandatory.
- Submission, acceptance and return must run in a database transaction and write the handoff event, activity event and audit event atomically.
- Serialize handoff transitions with database row locks and use the partial unique index for one SUBMITTED handoff per incident; return 409 for conflicting state changes.
- Do not let a frontend-provided role, actor ID, team ID, score or timestamp override server truth.
