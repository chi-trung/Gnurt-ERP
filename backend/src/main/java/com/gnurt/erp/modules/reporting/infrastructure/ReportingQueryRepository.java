package com.gnurt.erp.modules.reporting.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * Read-only SQL aggregations for the reporting module (docs/00-architecture.md §3 — reporting
 * reads all tables through dedicated read-only query repositories).
 */
@Repository
public class ReportingQueryRepository {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final JdbcTemplate jdbcTemplate;

    public ReportingQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Posted revenue (credit − debit) on account 4010 between two dates. */
    public BigDecimal revenueBetween(java.time.LocalDate from, java.time.LocalDate to) {
        return postedAccountMovement("4010", from, to, true);
    }

    /** Posted COGS (debit − credit) on account 5010 between two dates. */
    public BigDecimal cogsBetween(java.time.LocalDate from, java.time.LocalDate to) {
        return postedAccountMovement("5010", from, to, false);
    }

    private BigDecimal postedAccountMovement(String accountCode, java.time.LocalDate from,
                                             java.time.LocalDate to, boolean creditMinusDebit) {
        String expression = creditMinusDebit ? "(l.credit - l.debit)" : "(l.debit - l.credit)";
        BigDecimal value = jdbcTemplate.queryForObject("""
                select coalesce(sum(%s), 0)
                from journal_lines l
                join journal_entries e on e.id = l.entry_id
                join accounts a on a.id = l.account_id
                where e.status = 'POSTED' and a.code = ? and e.posting_date between ? and ?
                """.formatted(expression), BigDecimal.class, accountCode, from, to);
        return scale(value);
    }

    public BigDecimal totalReceivable() {
        return scale(jdbcTemplate.queryForObject("""
                select coalesce(sum(total_amount - paid_amount), 0)
                from sales_invoices
                where status in ('POSTED', 'PARTIALLY_PAID')
                """, BigDecimal.class));
    }

    public BigDecimal totalPayable() {
        return scale(jdbcTemplate.queryForObject("""
                select coalesce(sum(total_amount - paid_amount), 0)
                from supplier_bills
                where status in ('POSTED', 'PARTIALLY_PAID')
                """, BigDecimal.class));
    }

    public int overdueInvoiceCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from sales_invoices
                where status in ('POSTED', 'PARTIALLY_PAID')
                  and due_date < current_date and total_amount > paid_amount
                """, Integer.class);
        return count == null ? 0 : count;
    }

    public int lowStockCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from stock_balances b
                join products p on p.id = b.product_id
                where (b.on_hand_qty - b.reserved_qty) <= p.min_stock_level
                """, Integer.class);
        return count == null ? 0 : count;
    }

    public int pendingApprovalsCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select
                    (select count(*) from purchase_requisitions where status = 'PENDING_APPROVAL')
                  + (select count(*) from purchase_orders where status = 'PENDING_APPROVAL')
                  + (select count(*) from sales_orders where status = 'PENDING_APPROVAL')
                  + (select count(*) from stock_adjustments where status = 'PENDING_APPROVAL')
                  + (select count(*) from sales_returns where status = 'PENDING_APPROVAL')
                """, Integer.class);
        return count == null ? 0 : count;
    }

    public List<LowStockRow> lowStockAlerts(int limit) {
        return jdbcTemplate.query("""
                select b.id, w.code as warehouse_code, p.sku, p.name as product_name,
                       (b.on_hand_qty - b.reserved_qty) as available_qty, p.min_stock_level
                from stock_balances b
                join products p on p.id = b.product_id
                join warehouses w on w.id = b.warehouse_id
                where (b.on_hand_qty - b.reserved_qty) <= p.min_stock_level
                order by (b.on_hand_qty - b.reserved_qty - p.min_stock_level) asc
                limit ?
                """, (rs, rowNum) -> new LowStockRow(
                rs.getObject("id", java.util.UUID.class),
                rs.getString("warehouse_code"),
                rs.getString("sku"),
                rs.getString("product_name"),
                scale(rs.getBigDecimal("available_qty")),
                scale(rs.getBigDecimal("min_stock_level"))), limit);
    }

    public List<OverdueInvoiceRow> overdueInvoices(int limit) {
        return jdbcTemplate.query("""
                select i.id, i.invoice_no, c.name as customer_name, i.due_date,
                       (i.total_amount - i.paid_amount) as outstanding,
                       (current_date - i.due_date) as days_overdue
                from sales_invoices i
                join customers c on c.id = i.customer_id
                where i.status in ('POSTED', 'PARTIALLY_PAID')
                  and i.due_date < current_date and i.total_amount > i.paid_amount
                order by i.due_date asc
                limit ?
                """, (rs, rowNum) -> new OverdueInvoiceRow(
                rs.getObject("id", java.util.UUID.class),
                rs.getString("invoice_no"),
                rs.getString("customer_name"),
                rs.getObject("due_date", java.time.LocalDate.class),
                scale(rs.getBigDecimal("outstanding")),
                rs.getInt("days_overdue")), limit);
    }

    /** Pending PRs, POs, SOs, stock adjustments and sales returns for the approvals inbox. */
    public List<Map<String, Object>> pendingPrs() {
        return jdbcTemplate.queryForList("""
                select r.id, r.pr_no as doc_no,
                       coalesce(u.full_name, 'N/A') as requester,
                       r.request_date as doc_date,
                       coalesce((select sum(l.qty * l.estimated_price) from purchase_requisition_lines l
                                 where l.pr_id = r.id), 0) as amount,
                       r.status
                from purchase_requisitions r
                left join users u on u.id = r.requester_id
                where r.status = 'PENDING_APPROVAL'
                """);
    }

    public List<Map<String, Object>> pendingPos() {
        return jdbcTemplate.queryForList("""
                select o.id, o.po_no as doc_no, s.name as requester,
                       o.order_date as doc_date, o.total_amount as amount, o.status
                from purchase_orders o
                join suppliers s on s.id = o.supplier_id
                where o.status = 'PENDING_APPROVAL'
                """);
    }

    public List<Map<String, Object>> pendingSos() {
        return jdbcTemplate.queryForList("""
                select o.id, o.so_no as doc_no, c.name as requester,
                       o.order_date as doc_date, o.total_amount as amount, o.status
                from sales_orders o
                join customers c on c.id = o.customer_id
                where o.status = 'PENDING_APPROVAL'
                """);
    }

    public List<Map<String, Object>> pendingAdjustments() {
        return jdbcTemplate.queryForList("""
                select a.id, a.adjustment_no as doc_no, w.code as requester,
                       a.adjustment_date as doc_date, null::numeric as amount, a.status
                from stock_adjustments a
                join warehouses w on w.id = a.warehouse_id
                where a.status = 'PENDING_APPROVAL'
                """);
    }

    public List<Map<String, Object>> pendingSalesReturns() {
        return jdbcTemplate.queryForList("""
                select r.id, r.return_no as doc_no, c.name as requester,
                       r.return_date as doc_date, null::numeric as amount, r.status
                from sales_returns r
                join customers c on c.id = r.customer_id
                where r.status = 'PENDING_APPROVAL'
                """);
    }

    public List<Map<String, Object>> pendingLeaveRequests() {
        return jdbcTemplate.queryForList("""
                select l.id, e.employee_code as doc_no, e.full_name as requester,
                       l.start_date as doc_date, null::numeric as amount, l.status
                from leave_requests l
                join employees e on e.id = l.employee_id
                where l.status = 'PENDING'
                """);
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    public record LowStockRow(java.util.UUID id, String warehouseCode, String sku, String productName,
                              BigDecimal availableQty, BigDecimal minStockLevel) {
    }

    public record OverdueInvoiceRow(java.util.UUID id, String invoiceNo, String customerName,
                                    java.time.LocalDate dueDate, BigDecimal outstandingAmount,
                                    int daysOverdue) {
    }
}
