# RelayProof — Security and Evidence Handling

## Authentication
- Spring Security session-based browser authentication.
- Adaptive password hashing (BCrypt is acceptable).
- HttpOnly session cookie; Secure in HTTPS; SameSite=Lax or stricter where compatible.
- Keep CSRF enabled. React must obtain and send CSRF token for state-changing requests.
- Invalidate session on logout.
- Generic login error messages; never reveal account existence.
- Seed the initial admin only when the opt-in environment-backed bootstrap is enabled; protect its PostgreSQL transaction with an advisory lock, never log or commit credentials, and skip creation once an administrator exists.
- No public self-registration in MVP.
- Require a password change before a first-login user may access non-authentication APIs.
- Record successful logins and rejected login attempts for known accounts in the team audit stream; do not record credentials or tokens.
- Use `HttpOnly` and `SameSite=Lax` session cookies; enable `Secure` for HTTPS deployments.

## Authorisation
- Enforce permissions in backend service/API layer.
- Derive current user, role and team from authenticated principal.
- Scope all data queries to current user's team.
- Receiver-only checks for handoff decisions.
- ADMIN-only user management and audit viewing.
- Do not rely on disabled/hidden React controls as a security boundary.

## Evidence upload
Initial MVP allowlist:
- `.txt`, `.log`, `.csv`, `.pdf`, `.png`, `.jpg`, `.jpeg`
- Reject executable/script formats, HTML, SVG and archives in MVP.
- Initial maximum: 10 MB per file, configurable.
- Validate extension AND detected content type; do not trust browser MIME or filename.
- Generate storage key using UUID; original filename is display metadata only.
- Store outside frontend `public`/static directories.
- Download through authenticated controller after team/incident authorisation.
- Set safe `Content-Disposition: attachment`; avoid inline rendering of untrusted content.
- Normalise display filename; prevent path traversal.
- Handle partial failures so database metadata is not committed if file storage fails; clean up orphan files on rollback/failure.
- Keep storage root configurable by environment variable.

## Sensitive data
- Use synthetic incidents and fake logs only during development.
- Never put real API keys, passwords, access tokens, customer data or confidential company logs in RelayProof demo data.
- Do not log request bodies for login/upload endpoints.
- Redact secrets from error messages and logs.
- Store secrets in environment variables, not Git.
- `.env` must be ignored; provide `.env.example` with placeholders only.

## Operational safeguards
- Validate all input on server.
- Limit request and upload sizes.
- Use parameterised queries/JPA.
- Failed sign-ins are throttled per email and client address (in memory, single instance). Behind a reverse proxy, configure forwarded headers so the client address is the real one.
- Keep dependencies updated and review licences.
- Use HTTPS in any remotely accessible deployment.
- Backups and retention policies are future deployment decisions; do not claim production-grade compliance from the MVP.

## Integrity and audit
- A SHA-256 checksum is recorded at upload and verified before every download. It detects changed or corrupted files, but not someone who can edit both the file and the database.
- Password changes and evidence downloads are written to the audit stream.
