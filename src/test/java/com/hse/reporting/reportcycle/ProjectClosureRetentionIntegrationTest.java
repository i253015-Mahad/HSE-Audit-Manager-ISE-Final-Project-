package com.hse.reporting.reportcycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.hse.reporting.projectmanagement.ProjectReportSummary;
import com.hse.reporting.projectmanagement.RetentionPurgeService;

/**
 * Project closure (FR-32…FR-36, AC-27, AC-28), Manager-reassignment audit
 * (FR-45, FR-46, AC-38) and the three-month retention purge (FR-39, NFR-03, AC-30).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectClosureRetentionIntegrationTest extends ReportCycleTestSupport {

    @Autowired
    private ProjectReportSummary reportSummary;
    @Autowired
    private RetentionPurgeService retention;
    @Value("${hse.photos.directory}")
    private String photoDirectory;

    private final List<Long> auditedProjects = new ArrayList<>();

    @AfterEach
    void removeAudit() {
        for (Long id : auditedProjects) {
            jdbc.update("delete from audit_history where project_id = ?", id);
        }
        jdbc.update("delete from audit_history where actor_email = ?", ADMIN_EMAIL);
    }

    private void adminPost(String url, String... params) throws Exception {
        var request = post(url).with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf());
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        mockMvc.perform(request).andExpect(status().is3xxRedirection());
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private void closeAt(long projectId, LocalDateTime closedAt) {
        jdbc.update("update projects set state = 'CLOSED', closed_at = ? where id = ?",
            Timestamp.valueOf(closedAt), projectId);
    }

    // ------------------------------------------------------------ closure

    @Test
    void confirmedClosureClosesOpenDiscardsPendingAndAudits() throws Exception {
        long project = createProject();
        long open = submitReport(project, "Open " + System.nanoTime());
        approve(open);
        long pending = submitReportWithPhoto(project, "Pending " + System.nanoTime());
        String file = jdbc.queryForObject(
            "select stored_file_name from photograph_evidence where violation_id in "
                + "(select id from safety_violation where report_id = ?)", String.class, pending);
        assertTrue(Files.exists(Path.of(photoDirectory).resolve(file)));
        assertEquals(1, reportSummary.countOpen(project));
        assertEquals(1, reportSummary.countPending(project));

        adminPost("/projects/" + project + "/close", "confirm", "true");

        assertEquals("CLOSED", jdbc.queryForObject("select state from projects where id = ?", String.class, project));
        assertEquals("CLOSED", jdbc.queryForObject(
            "select progress_status from safety_report where id = ?", String.class, open));
        assertEquals(0, count("select count(*) from safety_report where id = ?", pending), "pending discarded");
        assertEquals(0, versionCount(pending));
        assertFalse(Files.exists(Path.of(photoDirectory).resolve(file)), "discarded photo file removed");
        assertEquals(1, count("select count(*) from audit_history where report_id = ? and action_type = 'REPORT_CLOSED' and actor_email = ?",
            open, ADMIN_EMAIL));
    }

    @Test
    void decliningClosureChangesNothing() throws Exception {
        long project = createProject();
        long pending = submitReport(project, "Declined " + System.nanoTime());

        adminPost("/projects/" + project + "/close", "confirm", "false");

        assertEquals("OPEN", jdbc.queryForObject("select state from projects where id = ?", String.class, project));
        assertEquals(1, count("select count(*) from safety_report where id = ?", pending));
    }

    // ------------------------------------------------------------ reassignment audit

    @Test
    void managerReassignmentWritesAuditEntry() throws Exception {
        long project = createProject();
        auditedProjects.add(project);

        adminPost("/projects/" + project + "/manager", "managerEmail", OTHER_MANAGER_EMAIL);

        assertEquals(1, count("select count(*) from audit_history where project_id = ? "
            + "and action_type = 'MANAGER_REASSIGNED' and actor_email = ?", project, ADMIN_EMAIL));
        String detail = jdbc.queryForObject(
            "select detail from audit_history where project_id = ?", String.class, project);
        assertTrue(detail.contains(CYCLE_MANAGER_EMAIL) && detail.contains(OTHER_MANAGER_EMAIL), detail);
    }

    // ------------------------------------------------------------ retention purge

    @Test
    void purgeRemovesAllDataOfExpiredProjectAndKeepsRecentOne() throws Exception {
        long expired = createProject();
        long recent = createProject();
        auditedProjects.add(expired);

        long open = submitReportWithPhoto(expired, "Purge open " + System.nanoTime());
        approve(open);
        long closed = submitReport(expired, "Purge closed " + System.nanoTime());
        approve(closed);
        mockMvc.perform(post("/reports/" + closed + "/close")
            .with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/reports/" + closed + "/delete")
            .with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
        jdbc.update("insert into corrective_action (report_id, description, recorded_by, updated_at) values (?, 'fix', ?, ?)",
            closed, ADMIN_EMAIL, Timestamp.valueOf(LocalDateTime.now()));
        long rejected = submitReport(expired, "Purge rejected " + System.nanoTime());
        reject(rejected, "Not clear");
        adminPost("/projects/" + expired + "/manager", "managerEmail", OTHER_MANAGER_EMAIL);

        long keep = submitReport(recent, "Keep " + System.nanoTime());
        String file = jdbc.queryForObject(
            "select stored_file_name from photograph_evidence where violation_id in "
                + "(select id from safety_violation where report_id = ?)", String.class, open);

        LocalDateTime now = LocalDateTime.now();
        closeAt(expired, now.minusMonths(3).minusMinutes(1));
        closeAt(recent, now.minusMonths(3).plusDays(1));
        retention.purgeExpired(now);

        assertEquals(0, count("select count(*) from projects where id = ?", expired));
        for (long id : new long[] {open, closed, rejected}) {
            assertEquals(0, count("select count(*) from safety_report where id = ?", id));
            assertEquals(0, count("select count(*) from safety_violation where report_id = ?", id));
            assertEquals(0, versionCount(id));
            assertEquals(0, notificationCount(id));
            assertEquals(0, count("select count(*) from corrective_action where report_id = ?", id));
            assertEquals(0, count("select count(*) from audit_history where report_id = ?", id));
        }
        assertEquals(0, count("select count(*) from audit_history where project_id = ?", expired));
        assertFalse(Files.exists(Path.of(photoDirectory).resolve(file)), "photo file removed");

        assertEquals(1, count("select count(*) from projects where id = ?", recent), "retained inside 3 months");
        assertEquals(1, count("select count(*) from safety_report where id = ?", keep));
    }

    @Test
    void openProjectIsNeverPurged() {
        long project = createProject();

        retention.purgeExpired(LocalDateTime.now().plusYears(10));

        assertEquals(1, count("select count(*) from projects where id = ?", project));
    }
}
