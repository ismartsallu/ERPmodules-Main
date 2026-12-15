package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FiscalCalendarRepository extends JpaRepository<FiscalCalendar, Long> {
    List<FiscalCalendar> findAllByOrderByIdAsc();
    Optional<FiscalCalendar> findByName(String name);
}
