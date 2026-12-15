package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {
    List<PayrollPeriod> findAllByOrderByYearDescMonthDesc();
    List<PayrollPeriod> findByYearOrderByMonthAsc(int year);
    Optional<PayrollPeriod> findByYearAndMonth(int year, int month);
}
