package com.erp.api.modules.platform;

import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.ForbiddenException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class AccessService {
    private final UserRoleAssignmentRepository assignments;
    private final OperatingUnitRepository ouRepo;
    private final LedgerRepository ledgerRepo;
    private final EntityManager em;
    private final CurrentUser currentUser;

    public AccessService(
            UserRoleAssignmentRepository assignments,
            OperatingUnitRepository ouRepo,
            LedgerRepository ledgerRepo,
            EntityManager em,
            CurrentUser currentUser
    ) {
        this.assignments = assignments;
        this.ouRepo = ouRepo;
        this.ledgerRepo = ledgerRepo;
        this.em = em;
        this.currentUser = currentUser;
    }

    public boolean can(String perm) {
        return can(perm, null, null);
    }

    public boolean can(String perm, ScopeType scope, Long scopeId) {
        Long uid = currentUser.getId();
        if (uid == null) return false;
        List<UserRoleAssignment> rows = assignments.findByUserId(uid).stream()
                .filter(a -> a.getRole() != null && a.getRole().getPermissions().stream()
                        .anyMatch(p -> p.getPermissionCode().equals(perm) || p.getPermissionCode().equals(Perm.ALL)))
                .toList();
        if (rows.isEmpty()) return false;
        if (scope == null) return true;

        for (UserRoleAssignment a : rows) {
            if (a.getScopeType() == ScopeType.Global) return true;
            if (a.getScopeType() == scope && Objects.equals(a.getScopeId(), scopeId)) return true;
            if (scope == ScopeType.OperatingUnit && a.getScopeType() == ScopeType.LegalEntity && scopeId != null) {
                boolean match = ouRepo.findById(scopeId).map(o -> Objects.equals(o.getLegalEntityId(), a.getScopeId())).orElse(false);
                if (match) return true;
            }
            if (scope == ScopeType.InventoryOrg && scopeId != null
                    && (a.getScopeType() == ScopeType.OperatingUnit || a.getScopeType() == ScopeType.LegalEntity)) {
                if (invOrgMatchesScope(scopeId, a.getScopeType(), a.getScopeId())) return true;
            }
        }
        return false;
    }

    public void ensure(String perm, ScopeType scope, long scopeId) {
        if (!can(perm, scope, scopeId)) throw new ForbiddenException();
    }

    public List<Long> visibleLegalEntities(String perm) {
        List<UserRoleAssignment> g = grants(perm);
        if (g == null) return null;
        return g.stream().filter(a -> a.getScopeType() == ScopeType.LegalEntity && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).distinct().toList();
    }

    public List<Long> visibleLedgers(String perm) {
        List<Long> les = visibleLegalEntities(perm);
        if (les == null) return null;
        if (les.isEmpty()) return List.of();
        return ledgerRepo.findByLegalEntityIdIn(les).stream().map(l -> l.getId()).toList();
    }

    public List<Long> visibleOus(String perm) {
        List<UserRoleAssignment> g = grants(perm);
        if (g == null) return null;
        List<Long> les = g.stream().filter(a -> a.getScopeType() == ScopeType.LegalEntity && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).toList();
        List<Long> ous = g.stream().filter(a -> a.getScopeType() == ScopeType.OperatingUnit && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).toList();
        return ouRepo.findAll().stream()
                .filter(o -> ous.contains(o.getId()) || les.contains(o.getLegalEntityId()))
                .map(o -> o.getId()).toList();
    }

    @SuppressWarnings("unchecked")
    public List<Long> visibleOrgs(String perm) {
        List<UserRoleAssignment> g = grants(perm);
        if (g == null) return null;
        List<Long> les = g.stream().filter(a -> a.getScopeType() == ScopeType.LegalEntity && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).toList();
        List<Long> ous = g.stream().filter(a -> a.getScopeType() == ScopeType.OperatingUnit && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).toList();
        List<Long> orgs = g.stream().filter(a -> a.getScopeType() == ScopeType.InventoryOrg && a.getScopeId() != null)
                .map(UserRoleAssignment::getScopeId).toList();
        if (les.isEmpty() && ous.isEmpty() && orgs.isEmpty()) return List.of();

        List<Object[]> rows = em.createNativeQuery("SELECT id, operating_unit_id, legal_entity_id FROM inv_orgs").getResultList();
        List<Long> out = new ArrayList<>();
        for (Object[] r : rows) {
            long id = ((Number) r[0]).longValue();
            long ouId = ((Number) r[1]).longValue();
            long leId = ((Number) r[2]).longValue();
            if (orgs.contains(id) || ous.contains(ouId) || les.contains(leId)) out.add(id);
        }
        return out;
    }

    private List<UserRoleAssignment> grants(String perm) {
        Long uid = currentUser.getId();
        if (uid == null) return List.of();
        List<UserRoleAssignment> rows = assignments.findByUserId(uid).stream()
                .filter(a -> a.getRole() != null && a.getRole().getPermissions().stream()
                        .anyMatch(p -> p.getPermissionCode().equals(perm) || p.getPermissionCode().equals(Perm.ALL)))
                .toList();
        if (rows.stream().anyMatch(a -> a.getScopeType() == ScopeType.Global)) return null;
        return rows.stream().filter(a -> a.getScopeId() != null).toList();
    }

    private boolean invOrgMatchesScope(long orgId, ScopeType type, Long scopeId) {
        try {
            @SuppressWarnings("unchecked")
            List<Object[]> rows = em.createNativeQuery("SELECT operating_unit_id, legal_entity_id FROM inv_orgs WHERE id = :id")
                    .setParameter("id", orgId)
                    .getResultList();
            if (rows.isEmpty()) return false;
            long ouId = ((Number) rows.get(0)[0]).longValue();
            long leId = ((Number) rows.get(0)[1]).longValue();
            return (type == ScopeType.OperatingUnit && Objects.equals(ouId, scopeId))
                    || (type == ScopeType.LegalEntity && Objects.equals(leId, scopeId));
        } catch (Exception e) {
            return false;
        }
    }
}
