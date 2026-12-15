package com.erp.api.modules.zatca;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ZatcaDeviceRepository extends JpaRepository<ZatcaDevice, Long> {
    List<ZatcaDevice> findByLegalEntityIdAndIsActiveTrueAndStatusOrderByIdAsc(long legalEntityId, ZatcaDeviceStatus status);
    List<ZatcaDevice> findAllByOrderByIdAsc();
}
