package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    Optional<Supplier> findByNumber(String number);
    Optional<Supplier> findByVatNumber(String vatNumber);
    List<Supplier> findByStatusIn(Collection<SupplierStatus> statuses);
    long countByStatus(SupplierStatus status);
}
