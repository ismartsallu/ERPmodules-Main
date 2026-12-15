package com.erp.api.modules.cm;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BankTransferRepository extends JpaRepository<BankTransfer, Long> {
    List<BankTransfer> findByLegalEntityIdOrderByDateDescIdDesc(long legalEntityId);
}
