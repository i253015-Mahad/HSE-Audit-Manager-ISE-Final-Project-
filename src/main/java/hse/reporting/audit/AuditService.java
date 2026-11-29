package hse.reporting.audit;

import org.springframework.stereotype.Service;

/** Records audit history in the caller's transaction (FR-46, ADR-05). */
@Service
public class AuditService {

    private final AuditHistoryRepository entries;

    public AuditService(AuditHistoryRepository entries) {
        this.entries = entries;
    }

    public void record(String actorEmail, String actionType, Long reportId) {
        entries.save(new AuditEntry(actorEmail, actionType, reportId));
    }

    /** FR-45 / FR-46: a project-level action such as a Manager reassignment. */
    public void recordForProject(String actorEmail, String actionType, Long projectId, String detail) {
        entries.save(new AuditEntry(actorEmail, actionType, projectId, detail));
    }

    /** FR-39: removes everything audited for a project and its reports when the project is purged. */
    public void purgeProject(Long projectId, java.util.Collection<Long> reportIds) {
        entries.deleteByProjectId(projectId);
        if (!reportIds.isEmpty()) {
            entries.deleteByReportIdIn(reportIds);
        }
    }
}
