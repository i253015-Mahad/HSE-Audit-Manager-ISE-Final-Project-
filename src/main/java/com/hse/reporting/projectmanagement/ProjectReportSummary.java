package com.hse.reporting.projectmanagement;

/**
 * Application-layer port through which the Project Management module asks the
 * Safety Report Management module about the reports of a project when closing
 * it (PRD flow 9.4).
 *
 * <p>Project Management must NOT read or write report records directly
 * (ADR-02 — capabilities own their data). The implementation is
 * {@code hse.reporting.application.report.ProjectReportAdapter}.
 */
public interface ProjectReportSummary {

    /** Number of reports in state Open for the project (FR-32 warning input). */
    long countOpen(Long projectId);

    /** Number of reports in state Pending Approval for the project (FR-35 warning input). */
    long countPending(Long projectId);

    /** Auto-close ALL Open reports of the project (FR-33, called on confirmed closure). */
    void closeAllOpen(Long projectId);

    /** Discard ALL Pending Approval reports of the project (FR-35, on confirmed closure). */
    void discardPending(Long projectId);
}
