package com.erp.api.modules.files;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    List<Attachment> findByEntityTypeAndEntityIdAndIsDeletedFalseOrderByIdAsc(String entityType, long entityId);
    List<Attachment> findByEntityTypeAndEntityIdAndLineIdAndIsDeletedFalseOrderByIdAsc(String entityType, long entityId, Long lineId);
    Optional<Attachment> findByIdAndIsDeletedFalse(long id);
}
