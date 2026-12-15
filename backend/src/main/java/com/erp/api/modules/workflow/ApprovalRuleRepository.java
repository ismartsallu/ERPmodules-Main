package com.erp.api.modules.workflow;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, Long> {
    List<ApprovalRule> findByDocumentTypeOrderBySequenceAscIdAsc(String documentType);
    List<ApprovalRule> findAllByOrderByIdAsc();
}
