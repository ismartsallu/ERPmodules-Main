package com.erp.api.modules.common;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DocumentSequenceRepository extends JpaRepository<DocumentSequence, Long> {
    List<DocumentSequence> findAllByOrderByIdAsc();

    List<DocumentSequence> findByDocumentType(String documentType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from DocumentSequence s where s.id = :id")
    Optional<DocumentSequence> findLockedById(long id);
}
