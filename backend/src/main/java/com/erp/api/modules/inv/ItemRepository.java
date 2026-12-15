package com.erp.api.modules.inv;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemRepository extends JpaRepository<Item, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Item i where i.id = :id")
    Optional<Item> lockById(@Param("id") long id);

    Optional<Item> findByCode(String code);
    Optional<Item> findByCodeIgnoreCase(String code);
    Optional<Item> findByBarcode(String barcode);
    Optional<Item> findBySupplierBarcode(String supplierBarcode);
    List<Item> findByIdIn(Collection<Long> ids);
    List<Item> findByCodeIn(Collection<String> codes);
    List<Item> findByBarcodeIn(Collection<String> barcodes);
    List<Item> findByTemplateIdOrderByCodeAsc(long templateId);
    List<Item> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAscCodeAsc(Instant from, Instant to);
}
