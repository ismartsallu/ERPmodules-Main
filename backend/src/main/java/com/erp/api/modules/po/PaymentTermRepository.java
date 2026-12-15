package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PaymentTermRepository extends JpaRepository<PaymentTerm, Long> {
    Optional<PaymentTerm> findByCode(String code);
    List<PaymentTerm> findAllByOrderByCodeAsc();
}
