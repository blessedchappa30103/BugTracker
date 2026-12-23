# BugTracker frontend

React and React DOM 19, React Router 7, TypeScript 5.9, Vite 7, npm and plain CSS. The exact dependency versions are recorded in `package-lock.json`. Node.js 22.12 or newer is required.

## Development and production

Start the existing backend using its project configuration and a PostgreSQL instance. For local development the Vite proxy forwards `/api` to `http://localhost:8080`.

```sh
npm ci
npm run dev
```

Open the URL printed by Vite. Run the same `dev` script from `package.json` in IntelliJ IDEA after selecting a Node.js interpreter.

```sh
npm run typecheck
npm test
npm run build
```

Deploy the contents of `dist/` on an HTTPS origin. In the reverse proxy, forward `/api/` unchanged to the backend and preserve the request cookie, `X-XSRF-TOKEN` and response `Set-Cookie` headers. Allow multipart request bodies up to the backend request limit of 21 MB. Return `index.html` for unmatched frontend routes and return the actual backend response for API routes. Keep the application and API on the same origin. Apply the backend's cookie policy for HTTPS. The Vite development proxy does not apply to a hosted production build.

## Application structure

| Location | Responsibility |
| --- | --- |
| `src/api/client.ts`, `auth.ts`, `types.ts` | HTTP, CSRF, authentication operations and server DTO types |
| `src/components/RequireSession.tsx`, `Workspace.tsx`, `WorkspaceUI.tsx` | Session guard, project membership, navigation, loading and form patterns |
| `src/components/AuthForm.tsx`, `AuthLayout.tsx`, `src/validation.ts` | Shared registration and login screens |
| `src/pages/` | Authentication, profile, projects, participants, administration, bugs, assignments, releases |
| `src/App.tsx`, `main.tsx` | Route definitions and browser bootstrap |
| `src/index.css`, `workspace.css` | Authentication and workspace styles |
| `public/fonts/`, `public/design/` | Local Inter fonts and Figma icons |
| `tests/` | API and route checks and the Firefox integration scenario |

## Implementation files

Added `src/api/client.ts`, `src/api/types.ts`, `src/components/Workspace.tsx`, `src/components/WorkspaceUI.tsx`, `src/workspace.css`, the profile, project, admin, bug, content and release page modules, the four local Figma SVGs, and `tests/browser/workflow.mjs`. Updated the existing app router, session guard, login, auth form, auth API, project list, stylesheet entry point and API tests. The original Figma archive, backend and dependency declarations were preserved.

## Routes and API mapping

All requests use `credentials: 'include'`. A fresh `GET /api/auth/csrf` precedes each mutation. The browser retains the server session cookie. The session guard checks `/api/auth/me` and handles HTTP 401 and an explicitly unavailable account. An operation-specific HTTP 403 is shown in place. After password change the backend invalidates the session and the frontend sends the user to login.

All paths in the following table are relative to `/api`.

| Frontend | Operations |
| --- | --- |
| `/register`, `/success` | `POST /auth/register`. Registration success links to login. |
| `/login`, session guard, workspace, `/profile` | `POST /auth/login`, `GET /auth/me`, `POST /auth/logout`, `POST /auth/change-password` |
| `/projects`, project picker | `GET /projects` |
| `/projects/:projectId` | `GET/PUT /projects/{projectId}`, `GET /projects/{projectId}/membership`. Dashboard reads project bugs and releases. |
| Project members | `GET/PUT /projects/{projectId}/members`. The list contains active memberships. Role changes and deactivation retain historical memberships in the database. |
| `/admin`, `/admin/users` | `GET/POST /users`, `PUT /users/{userId}`, `PATCH /users/{userId}/active`, `PATCH /users/{userId}/locked` |
| `/admin/projects` | `GET /admin/projects`, `POST /projects`, `PUT /projects/{projectId}/manager/{userId}`, `POST /projects/{projectId}/archive` |
| Project bugs | `GET/POST /projects/{projectId}/bugs`. Query parameters are `status`, `priority`, `query` and `assignedToMe`. |
| Bug details and edit | `GET/PUT/DELETE /bugs/{bugId}`, `PATCH /bugs/{bugId}/deadline` |
| Bug lifecycle | `POST /bugs/{bugId}/submit-for-fix`, `/start-work`, `/submit-for-verification`, and `GET/POST /bugs/{bugId}/verifications` |
| Assignment screen and bug card | `POST /bugs/{bugId}/assignments`, `GET /bugs/{bugId}/assignments/current`, `POST /bugs/{bugId}/assignments/cancel` |
| Comments | `GET/POST /bugs/{bugId}/comments`, `PUT /comments/{commentId}` |
| Files | `GET/POST /bugs/{bugId}/attachments` using multipart field `file`, `GET /attachments/{attachmentId}/download` |
| Commit and MR | `GET/POST /bugs/{bugId}/references`, `PUT /references/{refId}` |
| Bug history | `GET /bugs/{bugId}/history` |
| Project releases | `GET/POST /projects/{projectId}/releases`, `GET/PUT /releases/{releaseId}` |
| Release target and composition | `PUT /bugs/{bugId}/planned-release/{releaseId}`, `POST /releases/{releaseId}/bugs/{bugId}`, `POST /releases/{releaseId}/bugs/{bugId}/cancel` |
| Release transitions and history | `POST /releases/{releaseId}/publish`, `POST /releases/{releaseId}/cancel`, `GET /releases/{releaseId}/history` |

## Workflow and design sources

The final `BugTrack_MPP_superfinal.drawio` was inspected as Draw.io XML. Its activity and sequence pages separate creation, content changes and submission for fixing. Assigning a developer leaves the bug in PLANNED. The assigned developer starts work, optionally attaches Commit or MR references and submits the bug for verification. A tester's NOT_FIXED result preserves the active assignment and returns the bug to IN_PROGRESS. FIXED closes the bug and completes its assignment. A manager plans a release, separately assigns a target release to a bug and includes a closed bug in the actual release. Publishing releases the planned links. Cancelling the release or excluding a member of its composition records a cancellation.

All 13 supplied [Figma frames](https://www.figma.com/design/tuk4FRpAHMOOSGB7Lr9Q9z/?node-id=0-1) were reviewed, including the existing authentication screen. The workspace uses the reference's navy sidebar, white top bar, light background, Inter typography, color-coded statuses, cards, tables, detail columns and history icons. The browser layout reflows for smaller viewports. Profile, registration and registration confirmation use the same visual vocabulary. Project role comes from active membership, independently of system role. Displayed counters and rows use API data.

## Backend differences and limits

- User creation accepts a system role. User update accepts only name and email. There is no system-role update operation.
- Membership additions require a user UUID. The backend exposes no user search to project managers. Users can find their UUID in their profile. Availability, such as an account blocked after membership was granted, is checked by the server when assigning a developer.
- New attachments must match their extension and use one of `.png`, `.jpg`, `.jpeg`, `.webp`, `.gif`, `.pdf`, `.txt`, `.log`, `.csv`, `.json`, `.xml`, `.zip`, `.mp4`, or `.webm`. The file limit is 20 MiB and the original filename limit is 255 UTF-16 code units. Text formats use UTF-8. Existing attachment downloads remain available to authorized project members.
- Bug descriptions and reproduction steps allow up to 10,000 UTF-16 code units. Expected and actual results, comments, verification comments, and release descriptions allow up to 5,000. Search input allows up to 255. Existing longer values are readable. The edit form lets authorized users shorten them and saves the previous text in history.
- The administrator's project list does not include manager names, member counts or bug counts. Project content and membership remain restricted to actual members, including for global administrators.
- The design shows dashboard activity and administrator activity feeds, system settings and simulated role switches. There are no matching APIs for these views. The application uses available project metrics, per-entity history and actual roles.
- The current assignment API only returns an active assignment. Completed and cancelled changes appear in bug history. A release omits cancelled composition links. The frontend identifies those pairs through release history and renders their cancelled status separately.
- The release DTO lacks an author, creation date and composition count. The detail page shows the actual composition and does not assume those fields. The current API has no transition to IN_DEVELOPMENT.
- The administrator DTO mapper swaps the values of `lastLoginAt` and `accessCreatedAt` in the inspected backend. The frontend avoids displaying these mislabeled dates.
- The existing JAR failed on a clean PostgreSQL database because a migration expected `spring_session_attributes` to exist. The current master changelog then failed on duplicate `assignments` creation. Running only its first changelog produced CHAR columns where Hibernate expects UUID. This blocks validation of the standard fresh install and needs a backend migration fix.

## Browser integration tests

`tests/browser/workflow.mjs` creates unique test projects and accounts against a real backend. Run it only against a disposable database. Install or provide Playwright and its Firefox browser outside the frontend runtime dependencies. Set `BUGTRACKER_TEST_URL`, `BUGTRACKER_TEST_ADMIN_EMAIL` and `BUGTRACKER_TEST_ADMIN_PASSWORD` in the environment. Optional `PLAYWRIGHT_MODULE` accepts an installed Playwright module path and `BUGTRACKER_TEST_SCREENSHOTS` selects a screenshot directory.

```sh
node tests/browser/workflow.mjs
```

The integration environment uses the real backend classes and a disposable PostgreSQL schema. When the migration chain is unavailable, the browser check can run against a separate schema generated by Hibernate and the standard Spring Session initializer. Such a run checks the application and HTTP behavior, but does not validate Liquibase or constraints unique to migrated schemas.

## Verification results

- Passed `npm run typecheck`, `npm test` and `npm run build`. No lint script is configured.
- Passed the Firefox Playwright workflow against actual Spring Boot and PostgreSQL with the isolated Hibernate schema. It covered the admin and all project roles, a non-member, locked and inactive accounts, and read-only access to an archived project.
- Verified direct protected URLs, page reload, login, logout, registration without automatic login, password change, and a rejected cookie after server session invalidation. The wall-clock session timeout was not measured.
- Verified project editing, membership role change and deactivation, bug creation, editing and soft deletion, assignment and cancellation, deadline, comment editing, attachment upload and download, oversized file validation, Commit/MR editing, NOT_FIXED and FIXED, release targeting, composition changes, publication and cancellation.
- Compared real Firefox screens to Figma, including dashboard, bug details and system projects. Checked the mobile layout at 390px, Inter weights, and local SVG dimensions. No uncaught JavaScript errors or API 5xx responses were recorded during the passing run.
- This run does not certify the standard Liquibase installation or the migration-specific database constraints. No external hosting was performed.

## Authorship

OpenAI Codex assisted with implementation, review, browser test automation and documentation of the frontend. The user supplied the requirements and approved design, and the existing backend and domain diagrams supplied the application contracts.
