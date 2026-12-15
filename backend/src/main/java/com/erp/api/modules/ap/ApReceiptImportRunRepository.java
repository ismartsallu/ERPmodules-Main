package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApReceiptImportRunRepository extends JpaRepository<ApReceiptImportRun, Long> {
    List<ApReceiptImportRun> findAllByOrderByIdDesc();
}
