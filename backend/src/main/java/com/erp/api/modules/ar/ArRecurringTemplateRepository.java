package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface ArRecurringTemplateRepository extends JpaRepository<ArRecurringTemplate, Long> {
    List<ArRecurringTemplate> findByStatusAndNextRunDateLessThanEqualOrderByNextRunDateAscIdAsc(RecurringStatus status, LocalDate asOf);
    List<ArRecurringTemplate> findAllByOrderByStatusAscNextRunDateAscIdAsc();
}
