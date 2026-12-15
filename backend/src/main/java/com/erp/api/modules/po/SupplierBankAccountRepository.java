package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SupplierBankAccountRepository extends JpaRepository<SupplierBankAccount, Long> {
    List<SupplierBankAccount> findBySupplierIdOrderByIsPrimaryDescIdAsc(long supplierId);
    List<SupplierBankAccount> findByIbanHashAndStatusNot(String ibanHash, BankAccountStatus status);
}
