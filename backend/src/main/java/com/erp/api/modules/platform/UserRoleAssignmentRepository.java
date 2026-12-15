package com.erp.api.modules.platform;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserRoleAssignmentRepository extends JpaRepository<UserRoleAssignment, Long> {
    List<UserRoleAssignment> findByUserId(Long userId);
    boolean existsByUserIdAndRole_RequiresMfaTrue(Long userId);
    boolean existsByUserIdAndRoleIdAndScopeTypeAndScopeId(Long userId, Long roleId, ScopeType scopeType, Long scopeId);
}
