package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, Long> {
    List<PublicHoliday> findAllByOrderByDateAsc();
    List<PublicHoliday> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);
    Optional<PublicHoliday> findByDate(LocalDate date);
}
