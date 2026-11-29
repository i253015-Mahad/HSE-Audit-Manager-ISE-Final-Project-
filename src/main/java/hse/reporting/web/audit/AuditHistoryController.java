package hse.reporting.web.audit;

import hse.reporting.application.audit.AuditHistoryUseCase;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** FR-46: binds the Admin-only audit-history page to its use case (ASR-01). */
@Controller
public class AuditHistoryController {

    private final AuditHistoryUseCase history;

    public AuditHistoryController(AuditHistoryUseCase history) {
        this.history = history;
    }

    @GetMapping("/audit")
    public String history(Model model) {
        model.addAttribute("entries", history.history());
        return "audit/history";
    }
}
