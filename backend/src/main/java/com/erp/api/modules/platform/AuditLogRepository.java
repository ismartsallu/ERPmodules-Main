package com.erp.api.modules.platform;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    @Query("SELECT a FROM AuditLog a WHERE a.tableName = :tableName AND (:recordId IS NULL OR a.recordId = :recordId) ORDER BY a.id DESC")
    List<AuditLog> search(@Param("tableName") String tableName, @Param("recordId") String recordId, Pageable pageable);
}
