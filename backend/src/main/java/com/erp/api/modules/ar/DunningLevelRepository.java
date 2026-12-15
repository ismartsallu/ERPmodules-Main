package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DunningLevelRepository extends JpaRepository<DunningLevel, Long> {
    List<DunningLevel> findAllByOrderByDaysOverdueAscIdAsc();
    List<DunningLevel> findByIsActiveTrueOrderByDaysOverdueAsc();
    Optional<DunningLevel> findByCode(String code);
}
