package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OrderTypeRepository extends JpaRepository<OrderType, Long> {
    Optional<OrderType> findByCode(String code);
    List<OrderType> findAllByOrderByCodeAsc();
    List<OrderType> findByIsActiveTrueOrderByCodeAsc();
}
