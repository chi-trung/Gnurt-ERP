package com.gnurt.erp.modules.reporting.infrastructure;

import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.CompanyView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.DocumentView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.LineView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.PartnerView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only SQL used by the PDF document renderer (docs/00-architecture.md §3: the reporting
 * module reads every table through dedicated read-only query repositories).
 */
@Repository
public class DocumentPrintQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public DocumentPrintQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<DocumentView> findPurchaseOrder(UUID id) {
        return header("""
                select o.po_no as doc_no, o.order_date as doc_date, o.status, o.notes,
                       o.subtotal, o.discount_amount, o.tax_amount, o.total_amount,
                       null::numeric as paid_amount,
                       s.code as partner_code, s.name as partner_name, s.tax_code as partner_tax_code,
                       s.address as partner_address, s.phone as partner_phone,
                       w.name as warehouse_name, null::varchar as shipping_address
                from purchase_orders o
                join suppliers s on s.id = o.supplier_id
                join warehouses w on w.id = o.warehouse_id
                where o.id = ?
                """, id).map(header -> new DocumentView(
                "PURCHASE_ORDER", "PURCHASE ORDER", header.docNo(), header.docDate(), header.status(),
                "Supplier", header.partner(), header.warehouseName(), null, header.notes(),
                poLines(id), true, "Unit price",
                header.subtotal(), header.discountAmount(), header.taxAmount(), header.totalAmount(),
                null, true, loadCompany()));
    }

    public Optional<DocumentView> findGoodsReceiptNote(UUID id) {
        return header("""
                select g.grn_no as doc_no, g.receipt_date as doc_date, g.status, g.notes,
                       null::numeric as subtotal, null::numeric as discount_amount,
                       null::numeric as tax_amount, null::numeric as total_amount,
                       null::numeric as paid_amount,
                       s.code as partner_code, s.name as partner_name, s.tax_code as partner_tax_code,
                       s.address as partner_address, s.phone as partner_phone,
                       w.name as warehouse_name, null::varchar as shipping_address
                from goods_receipt_notes g
                join suppliers s on s.id = g.supplier_id
                join warehouses w on w.id = g.warehouse_id
                where g.id = ?
                """, id).map(header -> new DocumentView(
                "GOODS_RECEIPT", "GOODS RECEIPT NOTE", header.docNo(), header.docDate(), header.status(),
                "Supplier", header.partner(), header.warehouseName(), null, header.notes(),
                grnLines(id), false, "Unit cost",
                null, null, null, null, null, false, loadCompany()));
    }

    public Optional<DocumentView> findDeliveryOrder(UUID id) {
        return header("""
                select d.do_no as doc_no, d.delivery_date as doc_date, d.status, d.notes,
                       null::numeric as subtotal, null::numeric as discount_amount,
                       null::numeric as tax_amount, null::numeric as total_amount,
                       null::numeric as paid_amount,
                       c.code as partner_code, c.name as partner_name, c.tax_code as partner_tax_code,
                       c.address as partner_address, c.phone as partner_phone,
                       w.name as warehouse_name, d.shipping_address
                from delivery_orders d
                join customers c on c.id = d.customer_id
                join warehouses w on w.id = d.warehouse_id
                where d.id = ?
                """, id).map(header -> new DocumentView(
                "DELIVERY_ORDER", "DELIVERY ORDER", header.docNo(), header.docDate(), header.status(),
                "Customer", header.partner(), header.warehouseName(), header.shippingAddress(), header.notes(),
                doLines(id), false, "Unit cost",
                null, null, null, null, null, false, loadCompany()));
    }

    public Optional<DocumentView> findSalesOrder(UUID id) {
        return header("""
                select o.so_no as doc_no, o.order_date as doc_date, o.status, o.notes,
                       o.subtotal, o.discount_amount, o.tax_amount, o.total_amount,
                       null::numeric as paid_amount,
                       c.code as partner_code, c.name as partner_name, c.tax_code as partner_tax_code,
                       c.address as partner_address, c.phone as partner_phone,
                       w.name as warehouse_name, null::varchar as shipping_address
                from sales_orders o
                join customers c on c.id = o.customer_id
                join warehouses w on w.id = o.warehouse_id
                where o.id = ?
                """, id).map(header -> new DocumentView(
                "SALES_ORDER", "SALES ORDER", header.docNo(), header.docDate(), header.status(),
                "Customer", header.partner(), header.warehouseName(), null, header.notes(),
                soLines(id), true, "Unit price",
                header.subtotal(), header.discountAmount(), header.taxAmount(), header.totalAmount(),
                null, true, loadCompany()));
    }

    public Optional<DocumentView> findSalesInvoice(UUID id) {
        return header("""
                select i.invoice_no as doc_no, i.invoice_date as doc_date, i.status, null::varchar as notes,
                       i.subtotal, i.discount_amount, i.tax_amount, i.total_amount, i.paid_amount,
                       c.code as partner_code, c.name as partner_name, c.tax_code as partner_tax_code,
                       c.address as partner_address, c.phone as partner_phone,
                       w.name as warehouse_name, null::varchar as shipping_address
                from sales_invoices i
                join customers c on c.id = i.customer_id
                left join delivery_orders d on d.id = i.do_id
                left join warehouses w on w.id = d.warehouse_id
                where i.id = ?
                """, id).map(header -> new DocumentView(
                "SALES_INVOICE", "SALES INVOICE", header.docNo(), header.docDate(), header.status(),
                "Customer", header.partner(), header.warehouseName(), null, null,
                invoiceLines(id), true, "Unit price",
                header.subtotal(), header.discountAmount(), header.taxAmount(), header.totalAmount(),
                header.paidAmount(), true, loadCompany()));
    }

    // ---------------------------------------------------------------- lines

    private List<LineView> poLines(UUID poId) {
        return jdbcTemplate.query("""
                select p.sku, p.name as product_name, l.ordered_qty, l.unit_price,
                       l.discount_rate, l.tax_rate, l.line_total
                from purchase_order_lines l
                join products p on p.id = l.product_id
                where l.po_id = ?
                order by p.sku
                """, (rs, rowNum) -> new LineView(
                rs.getString("sku"), rs.getString("product_name"),
                rs.getBigDecimal("ordered_qty"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("discount_rate"), rs.getBigDecimal("tax_rate"),
                rs.getBigDecimal("line_total")), poId);
    }

    private List<LineView> grnLines(UUID grnId) {
        return jdbcTemplate.query("""
                select p.sku, p.name as product_name, l.received_qty,
                       l.unit_cost, (l.received_qty * l.unit_cost) as line_total
                from goods_receipt_note_lines l
                join products p on p.id = l.product_id
                where l.grn_id = ?
                order by p.sku
                """, (rs, rowNum) -> new LineView(
                rs.getString("sku"), rs.getString("product_name"),
                rs.getBigDecimal("received_qty"), rs.getBigDecimal("unit_cost"),
                null, null, rs.getBigDecimal("line_total")), grnId);
    }

    private List<LineView> doLines(UUID doId) {
        return jdbcTemplate.query("""
                select p.sku, p.name as product_name, l.delivered_qty,
                       l.unit_cost, (l.delivered_qty * l.unit_cost) as line_total
                from delivery_order_lines l
                join products p on p.id = l.product_id
                where l.do_id = ?
                order by p.sku
                """, (rs, rowNum) -> new LineView(
                rs.getString("sku"), rs.getString("product_name"),
                rs.getBigDecimal("delivered_qty"), rs.getBigDecimal("unit_cost"),
                null, null, rs.getBigDecimal("line_total")), doId);
    }

    private List<LineView> soLines(UUID soId) {
        return jdbcTemplate.query("""
                select p.sku, p.name as product_name, l.ordered_qty, l.unit_price,
                       l.discount_rate, l.tax_rate, l.line_total
                from sales_order_lines l
                join products p on p.id = l.product_id
                where l.so_id = ?
                order by p.sku
                """, (rs, rowNum) -> new LineView(
                rs.getString("sku"), rs.getString("product_name"),
                rs.getBigDecimal("ordered_qty"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("discount_rate"), rs.getBigDecimal("tax_rate"),
                rs.getBigDecimal("line_total")), soId);
    }

    private List<LineView> invoiceLines(UUID invoiceId) {
        return jdbcTemplate.query("""
                select p.sku, l.description, l.qty, l.unit_price,
                       l.discount_rate, l.tax_rate, l.line_total
                from sales_invoice_lines l
                left join products p on p.id = l.product_id
                where l.invoice_id = ?
                order by l.description
                """, (rs, rowNum) -> new LineView(
                rs.getString("sku"), rs.getString("description"),
                rs.getBigDecimal("qty"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("discount_rate"), rs.getBigDecimal("tax_rate"),
                rs.getBigDecimal("line_total")), invoiceId);
    }

    // ---------------------------------------------------------------- header + company

    private CompanyView loadCompany() {
        var rows = jdbcTemplate.query("""
                select company_name, tax_code, address, email, phone, base_currency
                from company_settings
                limit 1
                """, (rs, rowNum) -> new CompanyView(
                rs.getString("company_name"), rs.getString("tax_code"), rs.getString("address"),
                rs.getString("email"), rs.getString("phone"), rs.getString("base_currency")));
        return rows.isEmpty()
                ? new CompanyView("Gnurt Distribution Co., Ltd.", null, null, null, null, "VND")
                : rows.get(0);
    }

    private Optional<HeaderRow> header(String sql, UUID id) {
        List<HeaderRow> rows = jdbcTemplate.query(sql, (rs, rowNum) -> new HeaderRow(
                rs.getString("doc_no"),
                rs.getObject("doc_date", LocalDate.class),
                rs.getString("status"),
                rs.getString("notes"),
                rs.getBigDecimal("subtotal"),
                rs.getBigDecimal("discount_amount"),
                rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total_amount"),
                rs.getBigDecimal("paid_amount"),
                new PartnerView(
                        rs.getString("partner_code"),
                        rs.getString("partner_name"),
                        rs.getString("partner_tax_code"),
                        rs.getString("partner_address"),
                        rs.getString("partner_phone")),
                rs.getString("warehouse_name"),
                rs.getString("shipping_address")), id);
        return rows.stream().findFirst();
    }

    private record HeaderRow(String docNo, LocalDate docDate, String status, String notes,
                             BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount,
                             BigDecimal totalAmount, BigDecimal paidAmount, PartnerView partner,
                             String warehouseName, String shippingAddress) {
    }
}
