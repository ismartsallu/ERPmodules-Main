package com.erp.api.modules.cm;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {
    List<BankAccount> findByLegalEntityIdOrderByNameAsc(long legalEntityId);
    List<BankAccount> findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(long legalEntityId);
}
