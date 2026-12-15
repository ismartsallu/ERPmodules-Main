package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface CollectionActivityRepository extends JpaRepository<CollectionActivity, Long> {
    List<CollectionActivity> findAllByOrderByIdDesc();
    List<CollectionActivity> findByCustomerIdIn(Collection<Long> customerIds);
}
