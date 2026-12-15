package com.erp.api.modules.gl;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface GlBalanceRepository extends JpaRepository<GlBalance, GlBalanceId> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM GlBalance b WHERE b.ledgerId = :ledgerId AND b.codeCombinationId = :ccid AND b.periodId = :periodId AND b.balanceType = :balanceType AND b.budgetVersionId = :budgetVersionId")
    Optional<GlBalance> findLocked(long ledgerId, long ccid, long periodId, BalanceType balanceType, long budgetVersionId);

    List<GlBalance> findByLedgerIdAndBalanceTypeAndBudgetVersionId(long ledgerId, BalanceType balanceType, long budgetVersionId);

    List<GlBalance> findByLedgerIdAndCodeCombinationId(long ledgerId, long codeCombinationId);

    List<GlBalance> findByLedgerIdAndPeriodIdIn(long ledgerId, List<Long> periodIds);

    List<GlBalance> findByLedgerIdAndPeriodIdAndBalanceType(long ledgerId, long periodId, BalanceType balanceType);
}
