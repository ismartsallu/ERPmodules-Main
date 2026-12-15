package com.erp.api.modules.ap;

import com.erp.api.modules.po.*;
import com.erp.api.shared.DomainException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

public final class ApRules {
    private ApRules() {}

    public static final String DOC_TYPE = "AP_INVOICE";
    public static final String SOURCE_MODULE = "AP";
    public static final String QTY_ORDERED = "QTY_ORDERED";
    public static final String QTY_RECEIVED = "QTY_RECEIVED";
    public static final String PRICE = "PRICE";
    public static final String AMOUNT = "AMOUNT";
    public static final String SUPPLIER_HOLD = "SUPPLIER_HOLD";
    public static final String TAX = "TAX";
    public static final String MANUAL = "MANUAL";

    public static BigDecimal round2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal openBalance(ApInvoice inv) {
        return openBalance(inv.getType(), inv.getAmount(), inv.getAmountPaid(), inv.getPrepaymentApplied());
    }

    public static BigDecimal openBalance(ApInvoiceType type, BigDecimal amount, BigDecimal paid, BigDecimal applied) {
        BigDecimal a = amount == null ? BigDecimal.ZERO : amount;
        BigDecimal p = paid == null ? BigDecimal.ZERO : paid;
        BigDecimal app = applied == null ? BigDecimal.ZERO : applied;
        return type == ApInvoiceType.Prepayment ? a.subtract(p) : a.subtract(p).subtract(app);
    }

    public static boolean isPayable(ApInvoice inv) {
        return inv.getStatus() == ApInvoiceStatus.Validated
                && !inv.isHasOpenHolds()
                && (inv.getApprovalStatus() == ApApprovalStatus.NotRequired || inv.getApprovalStatus() == ApApprovalStatus.Approved)
                && inv.getPaymentStatus() != ApPaymentStatus.Paid
                && openBalance(inv).compareTo(BigDecimal.ZERO) != 0;
    }

    public static long liabilityAccount(ApInvoice inv, ApSetup setup) {
        if (inv.getType() == ApInvoiceType.Prepayment) return setup.getPrepaymentAccountId();
        return inv.getLiabilityAccountId() != null ? inv.getLiabilityAccountId() : setup.getLiabilityAccountId();
    }

    public static void ensureSupplierCanTransact(
            Supplier sup,
            SupplierSite site,
            boolean forPayment,
            boolean bankTransfer,
            List<SupplierBankAccount> bankAccounts
    ) {
        if (sup == null) throw new DomainException("Supplier not found.");
        if (sup.getStatus() != SupplierStatus.Active || !sup.isActive()) {
            throw new DomainException("Supplier " + sup.getName() + " is not active.");
        }
        if (sup.isOnHold()) {
            throw new DomainException("Supplier " + sup.getName() + " is on hold"
                    + (sup.getHoldReason() == null || sup.getHoldReason().isBlank() ? "." : ": " + sup.getHoldReason()));
        }
        if (site == null || site.getSupplierId() != sup.getId() || !site.isActive()) {
            throw new DomainException("Supplier site is missing or inactive.");
        }
        if (!site.isPay()) {
            throw new DomainException("Site " + site.getCode() + " is not a pay site.");
        }
        if (forPayment && bankTransfer) {
            boolean hasPrimary = bankAccounts.stream().anyMatch(b ->
                    b.getStatus() == BankAccountStatus.Active
                            && b.isPrimary()
                            && (b.getSiteId() == null || Objects.equals(b.getSiteId(), site.getId())));
            if (!hasPrimary) {
                throw new DomainException("Supplier " + sup.getName() + " has no active primary bank account.");
            }
        }
    }
}
