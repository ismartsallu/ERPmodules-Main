package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RfqLineRepository extends JpaRepository<RfqLine, Long> {
    List<RfqLine> findByRfqIdOrderByLineNumberAsc(long rfqId);
}
