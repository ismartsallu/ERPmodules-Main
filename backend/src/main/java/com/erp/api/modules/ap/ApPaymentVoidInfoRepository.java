package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApPaymentVoidInfoRepository extends JpaRepository<ApPaymentVoidInfo, Long> {
    Optional<ApPaymentVoidInfo> findByPaymentId(long paymentId);
}
