package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findByCategorySetIdOrderByCodeAsc(long categorySetId);
    List<Category> findByCategorySetIdAndIsActiveTrue(long categorySetId);
    boolean existsByIdAndCategorySetIdAndIsActiveTrue(long id, long categorySetId);
    Optional<Category> findByCategorySetIdAndCode(long categorySetId, String code);
    List<Category> findByCodeStartingWithIgnoreCase(String prefix);
}
