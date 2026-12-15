package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AccountingPeriodRepository extends JpaRepository<AccountingPeriod, Long> {
    @Query("SELECT p FROM AccountingPeriod p WHERE p.calendarId = :calId AND (:year IS NULL OR p.fiscalYear = :year) ORDER BY p.fiscalYear ASC, p.periodNum ASC")
    List<AccountingPeriod> findByCalendar(@Param("calId") long calId, @Param("year") Integer year);

    boolean existsByCalendarIdAndFiscalYear(long calendarId, int fiscalYear);
}
