package hse.reporting.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AuditHistoryRepository extends JpaRepository<AuditEntry, Long> {

    /** FR-46: newest first so the Admin-only history view needs no sorting in the view. */
    List<AuditEntry> findAllByOrderByCreatedAtDesc();

    /** FR-39: audit history is purged with its project (project-level entries). */
    void deleteByProjectId(Long projectId);

    /** FR-39: audit history is purged with its project (report entries). */
    void deleteByReportIdIn(Collection<Long> reportIds);
}
