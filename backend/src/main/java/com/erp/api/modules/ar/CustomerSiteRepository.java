package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CustomerSiteRepository extends JpaRepository<CustomerSite, Long> {
    List<CustomerSite> findByCustomerIdOrderByCodeAsc(long customerId);
    Optional<CustomerSite> findByIdAndCustomerId(long id, long customerId);
    List<CustomerSite> findByCustomerIdAndIsActiveTrueOrderByCodeAsc(long customerId);
    List<CustomerSite> findByCustomerIdAndIsPrimaryTrueAndIdNot(long customerId, long id);
    List<CustomerSite> findByIdIn(Collection<Long> ids);
}
