package hse.reporting.application.audit;

import java.time.LocalDateTime;

/**
 * One row of the Admin-only audit-history table (FR-46, AC-40).
 *
 * <p>The presentation layer only ever receives these view values; the
 * {@code RPT-%04d} reference is derived from the stored report id, as in the
 * report listings, and is {@code —} for actions without a report (for example
 * a Manager reassignment).
 */
public record AuditEntryItem(String actorEmail,
                             String actionType,
                             String reportReference,
                             String detail,
                             LocalDateTime timestamp) {
}
