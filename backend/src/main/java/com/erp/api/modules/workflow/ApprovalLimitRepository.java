package com.erp.api.modules.workflow;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalLimitRepository extends JpaRepository<ApprovalLimit, Long> {
    List<ApprovalLimit> findByDocumentType(String documentType);
    List<ApprovalLimit> findAllByOrderByIdAsc();
}
