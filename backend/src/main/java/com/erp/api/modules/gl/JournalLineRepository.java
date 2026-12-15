package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JournalLineRepository extends JpaRepository<JournalLine, Long> {
    List<JournalLine> findByJournalIdOrderByLineNumAsc(long journalId);
    List<JournalLine> findByJournalIdIn(List<Long> journalIds);
    boolean existsByJournalIdAndCodeCombinationId(long journalId, long codeCombinationId);
    void deleteByJournalId(long journalId);
}
