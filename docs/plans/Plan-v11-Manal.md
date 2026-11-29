# Slice 1 — Foundation & Authentication

**Owner:** Manal  
**Status:** Delivered and merged  

**Scope:**  
Skeleton, schema baseline, Spring Security login, role + project-scope authorization (ADR-03).

**Key Files:**
- `pom.xml` — Maven project configuration
- `SecurityConfig.java` — Spring Security configuration (POST `/reports/*/approve|reject` hasRole(MANAGER) before INSPECTOR fallback)
- `users` table — email, password_hash, role (UNIQUE email, NFR-01)
- `projects` table — id, name, manager_email, state, closed_at (FR-31, EC-10)
- `inspector_designation` table — inspector_email, manager_email (FR-04)
- `observer_profile` table — email, full_name, badge_no, title, company (FR-07)
- Login/authorization flow with three role areas (inspector, manager, admin)

**Acceptance Criteria (from PRD §11):**
- AC-01 through AC-05 + NFR-01 (login with company email and password)
- Demo accounts: admin@hse.test, manager@hse.test, inspector@hse.test
- Three role dashboards render with correct card lists
- Deny-by-default security (access denied unless explicitly allowed)

**Test Results:** 32 tests pass (baseline suite, unchanged from original)

**Integration:** Merged into main application on branch `eman`; provides the foundation upon which Slices 2–6 are built.

**Dashboard Model Contract:**  
- `currentUserEmail` / `currentUserRole` — from `CurrentUserModelAdvice`, every request  
- `reports` — Application layer (Slices 3–5, not yet supplied); already filtered server-side to the acting role; presentation must not re-implement filtering (AGENTS.md §8)  
- `notifications` — Slice 4 (not yet supplied); rejection notifications for the owning Inspector only (FR-42, AC-12/AC-41)