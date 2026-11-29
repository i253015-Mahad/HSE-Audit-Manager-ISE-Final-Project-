package hse.reporting.application.report;

import com.hse.reporting.application.ActorContext;
import com.hse.reporting.projectmanagement.ProjectDataPurge;
import com.hse.reporting.projectmanagement.ProjectReportSummary;
import com.hse.reporting.useraccess.access.Actor;
import com.hse.reporting.useraccess.access.AuthorizationDeniedException;
import com.hse.reporting.useraccess.domain.Role;
import hse.reporting.audit.AuditService;
import hse.reporting.notification.NotificationRepository;
import hse.reporting.photo.PhotoStore;
import hse.reporting.photo.PhotographEvidence;
import hse.reporting.photo.PhotographEvidenceRepository;
import hse.reporting.report.CorrectiveActionRepository;
import hse.reporting.report.ReportVersionRepository;
import hse.reporting.report.SafetyReport;
import hse.reporting.report.SafetyReportRepository;
import hse.reporting.report.SafetyReportService;
import hse.reporting.report.SubmissionStatus;
import hse.reporting.report.Violation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * The report side of project closure and retention purge — the implementation of
 * the ports Project Management uses to reach Safety Report Management (ADR-02:
 * Project Management never touches report data itself).
 *
 * <ul>
 *   <li>Closure (flow 9.4): counts for the FR-32 / FR-35 warnings, auto-close of
 *       every Open report (FR-33, audited as {@code REPORT_CLOSED}) and discard of
 *       every Pending Approval report (FR-35).</li>
 *   <li>Purge (FR-39, NFR-03): removal of every report of the project in all states
 *       with its violations, versions, corrective action, notifications,
 *       photographs (rows and files) and audit history.</li>
 * </ul>
 * All methods join the caller's transaction ({@code ProjectService.closeConfirmed},
 * {@code RetentionPurgeService}); photograph files are deleted only after it
 * commits, so a rollback never leaves rows without their files.
 */
@Service
public class ProjectReportAdapter implements ProjectReportSummary, ProjectDataPurge {

    private static final Logger log = LoggerFactory.getLogger(ProjectReportAdapter.class);

    private final SafetyReportRepository reports;
    private final SafetyReportService reportService;
    private final PhotographEvidenceRepository photos;
    private final PhotoStore photoStore;
    private final ReportVersionRepository versions;
    private final CorrectiveActionRepository actions;
    private final NotificationRepository notifications;
    private final SubmissionTokenRepository tokens;
    private final AuditService audit;
    private final ActorContext actorContext;

    public ProjectReportAdapter(SafetyReportRepository reports, SafetyReportService reportService,
                                PhotographEvidenceRepository photos, PhotoStore photoStore,
                                ReportVersionRepository versions, CorrectiveActionRepository actions,
                                NotificationRepository notifications, SubmissionTokenRepository tokens,
                                AuditService audit, ActorContext actorContext) {
        this.reports = reports;
        this.reportService = reportService;
        this.photos = photos;
        this.photoStore = photoStore;
        this.versions = versions;
        this.actions = actions;
        this.notifications = notifications;
        this.tokens = tokens;
        this.audit = audit;
        this.actorContext = actorContext;
    }

    @Override
    @Transactional(readOnly = true)
    public long countOpen(Long projectId) {
        return reports.countOpenByProjectId(projectId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countPending(Long projectId) {
        return reports.countByProjectIdAndSubmissionStatusAndDeletedFalse(
            projectId, SubmissionStatus.PENDING_APPROVAL);
    }

    /** FR-33 / FR-46: every Open report becomes Closed and is audited against the closing Admin. */
    @Override
    @Transactional
    public void closeAllOpen(Long projectId) {
        Actor admin = requireAdmin();
        for (SafetyReport report : reports.lockOpenByProjectId(projectId)) {
            reportService.close(report);
            audit.record(admin.email(), "REPORT_CLOSED", report.getId());
        }
    }

    /** FR-35 / BR-12: pending reports are discarded — removed with everything attached to them. */
    @Override
    @Transactional
    public void discardPending(Long projectId) {
        requireAdmin();
        removeReports(reports.lockPendingByProjectId(projectId));
    }

    /** FR-39 / NFR-03 / BR-14: runs from the retention scheduler, which has no acting user. */
    @Override
    @Transactional
    public void purgeProjectData(Long projectId) {
        List<SafetyReport> all = reports.findByProjectId(projectId);
        removeReports(all);
        audit.purgeProject(projectId, all.stream().map(SafetyReport::getId).toList());
    }

    private Actor requireAdmin() {
        Actor actor = actorContext.currentActor();
        if (actor.role() != Role.ADMIN) {
            throw new AuthorizationDeniedException("Only the HSE Engineer/Admin can finalise a project's reports.");
        }
        return actor;
    }

    private void removeReports(List<SafetyReport> doomed) {
        if (doomed.isEmpty()) {
            return;
        }
        List<Long> reportIds = doomed.stream().map(SafetyReport::getId).toList();
        List<Long> violationIds = doomed.stream()
            .flatMap(report -> report.getViolations().stream())
            .map(Violation::getId)
            .toList();
        List<String> files = List.of();
        if (!violationIds.isEmpty()) {
            files = photos.findByViolationIdIn(violationIds).stream()
                .map(PhotographEvidence::getStoredFileName)
                .toList();
            photos.deleteByViolationIdIn(violationIds);
        }
        versions.deleteByReportIdIn(reportIds);
        actions.deleteAllByIdInBatch(reportIds);
        notifications.deleteByReportIdIn(reportIds);
        tokens.deleteByReportIdIn(reportIds);
        reports.deleteAll(doomed); // violations are removed by the cascade
        deleteFilesAfterCommit(files);
    }

    private void deleteFilesAfterCommit(List<String> files) {
        if (files.isEmpty()) {
            return;
        }
        Runnable delete = () -> files.forEach(file -> {
            try {
                photoStore.deleteStoredFile(file);
            } catch (RuntimeException failure) {
                log.warn("Could not remove photograph file {}", file, failure);
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }
}
