package hse.reporting.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** FR-42: newest first, for one Inspector only. */
    List<Notification> findByInspectorEmailOrderByCreatedAtDesc(String inspectorEmail);

    /** FR-39 / FR-35: notifications go with their reports. */
    void deleteByReportIdIn(java.util.Collection<Long> reportIds);
}
