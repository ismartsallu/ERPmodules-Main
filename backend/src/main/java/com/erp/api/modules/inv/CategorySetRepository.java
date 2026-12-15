package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CategorySetRepository extends JpaRepository<CategorySet, Long> {
    List<CategorySet> findAllByOrderByCodeAsc();
    List<CategorySet> findByIsMandatoryTrue();
    Optional<CategorySet> findByCode(String code);
}
