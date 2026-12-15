package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PoRevisionRepository extends JpaRepository<PoRevision, Long> {
    List<PoRevision> findByPoIdOrderByRevisionDesc(long poId);
    Optional<PoRevision> findByPoIdAndRevision(long poId, int revision);
}
