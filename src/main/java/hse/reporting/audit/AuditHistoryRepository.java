package hse.reporting.audit;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditHistoryRepository extends JpaRepository<AuditEntry, Long> {
}
