package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ArPaymentPlanInstallmentRepository extends JpaRepository<ArPaymentPlanInstallment, Long> {
    List<ArPaymentPlanInstallment> findByPlanIdOrderBySequenceAsc(long planId);
    List<ArPaymentPlanInstallment> findByPlanIdInOrderBySequenceAsc(Collection<Long> planIds);
}
