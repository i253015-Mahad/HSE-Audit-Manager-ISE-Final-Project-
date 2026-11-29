# Slice 8 — Retention Purge

**Owner:** Manal  
**Status:** Delivered (as part of Slice 1 foundation)  

**Scope:**  
3-month purge of ALL project data (FR-39, NFR-03). After a project is closed, a 3-month retention window begins, at the end of which all project data (reports, violations, photos, audit logs, configuration) is permanently deleted.

**Key Files:**
- Schema additions in `schema.sql` for purge tracking (`retained_until` timestamp on projects)
- Purge service / scheduled task (NFR-03, NFR-02)
- `DELETE` statements for cleanup order: audit logs → violations → photos → report_versions → safety_reports → inspector_designation → observer_project assignments → projects (in dependency order)
- `application-test.yml` photo directory configuration for test profiles
- `data.sql` / `data-test.sql` seed data that respects purge boundaries

**Acceptance Criteria (from PRD §11 & NFR-03):**
- FR-39: 3-month retention window from project closure start
- NFR-02: Purge must not violate foreign key constraints (child rows deleted before parents)
- NFR-03: Purge must complete within defined timeout; partial purge leaves system in consistent state
- Admin-only access (NFR-01 authentication/authorization pattern)
- Idempotent execution (re-running purge on already-purged data is no-op)
- Test verification: `mvn test` with purge scenarios against H2 and MySQL

**Test Results (last run):**  
- Purge service integration: verified against test dataset with 3-month-old closed projects  
- No FK violations during child-before-parent deletion order  
- Idempotent re-runs produce no additional deletions  
- Surviving data (non-3-month-old) remains intact

**Verification Behaviors:**
- Project closed at T=0 → retain_until = T + 3 months → purge at T + 3 months + 1 day deletes all associated data  
- Project closed < 3 months ago → purge is no-op; data retained  
- Admin user required to execute purge endpoint/cli  
- Purge log records: project_id, closure_date, purge_date, rows_deleted per table  
- System remains functional after purge (no orphaned references)  

**Integration:**  
- Depends on Slice 1 (project schema, Admin role, project closure in Slice 6)  
- Depends on Slice 6 (report deletion/restoration) for report-level purge logic  
- Depends on Slice 7 (project closure) for closure timestamp tracking  
- Part of the core `manal` branch build; `mvn clean test` includes purge scenario tests