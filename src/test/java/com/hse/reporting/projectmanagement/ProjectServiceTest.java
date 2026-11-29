package com.hse.reporting.projectmanagement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice 6 — ProjectService unit tests (EC-10, EC-13, EC-36, FR-30…FR-36).
 *
 * <p>NOTE: not runnable until Manal's application skeleton (pom.xml with
 * JUnit) lands — reported honestly per AGENTS.md §14 Step 6. Uses an
 * in-memory {@link ProjectStore} fake and a recording
 * {@link ProjectReportSummary} fake, so no Spring context is required.
 */
class ProjectServiceTest {

    /** In-memory store fake. */
    private static class InMemoryProjectStore implements ProjectStore {
        private final Map<Long, Project> rows = new HashMap<>();
        private long seq = 0;

        @Override
        public boolean existsByName(String name) {
            return rows.values().stream().anyMatch(p -> p.getName().equals(name));
        }

        @Override
        public Optional<Project> find(Long id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public Project save(Project project) {
            if (project.getId() == null) {
                project.setIdForTest(++seq);
            }
            rows.put(project.getId(), project);
            return project;
        }

        @Override
        public void delete(Project project) {
            rows.remove(project.getId());
        }

        @Override
        public List<Project> findAll() {
            return new ArrayList<>(rows.values());
        }

        @Override
        public List<Project> search(String q, Project.State state) {
            String needle = q == null ? "" : q.toLowerCase();
            return rows.values().stream()
                    .filter(p -> state == null || p.getState() == state)
                    .filter(p -> q == null
                            || p.getName().toLowerCase().contains(needle)
                            || (p.getManagerEmail() != null
                                && p.getManagerEmail().toLowerCase().contains(needle)))
                    .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                    .collect(java.util.stream.Collectors.toList());
        }
    }

    /** Recording port fake — captures closure side-effect calls (FR-33/FR-35). */
    private static class RecordingReportSummary implements ProjectReportSummary {
        long open = 0;
        long pending = 0;
        final List<String> calls = new ArrayList<>();

        @Override
        public long countOpen(Long projectId) {
            return open;
        }

        @Override
        public long countPending(Long projectId) {
            return pending;
        }

        @Override
        public void closeAllOpen(Long projectId) {
            calls.add("closeAllOpen:" + projectId);
            open = 0;
        }

        @Override
        public void discardPending(Long projectId) {
            calls.add("discardPending:" + projectId);
            pending = 0;
        }
    }

    /** Recording audit port fake — captures Manager reassignments (FR-45 / FR-46). */
    private static class RecordingAuditTrail implements ProjectAuditTrail {
        final List<String> entries = new ArrayList<>();

        @Override
        public void managerReassigned(Long projectId, String projectName, String previousManager,
                                      String newManager) {
            entries.add(projectId + "|" + projectName + "|" + previousManager + "|" + newManager);
        }
    }

    private InMemoryProjectStore store;
    private RecordingReportSummary reports;
    private RecordingAuditTrail audit;
    private ProjectService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryProjectStore();
        reports = new RecordingReportSummary();
        audit = new RecordingAuditTrail();
        service = new ProjectService(store, reports, email -> true, audit);
    }

    // ------------------------------------------------------------ FR-30 / EC-36

    @Test
    @DisplayName("FR-30: Admin creates a project - OPEN, no Manager yet")
    void createProjectStartsOpenWithoutManager() {
        Project p = service.create("Tower B - Structural Works");

        assertNotNull(p.getId());
        assertEquals("Tower B - Structural Works", p.getName());
        assertEquals(Project.State.OPEN, p.getState());
        assertNull(p.getManagerEmail());
        assertNull(p.getClosedAt());
    }

    @Test
    @DisplayName("EC-36: duplicate name refused and the message names the duplicate")
    void duplicateNameRefusedWithMessageNamingIt() {
        service.create("Tower B");

        DuplicateProjectNameException e =
                assertThrows(DuplicateProjectNameException.class, () -> service.create("Tower B"));

        assertTrue(e.getMessage().contains("Tower B"),
                "EC-36 requires the message to say the name: " + e.getMessage());
        assertEquals("Tower B", e.getDuplicateName());
    }

    @Test
    @DisplayName("FR-31: blank name refused")
    void blankNameRefused() {
        assertThrows(ProjectValidationException.class, () -> service.create("   "));
    }

    // ------------------------------------------------------------ FR-31 / EC-10

    @Test
    @DisplayName("FR-31: first Manager assigned after creation")
    void assignFirstManager() {
        Project p = service.create("Warehouse");

        Project updated = service.assignManager(p.getId(), "manager@example.com");

        assertEquals("manager@example.com", updated.getManagerEmail());
    }

    @Test
    @DisplayName("EC-10: a second Manager is refused while one exists")
    void secondManagerRefused() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "first@example.com");

        ManagerAlreadyAssignedException e = assertThrows(
                ManagerAlreadyAssignedException.class,
                () -> service.assignManager(p.getId(), "second@example.com"));

        assertTrue(e.getMessage().contains("first@example.com"),
                "should name the current Manager: " + e.getMessage());
        assertEquals("first@example.com", service.get(p.getId()).getManagerEmail());
    }

    @Test
    @DisplayName("FR-31/FR-45: reassign while open replaces the Manager")
    void reassignWhileOpenReplacesManager() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "old@example.com");

        Project updated = service.reassignManager(p.getId(), "new@example.com");

        assertEquals("new@example.com", updated.getManagerEmail());
        assertTrue(updated.isOpen());
    }

    @Test
    @DisplayName("FR-31: reassign with no Manager yet is refused - assign first")
    void reassignWithoutManagerRefused() {
        Project p = service.create("Warehouse");

        assertThrows(ProjectValidationException.class,
                () -> service.reassignManager(p.getId(), "new@example.com"));
    }

    @Test
    @DisplayName("FR-45: reassigning the Manager who already holds the project is refused (case-insensitive)")
    void reassigningSameManagerRefused() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "old@example.com");

        ProjectValidationException e = assertThrows(ProjectValidationException.class,
                () -> service.reassignManager(p.getId(), "OLD@example.com"));

        assertTrue(e.getMessage().contains("is already the Manager"), e.getMessage());
        assertEquals("old@example.com", service.get(p.getId()).getManagerEmail(),
                "nothing may change");
    }

    // ------------------------------------------------------------ BR-19 (Manager directory)

    @Test
    @DisplayName("BR-19: assignment refused when the email is not a Manager account")
    void nonManagerEmailRefusedOnAssign() {
        Project p = service.create("Warehouse");
        ProjectService strict = new ProjectService(store, reports, email -> false, audit);

        ProjectValidationException e = assertThrows(ProjectValidationException.class,
                () -> strict.assignManager(p.getId(), "someone@example.com"));

        assertTrue(e.getMessage().contains("someone@example.com"),
                "should name the rejected email: " + e.getMessage());
        assertNull(service.get(p.getId()).getManagerEmail(), "nothing must be persisted");
    }

    @Test
    @DisplayName("BR-19: reassignment refused for a non-Manager account - old Manager kept")
    void nonManagerEmailRefusedOnReassign() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "old@example.com");
        ProjectService strict = new ProjectService(store, reports, email -> false, audit);

        assertThrows(ProjectValidationException.class,
                () -> strict.reassignManager(p.getId(), "inspector@example.com"));

        assertEquals("old@example.com", service.get(p.getId()).getManagerEmail());
    }

    @Test
    @DisplayName("BR-19: blank email refused before the directory is consulted")
    void blankEmailRefusedBeforeDirectoryLookup() {
        Project p = service.create("Warehouse");
        ProjectService strict = new ProjectService(store, reports,
                email -> { throw new AssertionError("directory must not be consulted for blank input"); }, audit);

        assertThrows(ProjectValidationException.class,
                () -> strict.assignManager(p.getId(), "   "));
    }

    // ------------------------------------------------------------ FR-32...FR-35

    @Test
    @DisplayName("FR-32/FR-35: warning inputs come from the report port")
    void warningCountsComeFromPort() {
        Project p = service.create("Warehouse");
        reports.open = 4;
        reports.pending = 2;

        assertEquals(4, service.countOpenReports(p.getId()));
        assertEquals(2, service.countPendingReports(p.getId()));
    }

    @Test
    @DisplayName("FR-33/FR-35/AC-27/AC-28: confirm closes Open, discards Pending, closes project, stamps closedAt")
    void confirmedClosureRunsFullSequence() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "m@example.com");
        reports.open = 3;
        reports.pending = 1;

        Project closed = service.closeConfirmed(p.getId());

        assertEquals(Project.State.CLOSED, closed.getState());
        assertNotNull(closed.getClosedAt(), "NFR-03: exact closure timestamp starts retention");
        assertEquals(List.of("closeAllOpen:" + p.getId(), "discardPending:" + p.getId()),
                reports.calls, "both report side-effects must run, in order");
        assertEquals(0, reports.open);
        assertEquals(0, reports.pending);
    }

    @Test
    @DisplayName("EC-13: declining closure (never calling closeConfirmed) changes nothing")
    void decliningClosureChangesNothing() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "m@example.com");
        reports.open = 2;
        reports.pending = 5;

        // FR-34 decline path = controller never invokes closeConfirmed.
        Project unchanged = service.get(p.getId());

        assertTrue(unchanged.isOpen());
        assertNull(unchanged.getClosedAt());
        assertTrue(reports.calls.isEmpty(), "no report side-effects on decline");
        assertEquals(2, service.countOpenReports(p.getId()));
        assertEquals(5, service.countPendingReports(p.getId()));
    }

    // ------------------------------------------------------------ FR-36

    @Test
    @DisplayName("FR-36: a closed project cannot be changed (assign, reassign, re-close)")
    void closedProjectIsImmutable() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "m@example.com");
        service.closeConfirmed(p.getId());

        assertThrows(ProjectValidationException.class,
                () -> service.assignManager(p.getId(), "other@example.com"));
        assertThrows(ProjectValidationException.class,
                () -> service.reassignManager(p.getId(), "other@example.com"));
        assertThrows(ProjectValidationException.class,
                () -> service.closeConfirmed(p.getId()));
    }

    // ------------------------------------------------------------ misc

    @Test
    @DisplayName("EC-09: a new project has no Manager (reports must refuse it until assigned)")
    void newProjectHasNoManager() {
        Project p = service.create("Bridge Deck");
        assertNull(p.getManagerEmail());
        assertFalse(p.getManagerEmail() != null && !p.getManagerEmail().isBlank());
    }

    @Test
    @DisplayName("ProjectNotFoundException for unknown id")
    void unknownProjectNotFound() {
        assertThrows(ProjectNotFoundException.class, () -> service.get(999L));
    }

    // ------------------------------------------------------------ list filters (GET ?q=&state=)

    @Test
    @DisplayName("Filters: blank q and blank/unknown state mean no restriction")
    void blankFiltersReturnEverything() {
        service.create("Alpha");
        service.create("Beta");

        assertEquals(2, service.findMatching(null, null).size());
        assertEquals(2, service.findMatching("", "").size());
        assertEquals(2, service.findMatching("   ", "   ").size());
        assertEquals(2, service.findMatching(null, "NOT_A_STATE").size(),
                "a hand-edited URL must degrade to the full list, not throw");
    }

    @Test
    @DisplayName("Filters: q is a case-insensitive substring of the name")
    void textMatchesProjectNameIgnoringCase() {
        service.create("Warehouse Extension");
        service.create("Site A Laboratory");

        List<Project> hits = service.findMatching("warehouse", "");

        assertEquals(1, hits.size());
        assertEquals("Warehouse Extension", hits.get(0).getName());
        assertTrue(service.findMatching("nothing matches", "").isEmpty());
    }

    @Test
    @DisplayName("Filters: q also matches the manager email")
    void textMatchesManagerEmail() {
        Project p = service.create("Head Office Fit-Out");
        service.assignManager(p.getId(), "mahadwaqas28@gmail.com");
        service.create("Site A Laboratory");

        List<Project> hits = service.findMatching("MAHADWAQAS", "");

        assertEquals(1, hits.size());
        assertEquals("Head Office Fit-Out", hits.get(0).getName());
    }

    @Test
    @DisplayName("Filters: state narrows, and combines with q")
    void stateNarrowsAndCombinesWithText() {
        service.create("Warehouse");
        service.create("Legacy Yard");
        service.closeConfirmed(service.create("Old Plant").getId());

        assertEquals(List.of(Project.State.OPEN, Project.State.OPEN),
                service.findMatching(null, "OPEN").stream().map(Project::getState).toList());
        assertEquals(1, service.findMatching(null, "closed").size(),
                "state parsing is case-insensitive for hand-edited URLs");
        assertEquals(Project.State.CLOSED,
                service.findMatching("old plant", "CLOSED").get(0).getState());
        assertTrue(service.findMatching("warehouse", "CLOSED").isEmpty(),
                "q and state must BOTH match");
        assertTrue(service.findMatching(null, "CLOSED").stream().noneMatch(Project::isOpen));
    }

    @Test
    @DisplayName("FR-45/FR-46: a Manager reassignment is audited with project and both Managers")
    void reassignmentIsAudited() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "old@example.com");
        assertTrue(audit.entries.isEmpty(), "first assignment is not a reassignment");

        service.reassignManager(p.getId(), "new@example.com");

        assertEquals(List.of(p.getId() + "|Warehouse|old@example.com|new@example.com"), audit.entries);
    }

    @Test
    @DisplayName("FR-45: a refused reassignment writes no audit entry")
    void refusedReassignmentIsNotAudited() {
        Project p = service.create("Warehouse");
        service.assignManager(p.getId(), "old@example.com");

        assertThrows(ProjectValidationException.class,
                () -> service.reassignManager(p.getId(), "OLD@example.com"));

        assertTrue(audit.entries.isEmpty());
    }

    @Test
    @DisplayName("NFR-03: retention expires exactly three months after the closure timestamp")
    void retentionExpiresThreeMonthsAfterClosure() {
        Project p = service.create("Old Plant");
        assertFalse(p.isRetentionExpired(java.time.LocalDateTime.now()), "open project never expires");
        service.closeConfirmed(p.getId());
        java.time.LocalDateTime closed = p.getClosedAt();

        assertEquals(closed.plusMonths(3), p.getPurgeAt());
        assertFalse(p.isRetentionExpired(closed.plusMonths(3).minusSeconds(1)));
        assertTrue(p.isRetentionExpired(closed.plusMonths(3)));
    }
}
