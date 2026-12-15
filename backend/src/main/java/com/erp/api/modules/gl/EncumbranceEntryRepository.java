package com.erp.api.modules.gl;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface EncumbranceEntryRepository extends JpaRepository<EncumbranceEntry, Long> {
    List<EncumbranceEntry> findByDocumentTypeAndDocumentIdOrderByIdAsc(String documentType, long documentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EncumbranceEntry e WHERE e.documentType = :documentType AND e.documentId = :documentId ORDER BY e.id ASC")
    List<EncumbranceEntry> findLockedByDocument(String documentType, long documentId);
}
