package com.erp.api.modules.cm;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BankStatementLineRepository extends JpaRepository<BankStatementLine, Long> {
    List<BankStatementLine> findByStatementIdOrderByLineNumberAsc(long statementId);
    boolean existsBySourceTypeAndSourceId(String sourceType, long sourceId);
}
