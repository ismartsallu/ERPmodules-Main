package com.erp.api.modules.gl;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface RecurringJournalRepository extends JpaRepository<RecurringJournal, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RecurringJournal r WHERE r.id = :id")
    Optional<RecurringJournal> findLockedById(long id);
}
