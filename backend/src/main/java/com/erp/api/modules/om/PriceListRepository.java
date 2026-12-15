package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PriceListRepository extends JpaRepository<PriceList, Long> {
    Optional<PriceList> findByCode(String code);
    List<PriceList> findAllByOrderByCodeAsc();
    List<PriceList> findByIsActiveTrueOrderByCodeAsc();
    List<PriceList> findByCustomerIdAndIsActiveTrueOrderByIdAsc(long customerId);
}
