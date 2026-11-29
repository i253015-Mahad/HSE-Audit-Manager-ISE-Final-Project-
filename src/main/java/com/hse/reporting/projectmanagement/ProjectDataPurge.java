package com.hse.reporting.projectmanagement;

/**
 * Port through which Project Management asks the report-owning modules to
 * permanently remove everything that belongs to a project when its three-month
 * retention period expires (PRD FR-39, NFR-03, BR-14): all reports in all
 * states and versions, violations, corrective actions, photograph files,
 * notifications and audit history. The project record itself is removed by
 * Project Management afterwards. Implementation:
 * {@code hse.reporting.application.report.ProjectReportAdapter}.
 */
public interface ProjectDataPurge {

    void purgeProjectData(Long projectId);
}
