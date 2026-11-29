package com.hse.reporting.reportcycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import hse.reporting.report.ProgressStatus;

/** Slice 5: corrective action and closure (FR-18…FR-22, FR-47, AC-18, AC-19, AC-21, AC-40). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportClosureIntegrationTest extends ReportCycleTestSupport {

    private static final String ADMIN = ADMIN_EMAIL;

    private long openReport() throws Exception {
        long id = submitReport(createProject(), "Closure " + System.nanoTime());
        approve(id);
        return id;
    }

    private void adminPost(long id, String path, String... params) throws Exception {
        var request = post("/reports/" + id + path).with(user(ADMIN).roles("ADMIN")).with(csrf());
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        mockMvc.perform(request).andExpect(status().is3xxRedirection());
    }

    @Test
    void adminRecordsEditsDeletesCorrectiveActionWhileOpen_thenClosesWithAudit() throws Exception {
        long id = openReport();
        adminPost(id, "/corrective-action", "description", "Fit guardrail");
        adminPost(id, "/corrective-action", "description", "Fit guardrail and retrain");
        mockMvc.perform(get("/reports/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(containsString("Fit guardrail and retrain")))
            .andExpect(content().string(containsString("Close report")));
        adminPost(id, "/corrective-action/delete");
        assertThat(jdbc.queryForObject("select count(*) from corrective_action where report_id = ?",
            Integer.class, id)).isZero();

        adminPost(id, "/corrective-action", "description", "Final fix");
        adminPost(id, "/close");
        assertThat(report(id).getProgressStatus()).isEqualTo(ProgressStatus.CLOSED);
        assertThat(jdbc.queryForObject(
            "select count(*) from audit_history where report_id = ? and action_type = 'REPORT_CLOSED' and actor_email = ?",
            Integer.class, id, ADMIN)).isEqualTo(1);

        // FR-19/FR-20: Closed is immutable — no edit, delete, or second close.
        mockMvc.perform(post("/reports/" + id + "/corrective-action").param("description", "x")
            .with(user(ADMIN).roles("ADMIN")).with(csrf())).andExpect(content().string(containsString("not Open")));
        mockMvc.perform(post("/reports/" + id + "/close").with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(content().string(containsString("not Open")));
        assertThat(jdbc.queryForObject("select count(*) from audit_history where report_id = ?",
            Integer.class, id)).isEqualTo(1);
        mockMvc.perform(get("/reports/" + id).with(user(ADMIN).roles("ADMIN")))
            .andExpect(content().string(not(containsString("Close report"))));
        jdbc.update("delete from corrective_action where report_id = ?", id);
        jdbc.update("delete from audit_history where report_id = ?", id);
    }

    @Test
    void managerSeesCorrectiveActionInspectorDoesNotAndNeitherCanChangeIt() throws Exception {
        long id = openReport();
        adminPost(id, "/corrective-action", "description", "Secret-fix-42");

        mockMvc.perform(get("/reports/" + id).with(user(CYCLE_MANAGER_EMAIL).roles("MANAGER")))
            .andExpect(content().string(containsString("Secret-fix-42")))
            .andExpect(content().string(not(containsString("Save corrective action"))));
        mockMvc.perform(get("/reports/" + id).with(user(INSPECTOR_EMAIL).roles("INSPECTOR")))
            .andExpect(content().string(not(containsString("Secret-fix-42"))));
        mockMvc.perform(get("/reports/" + id).with(user(OTHER_MANAGER_EMAIL).roles("MANAGER")))
            .andExpect(status().isForbidden());

        for (String role : new String[] {"MANAGER", "INSPECTOR"}) {
            mockMvc.perform(post("/reports/" + id + "/close").with(user("x@hse.local").roles(role)).with(csrf()))
                .andExpect(status().isForbidden());
        }
        assertThat(report(id).getProgressStatus()).isEqualTo(ProgressStatus.OPEN);
        jdbc.update("delete from corrective_action where report_id = ?", id);
    }

    @Test
    void closeBlockedAfterProjectClosed() throws Exception {
        long projectId = createProject();
        long id = submitReport(projectId, "Closed project " + System.nanoTime());
        approve(id);
        jdbc.update("update projects set state = 'CLOSED' where id = ?", projectId);
        mockMvc.perform(post("/reports/" + id + "/close").with(user(ADMIN).roles("ADMIN")).with(csrf()))
            .andExpect(content().string(containsString("project is closed")));
        assertThat(report(id).getProgressStatus()).isEqualTo(ProgressStatus.OPEN);
    }
}
