package com.erp.api.modules.platform;

import java.util.List;

public final class Perm {
    private Perm() {}

    public static final String ALL = "ALL_PERMISSIONS";
    public static final String MANAGE_USERS = "MANAGE_USERS";
    public static final String VIEW_AUDIT = "VIEW_AUDIT";
    public static final String ORG_VIEW = "ORG.VIEW";
    public static final String ORG_MANAGE = "ORG.MANAGE";
    public static final String OPEN_PERIOD = "GL.OPEN_PERIOD";
    public static final String CLOSE_PERIOD = "GL.CLOSE_PERIOD";

    public static final List<String> CATALOG = List.of(
            "ALL_PERMISSIONS",
            "AP.HOLD_RELEASE", "AP.INVOICE_ENTER", "AP.PAY", "AP.PERIOD_CLOSE", "AP.SETUP", "AP.VIEW",
            "AR.ADJUST", "AR.COLLECTIONS", "AR.CUSTOMER", "AR.PERIOD_CLOSE", "AR.RECEIPT", "AR.SETUP", "AR.TXN_ENTER", "AR.VIEW",
            "CM.MANAGE", "CM.RECONCILE", "CM.VIEW",
            "COMMON.MANAGE",
            "FIELDS.MANAGE",
            "GL.BUDGET_MANAGE", "GL.CLOSE_PERIOD", "GL.COA_MANAGE", "GL.JOURNAL_ENTER", "GL.JOURNAL_POST", "GL.OPEN_PERIOD", "GL.VIEW",
            "HR.LEAVE_ADMIN", "HR.MANAGE", "HR.SALARY_EDIT", "HR.SALARY_VIEW", "HR.SELF_SERVICE", "HR.SETUP", "HR.TERMINATE", "HR.TIME", "HR.VIEW",
            "INV.COST_UPDATE", "INV.ITEM_MANAGE", "INV.MINMAX", "INV.MOVE_ORDER", "INV.PERIOD_CLOSE", "INV.PHYSICAL", "INV.PHYSICAL_APPROVE", "INV.PHYSICAL_COUNT", "INV.RESERVE", "INV.SETUP", "INV.TRANSACT", "INV.VIEW",
            "MANAGE_USERS",
            "OM.HOLD_RELEASE", "OM.ORDER_ENTER", "OM.PRICE_LIST", "OM.RETURN", "OM.SETUP", "OM.SHIP", "OM.VIEW",
            "ORG.MANAGE", "ORG.VIEW",
            "PAY.APPROVE", "PAY.PAYSLIP", "PAY.RUN", "PAY.SETUP", "PAY.VIEW",
            "PO.EMERGENCY", "PO.PO_ENTER", "PO.RECEIVE", "PO.REQ_ENTER", "PO.SUPPLIER_MANAGE", "PO.VIEW",
            "TAX.MANAGE", "TAX.VIEW",
            "VIEW_AUDIT",
            "WF.ADMIN", "WF.EMERGENCY", "WF.USE",
            "ZATCA.MANAGE", "ZATCA.SUBMIT", "ZATCA.VIEW"
    );
}
