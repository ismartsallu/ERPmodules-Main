package com.erp.api.modules.notifications;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop50ByUserIdOrderByCreatedAtDesc(long userId);
    List<Notification> findTop50ByUserIdAndIsReadFalseOrderByCreatedAtDesc(long userId);
    List<Notification> findByUserIdAndIsReadFalse(long userId);
    long countByUserIdAndIsReadFalse(long userId);
    Optional<Notification> findByIdAndUserId(long id, long userId);
}
