package hse.reporting.application.audit;

import com.hse.reporting.application.ActorContext;
import com.hse.reporting.projectmanagement.ProjectAuditTrail;
import hse.reporting.audit.AuditService;
import org.springframework.stereotype.Service;

/**
 * FR-45 / FR-46 / AC-38 / EC-35: records the acting Admin, the action type and
 * the timestamp whenever a project's Manager is reassigned. Joins the caller's
 * transaction ({@code ProjectService.reassignManager}), so the entry and the
 * reassignment commit or roll back together.
 */
@Service
public class ManagerReassignmentAudit implements ProjectAuditTrail {

    public static final String ACTION_TYPE = "MANAGER_REASSIGNED";

    private final AuditService audit;
    private final ActorContext actorContext;

    public ManagerReassignmentAudit(AuditService audit, ActorContext actorContext) {
        this.audit = audit;
        this.actorContext = actorContext;
    }

    @Override
    public void managerReassigned(Long projectId, String projectName, String previousManager, String newManager) {
        audit.recordForProject(actorContext.currentActor().email(), ACTION_TYPE, projectId,
                projectName + ": " + previousManager + " → " + newManager);
    }
}
