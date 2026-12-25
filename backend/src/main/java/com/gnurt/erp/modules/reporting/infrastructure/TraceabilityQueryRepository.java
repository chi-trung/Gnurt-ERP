package com.gnurt.erp.modules.reporting.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only cross-table SQL for the end-to-end document traceability graph (issue #110).
 * No new migration: every link already exists in the business tables.
 */
@Repository
public class TraceabilityQueryRepository {

    private static final String ROUTE_PR = "/purchasing/requisitions";
    private static final String ROUTE_PO = "/purchasing/orders";
    private static final String ROUTE_GRN = "/inventory/grns";
    private static final String ROUTE_BILL = "/purchasing/bills";
    private static final String ROUTE_QT = "/sales/quotations";
    private static final String ROUTE_SO = "/sales/orders";
    private static final String ROUTE_DO = "/sales/deliveries";
    private static final String ROUTE_INVOICE = "/sales/invoices";
    private static final String ROUTE_RETURN = "/sales/returns";
    private static final String ROUTE_PAYMENT = "/accounting/payments";
    private static final String ROUTE_JOURNAL = "/accounting/journals";

    private final JdbcTemplate jdbcTemplate;

    public TraceabilityQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ---------------------------------------------------------------- P2P

    public Optional<Node> pr(UUID id) {
        return one("""
                select r.id, r.pr_no as doc_no, r.request_date as doc_date, r.status,
                       coalesce((select sum(l.qty * l.estimated_price) from purchase_requisition_lines l
                                 where l.pr_id = r.id), 0) as amount
                from purchase_requisitions r where r.id = ?
                """, id, "PR", ROUTE_PR);
    }

    public Optional<Node> po(UUID id) {
        return one("""
                select o.id, o.po_no as doc_no, o.order_date as doc_date, o.status, o.total_amount as amount
                from purchase_orders o where o.id = ?
                """, id, "PO", ROUTE_PO);
    }

    public List<Node> posByPr(UUID prId) {
        return many("""
                select o.id, o.po_no as doc_no, o.order_date as doc_date, o.status, o.total_amount as amount
                from purchase_orders o where o.pr_id = ? order by o.order_date, o.po_no
                """, "PO", ROUTE_PO, prId);
    }

    public Optional<Node> grn(UUID id) {
        return one("""
                select g.id, g.grn_no as doc_no, g.receipt_date as doc_date, g.status,
                       coalesce((select sum(l.received_qty * l.unit_cost) from goods_receipt_note_lines l
                                 where l.grn_id = g.id), 0) as amount
                from goods_receipt_notes g where g.id = ?
                """, id, "GRN", ROUTE_GRN);
    }

    public List<Node> grnsByPo(UUID poId) {
        return many("""
                select g.id, g.grn_no as doc_no, g.receipt_date as doc_date, g.status,
                       coalesce((select sum(l.received_qty * l.unit_cost) from goods_receipt_note_lines l
                                 where l.grn_id = g.id), 0) as amount
                from goods_receipt_notes g where g.po_id = ? order by g.receipt_date, g.grn_no
                """, "GRN", ROUTE_GRN, poId);
    }

    public Optional<Node> bill(UUID id) {
        return one("""
                select b.id, b.bill_no as doc_no, b.bill_date as doc_date, b.status, b.total_amount as amount
                from supplier_bills b where b.id = ?
                """, id, "BILL", ROUTE_BILL);
    }

    public List<Node> billsByPo(UUID poId) {
        return many("""
                select b.id, b.bill_no as doc_no, b.bill_date as doc_date, b.status, b.total_amount as amount
                from supplier_bills b where b.po_id = ? order by b.bill_date, b.bill_no
                """, "BILL", ROUTE_BILL, poId);
    }

    /** Foreign keys of a bill so the graph can walk up to PO / GRN / PR. */
    public Optional<BillLinks> billLinks(UUID billId) {
        return jdbcTemplate.query("""
                select po_id, grn_id from supplier_bills where id = ?
                """, (rs, rowNum) -> new BillLinks(
                rs.getObject("po_id", UUID.class), rs.getObject("grn_id", UUID.class)), billId)
                .stream().findFirst();
    }

    public Optional<GrnLinks> grnLinks(UUID grnId) {
        return jdbcTemplate.query("select po_id from goods_receipt_notes where id = ?",
                        (rs, rowNum) -> new GrnLinks(rs.getObject("po_id", UUID.class)), grnId)
                .stream().findFirst();
    }

    public Optional<PoLinks> poLinks(UUID poId) {
        return jdbcTemplate.query("select pr_id from purchase_orders where id = ?",
                        (rs, rowNum) -> new PoLinks(rs.getObject("pr_id", UUID.class)), poId)
                .stream().findFirst();
    }

    // ---------------------------------------------------------------- O2C

    public Optional<Node> quotation(UUID id) {
        return one("""
                select q.id, q.qt_no as doc_no, q.quote_date as doc_date, q.status, q.total_amount as amount
                from quotations q where q.id = ?
                """, id, "QT", ROUTE_QT);
    }

    public Optional<Node> salesOrder(UUID id) {
        return one("""
                select o.id, o.so_no as doc_no, o.order_date as doc_date, o.status, o.total_amount as amount
                from sales_orders o where o.id = ?
                """, id, "SO", ROUTE_SO);
    }

    public List<Node> salesOrdersByQuotation(UUID qtId) {
        return many("""
                select o.id, o.so_no as doc_no, o.order_date as doc_date, o.status, o.total_amount as amount
                from sales_orders o where o.qt_id = ? order by o.order_date, o.so_no
                """, "SO", ROUTE_SO, qtId);
    }

    public Optional<SoLinks> salesOrderLinks(UUID soId) {
        return jdbcTemplate.query("select qt_id from sales_orders where id = ?",
                        (rs, rowNum) -> new SoLinks(rs.getObject("qt_id", UUID.class)), soId)
                .stream().findFirst();
    }

    public Optional<Node> deliveryOrder(UUID id) {
        return one("""
                select d.id, d.do_no as doc_no, d.delivery_date as doc_date, d.status,
                       coalesce((select sum(l.delivered_qty * l.unit_cost) from delivery_order_lines l
                                 where l.do_id = d.id), 0) as amount
                from delivery_orders d where d.id = ?
                """, id, "DO", ROUTE_DO);
    }

    public List<Node> deliveryOrdersBySo(UUID soId) {
        return many("""
                select d.id, d.do_no as doc_no, d.delivery_date as doc_date, d.status,
                       coalesce((select sum(l.delivered_qty * l.unit_cost) from delivery_order_lines l
                                 where l.do_id = d.id), 0) as amount
                from delivery_orders d where d.so_id = ? order by d.delivery_date, d.do_no
                """, "DO", ROUTE_DO, soId);
    }

    public Optional<DoLinks> deliveryOrderLinks(UUID doId) {
        return jdbcTemplate.query("select so_id from delivery_orders where id = ?",
                        (rs, rowNum) -> new DoLinks(rs.getObject("so_id", UUID.class)), doId)
                .stream().findFirst();
    }

    public Optional<Node> invoice(UUID id) {
        return one("""
                select i.id, i.invoice_no as doc_no, i.invoice_date as doc_date, i.status, i.total_amount as amount
                from sales_invoices i where i.id = ?
                """, id, "INVOICE", ROUTE_INVOICE);
    }

    public Optional<InvoiceLinks> invoiceLinks(UUID invoiceId) {
        return jdbcTemplate.query("select so_id, do_id from sales_invoices where id = ?",
                        (rs, rowNum) -> new InvoiceLinks(
                                rs.getObject("so_id", UUID.class), rs.getObject("do_id", UUID.class)), invoiceId)
                .stream().findFirst();
    }

    public List<Node> invoicesBySo(UUID soId) {
        return many("""
                select i.id, i.invoice_no as doc_no, i.invoice_date as doc_date, i.status, i.total_amount as amount
                from sales_invoices i where i.so_id = ? order by i.invoice_date, i.invoice_no
                """, "INVOICE", ROUTE_INVOICE, soId);
    }

    public List<Node> invoicesByDo(UUID doId) {
        return many("""
                select i.id, i.invoice_no as doc_no, i.invoice_date as doc_date, i.status, i.total_amount as amount
                from sales_invoices i where i.do_id = ? order by i.invoice_date, i.invoice_no
                """, "INVOICE", ROUTE_INVOICE, doId);
    }

    public Optional<Node> salesReturn(UUID id) {
        return one("""
                select r.id, r.return_no as doc_no, r.return_date as doc_date, r.status,
                       coalesce((select sum(l.returned_qty * l.unit_cost) from sales_return_lines l
                                 where l.return_id = r.id), 0) as amount
                from sales_returns r where r.id = ?
                """, id, "RETURN", ROUTE_RETURN);
    }

    public List<Node> returnsByDo(UUID doId) {
        return many("""
                select r.id, r.return_no as doc_no, r.return_date as doc_date, r.status,
                       coalesce((select sum(l.returned_qty * l.unit_cost) from sales_return_lines l
                                 where l.return_id = r.id), 0) as amount
                from sales_returns r where r.do_id = ? order by r.return_date, r.return_no
                """, "RETURN", ROUTE_RETURN, doId);
    }

    public Optional<UUID> returnDoId(UUID returnId) {
        return jdbcTemplate.query("select do_id from sales_returns where id = ?",
                        (rs, rowNum) -> rs.getObject("do_id", UUID.class), returnId)
                .stream().findFirst();
    }

    // ---------------------------------------------------------------- payments + journals

    public List<Node> paymentsByTarget(String targetType, UUID targetId) {
        return many("""
                select p.id, p.payment_no as doc_no, p.payment_date as doc_date, p.status, p.amount as amount
                from payments p
                join payment_allocations a on a.payment_id = p.id
                where a.target_type = ? and a.target_id = ?
                order by p.payment_date, p.payment_no
                """, "PAYMENT", ROUTE_PAYMENT, targetType, targetId);
    }

    public List<Node> journalsBySource(String sourceType, UUID sourceId) {
        return many("""
                select e.id, e.entry_no as doc_no, e.posting_date as doc_date, e.status,
                       coalesce((select sum(l.debit) from journal_lines l where l.entry_id = e.id), 0) as amount
                from journal_entries e
                where e.source_type = ? and e.source_id = ?
                order by e.posting_date, e.entry_no
                """, "JOURNAL", ROUTE_JOURNAL, sourceType, sourceId);
    }

    // ---------------------------------------------------------------- row mapping

    private Optional<Node> one(String sql, UUID id, String entityType, String route) {
        return jdbcTemplate.query(sql, (rs, rowNum) -> map(rs, entityType, route), id)
                .stream().findFirst();
    }

    private List<Node> many(String sql, String entityType, String route, Object... args) {
        return jdbcTemplate.query(sql, (rs, rowNum) -> map(rs, entityType, route), args);
    }

    private Node map(java.sql.ResultSet rs, String entityType, String route) throws java.sql.SQLException {
        BigDecimal amount = rs.getBigDecimal("amount");
        return new Node(
                rs.getObject("id", UUID.class),
                entityType,
                rs.getString("doc_no"),
                rs.getObject("doc_date", LocalDate.class),
                rs.getString("status"),
                amount == null ? null : amount.setScale(4, RoundingMode.HALF_UP),
                route);
    }

    public record Node(UUID id, String entityType, String docNo, LocalDate date, String status,
                       BigDecimal amount, String route) {
    }

    public record BillLinks(UUID poId, UUID grnId) {
    }

    public record GrnLinks(UUID poId) {
    }

    public record PoLinks(UUID prId) {
    }

    public record SoLinks(UUID qtId) {
    }

    public record DoLinks(UUID soId) {
    }

    public record InvoiceLinks(UUID soId, UUID doId) {
    }
}
