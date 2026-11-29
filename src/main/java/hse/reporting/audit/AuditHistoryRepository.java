package hse.reporting.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditHistoryRepository extends JpaRepository<AuditEntry, Long> {

    /** FR-46: newest first so the Admin-only history view needs no sorting in the view. */
    List<AuditEntry> findAllByOrderByCreatedAtDesc();
}
