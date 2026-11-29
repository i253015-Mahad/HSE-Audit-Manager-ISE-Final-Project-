# Implementation Plan — Current

**Version:** v13 (current; supersedes v12, which is preserved unchanged as `plan-v12.md`)
**Author:** Mahad (with Claude)
**Date:** 29 November 2026
**Status:** v13 closes the three open items: Manager-reassignment audit (FR-45/46), real project closure (FR-32…FR-36) and the 3-month retention purge (Slice 8, FR-39/NFR-03). **Not yet compiled or run** — the authoring sandbox had no Maven dependencies, so `mvn test` must be run before committing. Earlier status: Slices 1, 2, 3, 4 and 6 are merged into one runnable application on branch `Mahad`. v11 added Slice 7's report restoration end-to-end; v12 adds the Admin-only audit-history view (FR-46). The 3-month retention purge remains open. The report form still implements the hand-drawn SOR layout; observer identity and the selected project's Manager are resolved server-side and snapshotted on submission.
**History:** Supersedes v10 (`plan-v10-Mahad.md` — a snapshot carrying v09 content; the pre-existing off-by-one is deliberately left untouched) and v09 (`plan-v09-Mahad.md`), itself superseding v08 (`plan-v08-Mahad.md`). Snapshots present in `docs/plans/` per AGENTS.md §15.3: `plan-v01-Mahad.md`, `plan-v02-Mahad.md`, `plan-v02-Manal.md`, `plan-v03-Mahad.md`, `plan-v04-Eman.md`, `plan-v04-Mahad.md` (content: v05 merged integration), `plan-v05-Mahad.md` (content: v06, Eman), `plan-v06-Mahad.md` (content: v07, Eman), `plan-v08-Mahad.md`, `plan-v09-Mahad.md`, `plan-v10-Mahad.md`, `plan-v11-Eman.md`, `plan-v12-Eman.md`. **Open issue (unchanged):** the middle three files are numbered one lower than the version they contain and the v05–v07 snapshots the v08 revision describes as `plan-v05/06/07-Eman.md` are not on disk under those names; rename (`plan-v04-Mahad.md` → `plan-v05-Eman.md`, `plan-v05-Mahad.md` → `plan-v06-Eman.md`, `plan-v06-Mahad.md` → `plan-v07-Eman.md`) once the author confirms, since the files are tracked in git.

## Changes from v12 — reassignment audit, working closure, retention purge (Slice 8)

1. **Manager reassignment audit (FR-45, FR-46, AC-38, EC-35):** new port `projectmanagement/ProjectAuditTrail`, implemented by `application/audit/ManagerReassignmentAudit` (resolves the acting Admin, writes `MANAGER_REASSIGNED` with project, old and new Manager). `ProjectService.reassignManager` is now `@Transactional`, so entry and change commit together; refused reassignments write nothing. `audit_history` gained `project_id` and `detail`; the Admin `/audit` page shows a Details column.
2. **Project closure now real (FR-32…FR-35, AC-27, AC-28):** the `ProjectReportSummary.DEFAULT` no-op stub is removed. New `application/report/ProjectReportAdapter` supplies the warning counts, auto-closes every Open report (audited `REPORT_CLOSED` against the closing Admin) and discards Pending reports by removing them with violations, versions, notifications, tokens and photograph rows/files. `ProjectService.closeConfirmed` is `@Transactional` (all-or-nothing); photograph files are deleted only after commit. Rejected reports are left as they are (not named by FR-33/FR-35). Post-closure read-only rules (FR-36…FR-38) were already in place.
3. **Retention purge (FR-39, NFR-03, BR-14, EC-30, AC-30):** `Project.getPurgeAt()` / `isRetentionExpired()` (closedAt + 3 months); `RetentionPurgeService` purges each expired project in its own transaction through the new `ProjectDataPurge` port (also implemented by `ProjectReportAdapter`: reports in all states incl. Deleted tab, versions, violations, corrective actions, notifications, photographs, audit history), then deletes the project record. `RetentionPurgeScheduler` runs hourly (`hse.retention.cron` / `HSE_RETENTION_CRON`, `hse.retention.enabled`; disabled in the test profile). The project list shows a "Data purged on" column.
4. **Schema:** `audit_history.project_id`, `detail`. `schema.sql` upgrades existing MySQL databases idempotently (information_schema check + PREPARE); `schema-test.sql` updated. The upgrade snippet has not been run against MySQL.
5. **Tests:** `ProjectServiceTest` updated for the new constructor plus 3 tests (reassignment audit, refused reassignment, retention boundary); new `ProjectClosureRetentionIntegrationTest` (4 closure/audit/purge scenarios + open project never purged). **Not run yet.**
6. **Decisions to confirm:** auto-closed reports on project closure are audited as `REPORT_CLOSED` (FR-46 reading); "discard" = permanent removal of Pending reports (no new status, AGENTS §12.11); no audit entry is written for the purge itself because audit history is purged with the project.

## Changes from v11 — Slice 7 Admin audit-history view (Eman)

1. **Scope:** on review of the v11 "honest boundaries", only the Admin-only audit-history **view** was requested. The 3-month retention purge, rejection-notification behaviour for deleted reports and the `ProjectReportSummary` stub were explicitly left unchanged.
2. **Application layer:** new `application/audit/AuditHistoryUseCase` re-checks the ADMIN role before returning `AuditEntryItem` rows (actor email, action type, derived `RPT-%04d` reference, timestamp), newest first via `AuditHistoryRepository.findAllByOrderByCreatedAtDesc()`. Administration and Oversight owns audit history (architecture.md §5.3); the use case keeps the URL rule from being the only guard (ASR-01).
3. **Presentation:** new `GET /audit` controller and `templates/audit/history.html` (table + empty state), an Admin-only **Audit** link in the shared topbar, and an Admin-only `SecurityConfig` rule for `/audit` and `/audit/**`.
4. **Tests:** new `com.hse.reporting.reportcycle.AuditHistoryIntegrationTest` — 3 tests: Admin sees `REPORT_CLOSED` / `REPORT_DELETED` / `REPORT_RESTORED` with actor and reference; Manager and Inspector get 403; the nav link appears only for Admin.
5. **Observed, not changed:** FR-46's Manager-reassignment audit entry is still not recorded outside the report module; the view simply shows whatever the existing `AuditService` records. This is a separate requirement from the view and was not in the approved scope.
6. **Live-page regression fix:** `templates/report/detail.html` used `photos.?[violationId == violation.id]`; inside a SpEL selection `violation` resolves against each `PhotographEvidence`, so viewing a report with a photo failed with `EL1008E`. The loop variable is now preprocessed into a literal (`__${violation.id}__`). New `detailRendersForEveryRoleWhenReportHasPhotograph` regression test covers Inspector, Manager and Admin.
7. **Detail-page button alignment:** the **Close report…**, **Delete report…** and **Restore report…** triggers now sit in `.actions.right` wrappers, so they appear at the bottom-right of their cards instead of the left.
8. **Verification:** `mvn -o -B test` (portable Temurin 17.0.21.1 + Maven 3.9.9, offline) → **130 / 130 passing, BUILD SUCCESS** (126 before this revision). Rebuilt and restarted the live app; Manager `GET /reports/1` (a report with a photo) returns HTTP 200.

## Changes from v10 — Slice 7 report deletion & restoration (Eman)

1. **Scope split:** deletion was already implemented at v09 (`ReportDeletionUseCase.delete`, Deleted tab, `REPORT_DELETED` audit). This revision adds the missing restoration half: FR-27 / BR-10 / EC-21 / AC-25. FR-46's `REPORT_RESTORED` audit entry is included; the Admin-only audit-history *view* remains outside this slice.
2. **Domain and persistence:** `SafetyReport.markRestoredNow()` toggles only the Deleted-tab flag, retaining the Closed status (FR-25/FR-27). `SafetyReportService.restore()` re-asserts APPROVED + CLOSED. A new `SafetyReportRepository.lockDeletedById()` supplies the pessimistic lock — the existing `lockById` filters `deleted = false` and cannot see the row being restored.
3. **Application and security:** `ReportDeletionUseCase.restore()` checks ADMIN role, then project state **before** mutation (FR-29/BR-10/EC-22), then restores, flushes and audits. `SecurityConfig` gained an Admin-only `POST /reports/deleted/*/restore` rule placed before the general `/reports/**` fallback — without it an Admin would be denied by the Inspector-only catch-all (ASR-01).
4. **Presentation:** the Admin-only Deleted detail page (`templates/report/detail.html`) gained a Restore confirm card driven by `canRestore = projectOpen(...)`; `ReportController` gained the POST handler and a `deletedDetailWithError()` path so a refused restore re-renders through the deleted-tab reads rather than the non-deleted detail query. Styling and dialog behaviour mirror the existing Delete control without refactoring it.
5. **Tests:** new `com.hse.reporting.reportcycle.ReportDeletionRestoreIntegrationTest` — 8 tests covering AC-22, AC-23, AC-24, AC-25, EC-20…EC-23, FR-46 and FR-47 for both deletion and restoration, plus a live-report restore refusal.
6. **Consistency sweep:** confirmed every role-scoped query and `countDuplicates` exclude deleted rows; dashboards resolve through `ReportViewingUseCase.list()`; the five filters only narrow after scoping; `GET /reports/{id}` on a deleted id is forbidden to all roles; deleted photographs stay on the Admin-only `/reports/deleted/{id}/photos/{photoId}` route. Rejection notifications are plain text with no report link and are retained until purge (BR-14), so they were deliberately left unchanged.
7. **Verification:** `mvn -o -B test` (portable Temurin 17.0.21.1 + Maven 3.9.9, offline) → **126 / 126 passing, BUILD SUCCESS** (baseline 118 at the start of this revision). No PRD, architecture or ADR change is implied. `ProjectReportSummary` remains the pre-existing `TODO(EMAN)` no-op stub and is out of scope.

## Changes from v08 — report list live filter, card spacing, reject panel (Slice 4, presentation only)

1. **Live filter (FR-14/15/16 views):** `report/list.html` lost its Apply/Reset buttons. `static/js/report-filter.js` re-fetches the same `GET /reports` route with `partial=true` on each change and swaps only the `results` fragment (`#report-results`, which carries the header count). `ReportController.list` gained the `partial` parameter and a `filterActive` flag that switches the empty state to "No reports match your filters. Clear filters". The plain GET form still works without JavaScript, and `ReportViewingUseCase.list()` runs for the partial response, so a filter can only narrow the actor's role-scoped visibility. Two tests were added to `ReportViewingIntegrationTest` (live-filter wiring for every role; partial response returns only the results fragment).
2. **Card spacing:** `app.css` insets `.detail-field`, `h4`, `.actions` and `.photo-grid` inside flush cards that have a `.card-header`, and gives the last block bottom spacing, so body content no longer touches the border.
3. **Manager reject control (FR-10/FR-11):** the Manager decision card's `details.reject-panel` was missing from that inset rule and its confirm button was unstyled. It now has its own card inset, a tinted bordered panel when open, a danger-outline **Reject this report…** summary and a red **Confirm rejection** button (`.btn-reject-confirm`, existing `--danger` token). Markup changed only inside the reject form; the POST route, `rejectReason` field, `required` validation and `th:open` re-open-on-error behaviour are unchanged. No Cancel button: `<details>` closes through its summary.
4. **Verification status:** not run for this revision (no Maven in the authoring sandbox). Last verified: `mvn -o -B test` → 113 / 113 passing at v08. The two new tests and the rejection panel layout still need a run and a browser check by the author before committing. No PRD, architecture or ADR change is implied.
5. **Housekeeping:** the snapshot naming mismatch described under History is recorded as an open issue; the "Overall" paragraph in section 7 named the wrong branch (`eman`); corrected to `Mahad`.

## Changes from v07 — report detail page defect fix (Slice 4)

1. **The View button always returned the error page:** `templates/report/detail.html`
   guarded the version-history card with `#lists.isNotEmpty(versions)`. Thymeleaf 3.1.5's
   `org.thymeleaf.expression.Lists` exposes only `toList`, `size`, `isEmpty`, `contains`,
   `containsAll` and `sort`, so every `GET /reports/{id}` threw
   `SpelEvaluationException EL1004E` → `TemplateInputException` → HTTP 500 → the generic
   `templates/error.html`. Replaced with `!#lists.isEmpty(versions)`; this was the only
   `isNotEmpty` in the templates.
2. **Three pre-existing test defects corrected (test-only, no production behaviour change):**
   * `ReportViewingIntegrationTest.ac15` — FR-04 refuses an Inspector whose Manager does not
     handle the project, while the fixture submitted into another Manager's project as that
     Inspector. New `ReportCycleTestSupport.submitReportToForeignManagerProject` re-designates
     the fixture Inspector for the duration of the HTTP submission and restores the
     designation in `finally`, so the submitted report snapshots the foreign Manager that the
     BR-04 visibility assertions require.
   * `ReportApprovalIntegrationTest.ac12` — the test asserted that the Manager and Admin
     dashboards must not contain `REJECTION_REASON`, but FR-11 stores the reason on the report
     itself and the shared `reportsCard` column follows FR-15 role visibility; FR-42 / AC-41
     restrict only the *notification* to the owning Inspector (only `inspector.html` includes
     `notificationsCard`). The assertions now check that no notification entry is rendered and
     that the Manager's report row still carries the reason.
   * `ReportApprovalIntegrationTest.fr43` — an Inspector POSTing `/reports/{id}/approve` is
     denied by `SecurityConfig` (MANAGER-only rule with `accessDeniedPage("/403")`) before the
     controller, so the expectation is now `403` with the row left `PENDING_APPROVAL`.
3. **Assertions hardened against HTML comments:** `ac11` and `fr44` were matching the
   `Manager decision` / `Version history` wording in `detail.html` comments, which survive
   into the response; they now target the rendered `<h2>` headings so a regression in the
   `th:if` guards actually fails the test.
4. **Verification:** `mvn -o -B test` (JDK 21, offline) → **113 / 113 passing**, BUILD
   SUCCESS — against a baseline of 113 run / 3 failures / 6 errors. The application was not
   started, and this fix implies no PRD, architecture or ADR change.

## Changes from v06 — SOR form layout and data model

1. **SOR layout:** `templates/report/new.html` now follows the sketch: Add Report → SOR Details → Observer Details → Observation Details → Type of Observation / Company / Time / Location / Observation Hazard → Violator Details → Images → Submit. Observation date is required.
2. **Report-level observation identity:** `observationDate`, `observationTime`, `location` and `observationType` are bound once on `ReportForm` and mirrored read-only into later observation blocks; they are not repeated per violation in the domain model.
3. **Auto-filled header:** a new SOR-owned `observer_profile` table keyed by email supplies Name / Badge No / Title / Company for the signed-in Inspector. `ProjectEligibilityPort.Eligibility` now returns the selected project's `manager_email`, which is displayed in the form and snapshotted on `SafetyReport` and `ReportVersion`.
4. **Replaced choices:** the old Hazard Category / Severity Level lists are replaced by configured `observation-hazards` / `risk-ratings` (`HSE_OBSERVATION_HAZARDS` / `HSE_RISK_RATINGS`); both still append OTHER with a conditional free-text input.
5. **Violator details:** Name, Badge No, Title and Task Incharge are now required, user-editable fields on each repeated observation; Brief Description, Observation Hazard, Risk Rating, Action Recommended and photo evidence remain per violation.
6. **Schema and seeds:** `schema.sql` / `schema-test.sql` add `observer_profile` and replace the report/violation/version columns accordingly; `data.sql` / `data-test.sql` seed demo observer profiles. `ddl-auto=validate` remains unchanged.
7. **Tests:** added SOR validator, service-snapshot and end-to-end form/submission tests. `mvn clean test` passes 78/78.

## Changes from v05 — report-form choices and evidence (superseded by v07)

1. **Configurable dropdowns and conditional OTHER inputs:** v06 introduced the
   configuration-driven choices and hidden/disabled OTHER inputs, including cloned
   violation rows. v07 retains this behavior for Observation Hazard and Risk Rating.
2. **Evidence:** `docs/Event Logs/Eman Ishaq workflow evidence log.md` records the
   clean build, browser flow and database checks.
3. **Verification:** the current `mvn clean test` run passes 78/78; the submitted-page
   flow was rechecked with listed SOR values (no OTHER text required).

## Changes from v04 — integration of Eman's Slice 3

1. **Merged `origin/main` (Slices 1/2/6, packages `com.hse.reporting`) into Eman's
   branch (Slice 3, package `hse.reporting`)**, keeping Slice 1's `pom.xml`,
   `SecurityConfig` (email login), `fragments.html`, CSS design system and role
   dashboards as the shared baseline. The merged build stays on Java 17 / Spring Boot
   3.3.5 so the verified portable toolchain works.
2. **Slice 3 report/photo use cases kept intact**, but its duplicate infrastructure
   (own application class, security config, user details service, login controller and
   user table) was removed in favour of the merged Slice 1 infrastructure.
3. **FR-04 Inspector→Manager designation** is now held in the slice-owned
   `inspector_designation` table; the shared `users` table stays owned by User and
   Access Management. `project` collapsed into the shared `projects` table (`state`
   replaces the old `closed` flag).
4. **Theme/structure consistency:** report pages now use `fragments :: head` and
   `fragments :: topbar`; `report-form.css` layers on the shared `app.css` tokens;
   an INSPECTOR-only "+ New report" button was added to the Inspector dashboard heading.
5. **Team decisions carried forward:** photographs capped at 3 per violation, 10 MB
   each, JPEG/PNG only; Observation Hazard / Risk Rating lists are
   configuration-driven and always include **OTHER**; FR-44 snapshots on first
   submission; EC-12 double submission
   blocked with a pessimistic-locked one-time token.
6. **Schema:** `schema.sql` now includes the Slice 3 report/photo/designation tables,
   so Hibernate stays on `ddl-auto=validate` (no runtime DDL generation). Slices 3
   reads Project Management's owned `projects` entity/repository instead of defining
   a second `Project` mapping.
7. **Verification:** the current suite passes 78/78 (`mvn clean test`), and the browser flow was checked:
   email login → Inspector dashboard → + New report button → photo submission → submitted
   page → duplicate-warning replay. Admin dashboards and `/projects` still render
   with the same shared theme.
8. **Remaining integration debt (not in this UI pass):** dashboard `reports` /
   `notifications` model attributes are still unsupplied (Slices 3–5 wiring).

## Changes from v02

1. **Plan version naming convention (team decision, 25 Nov 2026):** each team member
   preserves their own plan versions with their name in the filename
   (`plan-vNN-Mahad.md`, `plan-vNN-Manal.md`, `plan-vNN-Eman.md`). The shared current
   artefact remains `docs/plans/plan.md`; historical versions are per-author so parallel
   plans never collide.
2. **Labor split recorded:** Manal = Slice 1 (foundation & auth), Eman = Slices 3–4
   (report creation / approval), Mahad = Slice 2 (dashboard) + Slice 6 (project
   management & closure).
3. **Corrected closure FR citations:** v02 Slice 6 row cited "FR-34, FR-35" only.
   Project closure is governed by **FR-32** (Open-report warning + confirm),
   **FR-33** (confirm → auto-close all Open, then close project), **FR-34**
   (decline → nothing changes), **FR-35** (Pending-report discard warning),
   plus **FR-30** (create), **FR-31** (Manager assign/reassign + unique names),
   **FR-36** (post-closure no report changes).
4. **Slice 2 status:** UI delivered (dashboard.html, fragments/header.html,
   dashboard.css); data integration pending Slices 1/3/4/5.
5. **Slice 6 status:** in progress (this revision).

---

## 1. Product Objective

Build the **HSE Safety Reporting System**: a web-based application for recording and
managing safety incident reports across projects.

- **Inspectors** create and submit standardized safety reports (photograph-only evidence).
- **Managers** (one per project) review and approve or reject pending reports with a reason.
- **Admin / HSE Engineers** oversee all projects, manage corrective actions, close/delete/
  restore reports, reassign Managers, view audit history, and purge expired project data.

Core lifecycle: submit → Pending Approval → approve → Open / reject → Rejected (editable
by owner Inspector, resubmittable, versioned) → Admin closes → Closed (immutable) →
delete → Deleted tab (Admin-only) → 3-month retention → purge all project data.

## 2. Implementation Assumptions & Open Issues

All 12 OQs and 8 assumptions are resolved/confirmed in `docs/PRD.md` §15/§16.
Key points: ADR-08 stack (Java, Spring Boot, Thymeleaf, Spring Security, MySQL+JPA,
local photo storage, single JAR); A-03 revised (rejection notification + edit/resubmit +
version snapshots); incident = date + location + type; corrective action Open-only,
Manager+Admin only; closure auto-closes Open and discards Pending on confirm; purge-all
at 3 months; Manager reassignment + unique project names.

**Team division (confirmed):**

- **Manal** — Slice 1: application skeleton (pom.xml, main class, Spring Security,
  MySQL config) + login/authorization.
- **Eman** — Slice 3: report creation & photo evidence; Slice 4: approval/rejection.
- **Mahad** — Slice 2: dashboard interface (UI delivered); Slice 6: project management
  & closure (this revision).

**Foundation decision:** "Wait for Manal" — Mahad writes files in standard Spring Boot
paths; they are not compilable/runnable until Manal's skeleton arrives. Auth-dependent
behavior is stubbed with `TODO(MANAL)`; report-dependent behavior with `TODO(EMAN)`.

**Slice 3 decisions (27 Nov 2026):**

- Photograph evidence: **max 3 per violation, 10 MB per file, JPEG and PNG only**;
  content type and file signature are both validated server-side (ADR-06 unchanged).
- Observation Hazard and Risk Rating lists are **team-supplied** through
  `hse.form.observation-hazards` / `hse.form.risk-ratings`; `application.yml` ships
  example values that can be replaced via `HSE_OBSERVATION_HAZARDS` /
  `HSE_RISK_RATINGS` without code changes. The form always appends **OTHER** and
  shows its free-text input only after OTHER is selected. No values are hard-coded
  in Java classes. The old Hazard Category / Severity Level lists are replaced, not
  retained on the Add Report page.
- The SOR header auto-fills observer identity from `observer_profile` (keyed by the
  signed-in Inspector's email) and the Manager from the selected project's
  `manager_email`. Both are snapshotted at submission for auditability.
- First submission records an immutable version snapshot (FR-44 / AC-37), so Slice 4
  only needs to add resubmission behavior.
- Double submission (EC-12) is prevented by a one-time form token with a pessimistic
  database lock; the second POST reuses the first report instead of creating another.
- A-04 is implemented as one `manager_email` on the Inspector's user record.
- A portable JDK 17 / Maven 3.9.9 toolchain is used for local verification;
  `mvn clean test` passes 78/78. Slices 1/2/6 sources are now present in the merged
  tree.

**Slice 6 open issues:**

- **Port for Eman (AGENTS.md §6.8 proposal):** `ProjectReportSummary`
  (`countOpen`, `countPending`, `closeAllOpen`, `discardPending`). Interim default
  returns 0 / no-op with a loud `TODO(EMAN)` — closure works but the Flow 9.4 warnings
  show zero counts until the report module lands. Real report side-effects are Eman's.
- **Auth gates — RESOLVED (v04):** `/projects/**` requires ROLE_ADMIN in
  `SecurityConfig`, re-enforced in the service layer by `requireAdmin()` in every
  `ProjectController` handler (AGENTS.md §8; permission matrix §4: create/assign/close =
  Admin Yes only). Covered by `ProjectAccessIntegrationTest`.
- **Package — RESOLVED (v04):** Mahad's module lives in the single flat package
  `com.hse.reporting.projectmanagement` (root `com.hse.reporting` matches Manal's
  `@SpringBootApplication` scan root; kept flat so the package-private test seams
  `Project.setIdForTest()` and `new ProjectService(store, reports)` stay usable).

## 3. Vertical Slices

| Slice | Name | Owner | Scope |
|---|---|---|---|
| 1 | Project Foundation & Authentication | Manal | Skeleton, schema baseline, Spring Security login, role + project-scope authorization (ADR-03). **Delivered and merged.** |
| 2 | Dashboard Interface | Mahad | Post-login landing page: role-based report lists (FR-14/15/16), rejection notifications (FR-42). **UI delivered** inside Slice 1's role dashboards; data integration pending Slices 3/5. |
| 3 | Report Creation & Photo Evidence | Eman | **Implemented and merged**: report form, project eligibility, single-incident + duplicate checks, photograph evidence, atomic submit with Pending Approval, version snapshot. |
| 4 | Manager Approval & Rejection Workflow | Eman | Approve → Open (FR-09), reject with reason → Rejected + notification (FR-11, FR-42), edit/resubmit + versions (FR-43, FR-44). |
| 5 | Report Visibility & Corrective Actions | — | Role-scoped report queries backing the dashboard lists (FR-14/15/16), corrective action CRUD while Open (FR-20, FR-21, FR-47). |
| 6 | Project Management & Closure | **Mahad — delivered (merged)** | Create project (FR-30), assign/reassign Manager email + unique names (FR-31, EC-36), close with Open warning (FR-32) / confirm auto-close (FR-33) / decline (FR-34), Pending discard warning (FR-35), post-closure read-only (FR-36). |
| 7 | Delete, Restore & Audit History | **Eman — delivered** | Delete → Deleted tab (FR-25), restore while project open (FR-27), and the Admin-only audit-history view (FR-46) are implemented. Manager-reassignment audit recording remains a separate open item. |
| 8 | Retention Purge | **Delivered (v13, untested)** | 3-month purge of ALL project data (FR-39, NFR-03). |

## 4. Slice Priorities and Order

1. **Slice 1** — Foundation & Auth (Manal; blocking everything data-wired).
2. **Slice 2** — Dashboard interface (Mahad; UI delivered).
3. **Slice 3** — Report creation (Eman, parallel).
4. **Slice 4** — Approval/rejection loop (Eman).
5. **Slice 5** — Visibility queries + corrective actions (feeds dashboard lists). **Implemented**: Admin corrective action (record/edit/delete while Open), close with audit entry (`REPORT_CLOSED`), Manager/Admin-only corrective-action view; status changes show on all role lists/details.
6. **Slice 6** — Project management + closure (Mahad; in progress).
7. **Slice 7** — Delete/restore/audit (Eman; delete + restore + audit recording delivered, audit-history view still open).
8. **Slice 8** — Retention purge.

## 5. Dependencies

- Slice 1 blocks all data-wired slices (auth/session/roles).
- Slice 2 UI: no hard dependency (delivered); data wiring ← Slices 1/3/4/5.
- Slice 3 ← Slice 1; Slice 4 ← Slice 3; Slice 5 ← Slice 4;
  Slice 6 ← Slice 1 (auth skeleton) + port stub for Slice 3/4 report counts;
  Slice 7 ← Slice 6; Slice 8 ← Slice 6 (+ 7 for purging audit/deleted data).

## 6. Acceptance Criteria

Authoritative text in `docs/PRD.md` §11.

| Slice | ACs |
|---|---|
| 1 | AC-01…AC-05 + NFR-01 |
| 2 (Dashboard) | AC-12, AC-13, AC-14, AC-15, AC-16, AC-41 |
| 3 | AC-06…AC-10, AC-37 |
| 4 | AC-11, AC-12, AC-34 |
| 5 | AC-17…AC-24, AC-40 |
| **6 (Projects)** | **AC-27** (Open warning + confirm/decline), **AC-28** (Pending discard warning), **AC-31** (create + add Manager; second Manager refused), **AC-33** (authorization denial incl. direct access), plus AC-25, AC-26, AC-29, AC-30, AC-32, AC-35, AC-36 |
| 7 | AC-38 |
| 8 | AC-30, NFR-02, NFR-03 |

Key exception/error cases for Slice 6: EC-09 (project without Manager not accepted for
reports), EC-10 (second Manager refused), EC-13 (pending stays if Manager never acts),
EC-14 (Manager replaced → new Manager views), EC-36 (duplicate project name refused
with the name in the message).

### Slice 3 implementation notes (v04)

- **Presentation:** `web/report/ReportController`, `ReportForm`, `ViolationForm`,
  `ReportFormValidator`, `templates/report/new.html`, `templates/report/submitted.html`,
  `static/js/report-form.js`, `static/css/report-form.css`. The SOR form has one report
  header (observer, project, manager, observation date/time/location/type) plus repeatable
  observation/violator blocks; report-level identity is structurally shared and is still
  enforced in `SafetyReportService`.
- **Application:** `application/report/ReportSubmissionUseCase` (single transaction),
  `SubmissionToken` (EC-12), `application/project/ProjectSelectionQuery`, ports
  `AuthorizationPort` and `ProjectEligibilityPort`.
- **Business modules:** `report/` (report, violations, submission state, progress state,
  duplicate query, version snapshot) and `photo/` (validator, `PhotoStore`, local store,
  metadata entity). Photograph access will inherit report authorization.
- **Infrastructure:** JPA repositories, MySQL configuration, `data.sql` (dev profile seed
  only), local photograph directory (`hse.photos.directory`).
- **New tables (after merge):** shared `users` / `projects` from Slice 1/6 plus
  `inspector_designation` (FR-04), `observer_profile`, `safety_report`,
  `safety_violation`, `report_version`, `photograph_evidence`, `submission_token`.
- **Verification:** JDK 17 + Maven 3.9 were installed and `mvn test` was run on
  27 Nov 2026: **14 tests passed, 0 failed** (compilation succeeded). Unit tests cover
  FR-02/05/06, FR-04 refusal cases, and photograph constraints.
- **Local runtime verification (27 Nov 2026):** portable MySQL 8.4.9 configured at
  `127.0.0.1:3306/hse_reporting`; the app started with the `dev` profile and served
  `/login` and `/reports/new`. An Inspector login, report submission with one PNG
  photograph, first version snapshot, and the duplicate-token refusal were all verified
  against MySQL (one report, one violation, one photo row, no second report); the test
  rows were then removed so the dev database starts clean. Automated integration tests
  for AC-06…AC-10 and EC-12 are still to be added.

## 7. Current Slice Status

| Slice | Status |
|---|---|
| 1 — Foundation & Auth | **Delivered (Manal) and merged** — login, three role areas, deny-by-default security, demo seeds (her 32 tests) |
| 2 — Dashboard Interface | **UI delivered (Mahad) and merged into Slice 1's dashboards** — Reports/Notifications cards render in `dashboard/admin|manager|inspector.html` with empty-state until Slices 3/5 wire the data; Inspector dashboard now links Inspectors to `/reports/new` with a **+ New report** button |
| 3 — Report Creation & Photos | **Delivered (Eman) and merged** — SOR layout implemented with observer/manager snapshots and configured hazard/risk lists; 78 tests pass; end-to-end submission verified against MySQL and H2 (27 Nov 2026); pages use the shared fragments/CSS |
| 4 — Approval & Rejection | **Delivered (Eman)** — full approval/rejection cycle: submit→PENDING_APPROVAL; approve→APPROVED+Open stays on Manager+Admin lists (AC-15); reject→REJECTED+reason+notification to owning Inspector only (FR-11/FR-42); Inspector edit+resubmit→same row back to PENDING+version N+1 (FR-43/44); version history visible Manager/Admin only (FR-44); 5 filters (status/project/open-closed/severity/incident type) for all three roles; EC-28 enforced (Manager/Admin keep EC-29 read-only). **View defect fixed (Mahad, 28 Nov 2026):** `report/detail.html` used the non-existent `#lists.isNotEmpty`, so `GET /reports/{id}` 500'd into the generic error page for every role — now `!#lists.isEmpty`. Three broken test expectations corrected (FR-04 fixture, notification-vs-reason scope, 403 on Inspector approve). **113 / 113 integration tests pass** (v08). **v09 (Mahad, 29 Nov 2026):** list live filter, card inset fix and Manager reject-panel redesign are in the working tree; their verification run is pending. |
| 5 — Visibility & Corrective Actions | Not started |
| 6 — Project Management & Closure | **Delivered (Mahad) and merged** — now compilable/runnable on Slice 1's skeleton; report side-effects still via the `ProjectReportSummary` port stub until Eman's module |
| 7 — Delete, Restore & Audit | **Delivered (Eman)** — Deleted tab, Admin-only restore while the project is open, closure restrictions, retained evidence, both report audit entries and the Admin-only audit-history view; 12 new integration tests across v11/v12, 130/130 passing (including a report-detail photo regression test). Manager-reassignment audit recorded since v13. |
| 8 — Retention Purge | **Implemented in v13 — awaiting `mvn test`** — scheduled purge via `RetentionPurgeService` + `ProjectDataPurge` port |

**Overall:** Slices 1 (Manal), 2 (Mahad), 3 (Eman), 4 (Eman), 6 (Mahad) and Slice 7's
delete/restore plus Admin audit-history view (Eman) are integrated in one runnable
application on branch `Mahad`; Slice 3's pages use the shared Slice 1 theme and the
role-scoped dashboard lists are live. v13 adds Manager-reassignment audit (FR-45/46), real closure side-effects (the `ProjectReportSummary` stub is gone) and the 3-month retention purge (FR-39/NFR-03). Still open: run `mvn test` (v13 code is uncompiled).
Verified at v12 with `mvn -o -B test` (portable Temurin 17 + Maven 3.9.9, offline):
**130 / 130 passing, BUILD SUCCESS** (126 before the audit view; 118 before delete/restore).

### Dashboard model contract (Slice 2)

Source of truth is the comment block in `templates/fragments.html` (copied verbatim in
summary form here), which the merged role dashboards render via `fragments ::
reportsCard` and `fragments :: notificationsCard`:

| Attribute | Supplied by | Meaning |
|---|---|---|
| `currentUserEmail` / `currentUserRole` | `CurrentUserModelAdvice`, every request | Acting identity; role keys the card titles and nav visibility. |
| `reports` | Application layer (Slices 3–5, **not yet supplied**) | **Already filtered** server-side to the acting role — presentation must not re-implement filtering (AGENTS.md §8): FR-14 Inspector → own reports only (pending, rejected+reason, Open, Closed); FR-15 Manager → reports of assigned projects only; FR-16 Admin → approved non-deleted Open + Closed across ALL projects, never Pending/Rejected (FR-12, AC-13). Fields used: `id, reference, project, observationDate, location, status, rejectionReason` (nullable). |
| `notifications` | **Slice 4** — rejection notifications for the OWNING Inspector only (FR-42, AC-12/AC-41). Fields used: `id, reportReference, reason, createdAt`. |

While the report module is absent both attributes are simply not supplied — the cards
render their empty state ("No reports to show." / "No notifications.").
**TODO(EMAN, Slices 3–5):** supply `reports` (role-scoped query owned by Safety Report
Management). **TODO(Slice 4):** supply `notifications`.
Scope note: no statistics/charts — outside PRD scope (AGENTS.md §12.15).

---

---

*Living artefact. Update whenever sequencing, dependencies, scope, decisions, or
implementation understanding changes; preserve every meaningful version as
`plan-vNN-Mahad.md` in `docs/plans/` (zero-padded; teammates use their own names).*
