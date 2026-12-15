package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MinMaxRunRepository extends JpaRepository<MinMaxRun, Long> {
    List<MinMaxRun> findByOrgIdOrderByIdDesc(long orgId);
}
