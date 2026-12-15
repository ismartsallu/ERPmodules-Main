package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CategoryAccountRepository extends JpaRepository<CategoryAccount, Long> {
    List<CategoryAccount> findByCategoryIdOrderByOrgIdAsc(long categoryId);
    Optional<CategoryAccount> findByCategoryIdAndOrgId(long categoryId, long orgId);
}
