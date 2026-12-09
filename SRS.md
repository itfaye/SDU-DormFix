# Software Requirements Specification
## SDU DormFix — Dormitory Maintenance Management System

| | |
|---|---|
| **Version** | 1.3 |
| **Date** | December 10, 2026 |
| **Status** | Updated to match the implemented system |
| **Course project** | 15 weeks, development weeks 6–15 |

---

## Table of contents

1. [Introduction](#1-introduction)
2. [Overall description](#2-overall-description)
3. [Functional requirements](#3-functional-requirements)
4. [Request lifecycle](#4-request-lifecycle)
5. [Non-functional requirements](#5-non-functional-requirements)
6. [User interface requirements](#6-user-interface-requirements)
7. [Data requirements](#7-data-requirements)
8. [Release plan](#8-release-plan)
9. [Traceability matrix](#9-traceability-matrix)
10. [Open issues](#10-open-issues)

---

## 1. Introduction

### 1.1 Purpose

This document specifies the requirements for SDU DormFix, a web application that lets residents of the SDU University dormitories report maintenance problems and follow them until they are fixed. It is written for the development team, the course instructor and any future contributors, and it is the reference for design, implementation and testing.

### 1.2 Scope

SDU DormFix covers the full life of a maintenance request:

1. A student reports a problem with a category, description, location and photo.
2. A dormitory administrator sets its priority and assigns a worker with the right specialization.
3. The worker carries out the repair and reports what was done.
4. The student confirms the repair and rates the service.

The system also provides notifications, request history, filtering, duplicate grouping, maintenance statistics, account management and a chat between students and the maintenance team.

**Out of scope for version 1.1:** native mobile apps, changing or resetting an SDU ID password inside DormFix (the SDU portal protects that with a CAPTCHA, so students are sent to the portal), integration with other university systems, and payments.

**Added since version 1.0:** sign-in with the student’s SDU ID through the university portal, e-mail confirmation of new accounts, a CSV export of requests and students, worker availability, a private chat between a student and the dormitory office, and a phone number in the profile.

### 1.3 Definitions

| Term | Meaning |
|---|---|
| Request | A maintenance report created by a student |
| Task | A request as seen by the worker assigned to it |
| Incident | A group of requests with the same cause and location |
| Dormitory | A dorm building: Dorm A, B, C or D |
| Room | A three-digit room number inside a dormitory. The first digit is the floor (1–9), the last two are the place on that floor (section 2.6) |
| Specialization | A worker’s repair area, such as Plumbing or Wi-Fi & IT |
| MVP | Minimum viable product: the features in Sprints 1–2 |
| SP | Story points; here, the story estimate on a 1–10 scale |
| HC/LC, HV/LV | High/low cost and high/low value, used to prioritize stories |

### 1.4 References

| Document | Description |
|---|---|
| `Dormitory_Management_User_Stories.xlsx` | 29 user stories, QA test scenarios, sprint plan and sprint backlog |
| Figma design (SDU DormFix) | Shared UI kit, modals and system states, screens for all roles at Desktop 1440, Tablet 834 and Mobile 390 |

---

## 2. Overall description

### 2.1 Product perspective

SDU DormFix is a new, standalone web application. It replaces informal reporting by phone, paper or messenger. It is responsive, so the same application serves desktop, tablet and mobile browsers.

```mermaid
flowchart LR
    S[Student] -->|reports, confirms, rates| APP[SDU DormFix<br/>web application]
    A[Dormitory administrator] -->|assigns, manages, analyzes| APP
    W[Worker] -->|executes tasks| APP
    APP --> DB[(Database)]
    APP --> FS[(Photo storage)]
    APP -->|confirmation and password reset| MAIL[Email service]
    APP -->|checks SDU ID sign-in| PORTAL[SDU portal<br/>my.sdu.edu.kz]
```

### 2.2 User classes

| Role | Description | Main goals |
|---|---|---|
| Student | Dormitory resident; signs in with an SDU ID or creates an account through self-registration | Report problems, follow progress, confirm and rate repairs |
| Dormitory administrator | Dormitory staff; account created by the system. An administrator sees the requests of all dormitories | Review, prioritize and assign requests; manage workers and students; answer student messages; view and export statistics |
| Worker | Maintenance specialist; account created by an administrator, signs in only with e-mail and password | See assigned tasks, update status, describe completed work and attach a photo of the result |

### 2.3 Operating environment

- Modern browsers: current versions of Chrome, Edge, Firefox and Safari, including mobile Safari and Chrome.
- Layouts at three breakpoints: Desktop 1440 px, Tablet 834 px and Mobile 390 px.
- The client–server architecture, technology stack and hosting are decided by the team and recorded in the repository README.

### 2.4 Design and implementation constraints

- Users authenticate with e-mail and password. Students may also sign in with their SDU ID: DormFix passes the ID and password to the SDU portal and never stores the SDU password. Administrators and workers never use the SDU portal.
- Only students can self-register. Worker accounts are created by administrators, and administrator accounts by the system.
- The interface follows the Figma design system (section 6).
- The interface language is English.
- Development runs in five two-week sprints, from week 6 to week 15.

### 2.5 Assumptions and dependencies

- Each student lives in one dormitory and room and enters them at registration.
- The list of dormitories and specializations is known before launch.
- An e-mail service (SMTP) is available for account confirmation and password reset.
- The SDU portal is reachable for SDU ID sign-in. When it is not, students can still use e-mail and password.
- Week 6 starts on October 19, 2026. All sprint dates depend on this.

### 2.6 Room numbering

Every dormitory has floors 1 to 9, and every floor has the same 29 places. A room number is three digits: the floor, then the place.

| Places on a floor | Kind | Example on floor 1 |
|---|---|---|
| 01–24 | Living room (24 per floor) | 101 … 124 |
| 25–26 | Study room (2 per floor) | 125, 126 |
| 27–28 | Lounge / rest room (2 per floor) | 127, 128 |
| 29 | Kitchen (1 per floor) | 129 |

A student lives only in a living room. A maintenance request may be about any place, including a study room, a lounge or a kitchen. Letters, a wrong length, floor 0 and places 00 or 30–99 are refused, in the form next to the field.
---

## 3. Functional requirements

Each requirement traces back to a user story (US) in the workbook. The acceptance tests are the automated test classes listed in the traceability matrix (section 9); the `USxQATest` sheets of the workbook hold the original test scenarios.

**Priority** comes from the cost/value matrix: High = LC&HV (“Do now”) and Medium = HC&HV (“Do later”).

**General rule for every requirement:** only authorized users may perform an action, a failed or invalid attempt must not change stored data, and the system shows a clear result or explains why an operation could not be completed.


### 3.1 Authentication and accounts


#### FR-AUTH-01 Student Registration

**Source:** US1 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to create an account with my email and password so that I can start using the system.

The system shall create a Student account from full name, email, password, dormitory (A, B, C or D) and room (a living room, section 2.6), and log the student in.

- **Precondition:** Student is on the registration page.
- **Constraints:** Email must be valid and unique; password must have at least 8 characters; self-registration creates only the Student role and accepts only `@sdu.edu.kz` addresses. A password from a list of very common ones is refused, with the message next to the password field. The account is activated when the student opens the confirmation link sent by e-mail (valid for 24 hours); an unconfirmed registration of the same address can be started again.
- **Acceptance tests:** `EmailConfirmationTests`, `DormFixApplicationTests` (registration rules)

#### FR-AUTH-02 Student Login

**Source:** US2 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to log in with my email and password so that I can access my dormitory requests.

The system shall authenticate the student by email and password, start a session and open the student dashboard, and allow the student to log out.

- **Precondition:** A registered student is on the login page.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered.
- **SDU ID:** the student may instead enter the SDU ID and portal password. DormFix checks them on the SDU portal and creates the student’s DormFix account on the first successful sign-in. The portal password is not stored.
- **Attempt limits:** five failed attempts per account and address within 15 minutes, and 30 per address, block further attempts for that period (NFR-SEC-09).
- **Acceptance tests:** `DormFixApplicationTests` (sign-in, limits), `StoryChecksTest`

#### FR-AUTH-03 Administrator Login

**Source:** US3 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a dormitory administrator, I want to log in securely so that I can manage requests and workers.

The system shall authenticate administrator email and password and open the administrator dashboard. Administrator accounts are created by the system, not by self-registration.

- **Precondition:** An administrator account exists and the administrator is on the login page.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered. Administrators cannot sign in through the SDU portal.
- **Acceptance tests:** `StoryChecksTest`

#### FR-AUTH-04 Worker Login

**Source:** US12 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 3

> As a worker, I want to log in securely so that I can access my assigned tasks.

The system shall authenticate worker email and password and open the worker dashboard.

- **Precondition:** Administrator has created the worker account.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered. Workers cannot sign in through the SDU portal.
- **Acceptance tests:** `StoryChecksTest`

#### FR-AUTH-05 Password Reset

**Source:** US27 · **Actor:** All roles · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a user, I want to reset my forgotten password by email so that I can regain access to my account.

The system shall send a one-time reset link to the registered email and let the user set a new password.

- **Precondition:** A registered user is on the Forgot password page.
- **Constraints:** The reset link works once and expires after 30 minutes; the response is the same whether or not the email is registered. Only a hash of the link token is stored, and a successful reset ends all other sessions of the user.
- **SDU ID accounts:** the password of an SDU ID account belongs to the SDU portal. DormFix does not send a link for it; the page explains where to reset it (the SDU portal asks for a CAPTCHA, which DormFix does not pass on).
- **Acceptance tests:** `DormFixApplicationTests` (password reset)

### 3.2 Student profile


#### FR-PROF-01 View and Edit Profile and Room

**Source:** US4 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to view and update my dormitory and room so that my requests always use the correct location.

The system shall display the full name, email, dormitory and room entered at registration and let the student update dormitory and room. The same room rules apply as at registration (section 2.6).

- **Precondition:** Student is logged in.
- **Acceptance tests:** `DormFixApplicationTests` (profile, room rules), `RoomRulesTest`

#### FR-PROF-02 Phone Number and Password

**Source:** Audit follow-up (not a numbered user story) · **Actor:** Student, Worker, Administrator · **Priority:** Medium · **Sprint:** 5

> As a user, I want to give a phone number and change my own password so that the worker can reach me and my account stays safe.

The system shall let a student store an optional phone number, show it to the worker assigned to the student’s request and to administrators, and let any user with an e-mail account change the password after giving the current one.

- **Precondition:** The user is logged in.
- **Constraints:** A phone number has 7–20 characters (digits, spaces, `+`, `(`, `)`, `-`). After a password change the other sessions of the user end and the new password follows the same rules as at registration. SDU ID accounts change their password on the SDU portal. Wrong current passwords count towards the attempt limit.
- **Acceptance tests:** `DormFixApplicationTests` (phone number, change of password)

### 3.3 Maintenance requests (student)


#### FR-REQ-01 Create Maintenance Request

**Source:** US5 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to create a maintenance request so that I can report a problem in my dormitory room or common area.

The system shall save the description, category and the student’s dormitory and room (from the profile) with a unique request ID and status New.

- **Location:** the student may change the room to report a problem somewhere else, such as a study room, a lounge or the kitchen of a floor. The form shows the floor and the kind of room as soon as the three digits are typed.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `DormFixApplicationTests` (request validation), `StoryChecksTest`

#### FR-REQ-02 Choose Problem Category

**Source:** US6 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 2

> As a student, I want to select the type of problem so that the request can be directed to an appropriate specialist.

The system shall offer the available issue categories and store the selected category with the request.

- **Precondition:** Request form is open.
- **Acceptance tests:** `StoryChecksTest`

#### FR-REQ-03 Add Photo to Request

**Source:** US7 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to attach a photo so that the worker can understand the problem better.

The system shall upload an image, display its preview and link it to the correct request.

- **Precondition:** Student is creating a request.
- **Constraints:** JPG, PNG, WEBP or GIF, up to 10 MB each and up to 5 photos per request. The file type is checked from the file content, not from its name (NFR-SEC-07).
- **Acceptance tests:** `DormFixApplicationTests` (photo upload)

#### FR-REQ-04 View Request Status

**Source:** US8 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to see the status of my request so that I know whether the problem is being handled.

The system shall display the current status of each request belonging to the logged-in student.

- **Precondition:** Student has created a request.
- **Acceptance tests:** `StoryChecksTest`, `DormFixApplicationTests` (workflow)

#### FR-REQ-05 View Request History

**Source:** US18 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a student, I want to see my previous requests so that I can review past problems and resolutions.

The system shall list the student’s previous requests with their dates and final statuses.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `StoryChecksTest`

#### FR-REQ-06 Report Same Existing Problem

**Source:** US26 · **Actor:** Student · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 6

> As a student, I want to indicate that I have the same issue as an existing request so that duplicate maintenance requests are avoided.

The system shall link the student to an existing active common-area issue without creating a duplicate request.

- **Precondition:** A matching active common-area issue exists.
- **Decision (open issue 3):** an administrator groups related requests into an *incident*. Students see the open incidents on the dashboard under *Known problems in your dorm* and press *I have this problem too*. The system counts each student once per incident and does not create a new request.
- **Automatic grouping and suggestions:** after a common category (Wi-Fi, heating, electricity, plumbing, cleaning) is chosen, the Create Request form lists the open incidents of the student's dormitory and neighbours' single reports (never naming the neighbour). Joining a single report turns it into an incident and creates no request for the student. A new report of the same category and dormitory joins an open incident; the third report from different students within two days creates an incident without a worker and notifies the administrators. Room-specific categories (furniture, doors, other) are never grouped.
- **Acceptance tests:** `AutoIncidentTest`, `DormFixApplicationTests` (same problem)

### 3.4 Request management (administrator)


#### Clean-up of finished requests

An administrator can delete finished requests (Completed or Confirmed) permanently, so that they are not stored any more: the ticked ones, or all finished before a chosen age. Active requests can never be removed this way. The system shows how many requests will be deleted and asks for confirmation; the comments, notifications and uploaded photos of those requests are deleted too. Acceptance tests: `PurgeTest`.

#### FR-ADM-01 View All Requests

**Source:** US9 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to see all maintenance requests so that I can manage dormitory problems.

The system shall display maintenance requests within the administrator’s authorized dormitory scope.

- **Precondition:** Administrator is logged in.
- **Acceptance tests:** `StoryChecksTest`

#### FR-ADM-02 Set Request Priority

**Source:** US10 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a dormitory administrator, I want to set request priority so that urgent problems are addressed first.

The system shall save one of the supported priority values: Low, Medium, High or Emergency.

- **Precondition:** Administrator is viewing a request.
- **Acceptance tests:** `StoryChecksTest`

#### FR-ADM-03 Assign Worker

**Source:** US13 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to assign a request to the correct worker so that the problem is handled by a suitable specialist.

The system shall assign a New request to an available worker with the relevant specialization.

- **Precondition:** A New request and an available worker exist.
- **Acceptance tests:** `DormFixApplicationTests` (assignment checks), `WorkerReassignTest`

#### FR-ADM-04 Filter Requests

**Source:** US22 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a dormitory administrator, I want to filter requests by category, status, priority or dormitory so that I can quickly find important requests.

The system shall apply selected category, status, priority and dormitory filters to the request list.

- **Precondition:** Several requests exist.
- **Acceptance tests:** UI only: the filters run in the browser, checked by hand (no automated test)

### 3.5 Task execution (worker)


#### FR-WRK-01 View Assigned Tasks

**Source:** US14 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 3

> As a worker, I want to see tasks assigned to me so that I know which problems to solve.

The system shall list only tasks assigned to the logged-in worker with their status and location.

- **Precondition:** Worker is logged in.
- **Acceptance tests:** `StoryChecksTest`, `AgendaTest`

#### FR-WRK-02 View Task Details

**Source:** US15 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to see the full request details so that I know the problem and location.

The system shall display the assigned task’s description, category, location and attached photo.

- **Precondition:** Worker has an assigned task.
- **Acceptance tests:** `StoryChecksTest`, `AgendaTest`

#### FR-WRK-03 Start Work

**Source:** US16 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to mark a task In Progress so that the student knows repair work has started.

The system shall allow the assigned worker to change the status from Assigned to In Progress.

- **Precondition:** An Assigned request belongs to the worker.
- **Acceptance tests:** `DormFixApplicationTests` (workflow), `AgendaTest`

#### FR-WRK-04 Complete Task

**Source:** US17 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to mark a task Completed so that the student can review the repair.

The system shall allow the assigned worker to change an In Progress task to Completed.

- **Precondition:** The request is In Progress.
- **Constraints:** The worker must write a short repair summary and may attach photos of the result. The summary and photos are stored as a comment (FR-WRK-05). The worker can use *Contact student* to jump to the comment box, and sees the student’s phone number when one is given.
- **Acceptance tests:** `DormFixApplicationTests` (completion summary)

#### FR-WRK-05 Add Work Comment

**Source:** US21 · **Actor:** Worker · **Priority:** High · **Sprint:** 3 · **Estimate:** 2

> As a worker, I want to add a work comment so that I can explain what was repaired or replaced.

The system shall store a non-empty work comment with the worker’s identity and timestamp. A comment can carry photos.

- **Precondition:** Worker has access to a task.
- **Acceptance tests:** `DormFixApplicationTests` (completion summary), `ClearChatsTest`

### 3.6 Confirmation and feedback


#### FR-FB-01 Confirm Completed Request

**Source:** US19 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a student, I want to confirm the problem is solved so that the request can be closed.

The system shall allow the request owner to confirm a completed repair and change its status to Confirmed.

- **Precondition:** Worker marked the request Completed.
- **Acceptance tests:** `DormFixApplicationTests` (confirm, send back)

#### FR-FB-02 Rate Completed Work

**Source:** US20 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 2

> As a student, I want to rate completed work so that service quality can be evaluated.

The system shall accept a rating from 1 to 5 for the student’s own Confirmed request, with an optional written comment of up to 500 characters. The comment is shown to the worker and administrators with the request.

- **Precondition:** The student has confirmed the request.
- **Acceptance tests:** `DormFixApplicationTests` (rating and feedback), `WorkerReassignTest`

### 3.7 Notifications


#### FR-NOT-01 Receive Request Updates

**Source:** US23 · **Actor:** Student · **Priority:** Medium · **Sprint:** 3 · **Estimate:** 5

> As a student, I want to receive notifications about status changes so that I do not have to check manually.

The system shall notify the request owner when the request status changes and link the notification to the request.

- **Precondition:** Student has an active request.
- **Acceptance tests:** `StoryChecksTest`, `NoticeTest`

#### FR-NOT-02 Worker Notification

**Source:** US24 · **Actor:** Worker · **Priority:** High · **Sprint:** 3 · **Estimate:** 4

> As a worker, I want to receive notification of a new assigned task so that I can respond quickly.

The system shall notify the assigned worker when a new assignment is saved and link to the task.

- **Precondition:** Administrator assigns a request to a worker.
- **Acceptance tests:** `StoryChecksTest`, `AgendaTest`

### 3.8 User management


#### FR-USR-01 Manage Workers

**Source:** US11 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to create worker accounts with specializations so that requests can be assigned correctly.

The system shall create and update worker accounts (name, email, temporary password, specialization, categories, availability); workers cannot self-register.

- **Availability:** an administrator can mark a worker *not available* (holiday, sick leave). Students no longer see that worker when they book a visit; the administrator can still assign requests by hand.
- **Account:** an administrator can deactivate and reactivate a worker and issue a new temporary password. The worker’s sessions end at once and the request history is kept.

- **Precondition:** Administrator is on Worker Management.
- **Acceptance tests:** `DormFixApplicationTests` (worker management), `ScheduleTest`

#### FR-USR-02 Manage Students

**Source:** US28 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 4 · **Estimate:** 4

> As a dormitory administrator, I want to edit student rooms and deactivate accounts so that resident data stays accurate.

The system shall list student accounts with dormitory, room and request count; update dormitory and room; deactivate or reactivate an account while keeping its request history.

- **Precondition:** Administrator is on the Students page.
- **Acceptance tests:** `DormFixApplicationTests` (student management), `PurgeTest`

### 3.9 Statistics


#### FR-ANL-01 View Statistics

**Source:** US25 · **Actor:** Dormitory Administrator · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 6

> As a dormitory administrator, I want to see maintenance statistics so that I can understand common issues and performance.

The system shall calculate request counts, common issue categories and average repair time from stored request data.

- **Precondition:** Request data exists.
- **Constraints:** The period is 1 to 365 days (default 7). The counts by category and by status each add up to the number of submitted requests, and the average repair time uses resolved requests only.
- **Acceptance tests:** `US25QATest`, `ReportExportTest`, `OverviewTest`

#### FR-ANL-02 Export to CSV

**Source:** Audit follow-up (not a numbered user story) · **Actor:** Dormitory Administrator · **Priority:** Medium · **Sprint:** 5

> As a dormitory administrator, I want to download requests and students as a CSV file so that I can report to the dormitory office in a spreadsheet.

The system shall export the requests of a chosen period (in days) and the student directory as CSV files that open correctly in Excel.

- **Precondition:** The administrator is on *Statistics* (requests) or *Students* (students).
- **Constraints:** UTF-8 with a byte-order mark; one row per request or student; text that a spreadsheet could read as a formula (starting with `=`, `+`, `-` or `@`) is stored as plain text. Only administrators can download.
- **Acceptance tests:** `US25QATest`, `ReportExportTest`, `OverviewTest`

### 3.10 Chat


#### FR-CHAT-01 Chat with Maintenance Team

**Source:** US29 · **Actor:** Student · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 5

> As a student, I want to message the dormitory maintenance team so that I can clarify a request without visiting the office.

The system shall deliver text messages between the student and the dormitory administration, optionally linked to a request, and show unread counts on both sides.

- **Precondition:** Student is logged in.
- **Decision (open issue 6):** each student has one private conversation with the dormitory office. All administrators share one inbox, and the sender sees *Sent* or *Read*. Workers do not take part in the private chat; they use the shared dorm chat together with residents and administrators.
- **Acceptance tests:** `DormFixApplicationTests` (messages), `BlockChatTest`, `ClearChatsTest`, `ModerationTest`

---

#### FR-CHAT-02 Chat moderation

**Source:** Course supervisor request · **Actor:** All roles · **Priority:** Medium · **Sprint:** 5

> As the dormitory office, we want obscene and offensive messages to be stopped before anyone sees them, so that the chats stay respectful.

The system shall check every message written in the dorm chat, in the private chat and in comments on a request. A message that breaks the rules is not saved and not delivered; the author sees *Message not sent: it breaks the chat rules. Please avoid obscene or offensive language.* and keeps the text in the box, so it can be rewritten.

- **Level 1, word filter (always on):** obscene words in Russian, Kazakh and English, also transliterated (*blyat*, *suka*). It sees through stretched letters (*хууууй*), spaces and dots between letters (*х у й*), mask characters (*х\*й*) and look-alike letters or digits (Latin *x*, *y*; *3* for *з*). It checks whole words, so harmless words that merely contain a bad stem (*мандарин*, *педикюр*, *скипидар*) are allowed.
- **Level 2, AI check (optional):** when an Anthropic API key is configured, a small language model (Claude Haiku) also judges messages the word filter let through: insults, threats, hate speech and disguised words. Its answer is one short line, so a check costs a fraction of a tenge. Without a key, or if the service fails, the message is judged by the word filter alone and the chat keeps working.
- **Records for the office:** every refused message is saved with its author, the place (dorm chat, private chat, request comment), the reason and the time. Administrators see them on *Chat moderation* (the latest 100, newest first, with the number of repeat offenders). Other roles cannot read them.
- **Privacy:** the text of a message goes to the AI service only when the AI check is switched on and the word filter has not already refused it.
- **Acceptance tests:** `ProfanityFilterTest` (word filter, false positives), `ModerationTest` (API, AI level with a stand-in, administrator log)


#### FR-STAT-02 Statistics page

Besides the period statistics, the Statistics page shows the figures formerly on the dashboard (total, active and awaiting requests, satisfaction), counted live from the database. Acceptance tests: `OverviewTest`.

#### FR-STAT-03 Excel report

An administrator can download the report for the last N days as an Excel workbook with a Summary sheet (key figures, requests by status and category), a Requests sheet (one formatted row per request, header filters, frozen header, coloured statuses) and a Workers sheet. Text from users is always stored as plain text, never as a formula. Acceptance tests: `ReportExportTest`.

#### FR-SCHED-01 Team schedule

Administrators see for every worker whether they are busy or free now, the booked/free hours of the next 7 days, the time until the next visit and the next free hour. They can block free hours of a day (sick day, training) and release them again; booked hours are never changed by blocking and are reported back so the visit can be moved on the request page. Blocked hours are not offered to students and cannot be booked by anybody. Notifications can be deleted one by one or all at once by their owner, campus notices are listed above request updates. Acceptance tests: `ScheduleTest`.

#### FR-SCHED-02 Worker's own schedule

A worker has a "My Schedule" page with Today (timeline), Week and Month views and day-by-day navigation. Each visit shows the time (start and end), the address as dorm, floor and room (with the room type), the title, description, category, status (assigned, in progress, completed, confirmed), priority, the student who reported it with their phone, the student's comments and the incident code if any; the visit in progress is highlighted. Assigned tasks without a time are listed separately. The page refreshes on its own every 30 seconds, so a time change or reassignment by an administrator appears without reloading; the worker is notified ("Visit rescheduled", "New task assigned", "Task reassigned", "Visit cancelled") and receives one reminder during the hour before each visit. From a visit that has not started the worker can start it ("Start visit") or say "Can't come" with a reason, which is added to the comments and sent to the student and the administrators (the assignment stays until the office changes it). The visits can be downloaded as an iCalendar file (.ics, one event per visit with a 30-minute reminder) for Google Calendar or Outlook. A cancelled request is deleted, so it disappears from the schedule and the worker is told. Only the worker's own visits are returned; periods over 62 days are refused. Acceptance tests: `AgendaTest`. The student directory (Students page) is exported as a formatted Excel sheet; the CSV endpoint remains.

#### FR-ASSIGN-02 Worker choice, replacement and ratings

The worker list for a request contains only workers who handle its category; for "Other" every worker is offered and the general-purpose handyman is listed first. An administrator can replace the worker of an unfinished request (a task already in progress goes back to Assigned; the old worker is notified). A student's rating is stored as a permanent record for the worker who is assigned at the moment of confirmation, so it counts for the worker who actually did the job, and deleting a finished request (only Completed or Confirmed ones can be deleted) never changes any rating. Acceptance tests: `WorkerReassignTest`.

#### FR-CHAT-04 Clean-up of chats

Chats must not grow without limit. Administrators can delete chosen messages, or all messages, of a block chat, of one private conversation and of the moderation log; deleting everything always asks for confirmation and cannot be undone. An author can delete their own message in a block chat. An administrator can delete a comment on a request (not a status step). Students and workers cannot delete other people's messages or clear a chat. Acceptance tests: `ClearChatsTest`.

#### FR-CHAT-03 Block chats and moving

Each dormitory block (A, B, C, D) has its own chat. A student sees and writes only in the chat of the block they live in; workers and administrators can open any block. A student states their gender at registration; women can choose blocks A and B, men blocks C and D. A student cannot change the room directly: they send a *room change request* (only blocks meant for their gender can be chosen), and the dormitory office approves or declines it. After approval the room, and so the block chat, changes and the student gets a notification. Acceptance tests: `BlockChatTest`.

---

## 4. Request lifecycle

Every request has exactly one status at a time. Only the transitions below are allowed. Each transition is stored in the request’s history with the actor and a timestamp, and it triggers a notification to the student (FR-NOT-01).

```mermaid
stateDiagram-v2
    [*] --> New: Student submits request
    New --> Assigned: Administrator assigns worker
    Assigned --> InProgress: Worker starts work
    InProgress --> Completed: Worker marks completed
    Completed --> Confirmed: Student confirms repair
    Completed --> InProgress: Student - still needs work
    Confirmed --> [*]
```

| From | To | Actor | Requirement |
|---|---|---|---|
| — | New | Student | FR-REQ-01 |
| New | Assigned | Administrator | FR-ADM-03 |
| Assigned | In Progress | Assigned worker | FR-WRK-03 |
| In Progress | Completed | Assigned worker | FR-WRK-04 |
| Completed | Confirmed | Request owner | FR-FB-01 |
| Completed | In Progress | Request owner (“Still needs work”) | FR-FB-01 |

A student who books a visit with an available worker creates the request directly in the status Assigned. The “Still needs work” path comes from the Figma *Confirm completion* modal and is covered by an automated test (`DormFixApplicationTests`). Each status in the history carries its date, which the student sees on the progress timeline.

**Priority levels:** Low, Medium, High, Urgent (FR-ADM-02).

**Categories:** Plumbing, Electricity, Wi-Fi, Furniture, Heating, Cleaning, Doors & locks and Other.

---

## 5. Non-functional requirements

### 5.1 Security

| ID | Requirement |
|---|---|
| NFR-SEC-01 | Passwords are stored only as salted hashes (for example bcrypt or Argon2), never in plain text or in logs. |
| NFR-SEC-02 | All traffic uses HTTPS. |
| NFR-SEC-03 | Every API endpoint checks the user’s role and ownership on the server; hiding an element in the UI is not enough. |
| NFR-SEC-04 | Login and password-reset errors do not reveal whether an email is registered. |
| NFR-SEC-05 | Password-reset links work once and expire after 30 minutes. |
| NFR-SEC-06 | Deactivated accounts cannot log in. Their data and request history are kept. |
| NFR-SEC-07 | Uploaded files are accepted only as JPG, PNG, WEBP or GIF (checked by file content), up to 10 MB each. Uploaded files are served so that a browser never runs them as a page. |
| NFR-SEC-08 | Passwords have at least 8 characters and are not on a list of common passwords. Reset and confirmation links are stored only as hashes. |
| NFR-SEC-09 | Sign-in is limited to five failed attempts per account and address in 15 minutes and 30 per address; e-mails for reset and confirmation are limited per address and per hour. |
| NFR-SEC-10 | A password change, a reset, a deactivation and a new temporary password end the user’s earlier sessions. |
| NFR-SEC-11 | The web server sends Content-Security-Policy, X-Frame-Options, X-Content-Type-Options, Referrer-Policy and Permissions-Policy headers, and HSTS over HTTPS. |

### 5.2 Performance

| ID | Requirement |
|---|---|
| NFR-PERF-01 | Lists and dashboards load in under 2 s for up to 1,000 requests. |
| NFR-PERF-02 | A status-change notification appears within 1 minute. |
| NFR-PERF-03 | Lists are paginated at 10 items per page. |

### 5.3 Usability and accessibility

| ID | Requirement |
|---|---|
| NFR-UX-01 | Every screen works at Desktop 1440, Tablet 834 and Mobile 390 without horizontal scrolling. |
| NFR-UX-02 | Every list has loading, empty and error states, as defined in the Figma *Modals & system states* frame. |
| NFR-UX-03 | Form errors appear next to the field they refer to. |
| NFR-UX-04 | Text contrast meets WCAG 2.1 AA. |
| NFR-UX-05 | Status and priority are shown with text labels, not with color alone. |
| NFR-UX-06 | The user can choose a light or dark theme, or follow the device setting. Both themes keep the contrast of NFR-UX-04. |
| NFR-UX-07 | On a phone, tables turn into cards with a label above each value. |

### 5.4 Reliability and maintainability

| ID | Requirement |
|---|---|
| NFR-REL-01 | A failed operation leaves stored data unchanged. |
| NFR-REL-02 | Status transitions and role permissions are covered by automated tests (backend integration tests and frontend unit and component tests). |
| NFR-REL-03 | Every change reaches `main` through a reviewed pull request with passing CI. |
| NFR-REL-04 | The database can be seeded with demo data using one command. |
| NFR-REL-05 | Continuous integration runs the backend tests, the frontend tests and build, and the Docker image build on every pull request and on `main`. |
| NFR-REL-06 | A new version starts on an existing PostgreSQL database: new columns have defaults and old rows keep working. |

---

## 6. User interface requirements

The UI follows the Figma *Shared UI kit*.

| Token | Value |
|---|---|
| Primary (actions) | `#173D7A` |
| Text | `#17243B` |
| Canvas | `#F4F6FA` |
| Border | `#E2E7EF` |
| Font | Inter |
| Type scale | Page heading 28 · Section heading 18 · Body 14 (150% line height) · Control label 13 semibold · Metadata 11 |
| Spacing | 4 · 8 · 12 · 16 · 24 · 32 · 40 px (8 px rhythm) |
| Radius | Cards 12 px · Modals 16 px · Controls 8 px · Chips pill |
| Icons | 18–22 px, 1.7 px stroke |

### 6.1 Screens

| Role | Screens |
|---|---|
| All roles | Login (Student / Worker / Administrator tabs), Sign-up *(to be designed)*, Forgot password *(to be designed)* |
| Student | Dashboard, Create Request, My Requests, Request Details, Notifications, Profile, Chat |
| Worker | Dashboard, Assigned Tasks, Task Details |
| Administrator | Dashboard, All Requests, Workers, Students, Incidents, Statistics, Chat moderation |
| Modals | Assign worker & priority, Group reports into incident, Confirm completion, Rate your service, Mark task completed, Edit student account |
| System states | Loading, Empty, Request validation, Connection error, Sign-in error |

---

## 7. Data requirements

```mermaid
erDiagram
    USER ||--o{ REQUEST : creates
    USER ||--o{ REQUEST : "is assigned"
    DORMITORY ||--o{ ROOM : has
    ROOM ||--o{ USER : "houses (students)"
    ROOM ||--o{ REQUEST : "located in"
    CATEGORY ||--o{ REQUEST : classifies
    REQUEST ||--o{ PHOTO : has
    REQUEST ||--o{ STATUS_HISTORY : logs
    REQUEST ||--o{ COMMENT : has
    REQUEST ||--o| RATING : receives
    INCIDENT ||--o{ REQUEST : groups
    USER ||--o{ NOTIFICATION : receives
    USER ||--o{ MESSAGE : sends
```

| Entity | Key attributes |
|---|---|
| User | id, full name, email (unique), password hash, role (Student / Worker / Administrator), SDU ID flag, dormitory and room and phone (students), specialization, categories and availability (workers), active flag, session version |
| Dormitory / Room | id, name / number or shared-area name |
| Request | id, title, description, category, room, priority, status, author, assigned worker, visit date and hour, incident, rating and rating comment, created, updated and completed timestamps |
| Photo | id, request, uploader, file reference, kind (problem / result) |
| StatusHistory | request, from status, to status (dated step of the timeline), actor, comment, timestamp |
| Comment | request, author, text, timestamp |
| Rating | request, score 1–5, optional feedback |
| Incident | id, title, shared location, assigned specialist |
| IncidentReport | incident, student (one row per student), timestamp |
| Notification | user, request, text, read flag, timestamp |
| Message | sender, recipient or conversation, optional request, text, read flag, timestamp (private chat between a student and the office; the dorm chat is stored separately) |
| PasswordResetToken | user, token hash, expiry, used flag |
| EmailVerificationToken | user, token hash, expiry, used flag |
| RoomChangeRequest | student, from and to block and room, status (pending, approved, declined, withdrawn), timestamps |
| ModerationEvent | user, place (dorm chat / private chat / request comment), refused text, reason (word filter / AI category), timestamp |

---

## 8. Release plan

| Sprint | Weeks | Dates | Goal | Stories | SP |
|---|---|---|---|---|---|
| 1 | 6–7 | Oct 5 – Oct 18, 2026 | Registration, login, profile and request creation; shared UI kit | US1, US2, US3, US4, US5, US6, US7, US8 | 26 |
| 2 | 8–9 | Oct 19 – Nov 1, 2026 | Full repair path New → Completed; workers; assignment (MVP) | US9, US10, US11, US12, US13, US14, US15, US16, US17 | 26 |
| 3 | 10–11 | Nov 2 – Nov 15, 2026 | Notifications, confirmation, rating, filters, history, password reset | US18, US19, US20, US21, US22, US23, US24, US27 | 25 |
| 4 | 12–13 | Nov 16 – Nov 29 , 2026 | Statistics, incidents, student management, chat; responsive pass | US25, US26, US28, US29 | 21 |
| 5 | 14–15 | Nov 30 – Dec 13, 2026 | Testing, bug fixing, audit follow-up (security, worker management, CSV export), deployment, final defense | — | — |
| **Total** | | | | **29** | **98** |

The detailed tasks for each sprint are on the *Sprint Plan* and *Sprint Backlog* sheets of the workbook.

---

## 9. Traceability matrix

| US | User story | Requirement | Actor | Figma screen | Sprint | QA test |
|---|---|---|---|---|---|---|
| US1 | Student Registration | FR-AUTH-01 | Student | Sign-up · Login | 1 | `EmailConfirmationTests`, `DormFixApplicationTests` (registration rules) |
| US2 | Student Login | FR-AUTH-02 | Student | Login – Student tab · Sign-in error state | 1 | `DormFixApplicationTests` (sign-in, limits), `StoryChecksTest` |
| US3 | Administrator Login | FR-AUTH-03 | Dormitory Administrator | Login – Administrator tab | 1 | `StoryChecksTest` |
| US4 | View and Edit Profile and Room | FR-PROF-01 | Student | Student · Profile | 1 | `DormFixApplicationTests` (profile, room rules), `RoomRulesTest` |
| US5 | Create Maintenance Request | FR-REQ-01 | Student | Student · Create Request · Request validation state | 1 | `DormFixApplicationTests` (request validation), `StoryChecksTest` |
| US6 | Choose Problem Category | FR-REQ-02 | Student | Student · Create Request | 1 | `StoryChecksTest` |
| US7 | Add Photo to Request | FR-REQ-03 | Student | Student · Create Request | 1 | `DormFixApplicationTests` (photo upload) |
| US8 | View Request Status | FR-REQ-04 | Student | Student · Dashboard · My Requests · Request Details | 1 | `StoryChecksTest`, `DormFixApplicationTests` (workflow) |
| US9 | View All Requests | FR-ADM-01 | Dormitory Administrator | Administrator · Dashboard · All Requests | 2 | `StoryChecksTest` |
| US10 | Set Request Priority | FR-ADM-02 | Dormitory Administrator | Assign worker & priority modal | 2 | `StoryChecksTest` |
| US11 | Manage Workers | FR-USR-01 | Dormitory Administrator | Administrator · Workers | 2 | `DormFixApplicationTests` (worker management), `ScheduleTest` |
| US12 | Worker Login | FR-AUTH-04 | Worker | Login – Worker tab | 2 | `StoryChecksTest` |
| US13 | Assign Worker | FR-ADM-03 | Dormitory Administrator | Assign worker & priority modal | 2 | `DormFixApplicationTests` (assignment checks), `WorkerReassignTest` |
| US14 | View Assigned Tasks | FR-WRK-01 | Worker | Worker · Dashboard · Assigned Tasks | 2 | `StoryChecksTest`, `AgendaTest` |
| US15 | View Task Details | FR-WRK-02 | Worker | Worker · Task Details | 2 | `StoryChecksTest`, `AgendaTest` |
| US16 | Start Work | FR-WRK-03 | Worker | Worker · Task Details | 2 | `DormFixApplicationTests` (workflow), `AgendaTest` |
| US17 | Complete Task | FR-WRK-04 | Worker | Mark task completed modal | 2 | `DormFixApplicationTests` (completion summary) |
| US18 | View Request History | FR-REQ-05 | Student | Student · My Requests | 3 | `StoryChecksTest` |
| US19 | Confirm Completed Request | FR-FB-01 | Student | Confirm completion modal | 3 | `DormFixApplicationTests` (confirm, send back) |
| US20 | Rate Completed Work | FR-FB-02 | Student | Rate your service modal | 3 | `DormFixApplicationTests` (rating and feedback), `WorkerReassignTest` |
| US21 | Add Work Comment | FR-WRK-05 | Worker | Worker · Task Details · Mark task completed (repair summary) | 3 | `DormFixApplicationTests` (completion summary), `ClearChatsTest` |
| US22 | Filter Requests | FR-ADM-04 | Dormitory Administrator | Administrator · All Requests (filters) | 3 | UI only: the filters run in the browser, checked by hand (no automated test) |
| US23 | Receive Request Updates | FR-NOT-01 | Student | Student · Notifications | 3 | `StoryChecksTest`, `NoticeTest` |
| US24 | Worker Notification | FR-NOT-02 | Worker | Worker · Dashboard (badge) | 3 | `StoryChecksTest`, `AgendaTest` |
| US25 | View Statistics | FR-ANL-01 | Dormitory Administrator | Administrator · Statistics · Dashboard | 4 | `US25QATest`, `ReportExportTest`, `OverviewTest` |
| US26 | Report Same Existing Problem | FR-REQ-06 | Student | Administrator · Incidents · Group reports into incident modal | 4 | `AutoIncidentTest`, `DormFixApplicationTests` (same problem) |
| US27 | Password Reset | FR-AUTH-05 | All roles | Login · Forgot password | 3 | `DormFixApplicationTests` (password reset) |
| US28 | Manage Students | FR-USR-02 | Dormitory Administrator | Administrator · Students · Edit student account modal | 4 | `DormFixApplicationTests` (student management), `PurgeTest` |
| US29 | Chat with Maintenance Team | FR-CHAT-01 | Student | Student · Chat | 4 | `DormFixApplicationTests` (messages), `BlockChatTest`, `ClearChatsTest`, `ModerationTest` |
| — | Phone number and password | FR-PROF-02 | All roles | Student · Profile | 5 | `DormFixApplicationTests` |
| — | Export to CSV | FR-ANL-02 | Dormitory Administrator | Administrator · Statistics · Students | 5 | `US25QATest`, `ReportExportTest` |

---

## 10. Open issues

| # | Issue | Impact | Status |
|---|---|---|---|
| 1 | Figma has no Sign-up screen. | FR-AUTH-01 | **Closed.** The login page has a *Create account* mode with e-mail confirmation, and *Continue with SDU account* signs students in through the SDU portal. |
| 2 | Figma has no Forgot password screen. | FR-AUTH-05 | **Closed.** The screen follows the login design; SDU ID accounts are pointed to the SDU portal. |
| 3 | Incidents are grouped by the administrator in Figma, but US26 describes a student marking “I have this problem too”. | FR-REQ-06 | **Closed.** Both are kept: the administrator groups requests, and students press *I have the same problem* on an open incident (see FR-REQ-06: *I have this problem too*). |
| 4 | “Still needs work” (Completed → In Progress) has no test scenario. | Section 4 | **Closed.** Covered by an automated test. |
| 5 | Worker notifications have no dedicated screen. | FR-NOT-02 | **Closed.** A badge on the Worker Dashboard and the Notifications page. |
| 6 | Chat participants on the staff side are not defined. | FR-CHAT-01 | **Closed.** Administrators answer the private chat; workers use the shared dorm chat only. |
| 7 | The technology stack and hosting are not recorded. | Section 2.3 | **Closed.** Recorded in the README: Java 17, Spring Boot 3, PostgreSQL, React 18 with Vite, Docker Compose. |
| 8 | The SDU portal protects its password reset with a CAPTCHA, so DormFix cannot reset an SDU ID password for the student. | FR-AUTH-05 | **Open.** Needs an agreement with SDU IT (an official API or an OAuth sign-in). Until then DormFix links to the portal. |
| 9 | Real e-mail delivery depends on the SMTP account the team configures. | FR-AUTH-01, FR-AUTH-05 | **Open.** To be confirmed on the deployed environment in Sprint 5. |
| 10 | Deployment and the final test run are planned for Sprint 5. | Section 8 | **Open.** |
| 11 | The AI level of chat moderation needs an Anthropic API key and sends message text to an external service. | FR-CHAT-02 | **Open.** The key is added on the deployed environment; the team and the dormitory office should agree that message texts may be sent to the service. Without a key the word filter works alone. |

---

## Revision history

| Version | Date | Changes |
|---|---|---|
| 1.0 | 2026-10-21 | First version, based on 29 user stories, the Figma design and the sprint plan |
| 1.1 | 2026-11-12 | Brought in line with the implemented system: SDU ID sign-in, e-mail confirmation, sign-in limits and security headers, 10 MB photos (JPG, PNG, WEBP, GIF), worker completion summary and photo, rating comment, worker availability and account management, phone number and password change, CSV export, private chat rules, the US26 approach, light and dark themes. Closed open issues 1–7 and added 8–10. |
| 1.2 | 2026-11-12 | Room numbering (section 2.6) with validation in every form and on the server; dormitories A, B, C and D. Consistency rules found by the bug audit: only students create requests; an administrator can assign only a worker who handles the category and has an active account, and cannot give a finished repair to a worker again; a status override cannot create a request without a worker in progress or a confirmed repair without a rating; incidents take only open reports. |
| 1.3 | 2026-12-10 | Clean-up of chats: administrators can delete chosen messages or empty a block chat, a private conversation or the moderation log (with confirmation); authors delete their own block-chat messages; administrators delete request comments. Campus notices reach students and workers as notifications and stay in a list on the Notifications page. One chat per dormitory block replaces the shared dorm chat (students see only their own block); women live in blocks A and B and men in C and D, chosen at registration; moving to another room is a request that the office approves; the latest campus notice is shown at the top of the dashboard; a searchable request picker in the private chat. Usability: lists show 10 items per page; photos in the comment form and in comments are shown above the text; welcome card and *How it works* page for every role, menu tooltips, page titles, urgency hints and a list of missing fields on the request form. Deleting finished requests for good (administrator clean-up, photos removed with them). Chat moderation (FR-CHAT-02): a word filter and an optional AI check for the dorm chat, the private chat and request comments, with a log of refused messages for administrators. Added open issue 11. |
