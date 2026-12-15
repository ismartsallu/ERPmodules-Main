package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RfqSupplierRepository extends JpaRepository<RfqSupplier, Long> {
    List<RfqSupplier> findByRfqIdOrderByIdAsc(long rfqId);
}
