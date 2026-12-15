package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PickingRuleRepository extends JpaRepository<PickingRule, Long> {
    List<PickingRule> findAllByOrderByIdAsc();
}
