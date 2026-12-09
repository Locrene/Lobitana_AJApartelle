# Software Requirements Specification (SRS)

**IT342-G01 — Systems Integration and Architecture 1**

**Project title:** AJ Apartelle: A Web and Mobile Booking and Operations Management System with Calendar Integration
**Prepared by:** Maria Loraine L. Lobitana
**Date of submission:** November 5, 2026
**Version:** 1.6 (see [Revision history](#revision-history))

> This Markdown file is the **living copy** of the SRS. It is the source of truth for the project and must be kept in sync with the code. The submitted original is kept unchanged at [IT342_G01_Lobitana_MariaLoraine_AJApartelle_SRS.pdf](IT342_G01_Lobitana_MariaLoraine_AJApartelle_SRS.pdf). Diagrams are in [srs-figures/](srs-figures/).

---

## Revision history

| Version | Date | Author | Changes |
|---|---|---|---|
| 1.0 | 2026-11-05 | Maria Loraine L. Lobitana | Initial submitted SRS. |
| 1.0-md | 2026-11-15 | Maria Loraine L. Lobitana | Converted the PDF to this Markdown living copy; ERD tables transcribed from Figure 1. No requirement changes. |
| 1.1 | 2026-11-15 | Maria Loraine L. Lobitana | Added a Status column (Not started / In progress / Completed) to every functional requirement table (Sections 3.1–3.11) and to Table 5 (NFRs); legend added in Section 3. All FR-001–FR-062, FR-069, FR-070 and NFR-01–NFR-25 set to Not started. No requirement text changed. |
| 1.2 | 2026-11-15 | Maria Loraine L. Lobitana | Added NFR-26 (GitHub Actions CI/CD: build, test, lint, secret scan on every push and PR; merge blocked on failure; JAR/APK artifacts from `main`). Updated Table 3 (development tools) and Table 8 (Week 1) to reference it. Deployment to a hosting server is not covered yet. |
| 1.3 | 2026-11-25 | Maria Loraine L. Lobitana | Added FR-071 (email-and-password registration and sign-in with bcrypt hashes, Feature 8, Must Have); amended FR-041 wording so it no longer forbids passwords for non-Google accounts. Updated Table 4 (Must Have 47, total 71), Section 3 intro, Feature 8 description, Table 7 (UC-01), Appendix D (SO4), Appendix E (`/auth/register`, `/auth/login`, `/auth/logout`, `/auth/me`) and the USERS ERD table (`password_hash`); Figure 1 marked out of date. Status: FR-045, FR-062, FR-071 → Completed; FR-061 → In progress (email-and-password path done; Google path not built); FR-041, FR-042, FR-043 → In progress (Google sign-in not built yet); NFR-26 → In progress (backend, web and secret-scan CI jobs exist; mobile job not built yet). Fixed revision-history authors and the link to the submitted PDF. Reworded NFR-07 (web JWT only in an httpOnly, SameSite=Strict cookie, Secure over HTTPS, never in localStorage or sessionStorage; mobile token in Expo SecureStore) with a new verification method; NFR-07 → In progress (web verified; mobile not built). Allowed email-and-password accounts (FR-071) wherever a Google account was required: SO4, core feature 8 (Section 1.5), Section 1.6 limitations, A-02, A-03, FR-061 wording, and the glossary entries Step and JWT. Added REVOKED_TOKENS (jti PK, expires_at; server-side sign-out, FR-046) to the ERD tables, Section 5.1 text, Table 6 note and Appendix D (SO4); Figure 1 still out of date. NFR-17, NFR-18 → Completed; FR-044 and FR-046 left Not started (only partly covered until all Appendix F capabilities and the mobile app exist). Reworded the NFR-26 trigger to every push to `main` and every pull request, to match the CI workflow (status unchanged). Aligned the remaining sign-in and token wording with FR-071 and NFR-07: Section 1.6 (Testing-mode limitation), Table 2 (Guest), D-01, Feature 2 description, Table 7 (UC-01 name), Figure 8 key points, Appendix B summary and Appendix E (web cookie, planned mobile Bearer header, open item for the backend filter); Figures 2, 3, 4, 5, 6, 8 and 9 marked out of date (no status changed). Added `mobile_number` (nullable, 09XXXXXXXXX) to the USERS ERD table to match migration V1. Set the primary key of the ten Figure 1 tables to `id` in the ERD tables and stated the key convention with its exceptions (REVOKED_TOKENS `jti`; seven descriptive foreign key names; no foreign key renamed). USERS: added `updated_at`, marked `google_sub` and `photo_url` as planned with FR-041, and noted that the same future migration makes `password_hash` nullable with a CHECK that non-staff users have a password or google_sub (V1 unchanged). Corrected the Figure 1 out-of-date note. Defined linking of a Google sign-in to an existing account by verified email, keeping the role (self-registered GUEST: password cleared and tokens invalidated; STAFF and OWNER: password kept; 409 for a different google_sub): FR-041, FR-043, Feature 8 description, Table 7 (UC-01), Figure 8 note and key points, Appendix E (`/auth/google`). PAYMENTS: added `voided_at`, `voided_by` and `void_reason` with a CHECK and audit note (FR-029, NFR-08); removed `voided` (voided_at IS NOT NULL means voided); updated Table 6 and the Figure 1 and 6 notes. Added USERS `token_version` (built in migration V2; FR-041 linking will use it to invalidate tokens), the FR-041 note on sign-in with a null password hash, the owner void endpoint (Appendix E) and voiding as an alternate flow of UC-12. Increment 2 (User Profile and Password Management): added FR-072 (view and edit own profile), FR-073 (change password), FR-074 (forgot password) and FR-075 (reset password), all Must Have, with UC-24, UC-25 and UC-26; updated Table 4 (Must Have 51, total 75), the Section 3 intro, core feature 8 (Section 1.5), the Feature 8 description, Table 7 and Appendices B, D, E and F; amended FR-045 so deactivation also increments `token_version`; added the PASSWORD_RESET_TOKENS table (migration V2) to the ERD tables and Table 6; added Gmail SMTP for password reset emails (Section 1.5, Table 1, Table 3, D-08) and its app password to NFR-06; extended the Appendix E error format (field errors, 405, 415, 500); marked Figures 1, 2, 3, 6 and 9 out of date for these additions. Status after verification: FR-072, FR-073, FR-074 and FR-075 → Completed; FR-045 re-verified with the amended wording and remains Completed. Added the password length rule (at least 8 characters, at most 72 UTF-8 bytes) to FR-071, FR-073 and FR-075; already implemented and tested, statuses unchanged. |
| 1.4 | 2026-12-01 | Maria Loraine L. Lobitana | Increment 3 (Core System Features): rooms and rates, guest booking requests, the staff daily workflow, payments, expenses, the owner dashboard, the monthly summary, payment voids and the activity log. No requirement was added or removed; next free IDs stay FR-076, NFR-27, UC-27 and Table 4 is unchanged. Requirement wording (decisions of Increment 3): FR-003 (online requests start the next day or later; at most 90 nights; check-in at most 365 days ahead), FR-008 (YYMM = month of submission, NNNN restarts monthly), FR-010 (every 5 minutes and at start-up; system changes audited), FR-014 (requests past their expiry are not listed), FR-018 (rate rule; an unchanged check-in may stay in the past), FR-019 (staff cancel on any date, including no-shows), FR-021 (what each Today section lists), FR-022 (check-in window; not while another guest is checked in), FR-024 (409 UNPAID_BALANCE; record the payment and check out in one step), FR-025 (any status; confirm before marking an occupied room available), FR-026 (guest now, next arrival, counts), FR-027 (PHP 100,000 per payment; GCash reference 1 to 30 letters or digits; payments only for CONFIRMED, CHECKED_IN and CHECKED_OUT; client request ID), FR-029 (blank reason 400; repeat 409; paid flag recalculated), FR-031 and FR-032 (description up to 150 characters, active category, no future date, every staff member's entries), FR-035 and FR-036 (definitions of each figure; months 2000 to 2100), FR-038 (newest first, up to 200 per page, system changes), FR-059 (room number format; no deactivation with a checked-in guest or upcoming bookings), FR-060 (name, capacity 1 to 20, rate PHP 1.00 to 100,000.00, description up to 500 characters). ERD tables: ROOM_TYPES, ROOMS, BOOKINGS (rate of the booking, confirmation, cancellation, stay times, reason, checks, exclusion constraint `ex_bookings_room_dates`), PAYMENTS (checks, nullable client_request_id, no-delete trigger), EXPENSE_CATEGORIES (six seeded), EXPENSES (checks, no-delete trigger), AUDIT_LOG (nullable changed_by, actions, no-delete trigger) and the new BOOKING_REFERENCE_COUNTERS; OUTBOX_MESSAGES and SMS_LOG marked as not created yet; key convention and Table 6 updated (confirmed_by, cancelled_by; who records a booking); Figures 1, 6 and 10 marked out of date. Appendix C: cancellation, check-in, check-out, expiry and change-of-stay rules. Appendix E: request bodies, new endpoints (`/staff/dashboard`, `/staff/bookings`, `/staff/rooms`, `/staff/rooms/board`, GET `/bookings/{id}`, GET `/bookings/{id}/payments`, `/expense-categories`, GET and PUT on `/owner/rooms` and `/owner/room-types`), planned endpoints marked, the optional `details` field and the error-code table (including CONCURRENT_CHANGE). Status after verification: FR-001 to FR-003, FR-005 to FR-009, FR-011, FR-012, FR-014 to FR-019, FR-021 to FR-029, FR-031, FR-032, FR-035, FR-036, FR-038, FR-059, FR-060 → Completed; NFR-08, NFR-13 → Completed; FR-010 → In progress (decline SMS with FR-053); FR-044 → In progress (sync status, FR-039, not built); NFR-09 → In progress (mobile app not built); NFR-21 → In progress (calendar clause with FR-047). |
| 1.5 | 2026-12-03 | Maria Loraine L. Lobitana | SMS dropped from the system (decision of 2026-12-03: Semaphore is a paid service and the project must run at zero cost). Project title changed to "AJ Apartelle: A Web and Mobile Booking and Operations Management System with Calendar Integration" (header and Section 1.1). Removed in v1.5, IDs kept and never reused: Feature 10 (SMS Notifications) with FR-052 to FR-058, SO6, UC-20, UC-23, D-03, D-04, the SMS_LOG table (never created) and Appendix G; added the status value "Removed" to the Section 3 legend. Table 4: Must Have 51 → 45, Could Have 5 → 4, new row "Removed in v1.5" 7, total 75 unchanged. SMS parts removed from other requirements and text: FR-010 (no decline SMS; the guest sees the expired request in the bookings list), FR-039 (sync status lists Google Calendar updates only), NFR-03, NFR-12 and NFR-23 (no paid service), Section 1.2, the general objective, Sections 1.5 and 1.6, Section 2.1 and Table 1 (Semaphore row removed), Tables 2 and 3, D-07, Section 3 intro, OUTBOX_MESSAGES (Google Calendar updates only; FR-047 to FR-051), Table 6 (SMS_LOG relationship removed), Section 5.2 (three external systems), Table 7 (UC-18 no longer lists FR-058), Sections 5.3 and 5.5 with the Figure 7 key points, Table 8 (Weeks 1 and 3), the glossary entries CONFIRMED and Outbox, Appendix B summary, Appendix C and Appendix D (SO6). Semaphore references removed. Gmail SMTP stated as an external system in Section 2.1 and the glossary; Table 3 notes that every external service is free. External systems kept: Google OAuth 2.0 (FR-041 to FR-043), Google Calendar API (FR-047 to FR-051) and Gmail SMTP (FR-074). Figures 1 to 10 may still show SMS elements; a note in Section 5 says they no longer apply. Status after verification: FR-010 → Completed (v1.5): expiry every 5 minutes and at start-up, audited as a system change, covered by the booking expiry integration tests. No other status changed. Next free IDs stay FR-076, NFR-27, UC-27. |
| 1.6 | 2026-12-08 | Maria Loraine L. Lobitana | Project Hardening (Core Feature and External Integrations): Google Calendar sync built as the second external system next to Gmail SMTP, plus the hardening changes. Added NFR-27 (per-IP limits on the public password endpoints: at most 10 failed sign-in attempts in 15 minutes and 5 forgot-password requests in 1 hour per IP address; HTTP 429 TOO_MANY_REQUESTS with a Retry-After header), with a note in Feature 8. Requirement wording: FR-028 (CANCELLED, DECLINED and EXPIRED bookings show "Nothing owed"; the balance in the API and totals is unchanged), FR-047 (first name and last initial defined; event description; all-day events in Asia/Manila), FR-051 (the 24 hours count from the first attempt), FR-061 (confirmation before deactivating a staff account), NFR-26 (pipeline also on pushes to `develop`; merges into `develop` blocked once its branch protection requires the checks). D-02: environment variables `GOOGLE_CALENDAR_CREDENTIALS_FILE` and `GOOGLE_CALENDAR_ID`; calendar sync is off, and updates wait, when either is empty. New notes: ended sessions and the Not Found page (Feature 8); the outbox, sending right after the change is saved, no backfill and early check-out (Feature 9). Glossary: Last initial. ERD tables: OUTBOX_MESSAGES as built in migration V6 (types, statuses, checks, `created_at`, `first_attempted_at`, `sent_at`) and the use of BOOKINGS.calendar_event_id; Figure 1 note updated (figures not redrawn). Appendix E: 429 and the TOO_MANY_REQUESTS code; paged lists and their format (`/bookings/mine` with `tab`, `page`, `size`; `/staff/bookings`; `/owner/audit`; `/owner/outbox`); `/guest/dashboard` with the My Bookings tab counts; the `calendarSync` field of GET `/bookings/{id}`; the owner dashboard `calendar` block; `/owner/outbox` built. Status after verification: FR-046, FR-047, FR-048 (the update was also checked against Google Calendar in a manual test on 2026-12-08), FR-049, FR-050, FR-051, NFR-03, NFR-05, NFR-12, NFR-21 and NFR-27 → Completed (v1.6); FR-039 → In progress (dashboard block and `/owner/outbox`; the full page is not built); FR-044, FR-061 and NFR-26 stay In progress with updated notes; FR-028 re-verified with the amended wording and remains Completed. Table 4 unchanged. Next free IDs: FR-076, NFR-28, UC-27. |

<!-- Add a row for every change: bump the version (1.1, 1.2, …), list the IDs added/changed/removed. -->

---

## Table of contents

1. [Introduction](#1-introduction)
2. [Overall Description](#2-overall-description)
3. [System Features and Functional Requirements](#3-system-features-and-functional-requirements)
4. [Non-Functional Requirements](#4-non-functional-requirements)
5. [System Models (Diagrams)](#5-system-models-diagrams)
6. [Initial Project Timeline](#6-initial-project-timeline)
7. [References](#7-references)
8. [Appendices](#8-appendices)

---

## 1. Introduction

### 1.1. Project Title

AJ Apartelle: A Web and Mobile Booking and Operations Management System with Calendar Integration

### 1.2. Project Background

AJ Apartelle is a small, family-run apartelle that rents furnished rooms to guests for short and extended stays. The owner manages the business, often remotely, and keeps the booking, income, and expense records. Front-desk staff run day-to-day operations: they answer calls and messages from guests, receive arriving guests, check them in and out, collect payments in cash or by GCash, prepare rooms, and pay for daily supplies and repairs.

The apartelle already has a simple booking and expense application, but it is maintained by the owner. Its options are scattered across screens and it has no clear workflow, so staff who are not comfortable with technology avoid using it and report to the owner only from time to time. Guests, meanwhile, can book only by calling or sending a message, and they receive no formal confirmation or reminder.

**Guide questions**

- **What is the current problem or difficulty?** Booking, payment, and expense records are updated late or not at all because staff do not use the current application and do not consistently report check-ins, payments, and expenses. Room availability and financial figures therefore drift away from reality, which risks double bookings and inaccurate financial monitoring. Guests have no self-service way to check availability or book, and no confirmation or reminder, which leads to miscommunication and no-shows.
- **Who experiences this problem?** The owner, who cannot rely on the data to make decisions; the front-desk staff, who find the current system hard to use; and the guests, who lack a convenient and reliable way to book.
- **Why is a software system needed?** Only a shared, always-available system can make the front desk the place where data is recorded at the moment things happen. A guided interface lets non-technical staff record bookings, room status, payments, and expenses in a few taps; a database rule makes double bookings impossible; guests follow their requests in their own account; and integrations with Google sign-in and Google Calendar deliver accurate information to the owner, staff, and guests automatically instead of relying on people to relay it.

### 1.3. Problem Statement

The owner of AJ Apartelle currently maintains the booking and expense records, while the front-desk staff handle day-to-day operations. Because staff do not consistently report walk-in bookings, check-ins, payments, and expenses, the owner's records quickly become outdated. Room availability, income, and expense figures may not reflect what is actually happening in the apartelle, which risks double bookings and inaccurate financial monitoring.

The existing booking application also has scattered options and no clear workflow, so staff who are not tech-savvy avoid using it. Meanwhile, guests have no direct way to check availability or book online. They must call or message the apartelle and receive no formal confirmation or reminder, which leads to miscommunication and no-shows.

**Main problem:** AJ Apartelle has no single, easy-to-use system through which guests, staff, and the owner record and receive accurate booking and financial information at the time it happens.

### 1.4. Project Objectives

**General Objective**

To develop a web and mobile booking and operations management system for AJ Apartelle that lets guests request bookings online, enables non-technical staff to record bookings, room status, payments, and expenses as they happen, and integrates Google OAuth 2.0 and the Google Calendar API (with password reset emails sent through Gmail SMTP) so that the owner, staff, and guests receive accurate and timely booking information. The target is that every booking, payment, and expense handled at the apartelle is recorded in the system on the day it happens.

**Specific Objectives**

1. **(SO1)** To implement a guest booking module in which a signed-in guest can view real-time room availability and submit a booking request in no more than three steps (select room and dates; enter guest details and mobile number; review and submit), while automatically rejecting any request that overlaps a pending or confirmed booking for the same room. Each request is saved as Pending until staff confirm or decline it; a request not acted on within 24 hours, or by the check-in date if that comes first, is automatically declined. Guests can also view their bookings and cancel a booking before its check-in date.
2. **(SO2)** To develop a staff interface organized as a guided daily workflow (pending requests, arrivals, in-house guests, departures) in which confirming or declining a booking request, recording a walk-in or phone booking, changing a booking's dates or room, cancelling a booking, check-in, check-out, updating room status (available, occupied, cleaning), recording a payment, and entering an expense can each be completed in no more than three actions.
3. **(SO3)** To develop an owner dashboard that shows current occupancy, income, and expenses, including every transaction recorded by staff up to the moment the dashboard loads, and generates a monthly summary report of bookings, income, and expenses.
4. **(SO4)** To integrate Google OAuth 2.0 so that guests, staff, and the owner can sign in using Google accounts (or with an email address and password, FR-071) and can access only the features permitted by their assigned role.
5. **(SO5)** To integrate the Google Calendar API so that every booking that is confirmed, modified, or cancelled is reflected on the apartelle's shared booking calendar within one minute, with each event holding only the minimum details staff need.
6. **(SO6)** *Removed in v1.5 (decision of 2026-12-03).* SO6 planned SMS notices to guests through the Semaphore SMS API. Semaphore is a paid service and the project must run at zero cost, so SMS was dropped (Section 1.6). Guests see the status of each request in their own bookings list (FR-011) instead.

Terms such as "real-time availability", "step", "action", "Pending", "Confirmed", and "within one minute" are defined in [Appendix A](#81-appendix-a-glossary-and-definitions).

### 1.5. Scope of the Project

**Platforms.** A ReactJS web application used by guests (view rooms and request bookings) and by the owner (dashboard, reports, setup); a React Native mobile application for Android used by guests and by front-desk staff for daily operations. Both use the same Spring Boot REST API and PostgreSQL database, so data stays consistent across platforms.

**Users covered.** Guests, front-desk staff, and the owner (administrator). Walk-in and phone guests do not need an account: staff record their booking, including their mobile number so the front desk can contact them.

**Core features (11; feature 10 was removed in v1.5):**

1. Room listing with rates, details, and a real-time availability calendar
2. Online booking requests with automatic prevention of overlapping bookings and automatic decline of requests not acted on within 24 hours
3. Staff confirmation or decline of pending online booking requests, recording of walk-in and phone bookings, changing and cancelling of bookings by staff, and cancellation by guests before the check-in date
4. Guided staff workflow for arrivals, check-in, check-out, and room status (available, occupied, cleaning)
5. Manual recording of payments received at the front desk (cash or GCash transfer) and marking of bookings as paid
6. Daily expense recording by staff with categories
7. Owner dashboard for occupancy, income, and expenses, with monthly summary reports
8. Role-based access for guests, staff, and owner using Google sign-in or an email address and password (FR-071), with self-service profile and password management (FR-072 to FR-075)
9. Automatic synchronization of confirmed bookings to the shared Google Calendar
10. *Removed in v1.5:* SMS notifications (see Section 3.10)
11. Owner management of rooms, room rates, and staff accounts (add, edit, deactivate)

**External systems.** Google OAuth 2.0 (sign-in), Google Calendar API (shared booking calendar), and Gmail SMTP (password reset emails, FR-074). The Semaphore SMS API was removed in v1.5. The database, backend, web frontend, and mobile frontend form the base of the system and are not counted as external systems.

### 1.6. Limitations of the Project

- No online payment through a payment gateway; payments are received at the front desk in cash or GCash and recorded manually. Refunds are not processed in the system.
- No integration with online travel platforms such as Agoda, Booking.com, or Airbnb, so bookings made there must be entered by staff as phone bookings.
- No payroll, utility billing, supply inventory, or tax and BIR reporting.
- One property only; multiple branches are not supported.
- Android only. The mobile application is distributed as an installation file (APK); there is no iOS version and no Play Store or App Store listing.
- Online guests must have a Google account or an email address and password (FR-071) to sign in and book. Guests without an account can still book by phone or walk-in.
- An internet connection is required for most actions. Only the staff mobile app tolerates short outages: it queues payment and expense entries and shows the last loaded screens read-only (FR-069, FR-070). Bookings, confirmations, check-ins, and check-outs need a connection so the overlap rule and room status stay correct.
- No SMS or other text-message notices (removed in v1.5, because SMS gateways such as Semaphore charge for every message and the project must run at zero cost). Online guests follow their requests in their bookings list; staff call walk-in and phone guests when needed.
- While the Google OAuth consent screen is in Testing mode, only listed test accounts can sign in with Google (email-and-password sign-in under FR-071 is not affected); the app must be published before public use.

---

## 2. Overall Description

### 2.1. Product Perspective

AJ Apartelle Booking and Operations Management System is a new, multi-platform system: a ReactJS web application and a React Native Android application, both served by one Spring Boot REST API and one PostgreSQL database. It replaces the owner-maintained booking application and the current practice of booking by phone call or message.

The system follows a **client-server architecture**. Inside the backend it uses a **layered design** (controllers, services, repositories) organized as a **modular monolith**, and it uses **event-driven handling** for the external integrations: booking changes write records to an outbox table, and a background worker sends them to Google Calendar and retries failures, so an outage of Google Calendar never blocks or loses a booking. Password reset emails go to Gmail SMTP from a background task after commit, without the outbox (D-08). The architecture diagram is in [Appendix B](#82-appendix-b-system-architecture-diagram).

**Table 1. External interfaces of the system**

| Interface | Type | Data exchanged | Direction |
|---|---|---|---|
| Web and mobile apps to backend | REST/JSON over HTTPS, JWT | Rooms, bookings, payments, expenses, reports | Two-way |
| Google OAuth 2.0 | OpenID Connect / OAuth 2.0 | Google ID token: name, email, photo, Google account ID | Google to system |
| Google Calendar API | REST, service account | Event: room, guest first name and last initial, dates, reference | System to Google |
| Gmail SMTP | SMTP with STARTTLS (port 587) | Email address, first name, password reset link | System to Gmail |
| PostgreSQL | JDBC (Spring Data JPA) | All system data, outbox, audit log | Two-way |

### 2.2. User and Characteristics

**Table 2. Users and their characteristics**

| User | Characteristics | Platform | Main tasks |
|---|---|---|---|
| Guest | Members of the public of any age; familiar with smartphones and with signing in by Google account or by email and password (FR-071); may book once or occasionally. | Web, Android | View rooms and availability, request bookings, view and cancel own bookings |
| Front-desk Staff | Non-technical employees; use a smartphone daily for calls and messaging but avoid complex applications; work in shifts and are often interrupted by guests. | Android (primary) | Confirm or decline requests, record walk-ins, check in and out, update room status, record payments and expenses |
| Owner (Administrator) | Business owner; comfortable with web applications; often away from the property and needs accurate figures remotely. | Web (primary), Android | Monitor dashboard and reports, manage rooms, rates, staff accounts, review activity log; can also do any staff task |
| Scheduler (time) | Not a person: the system clock that triggers automatic jobs. | Backend | Expire unanswered requests, retry failed calendar updates |

### 2.3. Operating Environment

**Table 3. Operating environment**

| Component | Requirement |
|---|---|
| Mobile client | Android 8.0 (API level 26) or later, 2 GB RAM or more, screen 5.0 to 6.7 inches, Wi-Fi or mobile data. Built with React Native (Expo), installed from an APK file; uses on-device storage for the offline payment and expense queue. |
| Web client | Latest two versions of Google Chrome, Microsoft Edge, Mozilla Firefox, or Safari on a desktop, laptop, tablet, or phone (screen width 360 px or more). |
| Backend server | Java 21 (JDK), Spring Boot 3 (Spring Web, Spring Data JPA, Spring Security, Validation); at least 1 vCPU and 1 GB RAM; HTTPS endpoint. |
| Database | PostgreSQL 16 with the btree_gist extension; Docker container for development; Supabase free tier (used as plain PostgreSQL) for the shared demo database; schema managed by Flyway. |
| External services | Google Cloud project with OAuth 2.0 client IDs (web and Android) and the Google Calendar API enabled with a service account; Gmail account with an app password for SMTP (password reset emails, FR-074). All are free. |
| Development tools | IntelliJ IDEA or VS Code, Android Studio emulator, Node.js LTS, Git and GitHub with GitHub Actions for CI/CD (NFR-26), Swagger UI (springdoc-openapi), Postman, Figma for UI prototypes, JUnit 5 and Mockito for testing. |

### 2.4. Assumptions and Dependencies

**Assumptions**

- **A-01** Front-desk staff have an Android phone (Android 8.0 or later) with internet access at the front desk.
- **A-02** The owner and every staff member have a Google account or an email address and password (FR-071).
- **A-03** Online guests have a Google account or an email address and password (FR-071); walk-in and phone guests do not need an account.
- **A-04** Guests provide a valid Philippine mobile number in the format 09XXXXXXXXX.
- **A-05** Payments are received only at the front desk in cash or by GCash transfer, and staff record them on the same day.
- **A-06** The system serves one property with fewer than 50 rooms.
- **A-07** The apartelle has a Google account that owns the shared booking calendar, and staff can view that calendar on their phones.

**Dependencies**

- **D-01** Google OAuth 2.0 / Google Identity Services must be available, and the OAuth consent screen and client IDs must be configured, for Google sign-in; email-and-password sign-in (FR-071) does not depend on them.
- **D-02** The Google Calendar API must be enabled, and the service account must have permission to make changes to the shared calendar. The backend reads the path of the service account key file from the environment variable `GOOGLE_CALENDAR_CREDENTIALS_FILE` (the key file is kept outside the repository, NFR-06) and the shared calendar's ID from `GOOGLE_CALENDAR_ID`. When either is empty, calendar sync is off: the rest of the system works normally and calendar updates wait in the outbox until both are set and the backend restarts.
- **D-03** *Removed in v1.5* (was: a Semaphore account with prepaid credits for SMS).
- **D-04** *Removed in v1.5* (was: SMS delivery through the Philippine mobile networks).
- **D-05** The shared database uses the Supabase free tier, which pauses a project after a period without incoming requests. No keep-alive (heartbeat) is used; if the project has been paused, it is resumed from the Supabase dashboard before each laboratory session or demo, which takes a few minutes. Data is kept while a project is paused.
- **D-06** The system depends on open-source frameworks: Spring Boot, ReactJS, React Native (Expo), and PostgreSQL.
- **D-07** During development the backend runs only during laboratory sessions; for the pilot and the final demo it runs continuously. Scheduled jobs (request expiry and calendar retries) run only while the backend is on, and on startup they immediately process anything that became due while it was off.
- **D-08** Gmail SMTP (free) must be reachable, and a Gmail app password must be configured, for password reset emails (FR-074). These emails are sent in the background after the token is saved and do not use the outbox, because the outbox would have to store the raw token; if sending fails, the user requests a new link. Sign-in, profile and change password do not depend on it.

---

## 3. System Features and Functional Requirements

This section describes the eleven major features of the system and their functional requirements; Feature 10 (SMS Notifications) was removed in v1.5 and its IDs are kept but not reused. Every requirement has a unique identifier (FR-001 to FR-075; FR-069 and FR-070 were added to Feature 4 after the initial numbering, and FR-071 to FR-075 were added to Feature 8 in v1.3) and a priority using the MoSCoW method:

- **Must Have:** essential functionality; the system is not acceptable without it.
- **Should Have:** important but not critical; included if time allows within the schedule.
- **Could Have:** optional; included only after all Must and Should requirements are done.
- **Won't Have:** excluded from the current development scope (Section 3.12).

**Status** (last column of each requirement table, also used in Table 5) tracks implementation progress:

- **Not started:** no work done yet.
- **In progress:** partly built, or built but not yet verified.
- **Completed:** fully implemented and verified (tested or walked through against the requirement text). Optionally followed by the version that completed it, for example *Completed (v1.3)*.
- **Removed:** dropped from the scope in the version shown, for example *Removed in v1.5*. The ID is kept and never reused or renumbered.

**Table 4. Functional requirements by MoSCoW priority**

| Priority | Count |
|---|---|
| Must Have | 45 |
| Should Have | 13 |
| Could Have | 4 |
| Won't Have | 6 |
| Removed in v1.5 (FR-052 to FR-058: six Must Have, one Could Have) | 7 |
| **Total** | **75** |

### 3.1. Feature 1: Room Listing and Availability

**Description:** Shows every active room with its type, capacity, and nightly rate, and lets anyone check which rooms are free for a chosen date range. Availability is computed from all pending, confirmed, and checked-in bookings at the moment the page or screen loads. Supports SO1. Use cases: UC-02, UC-21.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-001 | The system shall display all active rooms with room number, room type, capacity, nightly rate (PHP), and description to any visitor, whether signed in or not. | Must Have | Completed (v1.4) |
| FR-002 | The system shall allow a user to enter a check-in and check-out date and shall list only rooms that have no PENDING, CONFIRMED, or CHECKED_IN booking overlapping those dates. | Must Have | Completed (v1.4) |
| FR-003 | The system shall reject a date range where the check-out date is not later than the check-in date, or where the check-in date is earlier than the current date (Asia/Manila time), and shall show an error message. An online booking request (FR-006) shall start no earlier than the next day, because a same-day request would already be past its expiry (FR-008); same-day guests call or walk in. A stay shall be at most 90 nights, with a check-in date at most 365 days ahead. | Must Have | Completed (v1.4) |
| FR-004 | The system shall show a monthly availability calendar for each room that marks the dates already booked. | Should Have | Not started |
| FR-005 | The system shall calculate and display the total price (number of nights multiplied by the nightly rate) before the guest submits a booking request. | Should Have | Completed (v1.4) |

### 3.2. Feature 2: Online Booking Requests

**Description:** Lets a guest who signed in (with Google or with email and password) request a room online, follow the status of the request, and cancel it. Online requests stay Pending until staff confirm or decline them, and unanswered requests expire automatically. Supports SO1. Use cases: UC-03, UC-04, UC-05, UC-19, UC-21.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-006 | The system shall allow a signed-in guest to submit a booking request in no more than three steps after sign-in: (1) select room and dates, (2) enter guest details and mobile number, (3) review and submit. | Must Have | Completed (v1.4) |
| FR-007 | The system shall require the guest's full name and a Philippine mobile number in the format 09XXXXXXXXX (11 digits) and shall reject any other format with an error message. | Must Have | Completed (v1.4) |
| FR-008 | The system shall save each online request with status PENDING, a unique booking reference (format AJ-YYMM-NNNN), and an expiry time equal to 24 hours after submission or the start of the check-in date, whichever comes first. YYMM is the year and month of submission (Asia/Manila) and NNNN restarts at 0001 every month; a refused request does not use up a number. | Must Have | Completed (v1.4) |
| FR-009 | The system shall prevent, at the database level, any two PENDING, CONFIRMED, or CHECKED_IN bookings for the same room from having overlapping dates; when a conflict occurs, nothing is saved and the user is told the room is no longer available. | Must Have | Completed (v1.4) |
| FR-010 | The system shall change every PENDING booking whose expiry time has passed to EXPIRED within 15 minutes. The check runs every 5 minutes and once at start-up, and each expiry is written to the audit log as a change made by the system. The guest sees the request as expired in his or her bookings list (FR-011). | Must Have | Completed (v1.5) |
| FR-011 | The system shall allow a guest to view a list of his or her own bookings showing reference, room, dates, status, total amount, and amount paid. | Must Have | Completed (v1.4) |
| FR-012 | The system shall allow a guest to cancel his or her own PENDING or CONFIRMED booking before the check-in date, changing its status to CANCELLED. | Must Have | Completed (v1.4) |
| FR-013 | The system shall allow a guest to add an optional note of up to 250 characters to a booking request (for example, estimated arrival time). | Could Have | Not started |

### 3.3. Feature 3: Booking Management by Staff

**Description:** Gives front-desk staff one place to confirm or decline online requests, record walk-in and phone bookings, and change or cancel bookings. Supports SO2. Use cases: UC-05, UC-06, UC-07, UC-08.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-014 | The system shall list all PENDING requests on the staff Today screen, oldest first, showing guest name, room, dates, and the time left before the request expires. Requests already past their expiry time are not listed; they can no longer be confirmed (HTTP 409) and are expired by FR-010. | Must Have | Completed (v1.4) |
| FR-015 | The system shall allow staff to confirm a pending request with one action, changing its status to CONFIRMED and recording the staff member and time. | Must Have | Completed (v1.4) |
| FR-016 | The system shall allow staff to decline a pending request with one action and an optional reason, changing its status to DECLINED. | Must Have | Completed (v1.4) |
| FR-017 | The system shall allow staff to record a walk-in or phone booking on one form (source, room, dates, guest name, mobile number), saved directly as CONFIRMED and subject to the same overlap rule as FR-009. | Must Have | Completed (v1.4) |
| FR-018 | The system shall allow staff to change the dates or room of a CONFIRMED booking, re-checking the overlap rule and recalculating the total amount: the booking keeps its own nightly rate when the room type stays the same and takes the new room type's current rate otherwise. A check-in date that is not changed may stay in the past (a late arrival extending the stay); a new check-in date follows FR-003. The paid flag follows the new total (FR-028). | Must Have | Completed (v1.4) |
| FR-019 | The system shall allow staff to cancel any PENDING or CONFIRMED booking with a reason, changing its status to CANCELLED. Staff may cancel on any date, including a booking whose guest did not arrive (no-show); the reason is required. | Must Have | Completed (v1.4) |
| FR-020 | The system shall allow staff to search bookings by reference, guest name, or mobile number. | Should Have | Not started |

### 3.4. Feature 4: Guided Daily Workflow and Room Status

**Description:** Organizes the staff app as a daily checklist so non-technical staff always know what to do next: pending requests, arrivals, in-house guests, and departures. Supports SO2. Use cases: UC-09, UC-10, UC-11.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-021 | The system shall show staff a Today screen with four sections (Pending requests, Arrivals today, In-house guests, Departures today), each showing a count of items. Arrivals today lists CONFIRMED bookings with a check-in date of today or earlier (late arrivals marked); In-house guests lists CHECKED_IN bookings leaving after today; Departures today lists CHECKED_IN bookings with a check-out date of today or earlier (overdue departures marked). | Must Have | Completed (v1.4) |
| FR-022 | The system shall allow staff to check in a CONFIRMED booking on or after its check-in date in no more than three actions, changing the booking to CHECKED_IN and the room to OCCUPIED. Check-in is allowed from the check-in date until the day before the check-out date, and is refused while another guest is still checked in to the room. | Must Have | Completed (v1.4) |
| FR-023 | The system shall allow staff to check out a CHECKED_IN booking in no more than three actions, changing the booking to CHECKED_OUT and the room to CLEANING. | Must Have | Completed (v1.4) |
| FR-024 | The system shall warn staff before check-out when the booking still has an unpaid balance and shall let staff record the payment or continue after confirming. The server refuses an unconfirmed check-out with an unpaid balance (HTTP 409 UNPAID_BALANCE, with the balance); the warning lets staff record the payment and check out in one step, and a check-out with a balance is written to the audit log. | Must Have | Completed (v1.4) |
| FR-025 | The system shall allow staff to set a room's status to AVAILABLE, OCCUPIED, or CLEANING in no more than three actions. Staff may set any status; marking a room that has a checked-in guest as AVAILABLE asks for confirmation first. | Must Have | Completed (v1.4) |
| FR-026 | The system shall show a room status board listing every active room, color-coded by status. Each room also shows the guest staying now and the next arrival, and the board counts the rooms in each status; every status is shown in words as well as colour. | Should Have | Completed (v1.4) |
| FR-069 | When the staff mobile app loses its internet connection, it shall save new payment and expense entries in an on-device queue, mark them "Waiting to sync", and send them automatically and in order when the connection returns; each entry carries a unique client request ID so the server saves it only once. | Should Have | Not started |
| FR-070 | While offline, the staff mobile app shall show the last loaded Today screen and room list as read-only with an "Offline" banner and the time of the last update, and shall disable actions that need the server (confirm, decline, walk-in, change, cancel, check-in, check-out, room status) until the connection returns. | Should Have | Not started |

### 3.5. Feature 5: Payment Recording

**Description:** Records payments received at the front desk in cash or by GCash transfer and keeps each booking's balance and paid status current. There is no online payment gateway. Supports SO2. Use case: UC-12.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-027 | The system shall allow staff to record a payment for a booking with an amount greater than zero, a method of CASH or GCASH, and a GCash reference number when the method is GCASH; the staff member and time are saved automatically. One payment is at most PHP 100,000.00. The GCash reference number has 1 to 30 letters or digits (spaces are removed), and a cash payment has none. Payments are recorded for CONFIRMED, CHECKED_IN and CHECKED_OUT bookings only (HTTP 409 otherwise). A form submitted twice with the same client request ID is saved once. | Must Have | Completed (v1.4) |
| FR-028 | The system shall compute each booking's balance as the total amount minus all valid payments and shall mark the booking as paid when the balance is zero or less. For a CANCELLED, DECLINED or EXPIRED booking the balance is kept unchanged in the API and in totals, but the web app shows "Nothing owed" instead of an amount due, because no new payment can be recorded for it (FR-027). | Must Have | Completed (v1.4) |
| FR-029 | The system shall not allow payments to be deleted; only the owner may void a payment by giving a reason, and a voided payment stays visible but is excluded from totals. A blank reason is refused (HTTP 400), voiding an already voided payment is refused (HTTP 409), and the booking's paid flag is recalculated. | Should Have | Completed (v1.4) |
| FR-030 | The system shall generate a printable payment receipt (PDF) showing booking reference, amount, method, and date. | Could Have | Not started |

### 3.6. Feature 6: Expense Recording

**Description:** Lets staff record the apartelle's daily expenses by category so the owner sees spending the same day it happens. Supports SO2. Use cases: UC-13, UC-16.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-031 | The system shall allow staff to record an expense with a category, an amount greater than zero, a short description, and an expense date (default: today) in no more than three actions. The description is at most 150 characters, the category must be active, and the expense date cannot be in the future. | Must Have | Completed (v1.4) |
| FR-032 | The system shall show staff the list of today's expenses and their total, including every staff member's entries. | Must Have | Completed (v1.4) |
| FR-033 | The system shall allow the owner to add, rename, and deactivate expense categories; deactivated categories are hidden from new entries but kept on old ones. | Should Have | Not started |
| FR-034 | The system shall allow staff to attach one photo of the receipt (JPEG or PNG, up to 5 MB) to an expense. | Could Have | Not started |

### 3.7. Feature 7: Owner Dashboard and Reports

**Description:** Gives the owner a remote, up-to-date view of occupancy, income, and expenses, plus monthly summaries and a record of who entered what. Supports SO3. Use cases: UC-14, UC-15, UC-18.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-035 | The system shall show the owner a dashboard with rooms occupied versus total rooms, today's income (sum of today's payments), today's expenses, and the number of pending requests, including every transaction saved up to the moment the dashboard loads. Rooms occupied counts active rooms with a CHECKED_IN booking and total rooms counts active rooms; today's income is the non-voided payments received today and today's expenses are the expenses dated today (Asia/Manila); pending requests are PENDING requests not yet past their expiry time. | Must Have | Completed (v1.4) |
| FR-036 | The system shall generate a monthly summary for a selected month showing bookings by status and source, nights sold, occupancy rate (%), income by payment method, expenses by category, and net income. Bookings by status and source are the bookings whose check-in date is in the month; nights sold are the nights inside the month (clipped at its first and last day) of CONFIRMED, CHECKED_IN and CHECKED_OUT bookings; occupancy rate = nights sold ÷ (active rooms × days in the month); income by payment method is the non-voided payments received in the month (Asia/Manila); expenses by category are those dated in the month; net income = income − expenses. A month from the years 2000 to 2100 can be chosen. | Must Have | Completed (v1.4) |
| FR-037 | The system shall show a chart of daily income and expenses for the last 30 days. | Should Have | Not started |
| FR-038 | The system shall show the owner an activity log of every create and update on bookings, payments, and expenses, with the staff member, date and time, and old and new values, filterable by date range and staff member. Entries are listed newest first, at most 200 per page; changes made by the system (FR-010) are shown as System. | Should Have | Completed (v1.4) |
| FR-039 | The system shall show the owner a sync status page listing Google Calendar updates with their status (PENDING, SENT, FAILED) and number of attempts. | Should Have | In progress (the owner dashboard shows whether calendar sync is on, the number of waiting updates, and the failed updates with links to their bookings; `GET /owner/outbox` lists updates by status with attempts and the last error; the full sync status page is not built) |
| FR-040 | The system shall export the monthly summary as a PDF file. | Could Have | Not started |

### 3.8. Feature 8: Google Sign-In and Role-Based Access

**Description:** Guests, staff, and the owner sign in with their Google accounts through Google OAuth 2.0, or with an email address and password (FR-071), and each user can use only the features of his or her role. A Google sign-in with a verified email that matches an existing account is linked to that account (FR-041): a self-registered guest account loses its password and all existing sessions, staff and owner accounts keep their password, and an account already linked to a different Google account is refused (409). Every signed-in user can maintain his or her own profile and password, and a user who forgot the password can reset it by email. Supports SO4. Use cases: UC-01, UC-24, UC-25, UC-26.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-041 | The system shall let users sign in on the web and mobile applications through Google OAuth 2.0 (Google Sign-In); the system shall not receive or store Google passwords. When the email of a Google sign-in matches an existing account, the system shall link google_sub to that account only if Google reports the email as verified. Linking a self-registered GUEST account shall also set password_hash to NULL and invalidate all its existing tokens; STAFF and OWNER accounts (created by the owner or seeded) shall keep their password. The system shall refuse with HTTP 409, changing nothing, if the account already has a different google_sub. Email-and-password sign-in is covered by FR-071. | Must Have | In progress |
| FR-042 | The backend shall verify each Google ID token's signature, audience (the system's client IDs), and expiry before starting a session, and shall then issue the system's own JSON Web Token (JWT) that expires after 8 hours. | Must Have | In progress |
| FR-043 | The system shall assign the role GUEST to a Google account signing in for the first time unless its email matches an existing account (including one the owner added as STAFF), which keeps its role when linked under FR-041; the first OWNER account is created when the system is installed. | Must Have | In progress |
| FR-044 | The backend shall check the user's role on every API request according to the role permission matrix (Appendix F) and shall return HTTP 403 without changing any data when the role is not allowed. | Must Have | In progress (every built endpoint, including `/owner/outbox`, is checked and tested for all roles; the full sync status page, FR-039, is not built yet) |
| FR-045 | The system shall refuse every request from a deactivated account, even when its JWT has not yet expired. Deactivation shall increment the account's token_version, so its earlier tokens stay invalid after reactivation. | Must Have | Completed (v1.3) |
| FR-046 | The system shall let users sign out, which removes the stored token from the device or browser. | Should Have | Completed (v1.6) |
| FR-071 | The system shall let users register and sign in with an email address and a password stored as a bcrypt hash, in addition to Google sign-in (FR-041). A new password shall be at least 8 characters and at most 72 UTF-8 bytes (bcrypt reads only the first 72 bytes); a longer password shall be rejected with a clear message and shall never match at sign-in. | Must Have | Completed (v1.3) |
| FR-072 | The system shall allow every signed-in user (guest, staff, owner) to view his or her own profile (full name, email, mobile number, role) and to edit the full name and mobile number with the same validation as registration. Email and role are read-only. The profile endpoints shall take the account only from the session, so a user cannot modify another user's profile. | Must Have | Completed (v1.3) |
| FR-073 | The system shall allow a signed-in user to change his or her password by entering the current password, a new password that meets the registration rules (at least 8 characters and at most 72 UTF-8 bytes, FR-071) and differs from the current one, and a matching confirmation. A wrong current password shall be rejected with HTTP 400 and a field error. On success the system shall store a bcrypt hash, increment token_version, invalidate unused reset links, and renew only the session that made the change, so every other session is signed out and the previous password no longer works. | Must Have | Completed (v1.3) |
| FR-074 | The system shall provide a "Forgot password?" option on the sign-in page that always answers with the same HTTP 200 message, whether or not the email has an account. For an active account it shall email a reset link holding a random 32-byte single-use token that expires after 30 minutes, store only the token's SHA-256 hash, and invalidate the account's earlier unused tokens. It shall create at most 3 links per account per hour and send no email to a deactivated account (FR-045). The email shall be plain text, state times in Asia/Manila, and contain no personal data other than the first name. | Must Have | Completed (v1.3) |
| FR-075 | The system shall let a user holding a valid reset token set a new password that meets the registration rules (at least 8 characters and at most 72 UTF-8 bytes, FR-071) and matches its confirmation. An invalid, expired, or used token, or one for a deactivated account, shall be rejected with HTTP 400 and one generic message. On success the system shall store a bcrypt hash, mark the token used, and increment token_version, so all existing sessions are signed out and the previous password no longer works. | Must Have | Completed (v1.3) |

**Note (FR-041):** Once password_hash can be null, email-and-password sign-in for such an account compares the password against a dummy hash (constant timing) and returns the generic invalid email or password error.

**Note (ended sessions and unknown pages, v1.6):** When a signed-in call gets HTTP 401 because the session ended (the token expired after 8 hours, FR-042; the user signed out elsewhere or changed the password, FR-046, FR-073; or the account was deactivated, FR-045), the web app clears the signed-in user and opens the sign-in page with the message "Your session ended. Please sign in again."; after signing in, the user returns to the same page if the role may open it. A failed sign-in is shown on the sign-in form as usual. An unknown web address shows a "Page not found (404)" page with a link home instead of redirecting.

**Note (request limits, v1.6):** Sign-in and forgot password are also limited per IP address (NFR-27).

### 3.9. Feature 9: Google Calendar Synchronization

**Description:** Keeps the apartelle's shared Google Calendar in step with confirmed bookings so staff and the owner can see arrivals and departures on their phones. Supports SO5. Use case: UC-22.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-047 | When a booking becomes CONFIRMED (including walk-in and phone bookings), the system shall create an all-day event from check-in to check-out on the shared booking calendar within one minute, titled "Rm \<room number\> · \<first name\> \<last initial\>. · \<booking reference\>". The first name is the first word of the guest's full name and the last initial is the first letter of its last word (for example, "Juan Dela Cruz" becomes "Juan C."); a one-word name is shown alone. The event description holds only the booking reference, room, dates and number of nights; events are all-day in the Asia/Manila time zone. | Must Have | Completed (v1.6) |
| FR-048 | When the dates or room of a confirmed booking change, the system shall update the same calendar event within one minute. | Must Have | Completed (v1.6) |
| FR-049 | When a confirmed booking is cancelled, the system shall delete its calendar event within one minute. | Must Have | Completed (v1.6) |
| FR-050 | The system shall not place mobile numbers, email addresses, or payment details on calendar events. | Must Have | Completed (v1.6) |
| FR-051 | If a Google Calendar call fails, the system shall keep the booking saved, retry the update every 5 minutes for up to 24 hours, and then mark it FAILED and show it to the owner. The 24 hours count from the update's first attempt. | Must Have | Completed (v1.6) |

**Note (v1.6):** Each update is written to the outbox (OUTBOX_MESSAGES) in the same transaction as the booking change and is sent right after the change is saved, on a background thread; a worker every 5 minutes sends what is still due. The event ID is created when the booking is confirmed and stored on the booking, so a repeated send never creates a second event. While calendar sync is off (D-02), updates wait in the outbox and are sent once it is on. Bookings confirmed before calendar sync was turned on get an event only when their dates or room change (FR-048); there is no backfill. The SRS does not define an early check-out; the event keeps the booked dates. Staff see each booking's calendar state on the booking page (synced, waiting to sync, failed and will retry, failed and not retried, or sync off).

### 3.10. Feature 10: SMS Notifications (removed in v1.5)

**Description:** *Removed in v1.5 (decision of 2026-12-03).* This feature planned text messages to guests through the Semaphore SMS API (confirmations, decline notices, reminders and cancellation notices). Semaphore is a paid service and the project must run at zero cost, so the feature was dropped before any of it was built. Guests follow their requests in their bookings list (FR-011). The IDs below are kept for traceability and are never reused. Supported SO6 (removed). Use cases: UC-20, UC-23 (removed).

| ID | Requirement (as planned before removal) | Priority | Status |
|---|---|---|---|
| FR-052 | Send the guest a booking confirmation SMS within one minute after a booking becomes CONFIRMED. | — (was Must Have) | Removed in v1.5 |
| FR-053 | Send a decline notice SMS within one minute after a request becomes DECLINED or EXPIRED. | — (was Must Have) | Removed in v1.5 |
| FR-054 | Send a cancellation notice SMS within one minute after a booking becomes CANCELLED. | — (was Must Have) | Removed in v1.5 |
| FR-055 | Send a check-in reminder SMS at 9:00 AM for each CONFIRMED booking arriving the next day. | — (was Must Have) | Removed in v1.5 |
| FR-056 | Keep each SMS within 160 characters and log every send. | — (was Must Have) | Removed in v1.5 |
| FR-057 | Retry a failed SMS every 5 minutes for up to 24 hours, never sending the same message twice. | — (was Must Have) | Removed in v1.5 |
| FR-058 | Let the owner resend a FAILED SMS from the sync status page. | — (was Could Have) | Removed in v1.5 |

### 3.11. Feature 11: Owner Management of Rooms, Rates, and Staff Accounts

**Description:** Lets the owner set up and maintain the rooms, room types and rates, and staff accounts that the rest of the system depends on. Supports SO4. Use cases: UC-16, UC-17.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-059 | The system shall allow the owner to add, edit, and deactivate rooms (unique room number, room type, active flag); deactivated rooms are hidden from availability while their past bookings are kept. A room number has 1 to 10 letters, digits or dashes and is stored in capital letters; a room with a checked-in guest or with upcoming PENDING or CONFIRMED bookings cannot be deactivated (HTTP 409). | Must Have | Completed (v1.4) |
| FR-060 | The system shall allow the owner to add and edit room types and nightly rates; a rate change applies only to bookings created after the change (each booking stores its own nightly rate). A room type name has 2 to 50 characters and is unique; capacity is 1 to 20 guests; the nightly rate is PHP 1.00 to 100,000.00 with at most 2 decimals; the description is at most 500 characters. | Must Have | Completed (v1.4) |
| FR-061 | The system shall allow the owner to add a staff account by email address (the staff member's Google account email, or an email address and temporary password under FR-071) and to deactivate or reactivate staff accounts. The web app asks the owner to confirm before deactivating a staff account. | Must Have | In progress (email-and-password path done; Google path not built) |
| FR-062 | The system shall prevent the owner from deactivating his or her own account. | Should Have | Completed (v1.3) |

### 3.12. Excluded Functionality (Won't Have)

The following were considered and are deliberately excluded from this release. They are listed so the scope baseline is clear; any of them may be proposed as a future enhancement.

| ID | Excluded functionality | Priority |
|---|---|---|
| FR-063 | Online payment through a payment gateway (card, GCash, or Maya checkout inside the system). | Won't Have |
| FR-064 | Refund processing. | Won't Have |
| FR-065 | Integration with online travel platforms such as Agoda, Booking.com, or Airbnb. | Won't Have |
| FR-066 | Payroll, utility billing, supply inventory, and tax or BIR reporting. | Won't Have |
| FR-067 | Management of multiple branches or properties. | Won't Have |
| FR-068 | An iOS application and publishing to the Google Play Store or Apple App Store. | Won't Have |

---

## 4. Non-Functional Requirements

The quality requirements below are measurable or verifiable. The last column states how each will be checked during testing (Week 4 of the timeline).

**Table 5. Non-functional requirements**

| ID | Category | Requirement | Verification | Status |
|---|---|---|---|---|
| NFR-01 | Performance | Room availability search, the staff Today screen, and the owner dashboard return results within 3 seconds for 95% of requests with up to 20 concurrent users on a 10 Mbps connection. | Load test (k6 or JMeter) | Not started |
| NFR-02 | Performance | The booking submission endpoint responds within 2 seconds of server processing time for 95% of requests. | Load test, server logs | Not started |
| NFR-03 | Performance | Google Calendar events are created, updated or deleted within 60 seconds after the booking change is saved in at least 95% of cases when Google Calendar is available. | Compare saved time with sent time in the outbox | Completed (v1.6) |
| NFR-04 | Security | All traffic between clients, backend, and external APIs uses HTTPS (TLS 1.2 or later). | Inspect endpoints and certificates | Not started |
| NFR-05 | Security | Role permissions are enforced by the backend, not only hidden in the user interface; every endpoint returns HTTP 403 for roles not allowed by Appendix F. | Automated API tests per role | Completed (v1.6) |
| NFR-06 | Security | API keys, the Google service account key, the Gmail SMTP app password, and the JWT secret are stored only in environment variables and never committed to the Git repository. | Repository secret scan, code review | Not started |
| NFR-07 | Security | On the web, the JWT is stored only in an httpOnly, SameSite=Strict cookie (Secure when served over HTTPS) and never in localStorage or sessionStorage. On mobile, the token is stored in Expo SecureStore. | Automated test of the Set-Cookie attributes (HttpOnly, SameSite=Strict, and Secure when COOKIE_SECURE=true); browser DevTools check after sign-in that `document.cookie`, localStorage and sessionStorage hold no token; code review that the mobile app reads and writes the token only through SecureStore | In progress (web verified; mobile not built) |
| NFR-08 | Accountability | Every create and update on bookings, payments, and expenses records the user and the date and time; payments and expenses are never hard-deleted. | Database inspection after test transactions | Completed (v1.4) |
| NFR-09 | Usability | A guest completes a booking request in no more than three steps after sign-in; staff complete check-in, check-out, payment recording, and expense entry in no more than three actions each. | Task walkthrough counting steps and actions | In progress (web walkthrough verified: guest booking 3 steps, each staff task 1 to 3 actions; the staff mobile app is not built) |
| NFR-10 | Usability | At least 4 of 5 first-time staff test users complete a check-in without help within 2 minutes. | Usability test with 5 participants | Not started |
| NFR-11 | Usability | Mobile tap targets are at least 48 dp, body text is at least 14 sp, and labels use plain English words without technical terms. | Design review of Figma prototype and app | Not started |
| NFR-12 | Reliability | A failed Google Calendar call never blocks, delays, or rolls back a booking; the update is retried every 5 minutes for up to 24 hours. After the backend restarts, overdue expiries and retries are processed within 5 minutes. | Fault test with external API disabled; restart test | Completed (v1.6) |
| NFR-13 | Reliability | When 10 requests for the same room and overlapping dates are sent at the same time, exactly one is saved and the other nine are rejected. | Concurrency test | Completed (v1.4) |
| NFR-14 | Reliability | The database is backed up daily with pg_dump and the last 7 backups are kept; a backup can be restored to a test database in under 30 minutes. | Restore drill | Not started |
| NFR-15 | Availability | The backend is available at least 99% of the time between 6:00 AM and 11:00 PM during a 2-week pilot. Before the pilot and the demo, the free-tier database is checked and resumed if it was paused (D-05). | Uptime monitor | Not started |
| NFR-16 | Maintainability | The backend follows the layered, modular structure (controller, service, repository per module); service-layer unit tests cover at least 60% of lines in the booking, payment, and auth modules. | Code review, coverage report (JaCoCo) | Not started |
| NFR-17 | Maintainability | Database schema changes are made only through versioned Flyway migrations. | Code review | Completed (v1.3) |
| NFR-18 | Maintainability | Every REST endpoint is documented in OpenAPI (Swagger UI). | Compare Swagger UI against Appendix E | Completed (v1.3) |
| NFR-19 | Compatibility | The mobile application runs on Android 8.0 (API level 26) or later on screens from 5.0 to 6.7 inches. | Test on emulator and at least 2 physical devices | Not started |
| NFR-20 | Compatibility | The web application works on the two latest versions of Chrome, Edge, Firefox, and Safari and adapts to screen widths from 360 px. | Cross-browser test | Not started |
| NFR-21 | Compliance | Guest personal data is handled according to the Data Privacy Act of 2012 (RA 10173): only name, email, and mobile number are collected; a privacy notice is shown before a booking is submitted; personal data is visible only to staff and the owner; calendar events hold no contact details. | Privacy checklist review | Completed (v1.6): only name, email and mobile number are collected; the privacy notice is shown before submission; personal data is visible only to staff and the owner through role checks; calendar events hold only the room, first name and last initial, dates and booking reference (FR-047, FR-050), checked by automated tests |
| NFR-22 | Capacity | The system supports at least 50 rooms and 10,000 bookings while still meeting NFR-01. | Load test with seeded data | Not started |
| NFR-23 | Cost | All integrations (Google OAuth 2.0, Google Calendar API, Gmail SMTP) run within free tiers; the system uses no paid service (SMS was removed in v1.5 for this reason). | Review of accounts | Not started |
| NFR-24 | Portability | The backend runs as a single executable JAR (or Docker image) configured only through environment variables, so it can move between hosts without code changes. | Deployment test on a second machine | Not started |
| NFR-25 | Reliability | No offline entry is lost or saved twice: when 10 payments and expenses are entered with the phone in airplane mode and the connection is then restored, all 10 appear on the server exactly once within 1 minute. | Airplane-mode test on Android | Not started |
| NFR-26 | Maintainability | The GitHub repository runs a GitHub Actions pipeline on every push to `main` and `develop` and every pull request that builds and tests the backend (JUnit with the JaCoCo report), lints and builds the web app, lints and type-checks the mobile app, and scans for committed secrets; a pull request cannot be merged into `main` (or into `develop`, once its branch protection requires the checks) unless the pipeline passes. Every push to `main` also produces downloadable build artifacts: the backend JAR (or Docker image) and the Android APK. | Inspect workflow runs for one failing and one passing pull request; download the artifacts from a `main` run | In progress (backend, web and secret-scan jobs run on `main`, `develop` and every pull request; the mobile job and the APK are not built yet) |
| NFR-27 | Security | The public password endpoints are limited per IP address: sign-in allows at most 10 failed attempts (wrong email or password, or an invalid request) in 15 minutes, and forgot password at most 5 requests in 1 hour. A request over the limit is not processed and gets HTTP 429 TOO_MANY_REQUESTS with a Retry-After header (seconds to wait); a successful sign-in is not counted. The per-account limit of 3 reset links per hour (FR-074) still applies. | Automated API tests of the limits, the 429 response and the Retry-After header | Completed (v1.6) |

---

## 5. System Models (Diagrams)

The diagrams below use the same names for entities, use cases, statuses, and classes as Sections 3 and 4, so each functional requirement can be traced to a use case, a table, and a class. Appendix D gives the full traceability matrix.

*As of v1.5, SMS was removed (Feature 10, FR-052 to FR-058, UC-20, UC-23, the SMS_LOG table and the Semaphore SMS API). Any SMS element still drawn in Figures 1 to 10 no longer applies; the tables and text in this document are current.*

### 5.1. Entity Relationship Diagram

Figure 1 shows the ten database tables in Crow's Foot notation; the ERD tables below also list REVOKED_TOKENS and PASSWORD_RESET_TOKENS, added in v1.3, and BOOKING_REFERENCE_COUNTERS, added in v1.4. Each table lists its attributes with data types; PK marks primary keys, FK foreign keys, and UK unique keys. Bookings that overlap for the same room are blocked by a PostgreSQL exclusion constraint on (room_id, date range) for PENDING, CONFIRMED, and CHECKED_IN bookings.

![Figure 1. Entity Relationship Diagram](srs-figures/fig01-erd.png)

*Figure 1. Entity Relationship Diagram of the AJ Apartelle system (Crow's Foot notation: `||` exactly one, `o|` zero or one, `o<` zero or many, `|<` one or many).*

*Out of date as of v1.3: Figure 1 shows the old primary key names (now `id` in all ten of its tables); does not show `USERS.mobile_number`, `USERS.password_hash` (FR-071), `USERS.updated_at` or the REVOKED_TOKENS table (FR-046); does not show `PAYMENTS.voided_at`, `voided_by`, `void_reason` or the voids relationship from USERS to PAYMENTS (FR-029); does not show `USERS.token_version` or the PASSWORD_RESET_TOKENS table and its relationship to USERS (FR-073 to FR-075); still shows the removed `PAYMENTS.voided`; and does not mark `USERS.google_sub` and `USERS.photo_url` as planned (FR-041). The ERD tables below give the current design; of these, migration V1 creates USERS (without the planned changes) and REVOKED_TOKENS, and migration V2 adds `USERS.token_version` and PASSWORD_RESET_TOKENS. As of v1.4 Figure 1 also does not show the Increment 3 columns, checks and constraints listed below, the BOOKING_REFERENCE_COUNTERS table, the nullable `AUDIT_LOG.changed_by`, or the relationships for confirming and cancelling bookings. Migration V3 creates ROOM_TYPES and ROOMS (and enables btree_gist), V4 creates BOOKINGS, BOOKING_REFERENCE_COUNTERS and AUDIT_LOG, and V5 creates PAYMENTS, EXPENSE_CATEGORIES and EXPENSES. As of v1.5 Figure 1 still shows SMS_LOG, which was removed with Feature 10 and was never created. As of v1.6 migration V6 creates OUTBOX_MESSAGES; Figure 1 does not show its columns `created_at`, `first_attempted_at` and `sent_at` or its checks.*

**ERD tables (transcribed from Figure 1)**

Key convention: each table's primary key is `id`, and foreign keys are `<table>_id` (for example, `bookings.room_id` and `payments.booking_id`). Exceptions: REVOKED_TOKENS is keyed by `jti` (migration V1) and BOOKING_REFERENCE_COUNTERS by `year_month` (migration V4), and these foreign keys keep their descriptive names: `bookings.guest_user_id`, `bookings.created_by`, `bookings.confirmed_by`, `bookings.cancelled_by`, `payments.received_by`, `payments.voided_by`, `expenses.category_id`, `expenses.recorded_by` and `audit_log.changed_by`.

| Table | Columns (key · name · type) |
|---|---|
| ROOM_TYPES | PK id bigint · UK name varchar(50) (unique ignoring case) · description text (null) · capacity int (CHECK 1 to 20) · nightly_rate numeric(10,2) (CHECK > 0) · created_at timestamptz · updated_at timestamptz. Migration V3. |
| ROOMS | PK id bigint · UK room_number varchar(10) (stored in capital letters) · FK room_type_id bigint · status varchar (CHECK AVAILABLE, OCCUPIED or CLEANING; default AVAILABLE) · active boolean (default true) · created_at timestamptz · updated_at timestamptz. Migration V3. |
| BOOKINGS | PK id bigint · UK reference varchar(12) (CHECK AJ-YYMM-NNNN) · FK room_id bigint · FK guest_user_id bigint (null) · guest_name varchar(100) · guest_mobile varchar(11) (CHECK 09XXXXXXXXX) · check_in_date date · check_out_date date (CHECK later than check_in_date) · source varchar (CHECK ONLINE, WALK_IN or PHONE; ONLINE needs guest_user_id) · status varchar (CHECK the seven Appendix C statuses) · nightly_rate numeric(10,2) (rate of the booking, FR-060) · total_amount numeric(10,2) · paid boolean · expires_at timestamptz (null; required while PENDING) · calendar_event_id varchar (null; set when the booking is confirmed and kept for the event's updates and delete, FR-047 to FR-049) · FK created_by bigint · created_at timestamptz · FK confirmed_by bigint (null) · confirmed_at timestamptz (null) · status_reason varchar(250) (null; decline or cancel reason) · FK cancelled_by bigint (null) · cancelled_at timestamptz (null) · checked_in_at timestamptz (null) · checked_out_at timestamptz (null) · updated_at timestamptz. Exclusion constraint `ex_bookings_room_dates`: EXCLUDE USING gist (room_id WITH =, daterange(check_in_date, check_out_date, '[)') WITH &&) WHERE status is PENDING, CONFIRMED or CHECKED_IN (FR-009). Migration V4. |
| PAYMENTS | PK id bigint · FK booking_id bigint · UK client_request_id varchar · amount numeric(10,2) · method varchar · gcash_reference varchar · FK received_by bigint · received_at timestamptz · voided_at timestamptz (null) · FK voided_by bigint (null, references users.id) · void_reason text (null) · CHECK (voided_at IS NULL OR (void_reason IS NOT NULL AND voided_by IS NOT NULL)). A payment is voided when voided_at IS NOT NULL. Payments are never deleted; voids are also written to AUDIT_LOG (FR-029, NFR-08). As built (migration V5): client_request_id is nullable (a form sent twice is saved once); CHECK amount > 0; CHECK method CASH or GCASH; CHECK GCASH has a gcash_reference of 1 to 30 letters or digits and CASH has none; a database trigger refuses DELETE and TRUNCATE. The PHP 100,000 limit per payment is checked by the API (FR-027). |
| EXPENSE_CATEGORIES | PK id bigint · UK name varchar(50) (unique ignoring case) · active boolean. Migration V5 adds six categories: Supplies, Repairs and maintenance, Utilities, Laundry, Toiletries, Other. |
| EXPENSES | PK id bigint · FK category_id bigint · UK client_request_id varchar (null) · amount numeric(10,2) (CHECK > 0) · description varchar(150) (CHECK not blank) · expense_date date · receipt_photo_url varchar (null, FR-034) · FK recorded_by bigint · recorded_at timestamptz. Expenses are never deleted (database trigger refuses DELETE and TRUNCATE). Migration V5. |
| USERS | PK id bigint · UK google_sub varchar (planned, added with FR-041) · UK email varchar · full_name varchar · mobile_number varchar(11) (nullable, format 09XXXXXXXXX) · photo_url varchar (planned, added with FR-041) · password_hash varchar (NOT NULL in V1; becomes nullable for Google-only and pre-added staff accounts in the same future FR-041 migration, with CHECK (role = 'STAFF' OR password_hash IS NOT NULL OR google_sub IS NOT NULL); staff pre-added without a password can sign in only once Google links their account) · role varchar · active boolean · created_at timestamptz · updated_at timestamptz (NOT NULL) · token_version int (NOT NULL DEFAULT 0, migration V2; copied to the JWT claim `tv`, and the authentication filter rejects a token whose `tv` differs; incremented on password change, password reset and deactivation, and later by FR-041 linking) |
| AUDIT_LOG | PK id bigint · entity varchar (BOOKING, PAYMENT or EXPENSE) · entity_id bigint · action varchar (CREATE, CONFIRM, DECLINE, CANCEL, EXPIRE, CHECK_IN, CHECK_OUT, CHANGE, PAID, VOID) · FK changed_by bigint (null when the system made the change, FR-010) · changed_at timestamptz · old_value jsonb (null for CREATE) · new_value jsonb. Written in the same transaction as the change; a database trigger refuses DELETE and TRUNCATE. Migration V4. |
| OUTBOX_MESSAGES | PK id bigint · FK booking_id bigint · type varchar(20) (CHECK CALENDAR_CREATE, CALENDAR_UPDATE or CALENDAR_DELETE) · payload jsonb (the event ID and only what the event shows: room, first name and last initial, dates, booking reference; FR-050) · status varchar(10) (CHECK PENDING, SENT or FAILED; default PENDING) · attempts int (default 0, CHECK ≥ 0) · next_attempt_at timestamptz · last_error text (null; a short reason such as "HTTP 503" or "Timeout", never personal data) · created_at timestamptz · first_attempted_at timestamptz (null; start of the 24-hour retry window, FR-051) · sent_at timestamptz (null; CHECK required when SENT). Holds Google Calendar updates only; written in the same transaction as the booking change (NFR-12). Migration V6. |
| SMS_LOG | *Removed in v1.5* with Feature 10 (FR-052 to FR-058); never created. |
| REVOKED_TOKENS | PK jti varchar(64) · expires_at timestamptz. Server-side sign-out (FR-046): the id (jti) of a signed-out JWT is stored here and rejected until the token would have expired; expired rows are purged hourly. No foreign keys. |
| PASSWORD_RESET_TOKENS | PK id bigint · FK user_id bigint (NOT NULL, references users.id) · UK token_hash varchar(64) (SHA-256 in hex; the raw token is never stored) · expires_at timestamptz (NOT NULL) · used_at timestamptz (null; set when the token is used or invalidated) · created_at timestamptz (NOT NULL; counted for the hourly limit). Created by migration V2; rows are purged one day after they expire (FR-074, FR-075). |
| BOOKING_REFERENCE_COUNTERS | PK year_month char(4) (YYMM, Asia/Manila) · last_number int. Holds the last NNNN used in AJ-YYMM-NNNN (FR-008); incremented in the booking's own transaction, so a refused booking does not use up a number. No foreign keys. Migration V4. |

**Table 6. ERD relationships and cardinalities**

| Entity | Relationship | Entity | Cardinality |
|---|---|---|---|
| ROOM_TYPES | classifies | ROOMS | One room type has one or many rooms; each room has exactly one type (1 to 1..N). |
| ROOMS | is reserved in | BOOKINGS | One room has zero or many bookings; each booking is for exactly one room (1 to 0..N). |
| USERS (guest) | requests | BOOKINGS | A guest user has zero or many bookings; a booking has zero or one guest user, since walk-in and phone guests have no account (0..1 to 0..N). |
| USERS | records | BOOKINGS | Each booking is created by exactly one user: staff or the owner for walk-in and phone bookings, the guest for an online request; a user creates zero or many bookings (1 to 0..N). |
| USERS (staff) | confirms | BOOKINGS | A booking is confirmed by zero or one staff user or owner (confirmed_by); a user confirms zero or many bookings (0..1 to 0..N). |
| USERS | cancels | BOOKINGS | A booking is cancelled by zero or one user, its guest or a staff user (cancelled_by); a user cancels zero or many bookings (0..1 to 0..N). |
| BOOKINGS | is paid by | PAYMENTS | One booking has zero or many payments; each payment belongs to exactly one booking (1 to 0..N). |
| USERS (staff) | receives | PAYMENTS | Each payment is received by exactly one staff user (1 to 0..N). |
| EXPENSE_CATEGORIES | groups | EXPENSES | One category has zero or many expenses; each expense has exactly one category (1 to 0..N). |
| USERS (staff) | records | EXPENSES | Each expense is recorded by exactly one staff user (1 to 0..N). |
| BOOKINGS | queues | OUTBOX_MESSAGES | One booking has zero or many pending calendar updates (1 to 0..N). |
| USERS (owner) | voids | PAYMENTS | One owner voids zero or many payments; a payment has zero or one voiding user (0..1 to 0..N). |
| USERS | makes | AUDIT_LOG | One user makes zero or many logged changes (1 to 0..N). |
| USERS | requests | PASSWORD_RESET_TOKENS | One user has zero or many reset tokens; each token belongs to exactly one user (1 to 0..N). |

REVOKED_TOKENS and BOOKING_REFERENCE_COUNTERS have no relationships to other tables: REVOKED_TOKENS is keyed only by the JWT id (jti), and BOOKING_REFERENCE_COUNTERS only by the month (YYMM). `AUDIT_LOG.entity_id` points to a booking, payment or expense according to `AUDIT_LOG.entity` and has no foreign key; a USERS row makes zero or many AUDIT_LOG entries, and system changes have none.

### 5.2. Use Case Models

The use case model has five actors inside or around one system boundary: Guest, Front-desk Staff, Owner, the Scheduler (time), and three external systems (Google OAuth 2.0, Google Calendar API, Gmail SMTP; the Semaphore SMS API was removed in v1.5). The Owner is a specialization (generalization) of Front-desk Staff and can perform every staff use case. For readability the model is shown in two figures with the same system boundary.

![Figure 2. Use case diagram, part 1](srs-figures/fig02-use-case-guest-owner.png)

*Figure 2. Use case diagram, part 1: Guest and Owner use cases.*

*Out of date as of v1.3: Figure 2 labels UC-01 "Sign in with Google"; UC-01 also covers email-and-password sign-in (FR-071). It also does not show UC-24, UC-25, UC-26 or Gmail SMTP. Table 7 is current.*

![Figure 3. Use case diagram, part 2](srs-figures/fig03-use-case-staff-scheduler.png)

*Figure 3. Use case diagram, part 2: Front-desk Staff and Scheduler use cases with «include» and «extend» relationships; the hollow arrow from Owner to Front-desk Staff is a generalization.*

*Out of date as of v1.3: Figure 3 labels UC-01 "Sign in with Google"; UC-01 also covers email-and-password sign-in (FR-071). It also does not show UC-24, UC-25, UC-26 or Gmail SMTP. Table 7 is current.*

**Table 7. Use case summary and traceability to functional requirements**

| ID | Use case | Actor(s) | Functional requirements |
|---|---|---|---|
| UC-01 | Sign in with Google or with email and password; link Google to an existing account with the same verified email (guest: password cleared and tokens invalidated; staff and owner: password kept; refused if already linked to a different Google account) | Guest, Staff, Owner; Google OAuth 2.0 | FR-041 to FR-046, FR-071 |
| UC-02 | View rooms and availability | Guest | FR-001 to FR-005 |
| UC-03 | Submit booking request | Guest | FR-006 to FR-009, FR-013 |
| UC-04 | View my bookings | Guest | FR-011 |
| UC-05 | Cancel booking | Guest, Staff | FR-012, FR-019 |
| UC-06 | Confirm or decline booking request | Staff | FR-014 to FR-016, FR-020 |
| UC-07 | Record walk-in or phone booking | Staff | FR-017 |
| UC-08 | Change booking dates or room | Staff | FR-018 |
| UC-09 | Check in guest | Staff | FR-021, FR-022, FR-070 |
| UC-10 | Check out guest | Staff | FR-023, FR-024 |
| UC-11 | Update room status | Staff | FR-025, FR-026 |
| UC-12 | Record payment (extends UC-09); alternate flow: the owner voids a payment by giving a reason (FR-029) | Staff; Owner (void) | FR-027 to FR-030, FR-069 |
| UC-13 | Record expense | Staff | FR-031, FR-032, FR-034, FR-069 |
| UC-14 | View owner dashboard | Owner | FR-035, FR-037 |
| UC-15 | Generate monthly report | Owner | FR-036, FR-040 |
| UC-16 | Manage rooms, rates, and expense categories | Owner | FR-033, FR-059, FR-060 |
| UC-17 | Manage staff accounts | Owner | FR-061, FR-062 |
| UC-18 | View activity log and sync status | Owner | FR-038, FR-039 |
| UC-19 | Expire unanswered requests | Scheduler (time) | FR-010 |
| UC-20 | *Removed in v1.5* (was: Send check-in reminders) | — | FR-055 (removed) |
| UC-21 | Check room availability (overlap rule) | Included by UC-03, UC-07, UC-08 | FR-002, FR-009 |
| UC-22 | Sync booking to Google Calendar | Included; Google Calendar API | FR-047 to FR-051 |
| UC-23 | *Removed in v1.5* (was: Send SMS notification) | — | FR-052 to FR-054, FR-056, FR-057 (removed) |
| UC-24 | View and edit own profile | Guest, Staff, Owner | FR-072 |
| UC-25 | Change password; alternate flow: a wrong current password or invalid new password is refused and nothing changes | Guest, Staff, Owner | FR-073, FR-045 |
| UC-26 | Reset a forgotten password by emailed link; alternate flows: no email for an unknown or deactivated account or above the hourly limit (same message shown); an invalid, expired, or used link is refused | Guest, Staff, Owner; Gmail SMTP | FR-074, FR-075 |

### 5.3. Activity Diagram

Figure 4 shows the main workflow: a guest's online booking request, the system's overlap check, the staff decision or automatic expiry, the calendar update, and the stay through check-out. Figure 5 shows the front-desk staff's guided daily workflow.

![Figure 4 part 1](srs-figures/fig04a-activity-booking.png)

*Figure 4. Activity diagram: online booking request to check-out (part 1 of 2).*

*Out of date as of v1.3: the first step in Figure 4 shows only Google sign-in; the guest may also sign in with email and password (FR-071).*

![Figure 4 part 2](srs-figures/fig04b-activity-booking.png)

*Figure 4 (continued). Activity diagram: online booking request to check-out (part 2 of 2).*

![Figure 5](srs-figures/fig05-activity-staff-daily.png)

*Figure 5. Activity diagram: front-desk staff guided daily workflow.*

*Out of date as of v1.3: the first step in Figure 5 shows only Google sign-in; staff may also sign in with email and password (FR-071).*

### 5.4. Class Diagram

Figure 6 shows the main domain classes (entities stored in the database), their enumerations, and the service and integration classes of the backend. Composition links a Booking to its Payments; dependencies show which services create, process, or use other classes.

![Figure 6](srs-figures/fig06-class-diagram.png)

*Figure 6. Class diagram of the AJ Apartelle backend.*

*Out of date as of v1.3: Figure 6 shows only Google sign-in in AuthService and no password hash in User; FR-071 adds both email-and-password sign-in and the hash. Payment also lacks the void fields and still shows the removed `voided` attribute (FR-029). It also does not show the token version, the reset token, or the profile and password services (FR-072 to FR-075). As of v1.4 it also does not show the Increment 3 classes: the staff booking, balance, expiry, payment (with void), expense, report and activity-log services, and the booking reference counter.*

### 5.5. Sequence Diagram

Figure 7 shows how a guest's booking request is saved or rejected, how staff confirmation commits the booking and the outbox record in one transaction, and how the outbox worker then calls Google Calendar, retrying on failure. Figure 8 shows Google sign-in and role assignment.

![Figure 7](srs-figures/fig07-sequence-booking.png)

*Figure 7. Sequence diagram: booking request, staff confirmation, calendar sync, and SMS confirmation (the SMS part was removed in v1.5).*

Key points from Figure 7: an overlap returns `409 ROOM_NOT_AVAILABLE` from the exclusion-constraint violation; a free slot returns `201 Created (reference, PENDING)`. Confirm runs one transaction (`status=CONFIRMED`, audit_log row, 1 outbox row, COMMIT), then a `BookingConfirmed` event after commit wakes the outbox worker. The worker calls `events.insert` and saves `calendar_event_id`; on error it sets `attempts+1, next_attempt_at = now + 5 min`; on success it marks the row SENT. The Semaphore and `sms_log` steps that Figure 7 still shows were removed in v1.5.

![Figure 8](srs-figures/fig08-sequence-signin.png)

*Figure 8. Sequence diagram: sign in with Google OAuth 2.0 and role-based session.*

*Out of date as of v1.3: step 17 of Figure 8 returns the JWT in the response body to both apps; on the web it is set only in a cookie (NFR-07). The key points below are current. Steps 11 to 13 also omit the verified-email check, account linking, the guest password and token reset, and the 409 for a different `google_sub` (FR-041). Figure 8 covers Google sign-in only, not FR-071.*

Key points from Figure 8: the client posts the Google ID token to `POST /api/v1/auth/google`; the backend verifies signature, audience, and expiry against Google's cached public keys (`401 INVALID_TOKEN` on failure), finds the user by `google_sub`, otherwise by email (for an existing account it links `google_sub` and keeps the role, only if Google reports the email as verified: for a self-registered GUEST it also sets `password_hash` to NULL and increments `token_version` to invalidate all existing tokens, while STAFF and OWNER keep their password; if the account already has a different `google_sub`, it returns `409` and changes nothing; if the email is not verified, it neither links nor signs in to that account; with no matching account it inserts a new GUEST), returns `403 ACCOUNT_INACTIVE` for deactivated accounts, otherwise issues the system JWT (role, 8-hour expiry). On the web it returns `200 {role, name}` and sets the JWT only in the httpOnly `AJ_TOKEN` cookie (NFR-07); for the planned mobile app it returns `200 {jwt, role, name}`, and the app keeps the token in Expo SecureStore.

---

## 6. Initial Project Timeline

Development runs for four weeks. The plan follows the build order of the system: base setup, sign-in, and setup data first, then the booking core, then the integrations, which are tested against real bookings. Because the schedule is short, all Must Have requirements are built first; Should Have and Could Have requirements are added only if time remains, as the MoSCoW priorities intend.

**Table 8. Initial project timeline**

| Week | Planned activity |
|---|---|
| Week 1 | **Foundation, sign-in, and setup.** Spring Boot project, PostgreSQL schema with Flyway (all tables and the overlap constraint), Swagger UI, GitHub repository with the GitHub Actions CI pipeline (NFR-26). Google Cloud project, OAuth clients, Google sign-in on web and mobile, JWT and role-based access (Feature 8). Owner setup of rooms, room types, rates, staff accounts, and expense categories (Feature 11); room listing and availability (Feature 1). Figma prototype of the main screens. |
| Week 2 | **Booking core and staff workflow.** Online booking requests with the overlap rule and automatic expiry; confirm, decline, walk-in, change, and cancel (Features 2 and 3). Staff Today screen, check-in, check-out, room status, payment and expense recording, audit log (Features 4, 5, 6). |
| Week 3 | **Integrations and owner dashboard.** Booking events, outbox table, worker, and retry job; Google Calendar synchronization (Feature 9); SMS (Feature 10) was removed in v1.5. Owner dashboard, monthly summary, activity log, and sync status (Feature 7). |
| Week 4 | **Testing and delivery.** Test every Must Have requirement and the NFRs; usability test with front-desk staff; bug fixing; Should Have items if time allows (including the offline queue, FR-069 and FR-070); Android APK build and deployment; final documentation and project presentation. |

---

## 7. References

- Agile Business Consortium. (n.d.). *MoSCoW prioritisation*. https://www.agilebusiness.org/dsdm-project-framework/moscow-prioritisation.html
- College of Computer Studies, Cebu Institute of Technology – University. (2026). *Overview of system integration* [Lecture slides]. IT342 Systems Integration and Architecture 1.
- College of Computer Studies, Cebu Institute of Technology – University. (2026). *Requirement engineering and analysis* [Lecture slides]. IT342 Systems Integration and Architecture 1.
- Google. (n.d.). *Google Calendar API overview*. Google for Developers. https://developers.google.com/calendar/api/guides/overview
- Google. (n.d.). *Using OAuth 2.0 to access Google APIs*. Google for Developers. https://developers.google.com/identity/protocols/oauth2
- Google. (n.d.). *Verify the Google ID token on your server side*. Google for Developers. https://developers.google.com/identity/gsi/web/guides/verify-google-id-token
- ISO/IEC/IEEE. (2018). *Systems and software engineering — Life cycle processes — Requirements engineering* (ISO/IEC/IEEE Standard No. 29148:2018).
- Meta Platforms. (n.d.). *React*. https://react.dev/
- Meta Platforms. (n.d.). *React Native*. https://reactnative.dev/
- National Privacy Commission. (2012). *Republic Act No. 10173: Data Privacy Act of 2012*. https://privacy.gov.ph/data-privacy-act/
- Object Management Group. (2017). *OMG Unified Modeling Language (UML), Version 2.5.1*. https://www.omg.org/spec/UML/2.5.1
- PostgreSQL Global Development Group. (n.d.). *Constraints: Exclusion constraints*. PostgreSQL documentation. https://www.postgresql.org/docs/current/ddl-constraints.html
- Richardson, C. (n.d.). *Pattern: Transactional outbox*. Microservices.io. https://microservices.io/patterns/data/transactional-outbox.html
- Spring. (n.d.). *Spring Boot reference documentation*. https://docs.spring.io/spring-boot/index.html

---

## 8. Appendices

### 8.1. Appendix A: Glossary and Definitions

| Term | Definition |
|---|---|
| Apartelle | A building offering furnished rooms for short or extended stays, combining features of an apartment and a hotel. |
| Booking reference | Unique code given to each booking, in the format AJ-YYMM-NNNN (for example, AJ-2611-0042). |
| PENDING | An online booking request waiting for staff to confirm or decline it; it holds the room and dates. |
| CONFIRMED | A booking accepted by staff, or a walk-in or phone booking recorded by staff. Only confirmed bookings are sent to the calendar. |
| Real-time availability | Availability that includes every pending and confirmed booking recorded up to the moment the page or screen loads; the overlap check runs again on submission. |
| Step (guest booking) | One screen the guest completes before moving to the next; counting starts after sign-in (Google or email and password). |
| Action (staff workflow) | One tap or click, such as opening a record, choosing an option, or pressing Save or Confirm; typing into the fields of one form counts as part of that form's action. |
| Within one minute | Measured from the moment the change is saved in the database. |
| Last initial | The first letter of the last word of a guest's full name, used with the first word (first name) on calendar events; for example, "Juan Dela Cruz" is shown as "Juan C." (FR-047). |
| Offline queue | On-device list in the staff app holding payment and expense entries made without internet; they are sent automatically, once each, when the connection returns. |
| Outbox | A database table holding Google Calendar updates that must be sent; a worker sends them and retries failures, so a calendar outage never loses a booking. |
| Gmail SMTP | Google's mail server, reached over SMTP with STARTTLS on port 587 using a Gmail app password; the system's external system for password reset emails (FR-074, D-08). |
| JWT | JSON Web Token: the signed token the backend issues after sign-in (Google or email and password) and checks on every request. |
| MoSCoW | Prioritization method: Must Have, Should Have, Could Have, Won't Have. |
| RA 10173 | Republic Act No. 10173, the Data Privacy Act of 2012 of the Philippines. |

### 8.2. Appendix B: System Architecture Diagram

![Figure 9](srs-figures/fig09-architecture.png)

*Figure 9. System architecture: client-server, layered backend, event-driven integrations.*

*Out of date as of v1.3: Figure 9 shows only Google sign-in; the apps may also sign in to the backend with email and password (FR-071), and the backend also sends password reset emails through Gmail SMTP (FR-074). The summary below is current.*

Summary: Web app (ReactJS; guests and owner) and Mobile app (React Native, Android; guests and front-desk staff) call the Spring Boot backend (layered modular monolith) over HTTPS REST/JSON with JWT, and sign in with Google OAuth 2.0 or with an email address and password (FR-071). Backend layers: Controllers (REST endpoints, validation, role checks) → Services (booking, room, payment, expense, report, user, audit) → Repositories (Spring Data JPA) → PostgreSQL (all data, outbox table, overlap exclusion constraint). An Outbox worker and scheduled jobs (events, expiry, retries) create, update and delete Google Calendar events. Password reset emails go to Gmail SMTP from a background task after commit (D-08). The Semaphore SMS API that Figure 9 still shows was removed in v1.5.

### 8.3. Appendix C: Booking Status Lifecycle

A booking moves through these statuses. Only CONFIRMED creates a calendar event; a change of dates or room updates it (FR-048), and CANCELLED deletes it (FR-049). No SMS is sent (removed in v1.5).

![Figure 10](srs-figures/fig10-booking-status.png)

*Figure 10. State diagram of booking statuses.*

*Out of date as of v1.4: Figure 10 does not show the change of dates or room of a CONFIRMED booking (FR-018), which keeps the status CONFIRMED. The table below is current.*

| From | Trigger | To |
|---|---|---|
| (start) | Guest submits online request | PENDING |
| (start) | Staff records walk-in or phone booking | CONFIRMED |
| PENDING | Staff confirms | CONFIRMED |
| PENDING | Staff declines | DECLINED (end) |
| PENDING | 24 hours pass or check-in date reached (checked every 5 minutes and at start-up, FR-010) | EXPIRED (end) |
| PENDING | Guest cancels before the check-in date, or staff cancel with a reason | CANCELLED (end) |
| CONFIRMED | Guest cancels before the check-in date, or staff cancel with a reason on any date, including a no-show | CANCELLED (end) |
| CONFIRMED | Staff change the dates or room (FR-018) | CONFIRMED |
| CONFIRMED | Staff checks in guest, from the check-in date until the day before check-out, when no other guest is still checked in to the room | CHECKED_IN |
| CHECKED_IN | Staff checks out guest; with an unpaid balance only after the payment is recorded or staff confirm (FR-024) | CHECKED_OUT (end) |

### 8.4. Appendix D: Requirements Traceability Matrix

| Specific objective | Features | Functional requirements | Use cases | Main tables |
|---|---|---|---|---|
| SO1 Guest booking module (3 steps, overlap rejection) | Features 1, 2 | FR-001 to FR-013 | UC-02, UC-03, UC-04, UC-05, UC-19, UC-21 | BOOKINGS, ROOMS, ROOM_TYPES |
| SO2 Guided staff workflow (3 actions) | Features 3, 4, 5, 6 | FR-014 to FR-034, FR-069, FR-070 | UC-05 to UC-13 | BOOKINGS, PAYMENTS, EXPENSES, EXPENSE_CATEGORIES, AUDIT_LOG |
| SO3 Owner dashboard and monthly report | Feature 7 | FR-035 to FR-040 | UC-14, UC-15, UC-18 | PAYMENTS, EXPENSES, BOOKINGS, AUDIT_LOG, OUTBOX_MESSAGES |
| SO4 Google OAuth 2.0 and role-based access | Features 8, 11 | FR-041 to FR-046, FR-059 to FR-062, FR-071 to FR-075 | UC-01, UC-16, UC-17, UC-24 to UC-26 | USERS, REVOKED_TOKENS, PASSWORD_RESET_TOKENS, ROOMS, ROOM_TYPES |
| SO5 Google Calendar sync within 1 minute | Feature 9 | FR-047 to FR-051 | UC-22 | BOOKINGS, OUTBOX_MESSAGES |
| SO6 *Removed in v1.5* (was: Semaphore SMS) | Feature 10 (removed) | FR-052 to FR-058 (removed) | UC-20, UC-23 (removed) | — |

### 8.5. Appendix E: REST API Endpoint Summary

All paths start with `/api/v1` and exchange JSON. Except the endpoints marked Public below, every call needs the system JWT. Web requests carry it in the httpOnly `AJ_TOKEN` cookie (current behavior, NFR-07); the planned mobile app will send it as `Authorization: Bearer <token>`. Errors use one format `{"code", "message"}`, plus `fieldErrors` for invalid fields, with HTTP 400, 401, 403, 404, or 409 (a conflict, such as an overlapping booking or a different linked Google account); a wrong method, wrong content type, or unexpected failure uses the same format with 405, 415, or 500, and a request over a per-IP limit (NFR-27) uses it with 429 and a `Retry-After` header. Some errors also carry `details`, for example the balance of UNPAID_BALANCE; the codes are listed after the table. "Staff" below means staff and the owner (Appendix F).

| Method | Path | Who | Purpose |
|---|---|---|---|
| POST | `/auth/google` | Public | Exchange a Google ID token for the system JWT and role; link an existing account with the same verified email (GUEST: clear password and invalidate tokens; STAFF, OWNER: keep password; 409 if linked to a different google_sub) (FR-041) |
| POST | `/auth/register` | Public | Create a GUEST account with email and password (FR-071) |
| POST | `/auth/login`, `/auth/logout` | Public | Email-and-password sign-in (FR-071), 429 after 10 failed attempts from one IP address in 15 minutes (NFR-27); sign out (FR-046) |
| GET | `/auth/me` | Any signed-in user | Current user and role |
| POST | `/auth/forgot-password` | Public | Request a reset link; body `{email}`; always the same 200 message (FR-074); 429 after 5 requests from one IP address in 1 hour (NFR-27) |
| POST | `/auth/reset-password` | Public | Set a new password; body `{token, newPassword, confirmPassword}` (FR-075) |
| GET, PUT | `/me/profile` | Any signed-in user (own) | View own profile; edit with body `{fullName, mobileNumber}` (FR-072) |
| POST | `/me/password` | Any signed-in user (own) | Change password; body `{currentPassword, newPassword, confirmPassword}`; renews the session cookie (FR-073) |
| GET | `/rooms`, `/rooms/availability` | Public | Active rooms with type, capacity, rate and description (FR-001); rooms free for `?checkIn&checkOut`, with nights and total price (FR-002, FR-003, FR-005) |
| GET | `/rooms/{id}/calendar` | Public | Booked dates of one room for a month (planned, FR-004) |
| POST | `/bookings` | Guest | Submit a booking request (PENDING); body `{roomId, checkIn, checkOut, guestName, guestMobile}` (FR-006 to FR-009) |
| GET | `/bookings/mine` | Guest | Guest's own bookings with amount paid and balance, paged (`page`, `size` default 20, at most 100); `?tab=upcoming` (soonest first), `past` or `cancelled` (latest check-in first) filters like the My Bookings tabs, and without `tab` all bookings are listed newest first (FR-011) |
| GET | `/guest/dashboard` | Guest | Own details and bookings: number upcoming and pending, the next booking, and `tabs` with the number of bookings in each My Bookings tab (`upcoming`, `past`, `cancelled`) (FR-011) |
| POST | `/bookings/{id}/cancel` | Guest (own), Staff | Cancel a PENDING or CONFIRMED booking; body `{reason}`: optional for the guest, who cancels only before the check-in date (FR-012); required for staff, on any date (FR-019) |
| GET | `/staff/today` | Staff | Pending, arrivals, in-house, departures, each with a count (FR-014, FR-021) |
| GET | `/staff/dashboard` | Staff | Staff home figures (Increment 1; kept) |
| GET | `/staff/bookings` | Staff | Bookings by `status` (repeatable; default PENDING and CONFIRMED) and check-in date range `from`, `to`; upcoming first, paged (`page`, `size` default 20, at most 100) |
| GET | `/staff/rooms`, `/staff/rooms/board` | Staff | Active rooms with status and the guest checked in (FR-025); the board adds the number of rooms per status and each room's next arrival (FR-026) |
| GET | `/bookings/{id}` | Staff | One booking with amount paid, balance and the actions allowed now; `calendarSync` gives the state of its latest Google Calendar update: SYNCED (sent), WAITING (not tried yet), RETRYING (failed, will be retried), FAILED (not retried any more), or OFF (waiting while calendar sync is off); it is left out when the booking has no calendar update (FR-047 to FR-051) |
| POST | `/bookings/{id}/confirm`, `/decline` | Staff | Confirm or decline a pending request; decline body `{reason}` optional (FR-015, FR-016) |
| POST | `/bookings/walk-in` | Staff | Record a walk-in or phone booking (CONFIRMED); body `{source: WALK_IN or PHONE, roomId, checkIn, checkOut, guestName, guestMobile}` (FR-017) |
| PATCH | `/bookings/{id}` | Staff | Change dates or room; body `{roomId, checkIn, checkOut}` (FR-018) |
| POST | `/bookings/{id}/check-in`, `/check-out` | Staff | Check in (FR-022) or check out; check-out body `{confirmUnpaid}` (FR-023, FR-024) |
| PATCH | `/rooms/{id}/status` | Staff | Set AVAILABLE, OCCUPIED, or CLEANING; body `{status}` (FR-025) |
| GET, POST | `/bookings/{id}/payments` | Staff | List a booking's payments, voided ones included; record a cash or GCash payment, body `{amount, method, gcashReference, clientRequestId}`: 201 when saved, 200 when the same clientRequestId was saved before (FR-027, FR-028) |
| POST, GET | `/expenses` | Staff, Owner | Record an expense, body `{categoryId, amount, description, expenseDate, clientRequestId}`; list one date's expenses and total, `?date=` (default today) (FR-031, FR-032) |
| GET | `/expense-categories` | Staff, Owner | Active expense categories (FR-031) |
| GET | `/owner/dashboard`, `/owner/reports/monthly` | Owner | Dashboard figures (FR-035), with a `calendar` block `{enabled, waiting, failed}`: whether calendar sync is on and the number of PENDING and FAILED calendar updates (FR-039, FR-051); monthly summary for `?month=YYYY-MM`, years 2000 to 2100 (FR-036) |
| GET, POST, PUT | `/owner/rooms`, `/owner/room-types` | Owner | List and manage rooms, room types and rates; PUT on `/{id}`; deactivate a room with `active: false` (FR-059, FR-060) |
| POST, PUT | `/owner/expense-categories` | Owner | Manage expense categories (planned, FR-033) |
| GET, POST, PATCH | `/owner/staff` | Owner | Add, activate, or deactivate staff |
| POST | `/owner/payments/{id}/void` | Owner | Void a payment; body `{reason}` required; 409 ALREADY_VOIDED on a repeat (FR-029) |
| GET | `/owner/audit` | Owner | Activity log, newest first; `?from&to` (Asia/Manila dates, both included), `userId`, `page`, `size` (default 50, at most 200); the page also repeats the filters `from`, `to` and `userId` (FR-038) |
| GET | `/owner/outbox` | Owner | Google Calendar updates by `status` (FAILED by default, PENDING or SENT), newest first, paged (`page`, `size` default 20, at most 100); each item has the booking ID and reference, type, status, attempts, last error and its times (created, first attempt, next attempt, sent) (FR-039, FR-051) |

**Paged lists** (`/bookings/mine`, `/staff/bookings`, `/owner/audit`, `/owner/outbox`) answer `{items, page, size, totalItems, totalPages}`. Pages are numbered from 0. A page below 0 or a size outside the allowed range gives 400 VALIDATION_ERROR with a field error on `page` or `size`.

**Error codes**

| Code | HTTP | When |
|---|---|---|
| VALIDATION_ERROR | 400 | One or more fields are invalid; `fieldErrors` names each field |
| INVALID_DATES | 400 | Dates break FR-003 or the FR-018 date rule, or a date range ends before it starts |
| BAD_REQUEST | 400 | The body is missing or malformed, or a value is refused by a database check |
| UNAUTHORIZED | 401 | Not signed in, or the session has ended |
| FORBIDDEN | 403 | The role may not use the endpoint (FR-044) |
| NOT_FOUND, BOOKING_NOT_FOUND, ROOM_NOT_FOUND, PAYMENT_NOT_FOUND | 404 | The record does not exist (or, for a guest, is not the guest's own); ROOM_NOT_FOUND also for a deactivated room |
| ROOM_NOT_AVAILABLE | 409 | The room has a PENDING, CONFIRMED or CHECKED_IN booking on one of the nights (FR-009) |
| INVALID_STATUS | 409 | The action is not allowed in the booking's current status (Appendix C) |
| REQUEST_EXPIRED | 409 | Confirming a request past its expiry time |
| CANCEL_TOO_LATE | 409 | A guest cancels on or after the check-in date |
| NOT_CHECK_IN_DAY | 409 | Check-in outside the check-in date to the day before check-out |
| ROOM_STILL_OCCUPIED | 409 | Check-in while another guest is still checked in to the room |
| UNPAID_BALANCE | 409 | Check-out with an unpaid balance and no confirmation; `details` gives balance, totalAmount and amountPaid (FR-024) |
| ALREADY_VOIDED | 409 | Voiding a payment that is already voided (FR-029) |
| DUPLICATE_REQUEST | 409 | A client request ID already used for another booking's payment, or saved at the same moment |
| ROOM_NUMBER_TAKEN, ROOM_TYPE_NAME_TAKEN | 409 | The room number or room type name is already used (FR-059, FR-060) |
| ROOM_HAS_UPCOMING_BOOKINGS | 409 | Deactivating a room with a checked-in guest or upcoming PENDING or CONFIRMED bookings (FR-059) |
| EMAIL_TAKEN | 409 | The email already has an account (FR-071) |
| CONCURRENT_CHANGE | 409 | Someone else changed the same data at the same moment, or the database broke a deadlock; trying again is safe |
| CONFLICT | 409 | Any other conflict with existing data |
| TOO_MANY_REQUESTS | 429 | Too many failed sign-ins or forgot-password requests from one IP address; the `Retry-After` header gives the seconds to wait (NFR-27) |

**Open items**

- The backend authentication filter currently reads the JWT only from the `AJ_TOKEN` cookie. It must also accept the `Authorization: Bearer <token>` header when the mobile app is built (NFR-07).

### 8.6. Appendix F: Role Permission Matrix

| Capability | Guest | Staff | Owner |
|---|---|---|---|
| View rooms and availability | Yes | Yes | Yes |
| View and edit own profile; change or reset own password | Yes | Yes | Yes |
| Submit, view, and cancel own bookings | Yes | No | No |
| Confirm, decline, walk-in, change, cancel any booking | No | Yes | Yes |
| Check-in, check-out, room status | No | Yes | Yes |
| Record payments and expenses | No | Yes | Yes |
| Void payments; manage expense categories | No | No | Yes |
| Dashboard, monthly reports, activity log, sync status | No | No | Yes |
| Manage rooms, rates, and staff accounts | No | No | Yes |

### 8.7. Appendix G: SMS Message Templates (removed in v1.5)

*Removed in v1.5 together with Feature 10 (SMS Notifications). The system sends no SMS.*
