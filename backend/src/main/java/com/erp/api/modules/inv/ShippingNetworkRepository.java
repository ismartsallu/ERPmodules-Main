package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ShippingNetworkRepository extends JpaRepository<ShippingNetwork, Long> {
    List<ShippingNetwork> findAllByOrderByIdAsc();
    Optional<ShippingNetwork> findByFromOrgIdAndToOrgId(long fromOrgId, long toOrgId);
    Optional<ShippingNetwork> findByFromOrgIdAndToOrgIdAndIsActiveTrueAndTransferType(long fromOrgId, long toOrgId, ShippingTransferType transferType);
    List<ShippingNetwork> findByToOrgIdAndIsActiveTrue(long toOrgId);
}
