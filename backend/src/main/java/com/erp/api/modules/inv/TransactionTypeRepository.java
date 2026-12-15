package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TransactionTypeRepository extends JpaRepository<TransactionType, Long> {
    List<TransactionType> findAllByOrderByIdAsc();
    Optional<TransactionType> findByCode(String code);
    Optional<TransactionType> findByCodeAndIsActiveTrue(String code);
}
