package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface MaterialTransactionSerialRepository extends JpaRepository<MaterialTransactionSerial, MaterialTransactionSerialId> {
    List<MaterialTransactionSerial> findByTransactionIdIn(Collection<Long> transactionIds);
}
