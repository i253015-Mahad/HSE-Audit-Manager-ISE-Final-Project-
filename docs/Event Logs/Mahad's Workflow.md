# Workflow Evidence Log — Mahad (Deliverable 4)

## Overview & Scope
This log records the evolution of the HSE Audit Manager product driven by **Mahad** (Project Lead / Core Integrator). It details the integration of authentication, implementation of project management capabilities, schema unification, security enforcement, and workflow verification.

---

## Slice & Work Log

### 1. Integration & Foundation Setup (Slice 1 & Base Architecture)
* **Slice ID / Name**: Slice 1 (Authentication & Access Foundation Integration) & Architecture Consolidation
* **Related Requirement(s)**: FR-01 to FR-12 (Authentication, Role-Based Access Control, Session Handling), ADR-01 to ADR-08
* **Leading / Responsible Member**: Mahad (Integrator & Lead)
* **Acceptance Criteria**:
  * AC-01: Anonymous users attempting to access protected endpoints (`/`, `/admin`, `/manager`, `/inspector`, `/projects/**`) are redirected to `/login`.
  * AC-02: Authenticated users are routed to their role-specific landing page based on `ROLE_ADMIN`, `ROLE_MANAGER`, or `ROLE_INSPECTOR`.
  * AC-03: Invalid credentials render clear login error alerts.
  * AC-04: Session expiry gracefully redirects to `/login?expired` with a clear user notice without crashing or creating redirect loops.
* **HITL / AFK Mode**: HITL (Human-in-the-Loop — interactive verification of login security, session cookie behavior, and role redirection).
* **AI Chat / Task Reference**: Session integration task (`Merge Manal's branch into Mahad`).
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Build System Creation)*: Added root `pom.xml` (Java 21, Spring Boot 3.5.16, Spring Data JPA, Security, Thymeleaf, H2) and `application.yml`.
  * *Iteration 2 (Logout & Session Fix)*: Fixed session redirect loop on logout by adding `.deleteCookies("JSESSIONID")` to `SecurityConfig` and tracking session age via `hse_last_seen` cookie in `CurrentUserModelAdvice`.
  * *Iteration 3 (UI Center Alignment)*: Updated `session-expired` / login flow styling to inherit `.page-login` layout so warning messages center properly.
* **Test / Check Result**:
  * Unit & Integration Tests: `HseUserDetailsServiceTest`, `AuthorizationServiceTest`, `DashboardAccessIntegrationTest` all passing.
  * Live HTTP Verification: Verified login redirects, valid/invalid credentials, session expiration banner via browser & curl.
* **Human Decision**: **Accept** (Live browser test passed).
* **Major Issue / Change**: Resolved redirect loops caused by stale JSESSIONID cookies during application restarts; unified session expiry onto `/login?expired`.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v04)
* **Integration Status**: Merged & fully operational on `Mahad` branch.

---

### 2. Project Management & Data Model Alignment (Slice 6)
* **Slice ID / Name**: Slice 6 (Project Management & Assignment System)
* **Related Requirement(s)**: FR-17 (Create Project), FR-18 (Assign Manager), FR-19 (Close Project), FR-20 (Project Access), BR-19 (Manager Directory Validation)
* **Leading / Responsible Member**: Mahad
* **Acceptance Criteria**:
  * AC-05: Admins can view all projects, create new projects, and assign/reassign project managers.
  * AC-06: Assigning/reassigning a project manager validates that the entered email exists in the user directory with `ROLE_MANAGER` (BR-19 constraint).
  * AC-07: Attempting to assign a manager who is already assigned to the project displays an explicit warning message.
  * AC-08: Non-Admin roles attempting to access `/projects/**` receive a styled 403 Access Denied page.
* **HITL / AFK Mode**: HITL (Interactive confirmation of Decision D1, schema migrations, and role assertion logic).
* **AI Chat / Task Reference**: Integration & BR-19 validation task (`com.hse.reporting.projectmanagement` consolidation).
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Package Consolidation)*: Moved legacy `hse.reporting.project` classes into a flat, clean package structure `com.hse.reporting.projectmanagement` to preserve package-private testing seams (`Project.setIdForTest()`).
  * *Iteration 2 (Data Boundary Decision D1)*: Dropped duplicate `project_manager` junction table. Made `projects.manager_email` the single source of truth in `schema.sql`, `schema-test.sql`, `data.sql`, and `data-test.sql`.
  * *Iteration 3 (BR-19 Directory Validation)*: Introduced `ManagerDirectory` interface and `JpaManagerDirectory` implementation to query `UserRepository` for manager role verification during assignment.
  * *Iteration 4 (CSRF Security Alignment)*: Ensured all 4 project management forms in Thymeleaf use `th:action` for automatic CSRF token inclusion. Added CSRF assertion unit tests in `ProjectAccessIntegrationTest`.
* **Test / Check Result**: `mvn test` executed — **62 / 62 tests passing** (including `ProjectServiceTest`, `ProjectAccessIntegrationTest`).
* **Human Decision**: **Accept** (Live validation confirmed: assigning invalid manager or duplicate manager produces expected error feedback).
* **Major Issue / Change**: Unified data model to eliminate table redundancy; enforced server-side validation for BR-19.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v04)
* **Integration Status**: Integrated on `Mahad` branch with local MySQL & H2 test profiles.

---

### 3. Dashboard UI & Template Unification
* **Slice ID / Name**: Role Dashboard Consolidation & Navigation Integration
* **Related Requirement(s)**: FR-13 (Admin Dashboard), FR-14 (Inspector Dashboard), FR-15 (Manager Dashboard), FR-16 (Role Navigation), FR-42 (Notifications Display)
* **Leading / Responsible Member**: Mahad
* **Acceptance Criteria**:
  * AC-09: Shared topbar (`fragments.html`) dynamically displays `Projects` navigation link only for `ROLE_ADMIN`.
  * AC-10: Inspector, Manager, and Admin dashboards render role-filtered Reports and Notifications cards with empty-state placeholders (pending Slices 3–5).
  * AC-11: Duplicate templates (`dashboard.html`, `header.html`) deleted; unified layout uses `headWithSite` fragment to load CSS cascade (`site.css` -> `dashboard.css` -> `app.css` -> `projects.css`).
* **HITL / AFK Mode**: HITL (User confirmed Decision D4 to merge Notifications and Reports cards into role templates).
* **AI Chat / Task Reference**: Dashboard merge & template fragment alignment task.
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Decision D4 Execution)*: Merged Mahad's notifications/reports cards into `inspector.html`, `manager.html`, and `admin.html`. Deleted orphan `templates/dashboard.html` and redundant `fragments/header.html`.
  * *Iteration 2 (CSS Resolution)*: Added `:has(> .card-header)` rule in `app.css` to prevent card layout collisions between design systems.
* **Test / Check Result**: HTML templates validated with Spring Thymeleaf engine; 200 OK across all dashboard routes.
* **Human Decision**: **Accept** ("I have tested the site and it is working wonderfully").
* **Major Issue / Change**: Eliminated template duplication and mapped role dashboard model contracts clearly in `plan.md` §7.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v04)
* **Integration Status**: Fully merged & active.

---

### 4. Portable Toolchain & Environment Setup
* **Slice ID / Name**: Environment Toolchain & MySQL Integration
* **Related Requirement(s)**: ADR-04 (Database Architecture), ADR-08 (Technology Stack)
* **Leading / Responsible Member**: Mahad
* **Acceptance Criteria**:
  * AC-12: Portable JDK 21, Maven 3.9, and MySQL 8.4 configured under `D:\Mahad\Tools\` without requiring global system installations.
  * AC-13: `start-mysql.ps1` script initializes and runs portable MySQL instance on port 3306.
* **HITL / AFK Mode**: HITL (User-guided toolchain folder location selection).
* **AI Chat / Task Reference**: Environment setup & script debugging task.
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Script Syntax Fix)*: Replaced garbled non-ASCII em-dash (`—`) on line 41 of `start-mysql.ps1` with standard hyphen (`-`) to fix PowerShell parser exception.
  * *Iteration 2 (Data Dir Recovery)*: Cleaned up locked MySQL InnoDB log files (`ibdata1`) to allow clean database initialization and service startup.
* **Test / Check Result**: Portable MySQL running on 3306; Spring Boot successfully connected and verified via `mysql -u hse -phse-dev-pass`.
* **Human Decision**: **Accept**.
* **Major Issue / Change**: Resolved PowerShell character encoding mismatch in script file.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v04) & `README.md`
* **Integration Status**: Deployed and functional on local machine.

---

### 5. Report Detail Page ("View") Defect Fix & Suite Green-Up
* **Slice ID / Name**: Slice 4 post-delivery hardening — report detail rendering defect
* **Related Requirement(s)**: FR-04 (Project Eligibility), FR-10 (Manager approve/reject), FR-11 (rejection reason stored with report), FR-42 / AC-41 (notification to owning Inspector only), FR-44 (version history visibility), BR-04 (role-scoped report visibility)
* **Leading / Responsible Member**: Mahad
* **Acceptance Criteria**:
  * AC-14: `GET /reports/{id}` renders `templates/report/detail.html` (200) for Inspector, Manager and Admin — the **View** action no longer falls through to the generic `templates/error.html`.
  * AC-15: Version-history card renders only for Manager/Admin (FR-44) and the Manager decision panel only while the report is Pending Approval (FR-10); both are now asserted on rendered markup rather than on template comments.
  * AC-16: Full suite green — `mvn -o -B test` reports **113 run, 0 failures, 0 errors** (BUILD SUCCESS), against a baseline of 113 run / 3 failures / 6 errors.
* **HITL / AFK Mode**: HITL (User selected the scope "Fix View bug + all 3 tests", then instructed "ok fix the issues, do not run the app, update the plan and my event log").
* **AI Chat / Task Reference**: Stop the website, then fix the report **View** button that always opened an error page.
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Stop the website)*: Identified and stopped the running Spring Boot process (PID 16464, `com.hse.reporting.HseReportingApplication` on port 8080); verified no other dev-server ports were listening.
  * *Iteration 2 (Root cause, not a data issue)*: `report/detail.html` line 130 used `#lists.isNotEmpty(versions)`. Thymeleaf 3.1.5 exposes no `isNotEmpty` on `org.thymeleaf.expression.Lists` (confirmed with `javap`), so every detail request threw `SpelEvaluationException EL1004E` → `TemplateInputException` → 500 → generic error page. Replaced with `!#lists.isEmpty(versions)`; it was the only `isNotEmpty` in the templates.
  * *Iteration 3 (Fixture corrected for FR-04)*: `ac15` submitted into another Manager's project as an Inspector designated to a different Manager, so FR-04 refused the POST and the redirect never happened. Added `ReportCycleTestSupport.submitReportToForeignManagerProject`, which re-designates the fixture Inspector for the duration of the HTTP call and restores it in `finally`, so the report snapshots the foreign Manager the BR-04 assertions need.
  * *Iteration 4 (Assertion scope corrected)*: `ac12` demanded that the Manager dashboard hide `REJECTION_REASON`, but FR-11 stores the reason on the report and the shared `reportsCard` column follows FR-15 visibility; FR-42/AC-41 restrict only the *notification* (only `inspector.html` includes `notificationsCard`). Assertions now check for no rendered notification plus the reason's presence in the Manager's row. `fr43` expected 200 for an Inspector POSTing `/reports/{id}/approve`, while `SecurityConfig` denies it MANAGER-only and returns 403 before the controller — expectation corrected to `isForbidden()` with the row left `PENDING_APPROVAL`.
  * *Iteration 5 (Assertions hardened)*: `ac11` and `fr44` were matching the `Manager decision` / `Version history` wording inside HTML comments in `detail.html`, which survive into the response. Both now target the rendered `<h2>` headings so a real regression in the `th:if` guards fails the test.
  * *Iteration 6 (Plan version history restored)*: bumping `plan.md` to v08 left v05, v06 and v07 without the snapshot files AGENTS.md §15.3 requires. Backfilled `plan-v05-Eman.md`, `plan-v06-Eman.md` and `plan-v07-Eman.md` from git history (`20491a1~1`, `20491a1`, `HEAD`); `plan-v07-Eman.md` verified byte-identical to the pre-edit `plan.md` with `fc /b`. `docs/plans/` now holds a continuous v01–v07 archive beside the active v08.
* **Test / Check Result**: Baseline before changes: **113 run / 3 failures / 6 errors** (all 6 errors were `TemplateInputException` in `report/detail.html`). After changes: **113 run / 0 failures / 0 errors — BUILD SUCCESS**. Verified with `$env:JAVA_HOME='D:\Mahad\Tools\jdk-21'; & 'D:\Mahad\Tools\maven\bin\mvn.cmd' -o -B test`. The application was **not** started, per the user's instruction.
* **Human Decision**: **Accept** (scope chosen by the user; app run explicitly waived).
* **Major Issue / Change**: One-line production fix in `templates/report/detail.html` plus three test corrections; 4 source files changed, 42 insertions, 14 deletions. Plan history gap closed (v05–v07 archived). No PRD, architecture or ADR change is implied.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v08), superseding `plan-v07-Eman.md`
* **Integration Status**: Applied on `Mahad`; left **uncommitted** pending explicit consent (AGENTS.md §15.1).

### 6. Report List Live Filter, Card Spacing & Reject Panel Redesign
* **Slice ID / Name**: Slice 4 post-delivery UI hardening — report list filtering and Manager rejection control (presentation layer only)
* **Related Requirement(s)**: FR-10 / FR-11 (Manager approve / reject with required reason), FR-14 / FR-15 / FR-16 (role-scoped report lists), FR-42 (rejection notification, unchanged)
* **Leading / Responsible Member**: Mahad
* **Acceptance Criteria**:
  * AC-17: The report list applies its five filters immediately (no Apply / Reset buttons) by fetching the same `GET /reports` route with `partial=true` and swapping only the `results` fragment; without JavaScript the plain GET form still works. Role-scoped visibility is unchanged because `ReportViewingUseCase.list()` runs for the partial response too.
  * AC-18: Body content inside flush (`padding: 0`) cards that have a `.card-header` no longer touches the card border.
  * AC-19: On the report detail page the Manager's Reject control opens a bordered, inset panel (reason label, hint, textarea) and ends in a red **Confirm rejection** button; the POST handler, validation and notification behaviour are unchanged.
* **HITL / AFK Mode**: HITL (User reported that the rejection box sat against the card boundary and the final confirm button looked unstyled, then asked for the UI fix and the documentation update together).
* **AI Chat / Task Reference**: Continue after the opencode compaction fallback — read `docs/AGENTS.md`, `plan.md` and this log, find the undocumented work, fix the rejection UI and bring the documents up to date.
* **Important Iterations & Self-Corrections**:
  * *Iteration 1 (Documentation gap)*: the live filter (`report-filter.js`, `partial` parameter and `filterActive` in `ReportController`, `#report-results` fragment in `report/list.html`, two tests in `ReportViewingIntegrationTest`), the `app.css` card inset rules and the `details.reject-panel` rules in `site.css` were in the working tree but absent from `plan.md` and this log. They are recorded here and in plan v09.
  * *Iteration 2 (Root cause of the rejection layout)*: the Manager decision card is flush, and the `app.css` inset rule only covered `.detail-field`, `h4`, `.actions` and `.photo-grid`, so `details.reject-panel` sat on the border. The confirm button had no class, so it rendered with browser defaults. Added a `.card:has(> .card-header) > details.reject-panel` inset, an open-state panel (tinted background, border, padding), a danger-outline summary button and a `.btn-reject-confirm` button using the existing `--danger` token.
  * *Iteration 2b (Snapshot naming check)*: entry 5 recorded backfilled `plan-v05/06/07-Eman.md`, but `docs/plans/` actually holds `plan-v04/05/06-Mahad.md` with the v05/v06/v07 content. Nothing was renamed (tracked files); the mismatch is logged as an open issue in `plan.md` v09 for the author to confirm.
  * *Iteration 3 (Scope kept small)*: label text and structure changed only inside the reject form; the form action, field name `rejectReason`, `required` attribute and `th:open="${decisionError != null}"` re-open behaviour are untouched. No existing test references the reject markup (searched `src/test` and `src/main`). A Cancel button was not added: `<details>` closes through its summary and a Cancel would need JavaScript.
* **Test / Check Result**: **Not run in this session.** The sandbox used for this revision had Java but no Maven or offline dependency cache, so `mvn -o -B test` and a browser check were not possible. Last verified result remains 113 run / 0 failures (v08); the two live-filter tests added since have not been executed by this author. **To do before committing:** run `$env:JAVA_HOME='D:\\Mahad\\Tools\\jdk-21'; & 'D:\\Mahad\\Tools\\maven\\bin\\mvn.cmd' -o -B test` and open a Pending report as a Manager to check the panel.
* **Human Decision**: Pending — to be recorded after the test run and visual check.
* **Major Issue / Change**: `templates/report/detail.html` (reject form markup) and `static/css/site.css` (reject panel styles) changed; documentation changed: this log, `plan.md` (v09), `plan-v09-Mahad.md`, `README.md`. No PRD, architecture or ADR change is implied.
* **Relevant plan.md Version**: `docs/plans/plan.md` (v09), superseding `plan-v08-Mahad.md`
* **Integration Status**: Applied on `Mahad`; left **uncommitted** pending explicit consent (AGENTS.md §15.1).

---

## Technical & Architectural Summary

### Branches & Repository Policy
* **Active Branch**: `Mahad` (ahead of `origin/Mahad`).
* **Branch Policy (AGENTS.md §15.1)**: All work performed directly on current working branch (`Mahad`). No unrequested branch creation.
* **Working Tree (28 Nov 2026)**: entry 5 left 9 files uncommitted — 4 source/test files (`templates/report/detail.html`, `ReportApprovalIntegrationTest.java`, `ReportCycleTestSupport.java`, `ReportViewingIntegrationTest.java`), `docs/plans/plan.md` (v08), 3 backfilled plan snapshots (`plan-v05-Eman.md`, `plan-v06-Eman.md`, `plan-v07-Eman.md`) and this log. No commit, push or branch was made without explicit consent.
* **Verification Tooling**: no `mvnw` and `mvn` is not on PATH; the suite is run offline with `$env:JAVA_HOME='D:\Mahad\Tools\jdk-21'; & 'D:\Mahad\Tools\maven\bin\mvn.cmd' -o -B test` (H2 profile `test`).

### Rejected / Revised Approaches
1. **Junction Table `project_manager` (Rejected)**: Initially present in Manal's Slice 1 DDL. Rejected in favor of direct `projects.manager_email` column (Decision D1) to simplify ownership queries and prevent state sync bugs.
2. **Dedicated `/session-expired` Page (Revised)**: Originally rendered an isolated error page. Revised to redirect directly to `/login?expired` with an inline alert banner for better UX and alignment with FR-08.
3. **Subpackage Hierarchy for Project Module (Rejected)**: Splitting into `projectmanagement.web/data/domain` was rejected to preserve package-private seams for `ProjectServiceTest`.

### ADR & Requirements Alignment
* **ADR-01 / ADR-02**: Monolithic Spring Boot web app with clear module boundaries (`useraccess` vs `projectmanagement`).
* **ADR-03**: Spring Security with BCrypt password hashing, session-based auth, and CSRF protection.
* **ADR-04**: MySQL 8.4 primary database with Spring Data JPA & JdbcTemplate queries; H2 in-memory DB for test execution.
* **BR-19**: Strict role verification before project manager assignment.
