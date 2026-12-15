package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_category_accounts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_cat_accounts_cat_org", columnNames = {"category_id", "org_id"})
})
public class CategoryAccount extends AuditableEntity {
    @Column(name = "category_id", nullable = false)
    private long categoryId;

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "inventory_account_id")
    private Long inventoryAccountId;

    @Column(name = "expense_account_id")
    private Long expenseAccountId;

    @Column(name = "cogs_account_id")
    private Long cogsAccountId;

    public long getCategoryId() { return categoryId; }
    public void setCategoryId(long categoryId) { this.categoryId = categoryId; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public Long getInventoryAccountId() { return inventoryAccountId; }
    public void setInventoryAccountId(Long inventoryAccountId) { this.inventoryAccountId = inventoryAccountId; }
    public Long getExpenseAccountId() { return expenseAccountId; }
    public void setExpenseAccountId(Long expenseAccountId) { this.expenseAccountId = expenseAccountId; }
    public Long getCogsAccountId() { return cogsAccountId; }
    public void setCogsAccountId(Long cogsAccountId) { this.cogsAccountId = cogsAccountId; }
}
