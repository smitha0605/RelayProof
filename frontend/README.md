# RelayProof frontend

RelayProof's browser application is built with React, TypeScript and Vite. It uses the backend's session cookie and CSRF-token endpoints; credentials and session tokens are never written to browser storage.

## Local development

1. Start the backend on `http://localhost:8080` with its approved database and environment configuration.
2. Copy `.env.example` to `.env` if the backend listens somewhere other than the default.
3. Install packages with `npm ci`.
4. Start Vite with `npm run dev`.

Vite proxies `/api` to the backend, keeping browser requests same-origin during development. For deployment, serve the frontend and reverse-proxy `/api` through the same HTTPS origin. Set `SESSION_COOKIE_SECURE=true` in the backend deployment.

## Verification

- `npm run lint`
- `npm test`
- `npm run build`
