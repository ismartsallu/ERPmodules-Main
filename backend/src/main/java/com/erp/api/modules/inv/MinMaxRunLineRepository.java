package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MinMaxRunLineRepository extends JpaRepository<MinMaxRunLine, Long> {
    List<MinMaxRunLine> findByRunId(long runId);
}
