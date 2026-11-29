package hse.reporting.report;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SafetyReportRepository extends JpaRepository<SafetyReport, Long> {

    /** Row-locked read so concurrent closes serialise (AC-20). */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SafetyReport r where r.id = :id and r.deleted = false and r.submissionStatus = hse.reporting.report.SubmissionStatus.APPROVED")
    Optional<SafetyReport> lockApprovedById(@Param("id") Long id);

    /** Row-locked read for deletion; state rules are applied by SafetyReportService. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SafetyReport r where r.id = :id and r.deleted = false")
    Optional<SafetyReport> lockById(@Param("id") Long id);

    /**
     * Row-locked read for restoration (FR-27). The inverse of {@link #lockById}:
     * that query filters {@code deleted = false}, so it cannot see the row a
     * restore must act on.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SafetyReport r where r.id = :id and r.deleted = true")
    Optional<SafetyReport> lockDeletedById(@Param("id") Long id);

    // ------------------------------------------------------------------
    // Project closure (FR-32…FR-35) and retention purge (FR-39).
    // ------------------------------------------------------------------

    /** FR-32 warning count: approved, non-deleted reports still Open. */
    @Query("""
        select count(r) from SafetyReport r
        where r.projectId = :projectId and r.deleted = false
          and r.submissionStatus = hse.reporting.report.SubmissionStatus.APPROVED
          and r.progressStatus = hse.reporting.report.ProgressStatus.OPEN
        """)
    long countOpenByProjectId(@Param("projectId") Long projectId);

    /** FR-35 warning count: reports awaiting approval. */
    long countByProjectIdAndSubmissionStatusAndDeletedFalse(Long projectId, SubmissionStatus submissionStatus);

    /** FR-33: Open reports of the project, row-locked so a concurrent single close cannot interleave (EC-31). */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select r from SafetyReport r
        where r.projectId = :projectId and r.deleted = false
          and r.submissionStatus = hse.reporting.report.SubmissionStatus.APPROVED
          and r.progressStatus = hse.reporting.report.ProgressStatus.OPEN
        """)
    List<SafetyReport> lockOpenByProjectId(@Param("projectId") Long projectId);

    /** FR-35: reports awaiting approval, row-locked so a concurrent approve/reject cannot interleave. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SafetyReport r where r.projectId = :projectId and r.deleted = false and r.submissionStatus = hse.reporting.report.SubmissionStatus.PENDING_APPROVAL")
    List<SafetyReport> lockPendingByProjectId(@Param("projectId") Long projectId);

    /** FR-39: every report of the project in every state, including the Deleted tab. */
    List<SafetyReport> findByProjectId(Long projectId);

    /** FR-06: observation date + location + type and identical brief description, excluding deleted reports. */
    @Query("""
        select count(v)
        from SafetyReport r join r.violations v
        where r.deleted = false
          and (:excludedReportId is null or r.id <> :excludedReportId)
          and r.observationDate = :observationDate
          and r.location = :location
          and r.observationType = :observationType
          and v.briefDescription = :briefDescription
        """)
    long countDuplicates(@Param("excludedReportId") Long excludedReportId,
                         @Param("observationDate") LocalDate observationDate,
                         @Param("location") String location,
                         @Param("observationType") IncidentType observationType,
                         @Param("briefDescription") String briefDescription);

    // ------------------------------------------------------------------
    // State-scoped reads used by the decision flow (approve/reject/resubmit).
    // ------------------------------------------------------------------

    @EntityGraph(attributePaths = "violations")
    Optional<SafetyReport> findByIdAndDeletedFalse(Long id);

    // ------------------------------------------------------------------
    // Role-scoped reads (FR-14, FR-15, FR-16). Deleted reports are excluded
    // everywhere (FR-28). Violations are fetched eagerly because every list
    // applies the severity filter and every detail page renders them — a lazy
    // collection here would mean N+1 queries and a lazy-init failure outside
    // an open session.
    // ------------------------------------------------------------------

    /** FR-14 / AC-14: an Inspector's own reports only. */
    @EntityGraph(attributePaths = "violations")
    List<SafetyReport> findByInspectorEmailAndDeletedFalseOrderBySubmittedAtDesc(String inspectorEmail);

    @EntityGraph(attributePaths = "violations")
    Optional<SafetyReport> findByIdAndInspectorEmailAndDeletedFalse(Long id, String inspectorEmail);

    /** FR-15 / AC-15: the reports of the projects a Manager currently handles. */
    @EntityGraph(attributePaths = "violations")
    List<SafetyReport> findByProjectIdInAndDeletedFalseOrderBySubmittedAtDesc(Collection<Long> projectIds);

    @EntityGraph(attributePaths = "violations")
    Optional<SafetyReport> findByIdAndProjectIdInAndDeletedFalse(Long id, Collection<Long> projectIds);

    /** FR-16 / AC-16: approved non-deleted reports — Pending and Rejected are never returned (FR-12). */
    @EntityGraph(attributePaths = "violations")
    List<SafetyReport> findBySubmissionStatusAndDeletedFalseOrderBySubmittedAtDesc(SubmissionStatus submissionStatus);

    @EntityGraph(attributePaths = "violations")
    Optional<SafetyReport> findByIdAndSubmissionStatusAndDeletedFalse(Long id, SubmissionStatus submissionStatus);

    // ------------------------------------------------------------------
    // Admin-only Deleted tab reads (FR-25, FR-26). These are never used by
    // role-scoped active lists; ReportViewingUseCase re-checks the Admin role.
    // ------------------------------------------------------------------

    @EntityGraph(attributePaths = "violations")
    List<SafetyReport> findByDeletedTrueOrderBySubmittedAtDesc();

    @EntityGraph(attributePaths = "violations")
    Optional<SafetyReport> findByIdAndDeletedTrue(Long id);
}
