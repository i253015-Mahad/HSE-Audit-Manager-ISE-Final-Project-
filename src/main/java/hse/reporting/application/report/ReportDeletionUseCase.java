package hse.reporting.application.report;

import com.hse.reporting.application.ActorContext;
import com.hse.reporting.projectmanagement.access.ProjectAccessQueries;
import com.hse.reporting.projectmanagement.access.ProjectAccessQueries.ProjectSummary;
import com.hse.reporting.useraccess.access.Actor;
import com.hse.reporting.useraccess.access.AuthorizationDeniedException;
import com.hse.reporting.useraccess.domain.Role;
import hse.reporting.audit.AuditService;
import hse.reporting.common.BusinessRuleException;
import hse.reporting.report.SafetyReport;
import hse.reporting.report.SafetyReportRepository;
import hse.reporting.report.SafetyReportService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Admin report deletion and restoration (FR-23…FR-29, BR-08…BR-10,
 * AC-22…AC-25).
 *
 * <p>Every operation re-checks role, report state and project state here;
 * the view only hides the button (ASR-01). Deletion is a soft delete that
 * retains the report's Closed status and moves it to the Admin-only Deleted
 * tab; restoration reverses that flag. Corrective action, version history and
 * photographs remain attached throughout.
 */
@Service
public class ReportDeletionUseCase {

    private final SafetyReportRepository reports;
    private final SafetyReportService reportService;
    private final AuditService audit;
    private final ProjectAccessQueries projectAccess;
    private final ActorContext actorContext;

    public ReportDeletionUseCase(SafetyReportRepository reports,
                                 SafetyReportService reportService,
                                 AuditService audit,
                                 ProjectAccessQueries projectAccess,
                                 ActorContext actorContext) {
        this.reports = reports;
        this.reportService = reportService;
        this.audit = audit;
        this.projectAccess = projectAccess;
        this.actorContext = actorContext;
    }

    /** FR-23 / BR-08: delete an eligible Closed report while its project is open. */
    @Transactional
    public void delete(Long reportId) {
        Actor actor = actorContext.currentActor();
        if (actor.role() != Role.ADMIN) {
            throw new AuthorizationDeniedException("Only the HSE Engineer/Admin can delete reports.");
        }

        SafetyReport report = reports.lockById(reportId)
            .orElseThrow(() -> new AuthorizationDeniedException("This report does not exist."));
        // Project state is checked BEFORE any mutation so a refusal after
        // closure leaves the entity untouched (FR-23, FR-29).
        requireProjectOpen(report.getProjectId());
        reportService.delete(report);
        reports.saveAndFlush(report);
        audit.record(actor.email(), "REPORT_DELETED", report.getId());
    }

    /** FR-27 / BR-10 / EC-21: Admin restores a deleted report while its project is open. */
    @Transactional
    public void restore(Long reportId) {
        Actor actor = actorContext.currentActor();
        if (actor.role() != Role.ADMIN) {
            throw new AuthorizationDeniedException("Only the HSE Engineer/Admin can restore reports.");
        }

        SafetyReport report = reports.lockDeletedById(reportId)
            .orElseThrow(() -> new AuthorizationDeniedException("This deleted report does not exist."));
        // As with deletion, check project state BEFORE mutating so a refusal
        // cannot leave a half-changed entity (FR-29, BR-10, EC-22).
        requireProjectOpen(report.getProjectId());
        reportService.restore(report);
        reports.saveAndFlush(report);
        audit.record(actor.email(), "REPORT_RESTORED", report.getId());
    }

    /** FR-23 / FR-27 / FR-29: neither deletion nor restoration survives project closure. */
    private void requireProjectOpen(Long projectId) {
        ProjectSummary project = projectAccess.projectsByIds(List.of(projectId)).stream()
            .findFirst()
            .orElse(null);
        if (project == null || !project.open()) {
            throw new BusinessRuleException(
                "The project is closed, so its reports can no longer be deleted or restored.");
        }
    }
}
