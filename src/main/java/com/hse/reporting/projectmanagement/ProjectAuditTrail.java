package com.hse.reporting.projectmanagement;

/**
 * Port through which Project Management asks Administration and Oversight to
 * record audit history (PRD FR-45, FR-46). Audit data is owned outside Project
 * Management, so it is reached through this interface only; the acting Admin is
 * resolved by the implementation
 * ({@code hse.reporting.application.audit.ManagerReassignmentAudit}).
 */
public interface ProjectAuditTrail {

    /** A project's Manager email was changed while the project was open. */
    void managerReassigned(Long projectId, String projectName, String previousManager, String newManager);
}
