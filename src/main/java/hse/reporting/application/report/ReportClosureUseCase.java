package hse.reporting.application.report;

import com.hse.reporting.application.ActorContext;
import com.hse.reporting.projectmanagement.access.ProjectAccessQueries;
import com.hse.reporting.useraccess.access.Actor;
import com.hse.reporting.useraccess.access.AuthorizationDeniedException;
import com.hse.reporting.useraccess.domain.Role;
import hse.reporting.audit.AuditService;
import hse.reporting.common.BusinessRuleException;
import hse.reporting.report.CorrectiveActionService;
import hse.reporting.report.SafetyReport;
import hse.reporting.report.SafetyReportRepository;
import hse.reporting.report.SafetyReportService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Admin corrective-action workflow (FR-18…FR-22, FR-46, AC-18…AC-21, AC-40). Every operation
 * re-checks role, report state and project state here; the view only hides buttons (ASR-01).
 */
@Service
public class ReportClosureUseCase {

    private final SafetyReportRepository reports;
    private final SafetyReportService reportService;
    private final CorrectiveActionService actions;
    private final AuditService audit;
    private final ProjectAccessQueries projectAccess;
    private final ActorContext actorContext;

    public ReportClosureUseCase(SafetyReportRepository reports, SafetyReportService reportService,
                                CorrectiveActionService actions, AuditService audit,
                                ProjectAccessQueries projectAccess, ActorContext actorContext) {
        this.reports = reports;
        this.reportService = reportService;
        this.actions = actions;
        this.audit = audit;
        this.projectAccess = projectAccess;
        this.actorContext = actorContext;
    }

    /** FR-20: record or edit corrective action while the report is Open. */
    @Transactional
    public void saveCorrectiveAction(Long reportId, String description) {
        Actor actor = actorContext.currentActor();
        actions.save(requireChangeable(reportId, actor).getId(), description, actor.email());
    }

    /** FR-20: delete corrective action while the report is Open. */
    @Transactional
    public void deleteCorrectiveAction(Long reportId) {
        actions.delete(requireChangeable(reportId, actorContext.currentActor()).getId());
    }

    /** FR-18 / AC-18 / AC-20 / AC-40: Open becomes Closed, audited; the row lock serialises concurrent closes. */
    @Transactional
    public void close(Long reportId) {
        Actor actor = actorContext.currentActor();
        SafetyReport report = requireChangeable(reportId, actor);
        reportService.close(report);
        reports.saveAndFlush(report);
        audit.record(actor.email(), "REPORT_CLOSED", report.getId());
    }

    private SafetyReport requireChangeable(Long reportId, Actor actor) {
        if (actor.role() != Role.ADMIN) {
            throw new AuthorizationDeniedException("Only the HSE Engineer/Admin can manage corrective action.");
        }
        SafetyReport report = reports.lockApprovedById(reportId)
            .orElseThrow(() -> new AuthorizationDeniedException("This report does not exist or is not approved."));
        reportService.requireOpen(report);
        // FR-22: no report changes once the project is closed.
        if (projectAccess.projectsByIds(List.of(report.getProjectId())).stream().anyMatch(p -> !p.open())) {
            throw new BusinessRuleException("The project is closed, so its reports can no longer be changed.");
        }
        return report;
    }
}
