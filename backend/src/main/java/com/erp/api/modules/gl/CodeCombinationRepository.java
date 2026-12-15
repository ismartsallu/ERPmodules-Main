package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CodeCombinationRepository extends JpaRepository<CodeCombination, Long> {
    Optional<CodeCombination> findByCoaIdAndCode(long coaId, String code);
    boolean existsByCoaId(long coaId);
    List<CodeCombination> findByCoaIdOrderByCodeAsc(long coaId);
    List<CodeCombination> findByCoaIdAndAllowBudgetingTrueAndIsEnabledTrueOrderByCodeAsc(long coaId);
    List<CodeCombination> findByIdIn(Collection<Long> ids);
}
