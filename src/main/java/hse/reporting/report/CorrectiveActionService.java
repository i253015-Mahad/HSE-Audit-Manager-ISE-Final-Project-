package hse.reporting.report;

import hse.reporting.common.BusinessRuleException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Corrective action rules (FR-20, FR-47). The caller has already established authority and that
 * the report is Open ({@link SafetyReportService#requireOpen}). Rows are keyed by report id and
 * untouched by delete/restore, so they are retained with the report (FR-47).
 */
@Service
public class CorrectiveActionService {

    static final int MAX_LENGTH = 4000;

    private final CorrectiveActionRepository actions;

    public CorrectiveActionService(CorrectiveActionRepository actions) {
        this.actions = actions;
    }

    public void save(Long reportId, String description, String adminEmail) {
        String text = description == null ? "" : description.trim();
        if (text.isEmpty()) {
            throw new BusinessRuleException("Enter the corrective action.");
        }
        if (text.length() > MAX_LENGTH) {
            throw new BusinessRuleException("Corrective action must be at most " + MAX_LENGTH + " characters.");
        }
        CorrectiveAction action = actions.findById(reportId).orElse(null);
        if (action == null) {
            actions.save(new CorrectiveAction(reportId, text, adminEmail));
        } else {
            action.update(text, adminEmail);
        }
    }

    public void delete(Long reportId) {
        actions.deleteById(reportId);
    }

    public Optional<CorrectiveAction> find(Long reportId) {
        return actions.findById(reportId);
    }
}
