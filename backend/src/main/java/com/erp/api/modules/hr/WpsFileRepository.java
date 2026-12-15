package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WpsFileRepository extends JpaRepository<WpsFile, Long> {
    List<WpsFile> findByRunIdOrderByIdDesc(long runId);
}
