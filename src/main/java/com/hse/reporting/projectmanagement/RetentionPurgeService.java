package com.hse.reporting.projectmanagement;

import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Three-month retention purge (PRD FR-39, NFR-03, BR-14, EC-30, AC-30).
 *
 * <p>A project closed at {@code closedAt} keeps all of its data until
 * {@code closedAt + 3 months}; from then on the report-owning modules remove
 * every report, version, violation, corrective action, photograph file,
 * notification and audit entry of the project through {@link ProjectDataPurge},
 * and Project Management removes the project record itself. Each project is
 * purged in its own transaction, so one failure neither blocks the others nor
 * leaves a half-purged project behind (the failed project is retried on the
 * next run).
 *
 * <p>Not reachable from any web route: it is run only by
 * {@link RetentionPurgeScheduler}.
 */
@Service
public class RetentionPurgeService {

    private static final Logger log = LoggerFactory.getLogger(RetentionPurgeService.class);

    private final ProjectStore projects;
    private final ProjectDataPurge dataPurge;
    private final TransactionTemplate transaction;

    public RetentionPurgeService(ProjectStore projects, ProjectDataPurge dataPurge,
                                 PlatformTransactionManager transactionManager) {
        this.projects = projects;
        this.dataPurge = dataPurge;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Purges every project whose retention window ended at or before {@code now}; returns how many. */
    public int purgeExpired(LocalDateTime now) {
        List<Long> expired = projects.search(null, Project.State.CLOSED).stream()
                .filter(project -> project.isRetentionExpired(now))
                .map(Project::getId)
                .toList();
        int purged = 0;
        for (Long id : expired) {
            try {
                if (Boolean.TRUE.equals(transaction.execute(status -> purge(id, now)))) {
                    purged++;
                }
            } catch (RuntimeException failure) {
                log.error("Retention purge of project {} failed; it will be retried on the next run", id, failure);
            }
        }
        return purged;
    }

    /** Re-checks expiry inside the transaction, so a project is never purged early. */
    private boolean purge(Long projectId, LocalDateTime now) {
        Project project = projects.find(projectId).orElse(null);
        if (project == null || !project.isRetentionExpired(now)) {
            return false;
        }
        dataPurge.purgeProjectData(projectId);
        projects.delete(project);
        log.info("Retention purge: removed project {} (\"{}\"), closed {}", projectId, project.getName(),
                project.getClosedAt());
        return true;
    }
}
