package hse.reporting.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** Corrective action recorded by an Admin on a report (BR-17); not a status. One per report. */
@Entity
@Table(name = "corrective_action")
public class CorrectiveAction {

    @Id
    @Column(name = "report_id")
    private Long reportId;

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(name = "recorded_by", nullable = false)
    private String recordedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected CorrectiveAction() {
    }

    CorrectiveAction(Long reportId, String description, String recordedBy) {
        this.reportId = reportId;
        update(description, recordedBy);
    }

    void update(String description, String recordedBy) {
        this.description = description;
        this.recordedBy = recordedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public String getDescription() {
        return description;
    }

    public String getRecordedBy() {
        return recordedBy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
