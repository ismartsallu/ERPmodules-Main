package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UomClassRepository extends JpaRepository<UomClass, Long> {
    List<UomClass> findAllByOrderByCodeAsc();
    Optional<UomClass> findByCode(String code);
}
