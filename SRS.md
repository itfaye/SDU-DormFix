# Software Requirements Specification
## SDU DormFix — Dormitory Maintenance Management System

| | |
|---|---|
| **Version** | 1.0 |
| **Date** | October 21, 2026 |
| **Status** | Draft for review |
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

**Out of scope for version 1.0:** login with SDU ID or the my.sdu.edu.kz portal, native mobile apps, integration with university systems, and payments.

### 1.3 Definitions

| Term | Meaning |
|---|---|
| Request | A maintenance report created by a student |
| Task | A request as seen by the worker assigned to it |
| Incident | A group of requests with the same cause and location |
| Dormitory | A dorm building (Dorm A, B, C) |
| Room | A room number or shared area inside a dormitory |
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
    APP -->|password reset| MAIL[Email service]
```

### 2.2 User classes

| Role | Description | Main goals |
|---|---|---|
| Student | Dormitory resident; creates an account through self-registration | Report problems, follow progress, confirm and rate repairs |
| Dormitory administrator | Dormitory staff; account created by the system | Review, prioritize and assign requests; manage workers and students; view statistics |
| Worker | Maintenance specialist; account created by an administrator | See assigned tasks, update status, document completed work |

### 2.3 Operating environment

- Modern browsers: current versions of Chrome, Edge, Firefox and Safari, including mobile Safari and Chrome.
- Layouts at three breakpoints: Desktop 1440 px, Tablet 834 px and Mobile 390 px.
- The client–server architecture, technology stack and hosting are decided by the team and recorded in the repository README.

### 2.4 Design and implementation constraints

- Users authenticate with email and password. SDU ID login is out of scope for version 1.0.
- Only students can self-register. Worker accounts are created by administrators, and administrator accounts by the system.
- The interface follows the Figma design system (section 6).
- The interface language is English.
- Development runs in five two-week sprints, from week 6 to week 15.

### 2.5 Assumptions and dependencies

- Each student lives in one dormitory and room and enters them at registration.
- The list of dormitories and specializations is known before launch.
- An email service is available for password reset.
- Week 6 starts on October 19, 2026. All sprint dates depend on this.

---

## 3. Functional requirements

Each requirement traces back to a user story (US) in the workbook. The acceptance tests for a requirement are the scenarios on the matching `USxQATest` sheet.

**Priority** comes from the cost/value matrix: High = LC&HV (“Do now”) and Medium = HC&HV (“Do later”).

**General rule for every requirement:** only authorized users may perform an action, a failed or invalid attempt must not change stored data, and the system shows a clear result or explains why an operation could not be completed.


### 3.1 Authentication and accounts


#### FR-AUTH-01 Student Registration

**Source:** US1 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to create an account with my email and password so that I can start using the system.

The system shall create a Student account from full name, email, password, dormitory and room, and log the student in.

- **Precondition:** Student is on the registration page.
- **Constraints:** Email must be valid and unique; password must have at least 8 characters; self-registration creates only the Student role. SDU ID login is out of scope for this version.
- **Acceptance tests:** `US1QATest`

#### FR-AUTH-02 Student Login

**Source:** US2 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to log in with my email and password so that I can access my dormitory requests.

The system shall authenticate the student by email and password, start a session and open the student dashboard, and allow the student to log out.

- **Precondition:** A registered student is on the login page.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered. SDU ID login is out of scope for this version.
- **Acceptance tests:** `US2QATest`

#### FR-AUTH-03 Administrator Login

**Source:** US3 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a dormitory administrator, I want to log in securely so that I can manage requests and workers.

The system shall authenticate administrator email and password and open the administrator dashboard. Administrator accounts are created by the system, not by self-registration.

- **Precondition:** An administrator account exists and the administrator is on the login page.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered. SDU ID login is out of scope for this version.
- **Acceptance tests:** `US3QATest`

#### FR-AUTH-04 Worker Login

**Source:** US12 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 3

> As a worker, I want to log in securely so that I can access my assigned tasks.

The system shall authenticate worker email and password and open the worker dashboard.

- **Precondition:** Administrator has created the worker account.
- **Constraints:** Passwords are stored only as secure hashes; error messages must not reveal whether an email is registered. SDU ID login is out of scope for this version.
- **Acceptance tests:** `US12QATest`

#### FR-AUTH-05 Password Reset

**Source:** US27 · **Actor:** All roles · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a user, I want to reset my forgotten password by email so that I can regain access to my account.

The system shall send a one-time reset link to the registered email and let the user set a new password.

- **Precondition:** A registered user is on the Forgot password page.
- **Constraints:** The reset link works once and expires after 30 minutes; the response is the same whether or not the email is registered.
- **Acceptance tests:** `US27QATest`

### 3.2 Student profile


#### FR-PROF-01 View and Edit Profile and Room

**Source:** US4 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to view and update my dormitory and room so that my requests always use the correct location.

The system shall display the full name, email, dormitory and room entered at registration and let the student update dormitory and room.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `US4QATest`

### 3.3 Maintenance requests (student)


#### FR-REQ-01 Create Maintenance Request

**Source:** US5 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 4

> As a student, I want to create a maintenance request so that I can report a problem in my dormitory room or common area.

The system shall save the description, category and the student’s dormitory and room (from the profile) with a unique request ID and status New.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `US5QATest`

#### FR-REQ-02 Choose Problem Category

**Source:** US6 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 2

> As a student, I want to select the type of problem so that the request can be directed to an appropriate specialist.

The system shall offer the available issue categories and store the selected category with the request.

- **Precondition:** Request form is open.
- **Acceptance tests:** `US6QATest`

#### FR-REQ-03 Add Photo to Request

**Source:** US7 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to attach a photo so that the worker can understand the problem better.

The system shall upload an image, display its preview and link it to the correct request.

- **Precondition:** Student is creating a request.
- **Acceptance tests:** `US7QATest`

#### FR-REQ-04 View Request Status

**Source:** US8 · **Actor:** Student · **Priority:** High · **Sprint:** 1 · **Estimate:** 3

> As a student, I want to see the status of my request so that I know whether the problem is being handled.

The system shall display the current status of each request belonging to the logged-in student.

- **Precondition:** Student has created a request.
- **Acceptance tests:** `US8QATest`

#### FR-REQ-05 View Request History

**Source:** US18 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a student, I want to see my previous requests so that I can review past problems and resolutions.

The system shall list the student’s previous requests with their dates and final statuses.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `US18QATest`

#### FR-REQ-06 Report Same Existing Problem

**Source:** US26 · **Actor:** Student · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 6

> As a student, I want to indicate that I have the same issue as an existing request so that duplicate maintenance requests are avoided.

The system shall link the student to an existing active common-area issue without creating a duplicate request.

- **Precondition:** A matching active common-area issue exists.
- **Acceptance tests:** `US26QATest`

### 3.4 Request management (administrator)


#### FR-ADM-01 View All Requests

**Source:** US9 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to see all maintenance requests so that I can manage dormitory problems.

The system shall display maintenance requests within the administrator’s authorized dormitory scope.

- **Precondition:** Administrator is logged in.
- **Acceptance tests:** `US9QATest`

#### FR-ADM-02 Set Request Priority

**Source:** US10 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a dormitory administrator, I want to set request priority so that urgent problems are addressed first.

The system shall save one of the supported priority values: Low, Medium, High or Emergency.

- **Precondition:** Administrator is viewing a request.
- **Acceptance tests:** `US10QATest`

#### FR-ADM-03 Assign Worker

**Source:** US13 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to assign a request to the correct worker so that the problem is handled by a suitable specialist.

The system shall assign a New request to an available worker with the relevant specialization.

- **Precondition:** A New request and an available worker exist.
- **Acceptance tests:** `US13QATest`

#### FR-ADM-04 Filter Requests

**Source:** US22 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a dormitory administrator, I want to filter requests by category, status, priority or dormitory so that I can quickly find important requests.

The system shall apply selected category, status, priority and dormitory filters to the request list.

- **Precondition:** Several requests exist.
- **Acceptance tests:** `US22QATest`

### 3.5 Task execution (worker)


#### FR-WRK-01 View Assigned Tasks

**Source:** US14 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 3

> As a worker, I want to see tasks assigned to me so that I know which problems to solve.

The system shall list only tasks assigned to the logged-in worker with their status and location.

- **Precondition:** Worker is logged in.
- **Acceptance tests:** `US14QATest`

#### FR-WRK-02 View Task Details

**Source:** US15 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to see the full request details so that I know the problem and location.

The system shall display the assigned task’s description, category, location and attached photo.

- **Precondition:** Worker has an assigned task.
- **Acceptance tests:** `US15QATest`

#### FR-WRK-03 Start Work

**Source:** US16 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to mark a task In Progress so that the student knows repair work has started.

The system shall allow the assigned worker to change the status from Assigned to In Progress.

- **Precondition:** An Assigned request belongs to the worker.
- **Acceptance tests:** `US16QATest`

#### FR-WRK-04 Complete Task

**Source:** US17 · **Actor:** Worker · **Priority:** High · **Sprint:** 2 · **Estimate:** 2

> As a worker, I want to mark a task Completed so that the student can review the repair.

The system shall allow the assigned worker to change an In Progress task to Completed.

- **Precondition:** The request is In Progress.
- **Acceptance tests:** `US17QATest`

#### FR-WRK-05 Add Work Comment

**Source:** US21 · **Actor:** Worker · **Priority:** High · **Sprint:** 3 · **Estimate:** 2

> As a worker, I want to add a work comment so that I can explain what was repaired or replaced.

The system shall store a non-empty work comment with the worker’s identity and timestamp.

- **Precondition:** Worker has access to a task.
- **Acceptance tests:** `US21QATest`

### 3.6 Confirmation and feedback


#### FR-FB-01 Confirm Completed Request

**Source:** US19 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 3

> As a student, I want to confirm the problem is solved so that the request can be closed.

The system shall allow the request owner to confirm a completed repair and change its status to Confirmed.

- **Precondition:** Worker marked the request Completed.
- **Acceptance tests:** `US19QATest`

#### FR-FB-02 Rate Completed Work

**Source:** US20 · **Actor:** Student · **Priority:** High · **Sprint:** 3 · **Estimate:** 2

> As a student, I want to rate completed work so that service quality can be evaluated.

The system shall accept a rating from 1 to 5 for the student’s own Confirmed request.

- **Precondition:** The student has confirmed the request.
- **Acceptance tests:** `US20QATest`

### 3.7 Notifications


#### FR-NOT-01 Receive Request Updates

**Source:** US23 · **Actor:** Student · **Priority:** Medium · **Sprint:** 3 · **Estimate:** 5

> As a student, I want to receive notifications about status changes so that I do not have to check manually.

The system shall notify the request owner when the request status changes and link the notification to the request.

- **Precondition:** Student has an active request.
- **Acceptance tests:** `US23QATest`

#### FR-NOT-02 Worker Notification

**Source:** US24 · **Actor:** Worker · **Priority:** High · **Sprint:** 3 · **Estimate:** 4

> As a worker, I want to receive notification of a new assigned task so that I can respond quickly.

The system shall notify the assigned worker when a new assignment is saved and link to the task.

- **Precondition:** Administrator assigns a request to a worker.
- **Acceptance tests:** `US24QATest`

### 3.8 User management


#### FR-USR-01 Manage Workers

**Source:** US11 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 2 · **Estimate:** 4

> As a dormitory administrator, I want to create worker accounts with specializations so that requests can be assigned correctly.

The system shall create and update worker accounts (name, email, temporary password, specialization, availability); workers cannot self-register.

- **Precondition:** Administrator is on Worker Management.
- **Acceptance tests:** `US11QATest`

#### FR-USR-02 Manage Students

**Source:** US28 · **Actor:** Dormitory Administrator · **Priority:** High · **Sprint:** 4 · **Estimate:** 4

> As a dormitory administrator, I want to edit student rooms and deactivate accounts so that resident data stays accurate.

The system shall list student accounts with dormitory, room and request count; update dormitory and room; deactivate or reactivate an account while keeping its request history.

- **Precondition:** Administrator is on the Students page.
- **Acceptance tests:** `US28QATest`

### 3.9 Statistics


#### FR-ANL-01 View Statistics

**Source:** US25 · **Actor:** Dormitory Administrator · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 6

> As a dormitory administrator, I want to see maintenance statistics so that I can understand common issues and performance.

The system shall calculate request counts, common issue categories and average repair time from stored request data.

- **Precondition:** Request data exists.
- **Acceptance tests:** `US25QATest`

### 3.10 Chat


#### FR-CHAT-01 Chat with Maintenance Team

**Source:** US29 · **Actor:** Student · **Priority:** Medium · **Sprint:** 4 · **Estimate:** 5

> As a student, I want to message the dormitory maintenance team so that I can clarify a request without visiting the office.

The system shall deliver text messages between the student and the dormitory administration, optionally linked to a request, and show unread counts on both sides.

- **Precondition:** Student is logged in.
- **Acceptance tests:** `US29QATest`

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

The “Still needs work” path comes from the Figma *Confirm completion* modal. It is not yet covered by a test scenario (see section 10).

**Priority levels:** Low, Medium, High, Emergency (FR-ADM-02).

**Categories:** at least Plumbing, Electricity, Internet / Wi-Fi and Other. The Figma screens also show Heating and Furniture.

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
| NFR-SEC-07 | Uploaded files are accepted only as JPG or PNG, up to 5 MB each. |

### 5.2 Performance

| ID | Requirement |
|---|---|
| NFR-PERF-01 | Lists and dashboards load in under 2 s for up to 1,000 requests. |
| NFR-PERF-02 | A status-change notification appears within 1 minute. |
| NFR-PERF-03 | Lists are paginated at 20 items per page. |

### 5.3 Usability and accessibility

| ID | Requirement |
|---|---|
| NFR-UX-01 | Every screen works at Desktop 1440, Tablet 834 and Mobile 390 without horizontal scrolling. |
| NFR-UX-02 | Every list has loading, empty and error states, as defined in the Figma *Modals & system states* frame. |
| NFR-UX-03 | Form errors appear next to the field they refer to. |
| NFR-UX-04 | Text contrast meets WCAG 2.1 AA. |
| NFR-UX-05 | Status and priority are shown with text labels, not with color alone. |

### 5.4 Reliability and maintainability

| ID | Requirement |
|---|---|
| NFR-REL-01 | A failed operation leaves stored data unchanged. |
| NFR-REL-02 | Status transitions and role permissions are covered by automated tests. |
| NFR-REL-03 | Every change reaches `main` through a reviewed pull request with passing CI. |
| NFR-REL-04 | The database can be seeded with demo data using one command. |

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
| Administrator | Dashboard, All Requests, Workers, Students, Incidents, Statistics |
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
| User | id, full name, email (unique), password hash, role (Student / Worker / Administrator), room (students), specialization and availability (workers), active flag |
| Dormitory / Room | id, name / number or shared-area name |
| Request | id, title, description, category, room, priority, status, author, assigned worker, incident, created and updated timestamps |
| Photo | id, request, uploader, file reference, kind (problem / result) |
| StatusHistory | request, from status, to status, actor, comment, timestamp |
| Comment | request, author, text, timestamp |
| Rating | request, score 1–5, optional feedback |
| Incident | id, title, shared location, assigned specialist |
| Notification | user, request, text, read flag, timestamp |
| Message | sender, recipient or conversation, optional request, text, read flag, timestamp |
| PasswordResetToken | user, token hash, expiry, used flag |

---

## 8. Release plan

| Sprint | Weeks | Dates | Goal | Stories | SP |
|---|---|---|---|---|---|
| 1 | 6–7 | Oct 19 – Nov 1, 2026 | Registration, login, profile and request creation; shared UI kit | US1, US2, US3, US4, US5, US6, US7, US8 | 26 |
| 2 | 8–9 | Nov 2 – Nov 15, 2026 | Full repair path New → Completed; workers; assignment (MVP) | US9, US10, US11, US12, US13, US14, US15, US16, US17 | 26 |
| 3 | 10–11 | Nov 16 – Nov 29, 2026 | Notifications, confirmation, rating, filters, history, password reset | US18, US19, US20, US21, US22, US23, US24, US27 | 25 |
| 4 | 12–13 | Nov 30 – Dec 13, 2026 | Statistics, incidents, student management, chat; responsive pass | US25, US26, US28, US29 | 21 |
| 5 | 14–15 | Dec 14 – Dec 27, 2026 | Testing, bug fixing, deployment, final defense | — | — |
| **Total** | | | | **29** | **98** |

The detailed tasks for each sprint are on the *Sprint Plan* and *Sprint Backlog* sheets of the workbook.

---

## 9. Traceability matrix

| US | User story | Requirement | Actor | Figma screen | Sprint | QA test |
|---|---|---|---|---|---|---|
| US1 | Student Registration | FR-AUTH-01 | Student | Sign-up (to be designed) · Login | 1 | `US1QATest` |
| US2 | Student Login | FR-AUTH-02 | Student | Login – Student tab · Sign-in error state | 1 | `US2QATest` |
| US3 | Administrator Login | FR-AUTH-03 | Dormitory Administrator | Login – Administrator tab | 1 | `US3QATest` |
| US4 | View and Edit Profile and Room | FR-PROF-01 | Student | Student · Profile | 1 | `US4QATest` |
| US5 | Create Maintenance Request | FR-REQ-01 | Student | Student · Create Request · Request validation state | 1 | `US5QATest` |
| US6 | Choose Problem Category | FR-REQ-02 | Student | Student · Create Request | 1 | `US6QATest` |
| US7 | Add Photo to Request | FR-REQ-03 | Student | Student · Create Request | 1 | `US7QATest` |
| US8 | View Request Status | FR-REQ-04 | Student | Student · Dashboard · My Requests · Request Details | 1 | `US8QATest` |
| US9 | View All Requests | FR-ADM-01 | Dormitory Administrator | Administrator · Dashboard · All Requests | 2 | `US9QATest` |
| US10 | Set Request Priority | FR-ADM-02 | Dormitory Administrator | Assign worker & priority modal | 2 | `US10QATest` |
| US11 | Manage Workers | FR-USR-01 | Dormitory Administrator | Administrator · Workers | 2 | `US11QATest` |
| US12 | Worker Login | FR-AUTH-04 | Worker | Login – Worker tab | 2 | `US12QATest` |
| US13 | Assign Worker | FR-ADM-03 | Dormitory Administrator | Assign worker & priority modal | 2 | `US13QATest` |
| US14 | View Assigned Tasks | FR-WRK-01 | Worker | Worker · Dashboard · Assigned Tasks | 2 | `US14QATest` |
| US15 | View Task Details | FR-WRK-02 | Worker | Worker · Task Details | 2 | `US15QATest` |
| US16 | Start Work | FR-WRK-03 | Worker | Worker · Task Details | 2 | `US16QATest` |
| US17 | Complete Task | FR-WRK-04 | Worker | Mark task completed modal | 2 | `US17QATest` |
| US18 | View Request History | FR-REQ-05 | Student | Student · My Requests | 3 | `US18QATest` |
| US19 | Confirm Completed Request | FR-FB-01 | Student | Confirm completion modal | 3 | `US19QATest` |
| US20 | Rate Completed Work | FR-FB-02 | Student | Rate your service modal | 3 | `US20QATest` |
| US21 | Add Work Comment | FR-WRK-05 | Worker | Worker · Task Details · Mark task completed (repair summary) | 3 | `US21QATest` |
| US22 | Filter Requests | FR-ADM-04 | Dormitory Administrator | Administrator · All Requests (filters) | 3 | `US22QATest` |
| US23 | Receive Request Updates | FR-NOT-01 | Student | Student · Notifications | 3 | `US23QATest` |
| US24 | Worker Notification | FR-NOT-02 | Worker | Worker · Dashboard (badge) | 3 | `US24QATest` |
| US25 | View Statistics | FR-ANL-01 | Dormitory Administrator | Administrator · Statistics · Dashboard | 4 | `US25QATest` |
| US26 | Report Same Existing Problem | FR-REQ-06 | Student | Administrator · Incidents · Group reports into incident modal | 4 | `US26QATest` |
| US27 | Password Reset | FR-AUTH-05 | All roles | Login · Forgot password (to be designed) | 3 | `US27QATest` |
| US28 | Manage Students | FR-USR-02 | Dormitory Administrator | Administrator · Students · Edit student account modal | 4 | `US28QATest` |
| US29 | Chat with Maintenance Team | FR-CHAT-01 | Student | Student · Chat | 4 | `US29QATest` |

---

## 10. Open issues

| # | Issue | Impact | Proposed resolution |
|---|---|---|---|
| 1 | Figma has no Sign-up screen. The login page shows “Continue with SDU account” and says that access is provided by SDU. | FR-AUTH-01 | Design a Sign-up screen, hide the SDU button and add a “Create account” link (Sprint 1). |
| 2 | Figma has no Forgot password screen. | FR-AUTH-05 | Design it before Sprint 3. |
| 3 | Incidents are grouped by the administrator in Figma, but US26 describes a student marking “I have this problem too”. | FR-REQ-06 | Choose one approach before Sprint 4 and update US26. |
| 4 | “Still needs work” (Completed → In Progress) appears in Figma but has no test scenario. | Section 4 | Add an alternative scenario to `US19QATest`. |
| 5 | Worker notifications have no dedicated screen. | FR-NOT-02 | Show a badge on the Worker Dashboard. |
| 6 | Chat participants on the staff side (administrator only, or workers too) are not defined. | FR-CHAT-01 | Decide before Sprint 4. |
| 7 | The technology stack and hosting are not recorded yet. | Section 2.3 | Add them to the README in Sprint 1. |

---

## Revision history

| Version | Date | Changes |
|---|---|---|
| 1.0 | 2026-10-21 | First version, based on 29 user stories, the Figma design and the sprint plan |
