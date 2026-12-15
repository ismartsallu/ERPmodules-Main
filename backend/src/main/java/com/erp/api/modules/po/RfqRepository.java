package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RfqRepository extends JpaRepository<Rfq, Long> {
    Optional<Rfq> findByNumber(String number);
}
