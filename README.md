# SDU DormFix

**Dormitory Maintenance Management System for SDU University (Kaskelen campus).**

Students report problems in their rooms, **book a visit from the right specialist**, follow the repair and confirm the result. Workers see their schedule and update task status. The dormitory office assigns workers, groups duplicate reports into incidents and tracks statistics. A shared **dorm chat** connects residents, maintenance staff and administration.

| Part | Technology |
|---|---|
| Frontend | React 18, React Router 6, Vite |
| Backend | Java 17, Spring Boot 3.3 (Web, Data JPA, Security, Validation) |
| Auth | JWT (stateless), BCrypt passwords, role-based access |
| Database | PostgreSQL 16 (H2 in-memory for quick local runs and tests) |
| Deployment | Docker Compose (PostgreSQL + API + nginx) |

![Login](docs/screenshots/01-login.png)

## Team

| Member | Role |
|---|---|
| Shakshanbay Nurassyl | Project Manager, UI/UX Design |
| Kassym Dauren | Backend, QA |
| Serzhanuly Yelarys | Frontend, QA |

---

## Quick start

### Option 1: Docker (everything at once)

```bash
docker compose up --build
```

Open **http://localhost:3000**. The API runs on http://localhost:8080, PostgreSQL on port 5432.

### Option 2: Run backend and frontend separately (for development)

**Backend** (needs JDK 17+ and Maven, or just open `backend/` in IntelliJ IDEA):

```bash
cd backend
# quick start with the in-memory H2 database (no PostgreSQL needed):
mvn spring-boot:run -Dspring-boot.run.profiles=dev
# or with PostgreSQL (database "dormfix", user/password "dormfix"):
mvn spring-boot:run
```

**Frontend** (needs Node.js 18+):

```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173**. Vite forwards `/api` requests to `localhost:8080`.

### Demo accounts

Created automatically on the first start. Password for all: **`password123`**

| Role | Email |
|---|---|
| Administrator | `admin@sdu.edu.kz` |
| Worker (carpenter) | `priya.nair@sdu.edu.kz` |
| Worker (plumber) | `timur.abenov@sdu.edu.kz` |
| Worker (IT & network) | `daniel.kim@sdu.edu.kz` |
| Student | `maya.chen@sdu.edu.kz` |
| Student | `lina.park@sdu.edu.kz` |

Students can also create their own account on the login page (email must end with `@sdu.edu.kz`).

**Blocks and gender.** Women live in blocks A and B, men in C and D. A student chooses this at registration and can then pick only those blocks. To move, the student sends a **room change request** from the profile; the dormitory office approves or declines it (Students page), and only then the room and the chat of the student change.

**Rooms.** Dormitories are A, B, C and D with floors 1–9. A room number has three digits: the floor and the place on it. Places 01–24 are living rooms (101–124 on floor 1), 25–26 study rooms, 27–28 lounges and 29 the kitchen (125, 126, 127, 128, 129 on floor 1). Students live in living rooms; a request can be about any place. The rules live in `Locations.java` (backend) and `rooms.js` (frontend), with tests on both sides.
Turn the demo data off with `SEED_DEMO_DATA=false`.

### Run the tests

```bash
cd backend
mvn test
```

The integration tests start the app on H2 and check sign-in, access rules, double-booking protection, the status workflow, the statistics (`US25QATest`), the CSV exports and the chat moderation (`ModerationTest`). `ProfanityFilterTest` checks the word filter on its own, including words it must not block.

Frontend unit and component tests (Vitest, React Testing Library, jsdom):

```bash
cd frontend
npm test          # one run, as in CI
npm run test:watch
```

They cover the API client (errors, field errors, sign-out on an expired token), formatting helpers, the theme, pagination and the shared modal and error components.

---

## Features

### Student
- **Create a request** with category, title, description, room and priority.
- **Book a specialist**: the system picks the worker for the category; the student chooses a day and a free hour. The database guarantees one slot can't be booked twice (unique constraint on worker + date + hour).
- Follow the request on a **dated progress timeline**, comment on it, **confirm the repair and rate** it (1–5 stars, with an optional written comment), or send it back with "Not fixed yet" and say what is still wrong.
- **Private chat with the dormitory office**: ask a question, optionally linked to one of your requests, and see when it was read. Unread messages show as a badge on "Chat".
- **Worker schedule**: a worker's "My Schedule" shows visits in time order for Today, Week or Month: time, a prominent address (dorm · floor · room), title, description, category, status, who reported it (with phone) and the student's comments. Tasks without a time wait in a separate list. The page refreshes every 30 s, so changes by the office appear on their own; a worker is told when a visit is rescheduled or reassigned and gets a reminder during the hour before each visit.
- **Worker schedule**: a worker's "My Schedule" shows visits in time order for Today, Week or Month: time, a prominent address (dorm · floor · room), title, description, category, status, who reported it (with phone) and the student's comments. Tasks without a time wait in a separate list. The page refreshes every 30 s, so changes by the office appear on their own; a worker is told when a visit is rescheduled or reassigned and gets a reminder during the hour before each visit.
- **Duplicate reports (US26)**: while creating a request, after choosing a common category (Wi-Fi, heating, electricity, plumbing, cleaning) the student sees "Is this already reported?": open incidents of their dorm and single reports of neighbours (without names). "I have this problem too" links them without a new request. The third similar report in a dorm within two days, or a report that matches an open incident, is grouped into an incident automatically (marked "Grouped automatically"; administrators are notified and assign the worker).
- **"I have this problem too"**: unresolved problems (incidents) of your dormitory are listed on the dashboard and on Create Request. One click links you to the problem instead of sending a duplicate request, and you get its updates.
- Profile: name, dorm, room, an optional **phone number** (the assigned worker sees it) and **change password** (other devices are signed out).
- Dashboard, notifications.

### Maintenance worker
- Dashboard with today's visits and bookings for the week.
- Assigned tasks: **Start work → Mark completed**. Completing needs a **repair summary** and may carry a **photo of the result**; both appear in the request's comments. **Contact student** jumps to the comment box.

### Dormitory administrator
- Dashboard: key numbers, requests by category and status, unassigned and urgent reports.
- **All requests**: search, filters, assign or reschedule a worker, change priority or status, delete. **Clean up**: delete finished requests for good, either the ticked ones or all older than 7 / 30 / 90 / 180 days (Confirmed only, or also Completed ones the student has not confirmed). The screen shows how many will go and asks first; comments, notifications and uploaded photos are removed with them.
- **Incidents**: group reports that share one cause (e.g. a Wi‑Fi outage on a floor). Resolving the incident completes every linked report and notifies the students.
- **Workers & schedule**: booked slots per worker per day, performance and ratings. **Edit a worker**: name, specialty, categories, *available for booking* (holiday, sick leave: students no longer see them, you can still assign by hand), deactivate or reactivate the account, and issue a **new temporary password**.
- **Students**: resident directory with request history.
- **Chat moderation**: messages the chats refused for obscene or offensive language, with author, place and reason. Entries can be ticked and deleted, or the whole log cleared.
- **Statistics**: the original page (period figures, request volume, categories, status, resolution time, worker table) plus the former dashboard figures at the top: total, active and awaiting requests and satisfaction. Totals come live from `GET /api/admin/overview`.
- **Export to Excel**: the Statistics button downloads `dormfix-report-<days>-days.xlsx` with three formatted sheets (Summary with key figures, Requests table with filters and coloured statuses, Workers). `GET /api/admin/stats/export.xlsx`; the plain CSV is still at `/api/admin/stats/export`.
- **Workers & Schedule**: the team at a glance (busy/free now, week load, time until the next visit, next free hour); "Hours" opens one worker hour by hour, where free hours can be blocked (sick day, day off) and released, and bookings opened to move them. Blocked hours cannot be booked.
- **Notifications**: campus notices come first; every user can delete single notifications or clear all of their own.
- **Request list**: filter by the day a request was created (Today, Yesterday, any date).
- **Assigning workers**: the list offers only workers who handle the request's category (for "Other" everyone, the handyman first). An assigned worker can be replaced; the student's rating then counts for the worker who finished the job.
- **Ratings** are stored separately (`worker_ratings`), so deleting finished requests never changes a worker's rating.
- **Clean up chats**: in a block chat or a private conversation the *Clean up* button lets you tick messages to delete or empty the chat (asks first). Authors can delete their own messages in a block chat; administrators can also delete a comment on a request.
- **Statistics**: requests per day, resolution rate, average repair time, worker performance, **CSV export**.
- **Campus notices** are shown at the top of the student and worker dashboards, sent as notifications to students and workers, and kept in a *Campus notices* list on the Notifications page.

### Everyone
- **Guidance for new users**: a welcome card on the dashboard (three steps, closed with *Got it*), a **How it works** page for each role (what every section is for, what the statuses mean, how urgent a request is), tooltips on the menu items, and a hint under the *Submit request* button saying what is still missing.
- **Block chats**: one chat for each dormitory block (A, B, C, D). A student sees and writes only in the chat of their own block; workers and administrators can open all four.
- **Private chat** (students and administrators): every student has one conversation with the dormitory office, all administrators share one inbox with unread counters, messages can be linked to a request, and the sender sees "Sent" / "Read". Workers only use the shared dorm chat.
- **Chat moderation**: obscene or offensive messages are stopped before they are sent (dorm chat, private chat and request comments). See [Chat moderation](#chat-moderation).
- **Notifications** for bookings, status changes, comments and notices.

## Request workflow

```
NEW ──► ASSIGNED ──► IN_PROGRESS ──► COMPLETED ──► CONFIRMED
 │         │              │              │             └ student confirms + rates
 │         │              │              └ worker finishes (student may reopen)
 │         │              └ worker starts
 │         └ student booked a slot, or admin assigned a worker
 └ student submitted without a time
```

| Who | Allowed changes |
|---|---|
| Worker | `ASSIGNED → IN_PROGRESS`, `IN_PROGRESS → COMPLETED` (own tasks only) |
| Student | `COMPLETED → CONFIRMED` (with rating), `COMPLETED → IN_PROGRESS`, cancel while `NEW`/`ASSIGNED` |
| Admin | any change |

---

## Project structure

```
sdu-dormfix/
├── backend/                     Spring Boot REST API
│   └── src/main/java/kz/sdu/dormfix/
│       ├── config/              security, JWT, demo data
│       ├── domain/              JPA entities and enums
│       ├── repository/          Spring Data repositories
│       ├── dto/                 request/response records
│       ├── service/             business logic
│       ├── web/                 REST controllers
│       └── exception/           error handling
├── frontend/                    React app (Vite)
│   └── src/
│       ├── components/          layout, tables, slot picker, charts
│       └── pages/               student/, worker/, admin/ + shared pages
├── prototype/index.html         clickable UI prototype (single file)
├── docs/screenshots/
└── docker-compose.yml
```

## Database

Tables are created automatically by Hibernate (`ddl-auto: update`).

| Table | Purpose |
|---|---|
| `users` | students, workers, administrators (role, dorm/room, specialty) |
| `worker_categories` | which categories each worker can be booked for |
| `maintenance_requests` | repair requests; `uk_worker_slot` prevents double booking |
| `request_updates` | comments and status history |
| `incidents` | groups of related requests |
| `incident_reports` | students who said "I have the same problem" about an incident (one row per student and incident) |
| `chat_messages` | dorm chat |
| `direct_messages` | private chat between a student and the dormitory office |
| `notices` | campus notices |
| `notifications` | personal notifications |

## REST API

All endpoints except login/register need the header `Authorization: Bearer <token>`.

| Method | Endpoint | Who | Description |
|---|---|---|---|
| POST | `/api/auth/login` | all | Sign in, returns a JWT |
| POST | `/api/auth/register` | all | Student self-registration |
| GET | `/api/auth/me` | signed in | Current user |
| PUT | `/api/auth/profile` | signed in | Update name, dorm, room, phone |
| POST | `/api/auth/change-password` | signed in | Change your own password (returns a new token; other sessions end) |
| GET | `/api/categories` | signed in | Categories with their worker |
| GET | `/api/workers` | signed in | Maintenance team |
| GET | `/api/workers/{id}/slots?date=` | signed in | Booked hours of a worker on a day |
| GET | `/api/workers/schedule?days=7` | admin, worker | Booked slots per worker per day |
| GET | `/api/requests` | signed in | Own (student), assigned (worker) or all (admin) |
| POST | `/api/requests` | student, admin | Create a request, optionally with a booking |
| GET | `/api/requests/{id}` | involved | Request details |
| PATCH | `/api/requests/{id}/status` | involved | Change status (see workflow rules); body may carry `note` and `photoUrls`, a worker **must** give a `note` when completing |
| POST | `/api/requests/{id}/confirm` | student | Confirm with a 1–5 `rating` and an optional `feedback` (max 500 characters) |
| PUT | `/api/requests/{id}/assignment` | admin | Assign worker, time, priority |
| DELETE | `/api/requests/{id}` | student, admin | Cancel / delete |
| GET/POST | `/api/requests/{id}/updates` | involved | Comments and history |
| GET/POST | `/api/incidents` | admin | List / create incidents |
| GET | `/api/known-problems` | student | Unresolved incidents of the student's dormitory (no names or requests of others) |
| POST | `/api/known-problems/{id}/same` | student | "I have this problem too": link the student to the incident, no new request; repeating it changes nothing |
| GET | `/api/incidents/candidates` | admin | Active requests not linked to an incident |
| PATCH | `/api/incidents/{id}/status` | admin | `IN_PROGRESS` or `RESOLVED` |
| PUT | `/api/incidents/{id}/worker` | admin | Change the worker |
| POST/DELETE | `/api/incidents/{id}/requests/{requestId}` | admin | Link / unlink a request |
| GET/POST | `/api/chat?afterId=` | signed in | Dorm chat (client polls every 3 s) |
| GET | `/api/messages/conversations` | student, admin | Your conversation (student) or the whole inbox (admin) with unread counts |
| GET | `/api/messages/thread?studentId=` | student, admin | Open a conversation and mark the other side's messages as read (students always get their own) |
| POST | `/api/messages` | student, admin | Send a message, optionally with `requestId` of the student's own request |
| GET | `/api/messages/unread-count` | signed in | Unread private messages (badge) |
| GET/POST | `/api/notices` | all / admin | Campus notices |
| GET | `/api/notifications` | signed in | Personal notifications |
| GET | `/api/notifications/unread-count` | signed in | Badge count |
| POST | `/api/notifications/read-all` | signed in | Mark all as read |
| GET | `/api/admin/stats?days=` | admin | Statistics |
| GET | `/api/admin/stats/export?days=` | admin | CSV report |
| GET / POST | `/api/chat?dorm=` | all | Messages of a block chat / post to it (students: own block only) |
| GET / POST / DELETE | `/api/room-change` | student | Own room change requests; ask for a move; withdraw |
| GET / POST | `/api/admin/room-changes` (`/{id}/approve`, `/{id}/reject`) | admin | Decide room change requests |
| POST | `/api/chat/clear`, `/api/messages/delete`, `/api/admin/moderation/delete` | admin | Delete chosen messages (`ids`) or all of a chat (`all`) |
| DELETE | `/api/chat/{id}`, `/api/requests/{id}/updates/{updateId}` | author / admin | Delete a chat message (own, or any for admin); delete a comment (admin) |
| POST | `/api/requests/purge` | admin | Delete finished requests for good: `{ids}` or `{olderThanDays, includeCompleted}`; `dryRun: true` only counts |
| GET | `/api/admin/moderation` | admin | Messages refused by chat moderation (latest 100) |
| GET | `/api/admin/students` | admin | Student directory |
| GET | `/api/admin/students/export` | admin | Student directory as CSV |
| GET | `/api/admin/workers` | admin | Every worker with e-mail, availability and account status |
| PUT | `/api/admin/workers/{id}` | admin | Edit a worker (name, specialty, categories, `available`, `active`) |
| POST | `/api/admin/workers/{id}/reset-password` | admin | New temporary password, the worker's sessions end |

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/dormfix` | Database URL |
| `DB_USER` / `DB_PASSWORD` | `dormfix` / `dormfix` | Database credentials |
| `JWT_SECRET` | dev value | **Change in production**, 32+ characters |
| `CORS_ORIGINS` | `http://localhost:*,http://127.0.0.1:*` | Allowed frontend origins (`*` matches any port) |
| `SEED_DEMO_DATA` | `true` | Create demo accounts on an empty database |
| `FRONTEND_URL` | `http://localhost:5173` | Address of the website, used in links inside e-mails |
| `SPRING_MAIL_HOST` | empty | SMTP server. **Setting it turns password-reset e-mails on** |
| `SPRING_MAIL_PORT` | `25` | SMTP port (usually `587`) |
| `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | empty | SMTP login |
| `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH` / `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE` | empty | Set both to `true` for most providers (Gmail, Office 365) |
| `MAIL_FROM` | `no-reply@dormfix.local` | Sender address of the e-mails |
| `EMAIL_VERIFICATION` | `auto` | Must new students confirm their e-mail before signing in? `auto` = only when SMTP is configured, `true` = always, `false` = never |
| `ANTHROPIC_API_KEY` | empty | Turns on the AI level of chat moderation (see below). Without it only the word filter works |
| `MODERATION_MODEL` | `claude-haiku-5-5` | Model used for the AI check |
| `MODERATION_ENABLED` | `true` | `false` switches chat moderation off completely |
| `app.security.login-max-attempts` | `5` | Wrong passwords per account and address before sign-in is blocked (`login-window-minutes`, default 15; `login-max-attempts-per-address`, default 30) |
| `VITE_API_URL` (frontend) | empty | Backend URL if it's on another host |

### Chat moderation

Every message in the dorm chat, the private chat and in request comments is checked before it is saved. A message that breaks the rules is not sent; the author sees a warning and keeps the text, and the refusal is recorded for administrators (page *Chat moderation*).

| Level | What it does | Needs |
|---|---|---|
| **1. Word filter** (always on) | Obscene words in Russian, Kazakh and English, also written in Latin letters, with stretched letters, spaces, dots, masks (`х*й`) or look-alike characters. Checks whole words, so *мандарин* or *скипидар* are fine. | Nothing |
| **2. AI check** (optional) | A small Claude model judges what the list cannot: insults, threats, hate speech, disguised words. Runs only for messages the word filter let through. One check costs a fraction of a tenge. | `ANTHROPIC_API_KEY` |

If the AI service is unreachable or the key is missing, the word filter alone decides and the chat keeps working. The AI check sends the text of the message to Anthropic, so switch it on only when everyone agrees to that. Docker: put the key into `.env` (see `.env.example`). Without Docker (PowerShell): `$env:ANTHROPIC_API_KEY="sk-ant-..."` before `mvn spring-boot:run`.

The word lists are in `ProfanityFilter.java`; to block or allow a word, edit the list and add a case to `ProfanityFilterTest`.

### Password reset e-mails

"Forgot password?" creates a one-time link that is valid for 30 minutes and sends it by e-mail.
Sending needs an SMTP account. Without one nothing is sent and the backend prints the link in its log:
`Password reset e-mails are OFF ... Password reset link for <address>: <link>`.

**Turn the e-mails on with Docker (2 minutes, Gmail):**

1. On your Google account turn on 2-Step Verification, then create an **app password**
   (https://myaccount.google.com/apppasswords). It is 16 characters; your normal password does not work.
2. Copy the example file and fill it in. `.env` is ignored by git, so the password is never committed:

   ```bash
   cp .env.example .env
   ```

   Set `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` and `MAIL_FROM` (the same Gmail address).
3. Restart the backend:

   ```bash
   docker compose up --build
   ```

4. In the backend log you should see `Password reset e-mails are ON: SMTP smtp.gmail.com:587 ...`.
   Request a reset for an account whose address you can read and check the inbox, including the spam
   folder. Self-registration only accepts `@sdu.edu.kz` addresses, so register with your own SDU e-mail.

Without Docker, set the same variables before `mvn spring-boot:run`. PowerShell:

```powershell
$env:SPRING_MAIL_HOST="smtp.gmail.com"; $env:SPRING_MAIL_PORT="587"
$env:SPRING_MAIL_USERNAME="you@gmail.com"; $env:SPRING_MAIL_PASSWORD="app-password"
$env:SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH="true"; $env:SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE="true"
$env:MAIL_FROM="you@gmail.com"; $env:FRONTEND_URL="http://localhost:5173"
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Notes:

- The demo accounts (`maya.chen@sdu.edu.kz`, workers, admin) have addresses that do not exist, so mail to them
  goes nowhere. Test with an account registered with your own address, or take the link from the log.
- Another provider only changes host and port (`smtp.office365.com` / `587`, or your university's SMTP server).
- If sending fails (wrong password, blocked port), the backend log shows `Could not send the password reset e-mail`
  with the reason; the user still sees the same neutral answer.

### Team workflow and CI

`.github/workflows/ci.yml` runs on every push to `main` and on every pull request:

| Job | What it does |
|---|---|
| Backend tests | `mvn test` on Java 17 (the tests use the in-memory H2 database, nothing else is needed) |
| Frontend tests and build | `npm ci`, `npm test` and `npm run build` on Node 20 |
| Docker images build | `docker compose config` and `docker compose build` |

Changes should reach `main` through a pull request (a template with a checklist is in `.github/pull_request_template.md`).
To make GitHub enforce it, the repository owner turns it on once: **Settings → Branches → Add branch protection rule** for `main`,
tick *Require a pull request before merging* (with 1 approval) and *Require status checks to pass*, and choose the three jobs above.

### Accessibility and look

- Text contrast meets WCAG 2.1 AA (4.5:1) in both themes; checked on every page for student, worker and administrator.
- **Theme: Auto / Light / Dark** in the sidebar (top bar on a phone); the choice is remembered in the browser.
- Tables turn into cards on a phone, so no page scrolls sideways.
- A form shows each message next to the field it is about; the API names the field in `fieldErrors` of a 400/409 answer.

### Sign-in security

| Protection | How it works |
|---|---|
| **Password guessing** | After 5 wrong passwords for one account from one address, sign-in is blocked for 15 minutes (HTTP 429), even with the right password. Other addresses are not affected, so a stranger cannot lock an owner out. One address trying many accounts is stopped after 30 failures. Unknown e-mails are counted exactly like known ones. The same limits protect "Sign in with SDU ID" and the confirmation code. Counters live in memory, so they reset when the server restarts. |
| **Passwords** | At least 8 characters; very common passwords (`password123`, `12345678`, ...) and passwords equal to the e-mail name are refused. Stored only as BCrypt hashes. |
| **E-mail confirmation** | A new student gets a link by e-mail (valid 24 hours) and cannot sign in until it is opened. Registering again with an address nobody confirmed replaces that attempt, so a stranger cannot block someone's own address. With `EMAIL_VERIFICATION=auto` this turns on by itself once SMTP is configured. |
| **Links** | Reset and confirmation links work once; only the SHA-256 hash of the token is stored in the database. Mail is limited to 3 per address and hour, silently. |
| **Sessions** | Resetting the password signs out every session opened before it. Deactivating an account does the same. |

**HTTP headers.** The website (nginx) sends a Content-Security-Policy that allows only its own scripts (Google Fonts is the only
outside source), `X-Frame-Options: DENY`, `X-Content-Type-Options`, `Referrer-Policy` and `Permissions-Policy`, and
`Strict-Transport-Security` once the request reached the proxy over HTTPS (`X-Forwarded-Proto: https`). The backend sends the same
basics, and answers every uploaded photo with `Content-Security-Policy: default-src 'none'; sandbox`, so nothing inside a file can run.

Behind nginx the visitor's address is taken from `X-Real-IP` (only when the request really comes from the proxy). Do not expose the backend port directly on a public server.

### Password reset for "Sign in with SDU ID" accounts

Students who sign in with their SDU ID are checked by the university portal (`my.sdu.edu.kz`, see
`SduPortalAuthProvider`). DormFix never stores their SDU password, so **the password can only be reset at SDU**.

What is implemented:

- On the SDU ID sign-in screen, "Forgot your SDU password?" opens the **Reset your SDU password** screen
  in the DormFix design: four steps and an "Open SDU password recovery" button that opens the official
  form `https://my.sdu.edu.kz/passwForgot/` in a new tab. The student solves the CAPTCHA there and SDU
  sends the e-mail.
- "Forgot password?" for e-mail accounts skips SDU-ID accounts (they have no DormFix password) and points
  them to the same screen.

What is **not** possible without the university: resetting the password inside DormFix itself.
The portal's recovery form is protected by a CAPTCHA (`captchaFilter.php`), has no public API, and
`/.well-known/openid-configuration` and `/oauth/authorize` do not exist, so there is no OAuth2, OpenID
Connect or SSO either. DormFix does not proxy the form or the CAPTCHA, because that would bypass the
portal's bot protection.

What the SDU IT department would have to provide for a fully integrated reset:

1. an official password-recovery API (an endpoint that starts the reset and sends the e-mail), **or**
2. OAuth2 / OpenID Connect / SSO access for sign-in and recovery, **or**
3. a server-side CAPTCHA integration for third-party sites (a site key and a verification endpoint),
   together with written permission for DormFix to use it.

With any of these the backend can call SDU from a new `SduPortalAuthProvider` method and the
"Reset your SDU password" screen can become a real in-app form.

## Ideas for the next iterations

- WebSocket (STOMP) for instant chat and notifications instead of polling.
- E-mail or Telegram copies of the in-app notifications (password reset e-mails already work).
- Flyway migrations instead of `ddl-auto`.
- Admin screens to add workers and edit their categories.

## Screenshots

| Student dashboard | Booking a specialist |
|---|---|
| ![](docs/screenshots/02-student-dashboard.png) | ![](docs/screenshots/03-booking.png) |
| **Admin dashboard** | **Incidents** |
| ![](docs/screenshots/05-admin-dashboard.png) | ![](docs/screenshots/06-incidents.png) |
| **Dorm chat** | **Statistics** |
| ![](docs/screenshots/07-dorm-chat.png) | ![](docs/screenshots/09-statistics.png) |

---
SDU University · Project Management course · 2026

## Deployment (Render)

The site can run as one container (the React app is bundled into the API) plus a PostgreSQL database, described in `render.yaml` and `render.Dockerfile`.

1. Push the repository to GitHub.
2. Sign in at https://render.com with GitHub, choose **New → Blueprint**, pick this repository and press **Apply**.
3. Wait for the first build (about 5–8 minutes). The address is shown on the service page, e.g. `https://sdu-dormfix.onrender.com`.
4. Optional settings are in the service's *Environment* tab: `ANTHROPIC_API_KEY` (AI chat check) and the `SPRING_MAIL_*` / `MAIL_FROM` values from `.env.example` (e-mails).

Notes for the free plan: the service goes to sleep after 15 minutes without visitors and needs about a minute to wake up (open it before a demo); the free database is deleted after 30 days; uploaded photos are kept only until the next restart. The demo accounts (`SEED_DEMO_DATA=true`) all use the password `password123` and the sign-in page shows them, so do not publish the address widely: set `SEED_DEMO_DATA` to `false` for a site with real users.
