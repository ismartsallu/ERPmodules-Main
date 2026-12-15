package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ArPaymentPlanRepository extends JpaRepository<ArPaymentPlan, Long> {
    List<ArPaymentPlan> findByStatus(PaymentPlanStatus status);
    List<ArPaymentPlan> findByCustomerIdAndStatus(long customerId, PaymentPlanStatus status);
    List<ArPaymentPlan> findByCustomerIdIn(Collection<Long> customerIds);
    List<ArPaymentPlan> findAllByOrderByIdDesc();
}
