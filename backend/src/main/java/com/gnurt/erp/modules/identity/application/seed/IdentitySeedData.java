package com.gnurt.erp.modules.identity.application.seed;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Canonical RBAC seed: the 7 system roles, the full permission matrix from
 * docs/01-domain-overview.md §5 and the demo accounts from README.md.
 */
public final class IdentitySeedData {

    private IdentitySeedData() {
    }

    public record PermissionSeed(String code, String module, String description) {
    }

    public record RoleSeed(String code, String name, String description) {
    }

    public record UserSeed(String email, String password, String fullName, String roleCode) {
    }

    public static final String BRANCH_HCM = "BR-HCM";
    public static final String BRANCH_HN = "BR-HN";

    /** All 47 permission codes of the RBAC matrix, grouped by module. */
    public static final List<PermissionSeed> PERMISSIONS = List.of(
            p("identity:user:manage", "Manage users"),
            p("identity:role:manage", "Manage roles and permissions"),
            p("identity:audit:read", "Read audit logs"),

            p("masterdata:product:read", "Read products"),
            p("masterdata:product:write", "Create and update products"),
            p("masterdata:partner:read", "Read customers and suppliers"),
            p("masterdata:partner:write", "Create and update customers and suppliers"),
            p("masterdata:warehouse:manage", "Manage warehouses"),
            p("masterdata:coa:manage", "Manage chart of accounts"),

            p("purchasing:pr:read", "Read purchase requisitions"),
            p("purchasing:pr:write", "Create and update purchase requisitions"),
            p("purchasing:pr:approve", "Approve or reject purchase requisitions"),
            p("purchasing:po:read", "Read purchase orders"),
            p("purchasing:po:write", "Create and update purchase orders"),
            p("purchasing:po:approve", "Approve or reject purchase orders"),
            p("purchasing:bill:write", "Create and update supplier bills"),
            p("purchasing:bill:post", "Post supplier bills"),
            p("purchasing:bill:override", "Override a 3-way match variance on supplier bills"),

            p("inventory:stock:read", "Read stock balances and ledger"),
            p("inventory:cost:read", "Read inventory cost and moving average cost"),
            p("inventory:grn:write", "Create and update goods receipt notes"),
            p("inventory:grn:confirm", "Confirm goods receipt notes"),
            p("inventory:do:write", "Create and update delivery orders"),
            p("inventory:do:confirm", "Confirm delivery orders"),
            p("inventory:transfer:write", "Create and complete stock transfers"),
            p("inventory:adjustment:write", "Create and submit stock adjustments"),
            p("inventory:adjustment:approve", "Approve stock adjustments"),

            p("sales:quotation:write", "Create and update quotations"),
            p("sales:order:read", "Read sales orders"),
            p("sales:order:write", "Create and update sales orders"),
            p("sales:order:approve", "Approve or reject sales orders"),
            p("sales:invoice:write", "Create and update sales invoices"),
            p("sales:invoice:post", "Post sales invoices"),
            p("sales:return:write", "Create and update sales returns"),
            p("sales:return:approve", "Approve sales returns"),

            p("accounting:journal:read", "Read journal entries"),
            p("accounting:journal:write", "Create manual journal entries"),
            p("accounting:journal:post", "Post journal entries"),
            p("accounting:payment:write", "Create AR receipts and AP payments"),
            p("accounting:period:manage", "Close and reopen fiscal periods"),
            p("accounting:report:read", "Read financial reports"),

            p("hrm:employee:read", "Read employees"),
            p("hrm:employee:write", "Create and update employees"),
            p("hrm:leave:approve", "Approve leave requests"),
            p("hrm:payroll:write", "Create and prepare payroll runs"),
            p("hrm:payroll:approve", "Approve and post payroll runs"),

            p("reporting:dashboard:read", "Read executive dashboard"),
            p("reporting:export:execute", "Execute Excel/PDF exports"),

            p("shared:file:upload", "Upload document attachments"),
            p("shared:file:read", "Download and list document attachments")
    );

    public static final List<RoleSeed> ROLES = List.of(
            new RoleSeed("ADMIN", "System Administrator", "Full access, user/role management, system settings, audit logs"),
            new RoleSeed("DIRECTOR", "Director / Approver", "View all reports and dashboards, approve documents"),
            new RoleSeed("PURCHASING", "Purchasing Officer", "Manage suppliers, create PR/PO, enter supplier bills"),
            new RoleSeed("WAREHOUSE", "Warehouse Keeper", "Receive GRN, confirm DO, transfers and stock counts"),
            new RoleSeed("SALES", "Sales Executive", "Manage customers, quotations and sales orders"),
            new RoleSeed("ACCOUNTANT", "Accountant", "Post bills/invoices, record payments, manage journals and reports"),
            new RoleSeed("HR", "HR Manager", "Manage employees, attendance, leave approval and payroll")
    );

    /** Role code -> granted permission codes (docs/01-domain-overview.md §5). */
    public static final Map<String, Set<String>> ROLE_PERMISSIONS = buildRolePermissions();

    public static final List<UserSeed> DEMO_USERS = List.of(
            new UserSeed("admin@gnurt-erp.local", "Admin@123456", "System Administrator", "ADMIN"),
            new UserSeed("director@gnurt-erp.local", "Erp@123456", "Director", "DIRECTOR"),
            new UserSeed("purchasing@gnurt-erp.local", "Erp@123456", "Purchasing Officer", "PURCHASING"),
            new UserSeed("warehouse@gnurt-erp.local", "Erp@123456", "Warehouse Keeper", "WAREHOUSE"),
            new UserSeed("sales@gnurt-erp.local", "Erp@123456", "Sales Executive", "SALES"),
            new UserSeed("accountant@gnurt-erp.local", "Erp@123456", "Accountant", "ACCOUNTANT"),
            new UserSeed("hr@gnurt-erp.local", "Erp@123456", "HR Manager", "HR")
    );

    private static PermissionSeed p(String code, String description) {
        return new PermissionSeed(code, code.substring(0, code.indexOf(':')), description);
    }

    private static Map<String, Set<String>> buildRolePermissions() {
        Map<String, Set<String>> matrix = new LinkedHashMap<>();

        Set<String> all = new LinkedHashSet<>();
        PERMISSIONS.forEach(permission -> all.add(permission.code()));
        matrix.put("ADMIN", all);

        matrix.put("DIRECTOR", setOf(
                "identity:audit:read",
                "masterdata:product:read", "masterdata:partner:read", "masterdata:warehouse:manage",
                "purchasing:pr:read", "purchasing:pr:approve", "purchasing:po:read", "purchasing:po:approve",
                "purchasing:bill:override",
                "inventory:stock:read", "inventory:cost:read", "inventory:adjustment:approve",
                "sales:order:read", "sales:order:approve", "sales:return:approve",
                "accounting:journal:read", "accounting:report:read",
                "hrm:employee:read", "hrm:leave:approve", "hrm:payroll:approve",
                "reporting:dashboard:read", "reporting:export:execute"));

        matrix.put("PURCHASING", setOf(
                "masterdata:product:read", "masterdata:product:write",
                "masterdata:partner:read", "masterdata:partner:write",
                "purchasing:pr:read", "purchasing:pr:write", "purchasing:po:read", "purchasing:po:write",
                "purchasing:bill:write",
                "inventory:stock:read", "inventory:cost:read",
                "reporting:dashboard:read", "reporting:export:execute"));

        matrix.put("WAREHOUSE", setOf(
                "masterdata:product:read", "masterdata:partner:read", "masterdata:warehouse:manage",
                "purchasing:po:read",
                "inventory:stock:read", "inventory:grn:write", "inventory:grn:confirm",
                "inventory:do:write", "inventory:do:confirm",
                "inventory:transfer:write", "inventory:adjustment:write",
                "sales:order:read", "sales:return:write",
                "reporting:dashboard:read", "reporting:export:execute"));

        matrix.put("SALES", setOf(
                "masterdata:product:read", "masterdata:partner:read", "masterdata:partner:write",
                "inventory:stock:read",
                "sales:quotation:write", "sales:order:read", "sales:order:write", "sales:return:write",
                "reporting:dashboard:read", "reporting:export:execute"));

        matrix.put("ACCOUNTANT", setOf(
                "identity:audit:read",
                "masterdata:product:read", "masterdata:partner:read", "masterdata:coa:manage",
                "purchasing:pr:read", "purchasing:po:read", "purchasing:bill:write", "purchasing:bill:post",
                "inventory:stock:read", "inventory:cost:read", "inventory:adjustment:approve",
                "sales:order:read", "sales:invoice:write", "sales:invoice:post", "sales:return:approve",
                "accounting:journal:read", "accounting:journal:write", "accounting:journal:post",
                "accounting:payment:write", "accounting:period:manage", "accounting:report:read",
                "hrm:employee:read", "hrm:payroll:approve",
                "reporting:dashboard:read", "reporting:export:execute"));

        matrix.put("HR", setOf(
                "hrm:employee:read", "hrm:employee:write", "hrm:leave:approve", "hrm:payroll:write",
                "reporting:dashboard:read", "reporting:export:execute"));

        // Document attachments (issue #34) are available to every authenticated role.
        matrix.values().forEach(permissions -> permissions.addAll(
                List.of("shared:file:upload", "shared:file:read")));

        return matrix;
    }

    private static Set<String> setOf(String... values) {
        return new LinkedHashSet<>(List.of(values));
    }
}
