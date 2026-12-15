package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApprovedSupplierItemRepository extends JpaRepository<ApprovedSupplierItem, Long> {
    List<ApprovedSupplierItem> findBySupplierIdOrderByIdAsc(long supplierId);
    List<ApprovedSupplierItem> findByItemId(long itemId);
    List<ApprovedSupplierItem> findByCategoryId(long categoryId);
}
