package com.erp.api.modules.cm;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BankStatementRepository extends JpaRepository<BankStatement, Long> {
    Optional<BankStatement> findByBankAccountIdAndStatementNumber(long bankAccountId, String statementNumber);
    List<BankStatement> findByBankAccountIdOrderByStatementDateDescIdDesc(long bankAccountId);
}
