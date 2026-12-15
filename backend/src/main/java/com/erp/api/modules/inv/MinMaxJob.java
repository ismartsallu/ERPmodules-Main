package com.erp.api.modules.inv;

import com.erp.api.modules.platform.Perm;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.platform.UserRoleAssignment;
import com.erp.api.modules.platform.UserRoleAssignmentRepository;
import com.erp.api.shared.Notifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class MinMaxJob {
    private final InventoryOrgRepository orgRepo;
    private final ItemRepository itemRepo;
    private final UserRoleAssignmentRepository assignRepo;
    private final MinMaxService minMax;
    private final Notifier notifier;

    public MinMaxJob(InventoryOrgRepository orgRepo, ItemRepository itemRepo,
                     UserRoleAssignmentRepository assignRepo, MinMaxService minMax, Notifier notifier) {
        this.orgRepo = orgRepo;
        this.itemRepo = itemRepo;
        this.assignRepo = assignRepo;
        this.minMax = minMax;
        this.notifier = notifier;
    }

    @Scheduled(cron = "0 0 5 * * MON", zone = "UTC")
    public void run() {
        List<UserRoleAssignment> allAssignments = assignRepo.findAll();
        for (InventoryOrg org : orgRepo.findByIsActiveTrue()) {
            List<MinMaxService.MinMaxRow> rows = minMax.plan(org, MinMaxLevel.Organization, null, true, true);
            if (rows.isEmpty()) continue;
            Set<Long> itemIds = new HashSet<>();
            rows.forEach(r -> itemIds.add(r.itemId()));
            List<String> codes = itemRepo.findByIdIn(itemIds).stream()
                    .map(Item::getCode).sorted().limit(10).toList();
            Set<Long> userIds = new HashSet<>();
            for (UserRoleAssignment a : allAssignments) {
                if (a.getRole() == null) continue;
                boolean hasPerm = a.getRole().getPermissions().stream()
                        .anyMatch(p -> InvPerm.MIN_MAX.equals(p.getPermissionCode()) || Perm.ALL.equals(p.getPermissionCode()));
                if (!hasPerm) continue;
                boolean inScope = a.getScopeType() == ScopeType.Global
                        || (a.getScopeType() == ScopeType.InventoryOrg && Objects.equals(a.getScopeId(), org.getId()))
                        || (a.getScopeType() == ScopeType.OperatingUnit && Objects.equals(a.getScopeId(), org.getOperatingUnitId()))
                        || (a.getScopeType() == ScopeType.LegalEntity && Objects.equals(a.getScopeId(), org.getLegalEntityId()));
                if (inScope) userIds.add(a.getUserId());
            }
            String body = "Items below their minimum quantity: " + String.join(", ", codes)
                    + (rows.size() > codes.size() ? ", ..." : "") + ".";
            for (Long u : userIds) {
                notifier.notifyUser(u, rows.size() + " items below minimum in " + org.getCode(), body, "/inv/min-max/run");
            }
        }
    }
}
