package com.erp.api.modules.gl;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface JournalRepository extends JpaRepository<Journal, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM Journal j WHERE j.id = :id")
    Optional<Journal> findLockedById(long id);

    List<Journal> findBySourceModuleAndSourceReferenceOrderByIdAsc(String sourceModule, String sourceReference);
    boolean existsBySourceModuleAndSourceReference(String sourceModule, String sourceReference);
    List<Journal> findByPeriodIdAndAutoReverseTrueAndStatusAndReversedJournalIdIsNullOrderByIdAsc(long periodId, JournalStatus status);
}
