package com.hse.reporting.reportcycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import hse.reporting.report.ProgressStatus;
import hse.reporting.report.SubmissionStatus;

/**
 * Slice 7 deletion and restoration (FR-23…FR-29, BR-08…BR-10, AC-22…AC-25,
 * EC-20…EC-23, FR-46, FR-47).
 *
 * <p>Every fixture uses a dedicated project and report id, and every audit /
 * corrective-action row is removed again in {@link #removeAuditRows()} so the
 * shared H2 context stays clean for the other cycle tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportDeletionRestoreIntegrationTest extends ReportCycleTestSupport {

    private static final String ADMIN = ADMIN_EMAIL;

    private final List<Long> trackedIds = new ArrayList<>();

    @AfterEach
    void removeAuditRows() {
        for (Long id : trackedIds) {
            jdbc.update("delete from audit_history where report_id = ?", id);
            jdbc.update("delete from corrective_action where report_id = ?", id);
        }
        trackedIds.clear();
    }

    // ------------------------------------------------------------------
    // fixtures / HTTP helpers
    // ------------------------------------------------------------------

    private long track(long id) {
        trackedIds.add(id);
        return id;
    }

    private long closedReport() throws Exception {
        long id = track(submitReport(createProject(), "Delete " + System.nanoTime()));
        approve(id);
        adminClose(id);
        return id;
    }

    private void adminClose(long id) throws Exception {
        mockMvc.perform(post("/reports/" + id + "/close")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());
    }

    private void adminDelete(long id) throws Exception {
        mockMvc.perform(post("/reports/" + id + "/delete")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reports/deleted/" + id));
    }

    private void adminRestore(long id) throws Exception {
        mockMvc.perform(post("/reports/deleted/" + id + "/restore")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/reports/" + id));
    }

    private boolean isDeleted(long id) {
        return reports.findById(id).orElseThrow().isDeleted();
    }

    private int auditCount(long id, String action) {
        Integer count = jdbc.queryForObject(
            "select count(*) from audit_history where report_id = ? and action_type = ?",
            Integer.class, id, action);
        return count == null ? 0 : count;
    }

    private int count(String sql, long id) {
        Integer count = jdbc.queryForObject(sql, Integer.class, id);
        return count == null ? 0 : count;
    }

    // ------------------------------------------------------------------
    // AC-23 — delete an eligible Closed report (FR-23, FR-25, FR-29)
    // ------------------------------------------------------------------

    @Test
    void ac23_adminDeletesClosedReportWhileProjectOpen() throws Exception {
        long id = closedReport();
        mockMvc.perform(get("/reports").with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(containsString(reference(id))));

        adminDelete(id);

        assertThat(isDeleted(id)).isTrue();
        // FR-25: deletion does not change the Closed status.
        assertThat(reports.findById(id).orElseThrow().getSubmissionStatus()).isEqualTo(SubmissionStatus.APPROVED);
        assertThat(reports.findById(id).orElseThrow().getProgressStatus()).isEqualTo(ProgressStatus.CLOSED);

        // Gone from every role's active list (FR-28) and from the active detail route.
        mockMvc.perform(get("/reports").with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(not(containsString(reference(id)))));
        mockMvc.perform(get("/reports").with(user(CYCLE_MANAGER_EMAIL).roles("MANAGER")))
            .andExpect(content().string(not(containsString(reference(id)))));
        mockMvc.perform(get("/reports").with(user(INSPECTOR_EMAIL).roles("INSPECTOR")))
            .andExpect(content().string(not(containsString(reference(id)))));
        mockMvc.perform(get("/reports/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isForbidden());

        // Present in the Admin-only Deleted tab, with the Restore control offered.
        mockMvc.perform(get("/reports/deleted").with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(reference(id))));
        mockMvc.perform(get("/reports/deleted/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Restore report")));

        assertThat(auditCount(id, "REPORT_DELETED")).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // AC-22 — ineligible states cannot be deleted (FR-24, BR-08)
    // ------------------------------------------------------------------

    @Test
    void ac22_adminCannotDeleteOpenPendingOrRejectedReports() throws Exception {
        long pending = track(submitReport(createProject(), "AC22 pending " + System.nanoTime()));
        long rejected = track(submitReport(createProject(), "AC22 rejected " + System.nanoTime()));
        reject(rejected, "Not adequate");
        long open = track(submitReport(createProject(), "AC22 open " + System.nanoTime()));
        approve(open);

        // FR-12/16: Admin cannot view Pending/Rejected reports at all, so those
        // attempts end in 403; the invariant checked below is that no deletion
        // happened. An Open report IS Admin-visible and gets the inline rule error.
        mockMvc.perform(post("/reports/" + pending + "/delete")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/reports/" + rejected + "/delete")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/reports/" + open + "/delete")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(content().string(containsString("must be Closed before it can be deleted")));

        assertThat(isDeleted(pending)).isFalse();
        assertThat(isDeleted(rejected)).isFalse();
        assertThat(isDeleted(open)).isFalse();
        assertThat(auditCount(pending, "REPORT_DELETED")).isZero();
        assertThat(auditCount(rejected, "REPORT_DELETED")).isZero();
        assertThat(auditCount(open, "REPORT_DELETED")).isZero();
    }

    // ------------------------------------------------------------------
    // AC-24 / EC-20 — the Deleted tab and its reports are Admin-only (FR-28)
    // ------------------------------------------------------------------

    @Test
    void ac24_managerAndInspectorCannotReachDeletedTabOrDeletedReport() throws Exception {
        long id = closedReport();
        adminDelete(id);

        for (String[] actor : new String[][] {
                {CYCLE_MANAGER_EMAIL, "MANAGER"}, {INSPECTOR_EMAIL, "INSPECTOR"}}) {
            mockMvc.perform(get("/reports/deleted").with(user(actor[0]).roles(actor[1])))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/reports/deleted/" + id).with(user(actor[0]).roles(actor[1])))
                .andExpect(status().isForbidden());
            mockMvc.perform(post("/reports/" + id + "/delete").with(user(actor[0]).roles(actor[1])).with(csrf()))
                .andExpect(status().isForbidden());
            mockMvc.perform(post("/reports/deleted/" + id + "/restore")
                    .with(user(actor[0]).roles(actor[1])).with(csrf()))
                .andExpect(status().isForbidden());
        }
        assertThat(isDeleted(id)).isTrue();
        assertThat(auditCount(id, "REPORT_RESTORED")).isZero();
    }

    // ------------------------------------------------------------------
    // AC-25 / EC-21 — restore while the project is open (FR-27, BR-10)
    // ------------------------------------------------------------------

    @Test
    void ac25_adminRestoresDeletedReportWhileProjectOpen() throws Exception {
        long id = closedReport();
        adminDelete(id);
        mockMvc.perform(get("/reports/deleted").with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(containsString(reference(id))));

        adminRestore(id);

        assertThat(isDeleted(id)).isFalse();
        assertThat(reports.findById(id).orElseThrow().getSubmissionStatus()).isEqualTo(SubmissionStatus.APPROVED);
        assertThat(reports.findById(id).orElseThrow().getProgressStatus()).isEqualTo(ProgressStatus.CLOSED);

        mockMvc.perform(get("/reports").with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(containsString(reference(id))));
        mockMvc.perform(get("/reports/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isOk());
        mockMvc.perform(get("/reports/deleted").with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(not(containsString(reference(id)))));

        assertThat(auditCount(id, "REPORT_DELETED")).isEqualTo(1);
        assertThat(auditCount(id, "REPORT_RESTORED")).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // EC-22 / EC-23 / FR-29 — project closure freezes the Deleted tab
    // ------------------------------------------------------------------

    @Test
    void ec23_adminCannotDeleteAfterProjectClosure() throws Exception {
        long id = closedReport();
        jdbc.update("update projects set state = 'CLOSED' where id = ?", report(id).getProjectId());

        mockMvc.perform(post("/reports/" + id + "/delete")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(content().string(containsString("project is closed")));

        assertThat(isDeleted(id)).isFalse();
        assertThat(auditCount(id, "REPORT_DELETED")).isZero();
    }

    @Test
    void ec22_adminCannotRestoreAfterProjectClosure() throws Exception {
        long id = closedReport();
        long projectId = reports.findById(id).orElseThrow().getProjectId();
        adminDelete(id);
        jdbc.update("update projects set state = 'CLOSED' where id = ?", projectId);

        // Deleted tab stays readable, but offers no Restore control (FR-29).
        mockMvc.perform(get("/reports/deleted/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Restore report"))));

        mockMvc.perform(post("/reports/deleted/" + id + "/restore")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(content().string(containsString("project is closed")));

        assertThat(isDeleted(id)).isTrue();
        assertThat(auditCount(id, "REPORT_RESTORED")).isZero();
    }

    // ------------------------------------------------------------------
    // FR-46 / FR-47 — audit entries and attached evidence survive both ways
    // ------------------------------------------------------------------

    @Test
    void auditAndPhotographVersionAndCorrectiveEvidenceSurviveDeleteAndRestore() throws Exception {
        long id = track(submitReportWithPhoto(createProject(), "Evidence " + System.nanoTime()));
        approve(id);
        mockMvc.perform(post("/reports/" + id + "/corrective-action")
                .with(user(ADMIN).roles("ADMIN")).with(csrf())
                .param("description", "Guardrail fitted"))
            .andExpect(status().is3xxRedirection());
        adminClose(id);

        String photoCountSql = "select count(*) from photograph_evidence p "
            + "join safety_violation v on p.violation_id = v.id where v.report_id = ?";
        int photosBefore = count(photoCountSql, id);
        int versionsBefore = versionCount(id);
        assertThat(photosBefore).isPositive();
        assertThat(versionsBefore).isPositive();
        assertThat(count("select count(*) from corrective_action where report_id = ?", id)).isEqualTo(1);

        adminDelete(id);

        assertThat(count(photoCountSql, id)).isEqualTo(photosBefore);
        assertThat(versionCount(id)).isEqualTo(versionsBefore);
        assertThat(count("select count(*) from corrective_action where report_id = ?", id)).isEqualTo(1);
        long photoId = jdbc.queryForObject("select p.id from photograph_evidence p "
            + "join safety_violation v on p.violation_id = v.id where v.report_id = ? limit 1",
            Long.class, id);
        mockMvc.perform(get("/reports/deleted/" + id + "/photos/" + photoId)
                .with(user(ADMIN).roles("ADMIN")))
            .andExpect(status().isOk());

        adminRestore(id);

        assertThat(count(photoCountSql, id)).isEqualTo(photosBefore);
        assertThat(versionCount(id)).isEqualTo(versionsBefore);
        assertThat(count("select count(*) from corrective_action where report_id = ?", id)).isEqualTo(1);
        assertThat(auditCount(id, "REPORT_DELETED")).isEqualTo(1);
        assertThat(auditCount(id, "REPORT_RESTORED")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
            "select count(*) from audit_history where report_id = ? and action_type = 'REPORT_RESTORED' and actor_email = ?",
            Integer.class, id, ADMIN)).isEqualTo(1);
    }

    @Test
    void liveReportCannotBeRestored() throws Exception {
        long id = closedReport();
        mockMvc.perform(post("/reports/deleted/" + id + "/restore")
                .with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(status().isForbidden());
        assertThat(isDeleted(id)).isFalse();
        assertThat(auditCount(id, "REPORT_RESTORED")).isZero();
    }
}
