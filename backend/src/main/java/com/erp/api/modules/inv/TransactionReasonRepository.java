package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TransactionReasonRepository extends JpaRepository<TransactionReason, Long> {
    List<TransactionReason> findAllByOrderByIdAsc();
}
