package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CustomerContactRepository extends JpaRepository<CustomerContact, Long> {
    List<CustomerContact> findByCustomerIdOrderByIdAsc(long customerId);
    Optional<CustomerContact> findByIdAndCustomerId(long id, long customerId);
    List<CustomerContact> findByCustomerIdAndIsPrimaryTrueAndIdNot(long customerId, long id);
}
