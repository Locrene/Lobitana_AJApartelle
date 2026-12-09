# AJ Apartelle – Booking and Operations Management System

IT342-G01 individual project by **Maria Loraine L. Lobitana**. The full SRS is in [`docs/`](docs/).

AJ Apartelle is a booking and operations system for a small, family-run apartelle. Guests request bookings online, front-desk staff run daily operations, and the owner monitors the business.

## Current activity: Project Hardening – Core Feature and External Integrations

The core feature hardened is **booking and front-desk operations**. The app calls two external systems: **Gmail SMTP** (password reset emails, FR-074) and the **Google Calendar API** (booking calendar sync, FR-047 to FR-051). The SRS was updated to v1.6 for this activity.

| Change | What it does |
|---|---|
| **Google Calendar sync** (FR-047 to FR-051, NFR-03, NFR-12) | Confirmed bookings, walk-ins included, appear on the shared calendar as all-day events; a change of dates or room moves the event, and cancelling removes it. Each change is saved in an outbox table together with the booking and sent right after, with 5-second connect and 10-second read timeouts. A failed send is retried every 5 minutes for 24 hours, so a Google outage never blocks a booking. Events show only the room, first name and last initial, dates and booking reference (FR-050). See [Google Calendar sync](#google-calendar-sync-free-optional-fr-047-to-fr-051). |
| **Calendar state for staff and owner** (FR-039, FR-051) | The staff booking page shows "Calendar: synced / waiting to sync / failed, will retry / failed, not retried". The owner dashboard shows whether sync is on, how many updates wait, and the failed ones. |
| **Request limits** (NFR-27, ISS-01) | At most 10 failed sign-ins in 15 minutes and 5 forgot-password requests in 1 hour per IP address; then HTTP 429 with a `Retry-After` header. |
| **Ended sessions and unknown pages** (FR-042, FR-045, FR-046) | When a session ends (expired, signed out elsewhere, password changed, account deactivated), the web app opens the sign-in page with "Your session ended. Please sign in again." and returns to the same page afterwards. Unknown addresses show a "Page not found (404)" page. |
| **Paged lists** (FR-011) | The staff Bookings list and the guest's My Bookings load 20 at a time with Previous and Next. |
| **"Nothing owed"** (FR-028, ISS-10) | Cancelled, declined and expired bookings no longer show an unpaid balance in red. |
| **Reset link address** (FR-074, ISS-03) | The backend checks `APP_FRONTEND_URL` at startup and warns when reset links would open only on this computer. See [Password reset links](#password-reset-links-app_frontend_url). |
| **Smaller fixes** (FR-061, ISS-09, NFR-26) | The owner confirms before deactivating a staff account; the staff and owner menu groups fold up on phones and tablets; CI also runs on pushes to `develop`. |
| **UI polish** (presentation only, no rule changes) | Home page in full-screen sections with room photos and Available/Booked badges for the chosen dates; "Change dates" in the booking wizard; registration asks for first and last name (saved as the full name); show/hide password; the owner dashboard shows "Needs attention" first; the staff Today screen lists arrivals, in-house guests, departures, then pending requests. Guests now land on the Home page (room list) after signing in. |
| **Tests** | 221 backend tests (JUnit 5, MockMvc, Testcontainers), including valid and invalid requests, 401, 403, another guest's booking, double booking, and Google Calendar and Gmail failures. See [Running the backend tests](#running-the-backend-tests). |

## What is built

| Area | Requirements |
|---|---|
| Accounts: register, sign in and out, roles (GUEST, STAFF, OWNER), own profile, change, forgot and reset password, staff accounts | FR-045, FR-046, FR-061 (email and password), FR-062, FR-071 to FR-075 |
| Rooms and rates: owner manages room types, rates and rooms; public room list and free-room search | FR-001 to FR-003, FR-005, FR-059, FR-060 |
| Guest bookings: request in 3 steps, booking reference, 24-hour expiry, own bookings, cancel; the database refuses double bookings | FR-006 to FR-012, NFR-13 |
| Front desk: Today screen, confirm or decline, walk-in and phone bookings, change dates or room, cancel, check-in and check-out, room status board | FR-014 to FR-019, FR-021 to FR-026 |
| Payments and expenses: cash and GCash payments, balance, owner voids with a reason; daily expenses | FR-027 to FR-029, FR-031, FR-032, NFR-08 |
| Owner: dashboard, monthly summary, activity log | FR-035, FR-036, FR-038 |
| External systems: Gmail SMTP reset emails, Google Calendar sync | FR-074, FR-047 to FR-051 |

## What remains

| Work | Requirements |
|---|---|
| Google sign-in and account linking, and adding staff by Google account | FR-041 to FR-043, FR-061 |
| React Native (Expo) Android app for guests and front-desk staff, with the offline payment and expense queue; also the mobile CI job and APK | FR-069, FR-070, NFR-07, NFR-09, NFR-11, NFR-19, NFR-25, NFR-26 |
| Full sync status page for the owner (the dashboard block and the `/owner/outbox` API exist) | FR-039, FR-044 |
| Should and Could Have features: room availability calendar, booking note, booking search, receipt PDF, expense categories management, receipt photo, 30-day chart, monthly report PDF | FR-004, FR-013, FR-020, FR-030, FR-033, FR-034, FR-037, FR-040 |
| Checks not run yet: load tests, HTTPS hosting, usability test, backups, uptime pilot, coverage target, cross-browser test | NFR-01, NFR-02, NFR-04, NFR-10, NFR-14 to NFR-16, NFR-20, NFR-22 to NFR-24 |
| Redraw the SRS figures marked out of date | ISS-05 |

SMS notifications were removed from the project in SRS v1.5 (Semaphore is a paid service), so they are not planned.

## Project Increment 2 – User Profile and Password Management

| Feature | What is implemented |
|---|---|
| **User profile** (FR-072) | Every role can view their own profile at `/profile` and edit the full name and mobile number, with the registration rules. Email and role are read-only. The endpoints have no user ID: the account always comes from the session. |
| **Forgot / reset password** (FR-074, FR-075) | *Forgot password?* on the login page emails a link through Gmail SMTP. The answer is the same whether or not the account exists. The token is 32 random bytes, stored only as a SHA-256 hash, valid for 30 minutes and usable once. A new request cancels earlier links, at most 3 links are sent per account per hour, and deactivated accounts get no email. |
| **Change password** (FR-073) | On the profile page. Requires the current password and a different new one with confirmation. The other sessions are signed out and the current one continues with a fresh cookie. |
| **Session invalidation** (FR-045) | Each JWT carries the user's `token_version`. A password change, a reset or a deactivation increases it, so older tokens get 401. |
| **Password rules** (FR-071, FR-073, FR-075) | At least 8 characters and at most 72 UTF-8 bytes (bcrypt reads only 72 bytes), with at least one letter and one number. Checked in the browser and on the server; a longer password never matches at sign-in. |

**New endpoints:** `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password`, `GET`/`PUT /api/v1/me/profile` and `POST /api/v1/me/password`. The full list is under [API endpoints](#api-endpoints).

**Email setup:** reset emails need `MAIL_USERNAME`, `MAIL_PASSWORD` (a Google app password), `MAIL_FROM` and `APP_FRONTEND_URL` in `backend/.env`. See [Gmail for password reset emails](#gmail-for-password-reset-emails-free).

**Look:** the web app was restyled in this increment (pandan green, Barlow font). This changed presentation only, not behavior.

Upgrading from Increment 1 applies migration V2 automatically. Everyone has to sign in again once, because older tokens have no version.

## Project Increment 1 – User Accounts and Authentication

| Feature | What is implemented |
|---|---|
| **User account creation** | Guest self-registration (full name, email, PH mobile `09XXXXXXXXX`, password + confirmation). Fields are validated on the frontend **and** the backend. Duplicate emails are blocked by an API check (HTTP 409) **and** a case-insensitive unique index in PostgreSQL. Passwords are hashed with **bcrypt** (cost 12). Public registration always creates role **GUEST**. The **OWNER** creates **STAFF** accounts, and the first OWNER is seeded from `.env`. |
| **Login and logout** | Email + password login. The error message ("Invalid email or password.") never says which of the two was wrong. A JWT (HS256, 8-hour expiry per SRS FR-042) is stored in an **httpOnly, SameSite=Strict cookie**. Logout revokes the token server-side (`revoked_tokens` table) and clears the cookie. A deactivated account is refused even if its token has not expired (FR-045). |
| **Role-based dashboards** | Guest, Staff and Owner dashboards with role-specific navigation. After login, each user is redirected to their own dashboard. (Since Project Hardening, guests land on the Home page with the room list; staff and owner still open their dashboards.) Frontend route guards send signed-out users to `/login` and wrong-role users to a 403 page. Backend URL rules and `@PreAuthorize` return **401** (not signed in) or **403** (wrong role). |

### Roles (SRS Section 2.2 / Appendix F)

| Role | How the account is created | Can access |
|---|---|---|
| `GUEST` | Self-registration at `/register` | Guest dashboard (`/guest`, `/api/v1/guest/**`) |
| `STAFF` | The owner adds it at **Staff Accounts** (`/owner/staff`) | Staff dashboard (`/staff`, `/api/v1/staff/**`) |
| `OWNER` | Created automatically on first backend start from `OWNER_*` values in `backend/.env` (only if no owner exists) | Owner dashboard, Staff Accounts (add / deactivate / reactivate staff) and the Staff Workspace (the owner can do any staff task) |

> **Note on sign-in method:** The SRS (FR-041) plans Google OAuth 2.0 sign-in. This increment's assignment requires registration with securely hashed passwords, so email/password authentication is implemented now. The JWT, roles and access rules are built so that Google Sign-In can be added later as another way to get the same JWT.

## Tech stack (per SRS Section 2.3)

- **Frontend:** ReactJS 18 (Vite), React Router
- **Backend:** Java 21, Spring Boot 3.3 (Spring Web, Spring Data JPA, Spring Security, Validation), JJWT
- **Database:** PostgreSQL 16, schema managed by **Flyway** migrations (`backend/src/main/resources/db/migration`)

## Project structure

```
backend/                 Spring Boot REST API (/api/v1), one package per module,
                         each with controller -> service -> repository
  src/main/java/.../auth        Login, logout, JWT, auth cookie, JWT filter, change / forgot / reset password
  src/main/java/.../user        Users, own profile, owner staff management, owner seeder
  src/main/java/.../dashboard   Role dashboards
  src/main/java/.../room        Rooms, room types and rates, room status
  src/main/java/.../booking     Booking requests, staff workflow, expiry job
  src/main/java/.../payment     Payments and voids
  src/main/java/.../expense     Expenses and categories
  src/main/java/.../report      Monthly summary
  src/main/java/.../audit       Activity log
  src/main/java/.../calendar    Google Calendar client, outbox and sync worker
  src/main/java/.../common      Errors (ApiError), security, request limits, paging, OpenAPI and time-zone config
  src/main/resources/db/migration Flyway SQL migrations
  src/test/java/...      Unit tests and Testcontainers integration tests
  .env.example           Template for secrets (copy to .env)
frontend/                React web app
  src/services/          All API calls (api.js, authService.js) and validation
  src/context/           AuthContext: the only place auth state lives
  src/routes/            ProtectedRoute / PublicOnlyRoute guards
  src/pages/, src/components/  UI (temporary, will be redesigned)
database/create_database.sql   Creates the DB user and database
docker-compose.yml       Local PostgreSQL 16 (laptops with Docker)
.github/workflows/ci.yml GitHub Actions CI (NFR-26)
docs/                    SRS (SRS.md living copy, submitted PDF, diagrams)
```

## Prerequisites (Windows)

1. **Git**: https://git-scm.com/download/win
2. **Java 21 JDK** (Eclipse Temurin 21): https://adoptium.net/ (during setup, enable *Set JAVA_HOME variable*)
3. **Node.js LTS**: https://nodejs.org/
4. **PostgreSQL 16**: https://www.postgresql.org/download/windows/ (EDB installer; remember the `postgres` password; keep port 5432)

You do not need to install Maven, because the repository includes the Maven wrapper (`mvnw` / `mvnw.cmd`).

## Setup

### 1. Clone

```bash
git clone https://github.com/Locrene/Lobitana_AJApartelle.git
cd Lobitana_AJApartelle
```

### 2. Database

Pick **one** of the three options below.

#### Docker (laptop)

If Docker Desktop is installed, start PostgreSQL 16 from the repository root:

```bash
docker compose up -d
```

This creates the `ajapartelle` database and user. `docker compose` reads `DB_PASSWORD` from a `.env` file in the **repository root**, not from `backend/.env`; without it the password is `change-me`, the same as `backend/.env.example`. If `backend/.env` uses another password, create a root `.env` with the same line (`DB_PASSWORD=<same value>`) before the first `docker compose up -d`. The database keeps the password from its first start; to change it later, run `docker compose down -v` (this deletes the local data) and start again. Stop it with `docker compose down`.

#### PostgreSQL installed on Windows

Open **SQL Shell (psql)** from the Start menu (press Enter for the defaults, then type your `postgres` password), and run:

```sql
CREATE USER ajapartelle WITH PASSWORD 'ajapartelle';
CREATE DATABASE ajapartelle OWNER ajapartelle;
```

(Or run `psql -U postgres -f database/create_database.sql`.) You do not need to create the tables by hand: Flyway creates them when the backend starts.
If you use this option, set `DB_PASSWORD=ajapartelle` in `backend/.env` (step 3).

#### No admin rights? (school/lab PCs)
Extract the PostgreSQL 16 Windows binaries ZIP (enterprisedb.com/download-postgresql-binaries) to `%USERPROFILE%`, then in `%USERPROFILE%\pgsql\bin` run `initdb -D %USERPROFILE%\pgdata -U postgres -A trust -E UTF8` and `pg_ctl -D %USERPROFILE%\pgdata -l %USERPROFILE%\pg.log start`, then create the user and database with `psql -U postgres` using the SQL above. No administrator rights are needed.


### 3. Backend `.env`

```bash
cd backend
copy .env.example .env
```

Edit `backend/.env`:

| Variable | Meaning |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection (must match step 2) |
| `JWT_SECRET` | Random string, **at least 32 characters** |
| `JWT_EXPIRATION_MINUTES` | Token lifetime (default 480 = 8 hours) |
| `COOKIE_SECURE` | `true` only when served over HTTPS |
| `FRONTEND_ORIGIN` | Frontend URL (default `http://localhost:5173`) |
| `MAIL_USERNAME` | Gmail address that sends the password reset emails |
| `MAIL_PASSWORD` | Google **app password** for that account (see below), not the Gmail password |
| `MAIL_FROM` | Sender address, normally the same as `MAIL_USERNAME` |
| `APP_FRONTEND_URL` | Web app base URL used in the reset link (default `http://localhost:5173`) |
| `GOOGLE_CALENDAR_CREDENTIALS_FILE` | Optional. Full path to the Google service account key (`.json`), kept **outside** the project folder (see below) |
| `GOOGLE_CALENDAR_ID` | Optional. ID of the calendar that receives confirmed bookings (see below) |
| `OWNER_EMAIL`, `OWNER_PASSWORD`, `OWNER_FULL_NAME`, `OWNER_MOBILE` | First owner account (seeded once, password stored as a bcrypt hash; the password must be at least 8 characters and at most 72 bytes) |

`.env` is gitignored. Never commit real secrets.

#### Gmail for password reset emails (free)

1. Turn on **2-Step Verification** for the sending Google account.
2. Create an app password at https://myaccount.google.com/apppasswords and put it in `MAIL_PASSWORD`.
3. Restart the backend.

Mail is sent in the background over `smtp.gmail.com:587` with STARTTLS (10-second connect, read and write timeouts). If sending fails, the page still shows the normal message (it never reveals whether an account exists), tells the person to send a new link if nothing arrives, and the backend logs the error `Password reset email failed (<reason>)` without the address or the link. `MailAuthenticationException` means the address or app password is wrong, and `MailSendException` usually means port 587 is blocked on the network. There is no automatic retry: request a new link.

#### Password reset links (`APP_FRONTEND_URL`)

The emailed link is `APP_FRONTEND_URL` + `/reset-password?token=...`, so it opens only where that address can be reached.

- The default `http://localhost:5173` works only on the computer running the app. The backend then logs one warning at startup: `Password reset links will only open on this computer.`
- To open links on another device on the same Wi-Fi (for example a phone), find the laptop's LAN address (`ipconfig` → IPv4 Address), set `APP_FRONTEND_URL=http://<that address>:5173` in `backend/.env`, start the frontend with `npm run dev -- --host`, and restart the backend. Allow Node.js through the Windows firewall if asked.
- The value must be an `http` or `https` address with no user name, `?query` or `#fragment`; otherwise the backend stops at startup with a message saying how to fix it. A trailing `/` is fine.

#### Google Calendar sync (free, optional; FR-047 to FR-051)

Confirmed bookings, walk-ins included, are added to a shared Google Calendar as all-day events. The event moves when the dates or room change and is removed when a confirmed booking is cancelled. Each event shows only the room, the guest's first name and last initial, the dates and the booking reference (FR-050). The app uses a Google service account, so there is no sign-in screen and no billing account.

1. In the [Google Cloud console](https://console.cloud.google.com/), create or pick a project and enable the **Google Calendar API** (**APIs & Services → Library**).
2. Go to **IAM & Admin → Service accounts → Create service account** (no roles needed). Open it, then **Keys → Add key → Create new key → JSON**. Save the file **outside this repository**, for example `C:/Users/<you>/secrets/ajapartelle-calendar.json`. The key is a password: never commit it, paste it into chat or put it in the project folder.
3. In [Google Calendar](https://calendar.google.com/), create a calendar for the apartelle (**Other calendars → + → Create new calendar**). In its **Settings and sharing → Share with specific people**, add the service account's email (it ends in `iam.gserviceaccount.com`) with **Make changes to events**.
4. On the same settings page, under **Integrate calendar**, copy the **Calendar ID**.
5. In `backend/.env`, set `GOOGLE_CALENDAR_CREDENTIALS_FILE` to the key's full path and `GOOGLE_CALENDAR_ID` to the calendar ID. Use forward slashes (`C:/Users/...`), because `.env` is read as a properties file, where `\` is an escape character. Then restart the backend.

At startup the backend logs one of these lines:

| Log line | Meaning |
|---|---|
| `Google Calendar sync is on.` | Ready. |
| `Google Calendar sync is off: ... are not both set.` | One or both variables are empty. The app works normally; calendar changes wait and are sent once both are set and the backend restarts. |
| `Google Calendar sync is off: the service account key file could not be read (<reason>).` | Wrong path, or not a service account key file. |

How sending works: each change is saved in the `outbox_messages` table together with the booking (FR-051, NFR-12), so a Google outage never blocks or undoes a booking. It is sent right after the booking is saved, in the background. If Google does not answer (5-second connect and 10-second read timeouts) or returns an error, a job retries every 5 minutes for 24 hours and then marks it failed. The logs show only the booking reference and a short reason, for example `Calendar event for booking AJ-2612-0001 failed (HTTP 403); next try in 5 minutes`:

- `HTTP 403`: the service account can see the calendar but not change it (share it with **Make changes to events**), or the Google Calendar API is not enabled in the project.
- `HTTP 404`: wrong `GOOGLE_CALENDAR_ID`, or the calendar is not shared with the service account.
- `Token request failed (HTTP 400)` or `(HTTP 401)`: the key was deleted or disabled, or this computer's clock is wrong.
- `Timeout` or `Network error`: no internet connection, or Google is slow; it retries on its own.

Staff see the state on each booking page (`Calendar: synced`, `waiting to sync`, `failed, will retry`, `failed, not retried` or `sync is off on this server`). The owner dashboard shows whether sync is on, how many changes are waiting, and the failed ones with links to their bookings (`GET /api/v1/owner/outbox?status=FAILED`, OWNER only). Bookings confirmed before sync was turned on get an event only when their dates or room change. Tests never call Google: the test settings always keep sync off.

### 4. Run the backend (terminal 1)

```bash
cd backend
mvnw.cmd spring-boot:run
```

(macOS/Linux: `./mvnw spring-boot:run`.) Wait for `Started AjApartelleApplication`. The first run also logs `Initial OWNER account created for ...`. The API runs at `http://localhost:8080/api/v1`.

### 5. Run the frontend (terminal 2)

```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173**. The Vite dev server forwards `/api` to the backend.

## Creating each type of account

- **Owner:** set `OWNER_*` in `backend/.env` before the first start. It is created once, when no owner exists yet.
- **Guest:** click *Create a guest account* on the login page.
- **Staff:** sign in as the owner, open **Staff Accounts**, fill in the form, and click **Add staff**. The owner can also deactivate and reactivate staff there.

## API endpoints

**The full, current list is in Swagger UI:** with the backend running, open **http://localhost:8080/swagger-ui.html** (OpenAPI JSON at `/v3/api-docs`). It covers every module: accounts, rooms, bookings, the staff workflow, payments, expenses, reports, the activity log and calendar sync. SRS Appendix E ([`docs/SRS.md`](docs/SRS.md)) gives the same list with the rules for each endpoint. The table below shows only the account endpoints from Increments 1 and 2.

| Method | Path | Access |
|---|---|---|
| POST | `/api/v1/auth/register` | Public (creates GUEST) |
| POST | `/api/v1/auth/login` | Public (sets httpOnly cookie) |
| POST | `/api/v1/auth/logout` | Public (revokes token, clears cookie) |
| GET | `/api/v1/auth/me` | Any signed-in user |
| POST | `/api/v1/auth/forgot-password` | Public (`{"email"}`; always the same 200 message) |
| POST | `/api/v1/auth/reset-password` | Public (`{"token", "newPassword", "confirmPassword"}`) |
| GET, PUT | `/api/v1/me/profile` | Any signed-in user, own account (`{"fullName", "mobileNumber"}`) |
| POST | `/api/v1/me/password` | Any signed-in user, own account (`{"currentPassword", "newPassword", "confirmPassword"}`) |
| GET | `/api/v1/guest/dashboard` | GUEST |
| GET | `/api/v1/staff/dashboard` | STAFF, OWNER |
| GET | `/api/v1/owner/dashboard` | OWNER |
| GET, POST | `/api/v1/owner/staff` | OWNER |
| PATCH | `/api/v1/owner/staff/{id}` | OWNER (`{"active": true/false}`) |

Errors use the SRS format `{"code": "...", "message": "..."}`, plus `fieldErrors` for invalid fields, with HTTP 400, 401, 403, 404, 405, 409, 415, 429 or 500. Paged lists answer `{items, page, size, totalItems, totalPages}`.

**Using Swagger UI:** endpoints are grouped by module. Protected endpoints use the login cookie, so call `POST /api/v1/auth/login` in Swagger UI first.

## Time zone

Business dates and schedules use **Asia/Manila** (`app.timezone` in `application.properties`). Timestamps are stored as `TIMESTAMPTZ`, and JSON dates are returned in Manila time.

## Running the backend tests

The tests are JUnit 5 with Spring Boot Test and MockMvc. The integration tests start a temporary PostgreSQL 16 with **Testcontainers**, so **Docker must be running** (Docker Desktop on Windows). They never use the shared Supabase database, and the mail sender is mocked, so they never send email.

```bash
cd backend
./mvnw test      # all tests (Windows: mvnw.cmd test)
./mvnw verify    # all tests plus the JaCoCo coverage report in target/site/jacoco/index.html (Windows: mvnw.cmd verify)
```

A good run ends with a line like this, with **Skipped: 0**, followed by `BUILD SUCCESS`:

```
Tests run: 221, Failures: 0, Errors: 0, Skipped: 0
```

If Docker is not running, the integration tests are skipped (the `Skipped` count is above 0) and only the unit tests run. Start Docker and run the command again. CI always runs them.

## Web app checks

```bash
cd frontend
npm ci
npm run lint
npm run build
```

## Continuous integration (NFR-26)

`.github/workflows/ci.yml` runs on every push to `main` or `develop` and on every pull request (from any branch):

| Job | What it does |
|---|---|
| `backend` | Java 21, `./mvnw verify` (tests against PostgreSQL 16), uploads the JaCoCo report |
| `web` | Node LTS, `npm ci`, `npm run lint`, `npm run build` |
| `secret-scan` | gitleaks over the full git history |
| `build-artifacts` | Pushes to `main` only: builds and uploads the backend JAR |

To block merges when CI fails, turn on branch protection for `main` and `develop` in GitHub (**Settings → Branches**) and require the `backend`, `web` and `secret-scan` checks (`build-artifacts` runs only on pushes to `main`).