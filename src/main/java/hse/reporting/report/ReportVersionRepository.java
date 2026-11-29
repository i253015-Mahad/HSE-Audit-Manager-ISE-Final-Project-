package hse.reporting.report;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportVersionRepository extends JpaRepository<ReportVersion, Long> {

    List<ReportVersion> findByReportIdOrderByVersionNumberAsc(Long reportId);

    /** FR-39 / FR-35: version history goes with its reports. */
    void deleteByReportIdIn(java.util.Collection<Long> reportIds);
}
