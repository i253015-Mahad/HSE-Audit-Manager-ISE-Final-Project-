package com.hse.reporting.reportcycle;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * FR-46 / AC-40: the Admin-only audit-history view.
 *
 * <p>Audit rows are shared through the H2 context, so each test tracks its own
 * report id and removes only those rows afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditHistoryIntegrationTest extends ReportCycleTestSupport {

    private final List<Long> trackedIds = new ArrayList<>();

    @AfterEach
    void removeAuditRows() {
        for (Long id : trackedIds) {
            jdbc.update("delete from audit_history where report_id = ?", id);
        }
        trackedIds.clear();
    }

    private long track(long id) {
        trackedIds.add(id);
        return id;
    }

    private void adminClose(long id) throws Exception {
        mockMvc.perform(post("/reports/" + id + "/close")
                .with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());
    }

    @Test
    void adminSeesClosureDeletionAndRestorationWithActorAndReference() throws Exception {
        long id = track(submitReport(createProject(), "Audit " + System.nanoTime()));
        approve(id);
        adminClose(id);
        mockMvc.perform(post("/reports/" + id + "/delete")
                .with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/reports/deleted/" + id + "/restore")
                .with(user(ADMIN_EMAIL).roles("ADMIN")).with(csrf()))
            .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/audit").with(user(ADMIN_EMAIL).roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Audit history")))
            .andExpect(content().string(containsString(ADMIN_EMAIL)))
            .andExpect(content().string(containsString("REPORT_CLOSED")))
            .andExpect(content().string(containsString("REPORT_DELETED")))
            .andExpect(content().string(containsString("REPORT_RESTORED")))
            .andExpect(content().string(containsString(reference(id))));
    }

    @Test
    void managerAndInspectorCannotViewAuditHistory() throws Exception {
        for (String[] actor : new String[][] {
                {CYCLE_MANAGER_EMAIL, "MANAGER"}, {INSPECTOR_EMAIL, "INSPECTOR"}}) {
            mockMvc.perform(get("/audit").with(user(actor[0]).roles(actor[1])))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void auditNavigationLinkOnlyShownToAdmin() throws Exception {
        mockMvc.perform(get("/admin").with(user(ADMIN_EMAIL).roles("ADMIN")))
            .andExpect(content().string(containsString("href=\"/audit\"")));
        mockMvc.perform(get("/manager").with(user(CYCLE_MANAGER_EMAIL).roles("MANAGER")))
            .andExpect(content().string(not(containsString("href=\"/audit\""))));
    }
}
