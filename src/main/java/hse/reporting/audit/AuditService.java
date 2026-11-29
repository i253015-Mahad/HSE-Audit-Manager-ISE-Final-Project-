package hse.reporting.audit;

import org.springframework.stereotype.Service;

/** Records audit history in the caller's transaction (FR-46, ADR-05). Viewing is Slice 7. */
@Service
public class AuditService {

    private final AuditHistoryRepository entries;

    public AuditService(AuditHistoryRepository entries) {
        this.entries = entries;
    }

    public void record(String actorEmail, String actionType, Long reportId) {
        entries.save(new AuditEntry(actorEmail, actionType, reportId));
    }
}
