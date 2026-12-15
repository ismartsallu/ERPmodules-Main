package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ItemStatusRepository extends JpaRepository<ItemStatus, Long> {
    List<ItemStatus> findAllByOrderByCodeAsc();
    List<ItemStatus> findByIsActiveTrue();
    Optional<ItemStatus> findByCode(String code);
    boolean existsByCodeAndIsActiveTrue(String code);
}
