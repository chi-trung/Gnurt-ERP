package com.gnurt.erp.demo;

import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.AllocationRequest;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.SavePaymentRequest;
import com.gnurt.erp.modules.accounting.application.PaymentService;
import com.gnurt.erp.modules.accounting.domain.PaymentMethod;
import com.gnurt.erp.modules.accounting.domain.PaymentType;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveAttendanceRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveEmployeeRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveLeaveRequest;
import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.GeneratePayrollRequest;
import com.gnurt.erp.modules.hrm.application.AttendanceService;
import com.gnurt.erp.modules.hrm.application.EmployeeService;
import com.gnurt.erp.modules.hrm.application.LeaveRequestService;
import com.gnurt.erp.modules.hrm.application.PayrollService;
import com.gnurt.erp.modules.hrm.domain.AttendanceStatus;
import com.gnurt.erp.modules.hrm.domain.LeaveType;
import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateDepartmentRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import com.gnurt.erp.modules.identity.application.seed.IdentitySeeder;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.SaveAdjustmentRequest;
import com.gnurt.erp.modules.inventory.api.dto.InventoryDtos.StockBalanceResponse;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.SaveTransferRequest;
import com.gnurt.erp.modules.inventory.application.InventoryQueryService;
import com.gnurt.erp.modules.inventory.application.StockAdjustmentService;
import com.gnurt.erp.modules.inventory.application.StockTransferService;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateCategoryRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateTaxRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateUomRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateWarehouseRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.WarehouseResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateCustomerRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateSupplierRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CustomerResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.SupplierResponse;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.CreateProductRequest;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ProductResponse;
import com.gnurt.erp.modules.masterdata.application.CategoryService;
import com.gnurt.erp.modules.masterdata.application.PartnerService;
import com.gnurt.erp.modules.masterdata.application.ProductService;
import com.gnurt.erp.modules.masterdata.application.TaxService;
import com.gnurt.erp.modules.masterdata.application.UomService;
import com.gnurt.erp.modules.masterdata.application.WarehouseService;
import com.gnurt.erp.modules.masterdata.application.seed.MasterDataSeeder;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillResponse;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.SaveBillRequest;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.GrnLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.SaveGrnRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.EmployeeResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.ConvertRequisitionRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PoLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SavePurchaseOrderRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SaveRequisitionRequest;
import com.gnurt.erp.modules.purchasing.application.GoodsReceiptNoteService;
import com.gnurt.erp.modules.purchasing.application.PurchaseOrderService;
import com.gnurt.erp.modules.purchasing.application.PurchaseRequisitionService;
import com.gnurt.erp.modules.purchasing.application.SupplierBillService;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.DoLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.InvoiceLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveDoRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveInvoiceRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveReturnRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.ConvertQuotationRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.QuotationLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveQuotationRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveSalesOrderRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderLineRequest;
import com.gnurt.erp.modules.sales.application.DeliveryOrderService;
import com.gnurt.erp.modules.sales.application.QuotationService;
import com.gnurt.erp.modules.sales.application.SalesInvoiceService;
import com.gnurt.erp.modules.sales.application.SalesOrderService;
import com.gnurt.erp.modules.sales.application.SalesReturnService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Idempotent Phase 6 demo dataset for Gnurt Distribution Co., Ltd.
 * Active only under the {@code demo} Spring profile (issue #17).
 *
 * <p>Generates 6 months of realistic B2B IT &amp; office equipment history: branches/warehouses,
 * 24 SKUs across 4 categories, 12 customers, 6 suppliers, monthly PR → PO → GRN → Bill → Payment
 * and Quotation → SO → DO → Invoice → Receipt flows, transfers, stock adjustments, a sales
 * return, employees with attendance/leave and posted payroll runs. Every posting goes through the
 * real module services, so stock valuation, GRNI clearing and the double-entry journal stay
 * consistent (journal entries always balance).</p>
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final BigDecimal VAT10 = new BigDecimal("10");

    private final IdentitySeeder identitySeeder;
    private final MasterDataSeeder masterDataSeeder;
    private final IdentityFacade identityFacade;
    private final CategoryService categoryService;
    private final UomService uomService;
    private final TaxService taxService;
    private final WarehouseService warehouseService;
    private final ProductService productService;
    private final PartnerService partnerService;
    private final PurchaseRequisitionService requisitionService;
    private final PurchaseOrderService purchaseOrderService;
    private final GoodsReceiptNoteService grnService;
    private final SupplierBillService billService;
    private final QuotationService quotationService;
    private final SalesOrderService salesOrderService;
    private final DeliveryOrderService deliveryOrderService;
    private final SalesInvoiceService salesInvoiceService;
    private final SalesReturnService salesReturnService;
    private final PaymentService paymentService;
    private final StockTransferService transferService;
    private final StockAdjustmentService adjustmentService;
    private final InventoryQueryService inventoryQueryService;
    private final EmployeeService employeeService;
    private final AttendanceService attendanceService;
    private final LeaveRequestService leaveRequestService;
    private final PayrollService payrollService;
    private final JdbcTemplate jdbcTemplate;

    public DemoDataSeeder(IdentitySeeder identitySeeder,
                          MasterDataSeeder masterDataSeeder,
                          IdentityFacade identityFacade,
                          CategoryService categoryService,
                          UomService uomService,
                          TaxService taxService,
                          WarehouseService warehouseService,
                          ProductService productService,
                          PartnerService partnerService,
                          PurchaseRequisitionService requisitionService,
                          PurchaseOrderService purchaseOrderService,
                          GoodsReceiptNoteService grnService,
                          SupplierBillService billService,
                          QuotationService quotationService,
                          SalesOrderService salesOrderService,
                          DeliveryOrderService deliveryOrderService,
                          SalesInvoiceService salesInvoiceService,
                          SalesReturnService salesReturnService,
                          PaymentService paymentService,
                          StockTransferService transferService,
                          StockAdjustmentService adjustmentService,
                          InventoryQueryService inventoryQueryService,
                          EmployeeService employeeService,
                          AttendanceService attendanceService,
                          LeaveRequestService leaveRequestService,
                          PayrollService payrollService,
                          JdbcTemplate jdbcTemplate) {
        this.identitySeeder = identitySeeder;
        this.masterDataSeeder = masterDataSeeder;
        this.identityFacade = identityFacade;
        this.categoryService = categoryService;
        this.uomService = uomService;
        this.taxService = taxService;
        this.warehouseService = warehouseService;
        this.productService = productService;
        this.partnerService = partnerService;
        this.requisitionService = requisitionService;
        this.purchaseOrderService = purchaseOrderService;
        this.grnService = grnService;
        this.billService = billService;
        this.quotationService = quotationService;
        this.salesOrderService = salesOrderService;
        this.deliveryOrderService = deliveryOrderService;
        this.salesInvoiceService = salesInvoiceService;
        this.salesReturnService = salesReturnService;
        this.paymentService = paymentService;
        this.transferService = transferService;
        this.adjustmentService = adjustmentService;
        this.inventoryQueryService = inventoryQueryService;
        this.employeeService = employeeService;
        this.attendanceService = attendanceService;
        this.leaveRequestService = leaveRequestService;
        this.payrollService = payrollService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed();
    }

    /**
     * Idempotent: re-running creates nothing when the demo dataset is already present.
     *
     * <p>Sprint v1.1 enrichment (departments for both branches, overdue invoices and pending
     * approval documents) is applied both after a fresh historical seed and on databases that
     * already contain the 6-month dataset, so an existing demo environment picks it up on the
     * next start without duplicating anything.</p>
     */
    @Transactional
    public void seed() {
        identitySeeder.seed();
        masterDataSeeder.seed();
        SeedContext ctx;
        if (isAlreadySeeded()) {
            log.info("Demo dataset already present — ensuring v1.1 enrichment only");
            ctx = loadExistingContext();
        } else {
            log.info("Seeding Gnurt Distribution 6-month demo dataset...");
            ctx = seedMasterData();
            seedHrm(ctx);
            seedSixMonthsOfHistory(ctx);
            log.info("Demo dataset ready: {} warehouses, {} products, {} customers, {} suppliers",
                    ctx.warehouses.size(), ctx.products.size(), ctx.customers.size(), ctx.suppliers.size());
        }
        seedDepartments(ctx);
        seedOverdueInvoices(ctx);
        seedPendingApprovals(ctx);
    }

    // ---------------------------------------------------------------- Sprint v1.1 enrichment

    /** Loads the already-seeded reference data so enrichment steps can run on an existing demo DB. */
    private SeedContext loadExistingContext() {
        SeedContext ctx = new SeedContext();
        ctx.branches = identityFacade.listBranches().stream()
                .collect(Collectors.toMap(BranchResponse::code, b -> b));
        BranchResponse hcm = ctx.branches.get("BR-HCM");
        ctx.hcmBranchId = hcm == null ? null : hcm.id();
        ctx.warehouses = warehouseService.list().stream()
                .collect(Collectors.toMap(WarehouseResponse::code, w -> w));
        ctx.products = productService.list(null, null, null, PageRequest.of(0, 100)).items();
        ctx.customers = partnerService.listCustomers(null, null, PageRequest.of(0, 100)).items();
        ctx.suppliers = partnerService.listSuppliers(null, null, PageRequest.of(0, 100)).items();
        ctx.employees = employeeService.list(null, null, PageRequest.of(0, 100)).items().stream()
                .map(EmployeeResponse::id)
                .collect(Collectors.toList());
        for (ProductResponse product : ctx.products) {
            BigDecimal cost = product.standardCost() != null ? product.standardCost() : product.salePrice();
            ctx.costs.put(product.sku(), cost == null ? BigDecimal.ZERO : cost);
        }
        return ctx;
    }

    /** Six departments per branch (code is globally unique, so BR-HN uses the HN- prefix). */
    private void seedDepartments(SeedContext ctx) {
        Set<String> existing = new HashSet<>();
        for (DepartmentResponse department : identityFacade.listDepartments()) {
            existing.add(department.code());
        }
        String[][] defs = {
                {"SALES", "Sales"},
                {"PURCH", "Purchasing"},
                {"WH", "Warehouse"},
                {"ACC", "Accounting"},
                {"HR", "Human Resources"},
                {"IT", "Information Technology"}};
        int created = 0;
        BranchResponse hcm = ctx.branches.get("BR-HCM");
        BranchResponse hn = ctx.branches.get("BR-HN");
        if (hcm != null) {
            created += createDepartments(existing, hcm, defs, "");
        }
        if (hn != null) {
            created += createDepartments(existing, hn, defs, "HN-");
        }
        if (created > 0) {
            log.info("Seeded {} demo departments across BR-HCM and BR-HN", created);
        }
    }

    private int createDepartments(Set<String> existing, BranchResponse branch, String[][] defs, String prefix) {
        int created = 0;
        for (String[] def : defs) {
            String code = prefix + def[0];
            if (existing.contains(code)) {
                continue;
            }
            identityFacade.createDepartment(new CreateDepartmentRequest(branch.id(), code,
                    branch.code() + " " + def[1], null, true));
            existing.add(code);
            created++;
        }
        return created;
    }

    /** 3 posted invoices already past their due date (one partially paid) for the overdue table. */
    private void seedOverdueInvoices(SeedContext ctx) {
        Integer overdue = jdbcTemplate.queryForObject("""
                select count(*) from sales_invoices
                where status in ('POSTED', 'PARTIALLY_PAID')
                  and due_date < current_date and total_amount > paid_amount
                """, Integer.class);
        if (overdue != null && overdue > 0) {
            return;
        }
        LocalDate today = LocalDate.now();
        int[] invoiceDaysAgo = {45, 60, 75};
        int[] dueDaysAgo = {15, 25, 40};
        for (int i = 0; i < 3; i++) {
            CustomerResponse customer = ctx.customers.get((i + 6) % ctx.customers.size());
            ProductResponse item = ctx.products.get((i * 5 + 2) % ctx.products.size());
            BigDecimal qty = BigDecimal.valueOf(2 + i);
            BigDecimal unitPrice = ctx.costs.getOrDefault(item.sku(), item.salePrice());
            var invoice = salesInvoiceService.create(new SaveInvoiceRequest(customer.id(), null, null,
                    today.minusDays(invoiceDaysAgo[i]), today.minusDays(dueDaysAgo[i]),
                    List.of(new InvoiceLineRequest(item.id(), item.name(), qty, unitPrice,
                            BigDecimal.ZERO, VAT10))));
            salesInvoiceService.post(invoice.id());
            if (i == 0) {
                // partial receipt so the table shows a PARTIALLY_PAID overdue invoice too
                BigDecimal partial = invoice.totalAmount()
                        .multiply(new BigDecimal("0.40"))
                        .setScale(2, RoundingMode.HALF_UP);
                var receipt = paymentService.create(new SavePaymentRequest(PaymentType.RECEIPT, "CUSTOMER",
                        customer.id(), today.minusDays(dueDaysAgo[i] - 5), PaymentMethod.BANK_TRANSFER,
                        partial, "Partial payment for " + invoice.invoiceNo(),
                        List.of(new AllocationRequest("SALES_INVOICE", invoice.id(), partial)), null), null, null);
                paymentService.post(receipt.id());
            }
        }
        log.info("Seeded 3 overdue demo sales invoices");
    }

    /** Pending approval documents so the Approvals inbox has actionable rows immediately. */
    private void seedPendingApprovals(SeedContext ctx) {
        if (countPending("purchase_requisitions") == 0) {
            for (int i = 0; i < 2; i++) {
                ProductResponse item = ctx.products.get((i * 7 + 1) % ctx.products.size());
                BigDecimal price = ctx.costs.getOrDefault(item.sku(), item.salePrice());
                var pr = requisitionService.create(new SaveRequisitionRequest(ctx.hcmBranchId,
                        LocalDate.now().minusDays(1 + i), LocalDate.now().plusDays(6),
                        "Pending approval demo PR #" + (i + 1),
                        List.of(new RequisitionLineRequest(item.id(), BigDecimal.valueOf(5 + i * 5L),
                                price, null))), null, ctx.hcmBranchId);
                requisitionService.submit(pr.id());
            }
        }
        if (countPending("purchase_orders") == 0) {
            WarehouseResponse warehouse = ctx.warehouses.get("WH-HCM-01");
            for (int i = 0; i < 2; i++) {
                SupplierResponse supplier = ctx.suppliers.get((i + 1) % ctx.suppliers.size());
                ProductResponse item = ctx.products.get((i * 6 + 3) % ctx.products.size());
                BigDecimal price = ctx.costs.getOrDefault(item.sku(), item.salePrice());
                var po = purchaseOrderService.create(new SavePurchaseOrderRequest(null, supplier.id(),
                        warehouse.id(), LocalDate.now().minusDays(1 + i), LocalDate.now().plusDays(5 + i),
                        "Pending approval demo PO #" + (i + 1),
                        List.of(new PoLineRequest(item.id(), BigDecimal.valueOf(10 + i * 5L), price,
                                BigDecimal.ZERO, VAT10)), null));
                purchaseOrderService.submit(po.id());
            }
        }
        if (countPending("sales_orders") == 0) {
            WarehouseResponse warehouse = ctx.warehouses.get("WH-HCM-01");
            for (int i = 0; i < 2; i++) {
                CustomerResponse customer = ctx.customers.get((i + 2) % ctx.customers.size());
                ProductResponse item = ctx.products.get((i * 4 + 2) % ctx.products.size());
                var so = salesOrderService.create(new SaveSalesOrderRequest(customer.id(), warehouse.id(),
                        LocalDate.now().minusDays(1 + i), LocalDate.now().plusDays(4 + i),
                        "Pending approval demo SO #" + (i + 1),
                        List.of(new SalesOrderLineRequest(item.id(), BigDecimal.valueOf(3 + i),
                                item.salePrice(), BigDecimal.ZERO, VAT10)), null), null);
                salesOrderService.submit(so.id());
            }
        }
        if (countPending("stock_adjustments") == 0) {
            WarehouseResponse warehouse = ctx.warehouses.get("WH-HCM-01");
            for (ProductResponse item : ctx.products) {
                BigDecimal onHand = currentOnHand(ctx, warehouse.code(), item.sku());
                if (onHand.compareTo(new BigDecimal("2")) >= 0) {
                    var adjustment = adjustmentService.create(new SaveAdjustmentRequest(warehouse.id(),
                            LocalDate.now(), "Cycle count pending approval - " + item.sku(),
                            List.of(new com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentLineRequest(
                                    item.id(), onHand.subtract(BigDecimal.ONE)))));
                    adjustmentService.submit(adjustment.id());
                    break;
                }
            }
        }
        Integer pendingLeaves = jdbcTemplate.queryForObject(
                "select count(*) from leave_requests where status = 'PENDING'", Integer.class);
        if (pendingLeaves == null || pendingLeaves == 0) {
            if (ctx.employees.size() >= 2) {
                leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(0), LeaveType.ANNUAL,
                        LocalDate.now().plusDays(7), LocalDate.now().plusDays(9),
                        "Annual leave waiting for manager approval"));
                leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(1), LeaveType.SICK,
                        LocalDate.now().plusDays(2), LocalDate.now().plusDays(2),
                        "Medical appointment waiting for approval"));
            }
        }
    }

    private int countPending(String table) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from " + table + " where status = 'PENDING_APPROVAL'", Integer.class);
        return count == null ? 0 : count;
    }

    private boolean isAlreadySeeded() {
        return productService.list("SKU-LAP-001", null, null, PageRequest.of(0, 1)).totalElements() > 0;
    }

    // ---------------------------------------------------------------- master data

    private SeedContext seedMasterData() {
        costRegistry.clear();
        Map<String, BranchResponse> branches = identityFacade.listBranches().stream()
                .collect(Collectors.toMap(BranchResponse::code, b -> b));
        BranchResponse hcm = branches.get("BR-HCM");
        BranchResponse hn = branches.get("BR-HN");

        List<WarehouseResponse> warehouses = List.of(
                warehouseService.create(new CreateWarehouseRequest(hcm.id(), "WH-HCM-01",
                        "Tan Binh Main Warehouse", "Tan Binh District, Ho Chi Minh City", true)),
                warehouseService.create(new CreateWarehouseRequest(hcm.id(), "WH-HCM-02",
                        "District 7 Secondary Warehouse", "District 7, Ho Chi Minh City", true)),
                warehouseService.create(new CreateWarehouseRequest(hn.id(), "WH-HN-01",
                        "Cau Giay Warehouse", "Cau Giay District, Hanoi", true)));
        Map<String, WarehouseResponse> wh = warehouses.stream()
                .collect(Collectors.toMap(WarehouseResponse::code, w -> w));

        Map<String, String> categories = new java.util.LinkedHashMap<>();
        categories.put("CAT-LAP", categoryService.create(new CreateCategoryRequest(null, "CAT-LAP",
                "Laptops & Computers", true)).id().toString());
        categories.put("CAT-MON", categoryService.create(new CreateCategoryRequest(null, "CAT-MON",
                "Monitors & Displays", true)).id().toString());
        categories.put("CAT-ACC", categoryService.create(new CreateCategoryRequest(null, "CAT-ACC",
                "IT Accessories", true)).id().toString());
        categories.put("CAT-OFF", categoryService.create(new CreateCategoryRequest(null, "CAT-OFF",
                "Office Equipment", true)).id().toString());

        Map<String, String> uoms = new java.util.LinkedHashMap<>();
        uoms.put("PCS", uomService.create(new CreateUomRequest("PCS", "Piece", true)).id().toString());
        uoms.put("BOX", uomService.create(new CreateUomRequest("BOX", "Box", true)).id().toString());
        uoms.put("SET", uomService.create(new CreateUomRequest("SET", "Set", true)).id().toString());

        String vat10 = taxService.create(new CreateTaxRequest("VAT10", "VAT 10%", VAT10, true, true)).id().toString();
        taxService.create(new CreateTaxRequest("VAT8", "VAT 8%", new BigDecimal("8"), false, true));
        taxService.create(new CreateTaxRequest("VAT0", "VAT 0%", BigDecimal.ZERO, false, true));

        List<ProductResponse> products = new ArrayList<>();
        products.add(product("SKU-LAP-001", "Dell Latitude 5440", "CAT-LAP", "PCS", categories, uoms, vat10,
                "18500000", "21900000", 5));
        products.add(product("SKU-LAP-002", "Lenovo ThinkPad E14 Gen 5", "CAT-LAP", "PCS", categories, uoms, vat10,
                "17200000", "20500000", 5));
        products.add(product("SKU-LAP-003", "HP ProBook 450 G10", "CAT-LAP", "PCS", categories, uoms, vat10,
                "16800000", "19900000", 5));
        products.add(product("SKU-LAP-004", "Dell Precision 3581", "CAT-LAP", "PCS", categories, uoms, vat10,
                "28500000", "33900000", 3));
        products.add(product("SKU-LAP-005", "ASUS ExpertBook B1", "CAT-LAP", "PCS", categories, uoms, vat10,
                "13900000", "16500000", 5));
        products.add(product("SKU-LAP-006", "Acer TravelMate P2", "CAT-LAP", "PCS", categories, uoms, vat10,
                "12500000", "14900000", 5));
        products.add(product("SKU-MON-001", "Dell UltraSharp U2723QE 27\"", "CAT-MON", "PCS", categories, uoms, vat10,
                "11200000", "13500000", 4));
        products.add(product("SKU-MON-002", "LG 27UP850-W 4K Monitor", "CAT-MON", "PCS", categories, uoms, vat10,
                "9800000", "11800000", 4));
        products.add(product("SKU-MON-003", "HP E24 G5 FHD Monitor", "CAT-MON", "PCS", categories, uoms, vat10,
                "3850000", "4690000", 6));
        products.add(product("SKU-MON-004", "Samsung ViewFinity S6 32\"", "CAT-MON", "PCS", categories, uoms, vat10,
                "7200000", "8900000", 4));
        products.add(product("SKU-MON-005", "Dell P2422H 24\" Monitor", "CAT-MON", "PCS", categories, uoms, vat10,
                "3450000", "4290000", 6));
        products.add(product("SKU-MON-006", "LG 24MP60G-B Monitor", "CAT-MON", "PCS", categories, uoms, vat10,
                "2750000", "3490000", 6));
        products.add(product("SKU-ACC-001", "Logitech MX Keys Keyboard", "CAT-ACC", "PCS", categories, uoms, vat10,
                "2350000", "2990000", 10));
        products.add(product("SKU-ACC-002", "Logitech M330 Silent Mouse", "CAT-ACC", "PCS", categories, uoms, vat10,
                "420000", "590000", 20));
        products.add(product("SKU-ACC-003", "USB-C Docking Station 11-in-1", "CAT-ACC", "PCS", categories, uoms, vat10,
                "2150000", "2850000", 10));
        products.add(product("SKU-ACC-004", "Samsung 980 NVMe SSD 1TB", "CAT-ACC", "PCS", categories, uoms, vat10,
                "1450000", "1950000", 10));
        products.add(product("SKU-ACC-005", "Cisco CBS250 24-Port Switch", "CAT-ACC", "PCS", categories, uoms, vat10,
                "8650000", "10500000", 3));
        products.add(product("SKU-ACC-006", "Logitech Brio 4K Webcam", "CAT-ACC", "PCS", categories, uoms, vat10,
                "2650000", "3290000", 8));
        products.add(product("SKU-OFF-001", "HP LaserJet Pro M404dn", "CAT-OFF", "PCS", categories, uoms, vat10,
                "5850000", "7100000", 4));
        products.add(product("SKU-OFF-002", "Canon i-SENSYS LBP223dw", "CAT-OFF", "PCS", categories, uoms, vat10,
                "4560000", "5590000", 4));
        products.add(product("SKU-OFF-003", "HP 58A Toner Cartridge", "CAT-OFF", "BOX", categories, uoms, vat10,
                "1250000", "1690000", 12));
        products.add(product("SKU-OFF-004", "Canon 052 Toner Cartridge", "CAT-OFF", "BOX", categories, uoms, vat10,
                "1100000", "1490000", 12));
        products.add(product("SKU-OFF-005", "Double A A4 Paper 70gsm", "CAT-OFF", "BOX", categories, uoms, vat10,
                "280000", "380000", 50));
        products.add(product("SKU-OFF-006", "Epson EcoTank L3250 Printer", "CAT-OFF", "PCS", categories, uoms, vat10,
                "3450000", "4290000", 4));

        String[] customerNames = {
                "Saigon Tech Solutions JSC", "Hanoi Digital Solutions Co.", "Minh Khang Trading Ltd",
                "FPT Education School", "VietOffice Services JSC", "Da Nang Software Park",
                "Binh Duong Industrial Systems", "Mekong Retail Group", "Thang Long IT Services",
                "Vinh Phat Office Supplies", "Can Tho Digital School", "Nam Viet Reseller Co."};
        List<CustomerResponse> customers = new ArrayList<>();
        for (int i = 0; i < customerNames.length; i++) {
            String code = String.format("CUS-%03d", i + 1);
            int terms = i % 2 == 0 ? 30 : (i % 3 == 0 ? 15 : 45);
            customers.add(partnerService.createCustomer(new CreateCustomerRequest(code, customerNames[i],
                    "03123456" + String.format("%02d", i + 10),
                    "purchasing" + (i + 1) + "@" + code.toLowerCase() + ".vn",
                    "090" + String.format("%07d", 1000000 + i * 137), "Ho Chi Minh City",
                    terms, new BigDecimal(i < 4 ? "500000000" : "250000000"), true)));
        }

        String[] supplierNames = {
                "Dell Technologies Vietnam", "Lenovo Vietnam", "HP Vietnam",
                "Cisco Systems Vietnam", "Logitech Vietnam", "Canon Vietnam"};
        List<SupplierResponse> suppliers = new ArrayList<>();
        for (int i = 0; i < supplierNames.length; i++) {
            String code = String.format("SUP-%03d", i + 1);
            suppliers.add(partnerService.createSupplier(new CreateSupplierRequest(code, supplierNames[i],
                    "01012345" + String.format("%02d", i + 10),
                    "orders" + (i + 1) + "@supplier-" + (i + 1) + ".vn",
                    "028" + String.format("%07d", 2000000 + i * 211), "Ho Chi Minh City",
                    i < 3 ? 30 : 45, true)));
        }

        SeedContext ctx = new SeedContext();
        ctx.branches = branches;
        ctx.hcmBranchId = hcm.id();
        ctx.warehouses = wh;
        ctx.products = products;
        ctx.customers = customers;
        ctx.suppliers = suppliers;
        ctx.costs = new java.util.HashMap<>(costRegistry);
        return ctx;
    }

    private final Map<String, BigDecimal> costRegistry = new java.util.HashMap<>();

    private ProductResponse product(String sku, String name, String categoryCode, String uomCode,
                                    Map<String, String> categories, Map<String, String> uoms,
                                    String taxId, String standardCost, String salePrice, int minStock) {
        ProductResponse created = productService.create(new CreateProductRequest(sku, null, name,
                java.util.UUID.fromString(categories.get(categoryCode)),
                java.util.UUID.fromString(uoms.get(uomCode)),
                java.util.UUID.fromString(taxId),
                new BigDecimal(standardCost), new BigDecimal(salePrice),
                BigDecimal.valueOf(minStock), null, true));
        // standardCost is hidden from callers without inventory:cost:read, so keep our own registry
        costRegistry.put(sku, new BigDecimal(standardCost));
        return created;
    }

    /** Mutable context carried through the seeding steps. */
    private static final class SeedContext {
        private Map<String, BranchResponse> branches;
        private java.util.UUID hcmBranchId;
        private Map<String, WarehouseResponse> warehouses;
        private List<ProductResponse> products;
        private List<CustomerResponse> customers;
        private List<SupplierResponse> suppliers;
        private List<java.util.UUID> employees = new ArrayList<>();
        private Map<String, BigDecimal> costs = new java.util.HashMap<>();
    }

    // ---------------------------------------------------------------- HRM

    private void seedHrm(SeedContext ctx) {
        String[] names = {
                "Nguyen Van An", "Tran Thi Bich", "Le Minh Cuong", "Pham Thu Dung", "Hoang Van Em",
                "Vu Thi Giang", "Dang Quoc Hung", "Bui Thi Lan", "Do Van Minh", "Ngo Thi Ngoc",
                "Ly Van Phuc", "Truong Thi Quynh", "Phan Van Son", "Vo Thi Trang", "Dinh Van Tung"};
        String[] positions = {
                "Sales Executive", "Sales Executive", "Sales Executive", "Warehouse Keeper", "Warehouse Keeper",
                "Accountant", "Purchasing Officer", "HR Manager", "IT Support", "Sales Executive",
                "Warehouse Keeper", "Accountant", "Purchasing Officer", "Sales Executive", "Director"};
        int[] salaries = {
                15000000, 14000000, 13500000, 12000000, 11500000, 16000000, 14500000, 18000000, 13000000,
                15200000, 11800000, 16500000, 14200000, 13800000, 32000000};

        for (int i = 0; i < names.length; i++) {
            String code = String.format("NV-%03d", i + 1);
            String email = "employee" + (i + 1) + "@gnurt-erp.local";
            var created = employeeService.create(new SaveEmployeeRequest(code, null, names[i], email,
                    "090" + String.format("%07d", 3000000 + i * 97), null, ctx.hcmBranchId,
                    positions[i], LocalDate.of(2022 + (i % 3), 1 + (i % 9), 1 + (i % 25)),
                    BigDecimal.valueOf(salaries[i]), null));
            ctx.employees.add(created.id());
        }

        // attendance for the last 10 weekdays: mostly present, occasional late
        LocalDate cursor = LocalDate.now();
        int recorded = 0;
        while (recorded < 10) {
            if (cursor.getDayOfWeek().getValue() <= 5) {
                for (int i = 0; i < ctx.employees.size(); i++) {
                    var status = (cursor.getDayOfMonth() + i) % 11 == 0 ? AttendanceStatus.LATE : AttendanceStatus.PRESENT;
                    Instant checkIn = cursor.atTime(8, status == AttendanceStatus.LATE ? 20 : 5).toInstant(ZoneOffset.UTC);
                    Instant checkOut = cursor.atTime(17, 30).toInstant(ZoneOffset.UTC);
                    attendanceService.record(new SaveAttendanceRequest(ctx.employees.get(i), cursor,
                            status, checkIn, checkOut, null));
                }
                recorded++;
            }
            cursor = cursor.minusDays(1);
        }

        // leave requests: one approved UNPAID (last month), one approved ANNUAL, one pending, one rejected
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        var unpaid = leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(1), LeaveType.UNPAID,
                lastMonth.atDay(12), lastMonth.atDay(13), "Personal travel"));
        leaveRequestService.approve(unpaid.id(), null);

        var annual = leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(2), LeaveType.ANNUAL,
                lastMonth.atDay(20), lastMonth.atDay(21), "Family event"));
        leaveRequestService.approve(annual.id(), null);

        var pending = leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(3), LeaveType.SICK,
                LocalDate.now().plusDays(5), LocalDate.now().plusDays(5), "Medical appointment"));
        leaveRequestService.cancel(pending.id());

        var rejected = leaveRequestService.create(new SaveLeaveRequest(ctx.employees.get(4), LeaveType.ANNUAL,
                LocalDate.now().plusDays(12), LocalDate.now().plusDays(14), "Peak season request"));
        leaveRequestService.reject(rejected.id(), null, "Peak season — insufficient coverage");

        // payroll for the last month (posted + paid) and a DRAFT for the current month
        var postedRun = payrollService.generate(new GeneratePayrollRequest(lastMonth.toString()));
        payrollService.approve(postedRun.id(), null);
        payrollService.post(postedRun.id());
        payrollService.pay(postedRun.id());
        payrollService.generate(new GeneratePayrollRequest(YearMonth.now().toString()));
    }

    // ---------------------------------------------------------------- 6 months of documents

    private void seedSixMonthsOfHistory(SeedContext ctx) {
        YearMonth start = YearMonth.now().minusMonths(5);
        String[] warehouseCodes = {"WH-HCM-01", "WH-HCM-02", "WH-HN-01"};

        for (int m = 0; m < 6; m++) {
            YearMonth month = start.plusMonths(m);
            LocalDate baseDate = month.atDay(Math.min(3 + m, month.lengthOfMonth()));

            // ---- Procurement cycle (PR → PO → GRN → Bill → Payment)
            for (int p = 0; p < 2; p++) {
                SupplierResponse supplier = ctx.suppliers.get((m * 2 + p) % ctx.suppliers.size());
                WarehouseResponse warehouse = ctx.warehouses.get(warehouseCodes[(m + p) % warehouseCodes.length]);
                List<ProductResponse> items = pickProducts(ctx, 2, (m * 2 + p) * 3);

                List<RequisitionLineRequest> prLines = new ArrayList<>();
                for (ProductResponse item : items) {
                    prLines.add(new RequisitionLineRequest(item.id(), BigDecimal.valueOf(10 + p * 5),
                            ctx.costs.get(item.sku()), null));
                }
                var pr = requisitionService.create(new SaveRequisitionRequest(ctx.hcmBranchId, baseDate,
                        baseDate.plusDays(7), "Monthly replenishment " + month, prLines), null, ctx.hcmBranchId);
                requisitionService.submit(pr.id());
                requisitionService.approve(pr.id(), null);

                var po = requisitionService.convertToPo(pr.id(), new ConvertRequisitionRequest(
                        supplier.id(), warehouse.id(), baseDate, baseDate.plusDays(5),
                        "Replenishment for " + month));
                purchaseOrderService.submit(po.id());
                purchaseOrderService.approve(po.id(), null);

                List<GrnLineRequest> grnLines = new ArrayList<>();
                List<BillLineRequest> billLines = new ArrayList<>();
                BigDecimal billTotal = BigDecimal.ZERO;
                for (int i = 0; i < po.lines().size(); i++) {
                    var poLine = po.lines().get(i);
                    grnLines.add(new GrnLineRequest(poLine.id(), poLine.orderedQty()));
                    billLines.add(new BillLineRequest(poLine.productId(), poLine.productName(),
                            poLine.orderedQty(), poLine.unitPrice(), VAT10));
                    BigDecimal net = poLine.orderedQty().multiply(poLine.unitPrice());
                    billTotal = billTotal.add(net.multiply(new BigDecimal("1.10")));
                }
                var grn = grnService.create(new SaveGrnRequest(po.id(), baseDate.plusDays(2),
                        "Goods received for " + po.poNo(), grnLines), null);
                grnService.confirm(grn.id(), null);

                BillResponse bill = billService.create(new SaveBillRequest(
                        "INV-" + supplier.code() + "-" + month, supplier.id(), po.id(), grn.id(),
                        baseDate.plusDays(3), baseDate.plusDays(33), billLines, null));
                billService.post(bill.id());

                // pay every bill in the following week
                BigDecimal payable = bill.totalAmount().setScale(4, java.math.RoundingMode.HALF_UP);
                var supplierPayment = paymentService.create(new SavePaymentRequest(PaymentType.PAYMENT,
                        "SUPPLIER", supplier.id(), baseDate.plusDays(8),
                        p == 0 ? PaymentMethod.BANK_TRANSFER : PaymentMethod.CASH, payable,
                        "Payment for " + bill.billNo(),
                        List.of(new AllocationRequest("SUPPLIER_BILL", bill.id(), payable)),
                        null), null, null);
                paymentService.post(supplierPayment.id());
            }

            // ---- Sales cycle (Quotation → SO → DO → Invoice → Receipt)
            for (int s = 0; s < 2; s++) {
                CustomerResponse customer = ctx.customers.get((m * 2 + s) % ctx.customers.size());
                BigDecimal qty = BigDecimal.valueOf(1 + s);
                WarehouseResponse warehouse = ctx.warehouses.get(warehouseCodes[(m + s) % warehouseCodes.length]);
                StockBalanceResponse inStock = pickInStock(ctx, warehouse.id(), qty);
                if (inStock == null) {
                    warehouse = ctx.warehouses.get("WH-HCM-01");
                    inStock = pickInStock(ctx, warehouse.id(), qty);
                }
                if (inStock == null) {
                    log.info("Skipping sales document for {} — no available stock yet", month);
                    continue;
                }
                ProductResponse item = productById(ctx, inStock.productId());

                var quotation = quotationService.create(new SaveQuotationRequest(customer.id(), baseDate,
                        baseDate.plusDays(14), "Quote for " + customer.code(),
                        List.of(new QuotationLineRequest(item.id(), qty, item.salePrice(), BigDecimal.ZERO, VAT10))),
                        null);
                quotationService.send(quotation.id());
                quotationService.accept(quotation.id());
                var so = quotationService.convertToSo(quotation.id(), new ConvertQuotationRequest(
                        warehouse.id(), baseDate.plusDays(1), baseDate.plusDays(5), null), null);
                salesOrderService.submit(so.id());
                salesOrderService.approve(so.id(), null);

                List<DoLineRequest> doLines = new ArrayList<>();
                List<InvoiceLineRequest> invoiceLines = new ArrayList<>();
                for (var line : so.lines()) {
                    doLines.add(new DoLineRequest(line.id(), line.orderedQty()));
                    invoiceLines.add(new InvoiceLineRequest(line.productId(), line.productName(),
                            line.orderedQty(), line.unitPrice(), BigDecimal.ZERO, VAT10));
                }
                var doOrder = deliveryOrderService.create(new SaveDoRequest(so.id(), baseDate.plusDays(2),
                        customer.name() + ", Ho Chi Minh City", "Delivery for " + so.soNo(), doLines));
                deliveryOrderService.confirm(doOrder.id(), null);

                var invoice = salesInvoiceService.create(new SaveInvoiceRequest(customer.id(), so.id(),
                        doOrder.id(), baseDate.plusDays(2), baseDate.plusDays(32), invoiceLines));
                salesInvoiceService.post(invoice.id());

                var receipt = paymentService.create(new SavePaymentRequest(PaymentType.RECEIPT, "CUSTOMER",
                        customer.id(), baseDate.plusDays(10),
                        s == 0 ? PaymentMethod.BANK_TRANSFER : PaymentMethod.CASH,
                        invoice.totalAmount(), "Receipt for " + invoice.invoiceNo(),
                        List.of(new AllocationRequest("SALES_INVOICE", invoice.id(), invoice.totalAmount())),
                        null), null, null);
                paymentService.post(receipt.id());

                // in month 3, return 1 unit from the confirmed delivery
                if (m == 3 && s == 0 && !doOrder.lines().isEmpty()) {
                    var doLine = doOrder.lines().get(0);
                    var salesReturn = salesReturnService.create(new SaveReturnRequest(doOrder.id(),
                            baseDate.plusDays(6), "Damaged on arrival",
                            List.of(new com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.ReturnLineRequest(
                                    doLine.id(), BigDecimal.ONE))));
                    salesReturnService.submit(salesReturn.id());
                    salesReturnService.approve(salesReturn.id(), null);
                    salesReturnService.receive(salesReturn.id());
                }
            }

            // ---- inter-warehouse transfer every 2nd month (only when the source has stock)
            if (m % 2 == 0) {
                StockBalanceResponse inStock = pickInStock(ctx,
                        ctx.warehouses.get("WH-HCM-01").id(), BigDecimal.ONE);
                if (inStock != null) {
                    var transfer = transferService.create(new SaveTransferRequest(
                            ctx.warehouses.get("WH-HCM-01").id(), ctx.warehouses.get("WH-HCM-02").id(),
                            baseDate.plusDays(4), "Stock rebalance",
                            List.of(new com.gnurt.erp.modules.inventory.api.dto.TransferDtos.TransferLineRequest(
                                    inStock.productId(), BigDecimal.ONE))));
                    transferService.complete(transfer.id());
                }
            }

            // ---- stock count adjustment every 3rd month
            if (m % 3 == 0) {
                ProductResponse item = ctx.products.get((m + 5) % ctx.products.size());
                WarehouseResponse warehouse = ctx.warehouses.get("WH-HCM-01");
                BigDecimal onHand = currentOnHand(ctx, warehouse.code(), item.sku());
                BigDecimal counted = onHand.subtract(BigDecimal.ONE).max(BigDecimal.ZERO);
                var adjustment = adjustmentService.create(new SaveAdjustmentRequest(warehouse.id(),
                        baseDate.plusDays(6), "Quarterly stock count " + month,
                        List.of(new com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentLineRequest(
                                item.id(), counted))));
                adjustmentService.submit(adjustment.id());
                adjustmentService.approve(adjustment.id(), null);
            }
        }
    }

    private StockBalanceResponse pickInStock(SeedContext ctx, java.util.UUID warehouseId, BigDecimal qty) {
        var page = inventoryQueryService.listBalances(null, warehouseId, false, PageRequest.of(0, 100));
        for (StockBalanceResponse balance : page.items()) {
            if (balance.availableQty().compareTo(qty) >= 0 && productById(ctx, balance.productId()) != null) {
                return balance;
            }
        }
        return null;
    }

    private ProductResponse productById(SeedContext ctx, java.util.UUID productId) {
        for (ProductResponse product : ctx.products) {
            if (product.id().equals(productId)) {
                return product;
            }
        }
        return null;
    }

    private List<ProductResponse> pickProducts(SeedContext ctx, int count, int offset) {
        List<ProductResponse> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            items.add(ctx.products.get((offset + i) % ctx.products.size()));
        }
        return items;
    }

    private BigDecimal currentOnHand(SeedContext ctx, String warehouseCode, String sku) {
        WarehouseResponse warehouse = ctx.warehouses.get(warehouseCode);
        var page = inventoryQueryService.listBalances(sku, warehouse.id(), false, PageRequest.of(0, 20));
        for (StockBalanceResponse balance : page.items()) {
            if (sku.equals(balance.sku())) {
                return balance.onHandQty();
            }
        }
        return BigDecimal.ZERO;
    }
}
