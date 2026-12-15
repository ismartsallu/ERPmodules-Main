package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecurringJournalLineRepository extends JpaRepository<RecurringJournalLine, Long> {
    List<RecurringJournalLine> findByRecurringJournalIdOrderByLineNumAsc(long recurringJournalId);
    void deleteByRecurringJournalId(long recurringJournalId);
}
