package hse.reporting.application.audit;

import com.hse.reporting.application.ActorContext;
import com.hse.reporting.useraccess.access.Actor;
import com.hse.reporting.useraccess.access.AuthorizationDeniedException;
import com.hse.reporting.useraccess.domain.Role;
import hse.reporting.application.report.ReportViewingUseCase;
import hse.reporting.audit.AuditHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * FR-46 / AC-40: the Admin-only audit-history view.
 *
 * <p>Administration and Oversight owns the audit record (architecture.md §5.3
 * data ownership); this use case reads it and re-checks the acting role so the
 * URL rule in SecurityConfig is not the only guard (ASR-01).
 */
@Service
public class AuditHistoryUseCase {

    private final AuditHistoryRepository entries;
    private final ActorContext actorContext;

    public AuditHistoryUseCase(AuditHistoryRepository entries, ActorContext actorContext) {
        this.entries = entries;
        this.actorContext = actorContext;
    }

    /** Recorded closure/deletion/restoration and Manager-reassignment actions, newest first. */
    @Transactional(readOnly = true)
    public List<AuditEntryItem> history() {
        Actor actor = actorContext.currentActor();
        if (actor.role() != Role.ADMIN) {
            throw new AuthorizationDeniedException("Only the HSE Engineer/Admin can view audit history.");
        }
        return entries.findAllByOrderByCreatedAtDesc().stream()
            .map(entry -> new AuditEntryItem(
                entry.getActorEmail(),
                entry.getActionType(),
                entry.getReportId() == null ? "—" : ReportViewingUseCase.reference(entry.getReportId()),
                entry.getDetail() == null ? "" : entry.getDetail(),
                entry.getCreatedAt()))
            .toList();
    }
}
