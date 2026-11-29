package hse.reporting.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** FR-46: actor, action type and timestamp of a privileged action. */
@Entity
@Table(name = "audit_history")
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "actor_email", nullable = false)
    private String actorEmail;

    @Column(name = "action_type", nullable = false)
    private String actionType;

    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected AuditEntry() {
    }

    AuditEntry(String actorEmail, String actionType, Long reportId) {
        this.actorEmail = actorEmail;
        this.actionType = actionType;
        this.reportId = reportId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public String getActionType() {
        return actionType;
    }

    public Long getReportId() {
        return reportId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
