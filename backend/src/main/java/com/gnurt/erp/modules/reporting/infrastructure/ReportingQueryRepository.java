package com.gnurt.erp.modules.reporting.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only SQL aggregations for the reporting module (docs/00-architecture.md §3 — reporting
 * reads all tables through dedicated read-only query repositories).
 *
 * <p>Every query accepts an optional {@code branchId}. When it is {@code null} the figures are
 * company-wide; when set, the aggregation is scoped to documents whose warehouse (or, for
 * purchase requisitions, whose document header) belongs to that branch. Branch attribution flows
 * through the source documents of posted journal entries: {@code INVOICE → DO → warehouse},
 * {@code DO → warehouse}, {@code SALES_RETURN → warehouse}, {@code GRN → warehouse}.</p>
 */
@Repository
public class ReportingQueryRepository {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    /** Joins that resolve the branch of a posted journal entry from its source document. */
    private static final String JOURNAL_BRANCH_JOINS = """
            left join sales_invoices si on e.source_type = 'INVOICE' and si.id = e.source_id
            left join delivery_orders ido on ido.id = si.do_id
            left join delivery_orders cdo on e.source_type = 'DO' and cdo.id = e.source_id
            left join sales_returns sr on e.source_type = 'SALES_RETURN' and sr.id = e.source_id
            left join goods_receipt_notes grn on e.source_type = 'GRN' and grn.id = e.source_id
            left join warehouses w on w.id = coalesce(ido.warehouse_id, cdo.warehouse_id,
                sr.warehouse_id, grn.warehouse_id)
            """;

    private final JdbcTemplate jdbcTemplate;

    public ReportingQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<UUID> findBranchIdByCode(String branchCode) {
        return jdbcTemplate.query("select id from branches where code = ?",
                        (rs, rowNum) -> rs.getObject("id", UUID.class), branchCode)
                .stream().findFirst();
    }

    /** Posted revenue (credit − debit) on account 4010 between two dates. */
    public BigDecimal revenueBetween(LocalDate from, LocalDate to, UUID branchId) {
        return postedAccountMovement("4010", from, to, true, branchId);
    }

    /** Posted COGS (debit − credit) on account 5010 between two dates. */
    public BigDecimal cogsBetween(LocalDate from, LocalDate to, UUID branchId) {
        return postedAccountMovement("5010", from, to, false, branchId);
    }

    private BigDecimal postedAccountMovement(String accountCode, LocalDate from, LocalDate to,
                                             boolean creditMinusDebit, UUID branchId) {
        String expression = creditMinusDebit ? "(l.credit - l.debit)" : "(l.debit - l.credit)";
        StringBuilder sql = new StringBuilder("""
                select coalesce(sum(%s), 0)
                from journal_lines l
                join journal_entries e on e.id = l.entry_id
                join accounts a on a.id = l.account_id
                """.formatted(expression));
        List<Object> args = new ArrayList<>();
        args.add(accountCode);
        args.add(from);
        args.add(to);
        if (branchId != null) {
            sql.append(JOURNAL_BRANCH_JOINS);
        }
        sql.append("where e.status = 'POSTED' and a.code = ? and e.posting_date between ? and ?\n");
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        BigDecimal value = jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray());
        return scale(value);
    }

    public BigDecimal totalReceivable(UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select coalesce(sum(i.total_amount - i.paid_amount), 0)
                from sales_invoices i
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("""
                    left join delivery_orders d on d.id = i.do_id
                    left join warehouses w on w.id = d.warehouse_id
                    """);
        }
        sql.append("where i.status in ('POSTED', 'PARTIALLY_PAID')\n");
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        return scale(jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray()));
    }

    public BigDecimal totalPayable(UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select coalesce(sum(b.total_amount - b.paid_amount), 0)
                from supplier_bills b
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("""
                    left join purchase_orders o on o.id = b.po_id
                    left join warehouses w on w.id = o.warehouse_id
                    """);
        }
        sql.append("where b.status in ('POSTED', 'PARTIALLY_PAID')\n");
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        return scale(jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray()));
    }

    public int overdueInvoiceCount(UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select count(*)
                from sales_invoices i
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("""
                    left join delivery_orders d on d.id = i.do_id
                    left join warehouses w on w.id = d.warehouse_id
                    """);
        }
        sql.append("""
                where i.status in ('POSTED', 'PARTIALLY_PAID')
                  and i.due_date < current_date and i.total_amount > i.paid_amount
                """);
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
        return count == null ? 0 : count;
    }

    public int lowStockCount(UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select count(*)
                from stock_balances b
                join products p on p.id = b.product_id
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("join warehouses w on w.id = b.warehouse_id\n");
        }
        sql.append("where (b.on_hand_qty - b.reserved_qty) <= p.min_stock_level\n");
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
        return count == null ? 0 : count;
    }

    public int pendingApprovalsCount(UUID branchId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("select\n");
        // PR carries its own branch_id
        sql.append("  (select count(*) from purchase_requisitions r where r.status = 'PENDING_APPROVAL'")
                .append(branchId != null ? " and r.branch_id = ?" : "").append(")\n");
        if (branchId != null) {
            args.add(branchId);
        }
        sql.append("+ (select count(*) from purchase_orders o")
                .append(branchId != null ? " join warehouses w on w.id = o.warehouse_id" : "")
                .append(" where o.status = 'PENDING_APPROVAL'")
                .append(branchId != null ? " and w.branch_id = ?" : "").append(")\n");
        if (branchId != null) {
            args.add(branchId);
        }
        sql.append("+ (select count(*) from sales_orders o")
                .append(branchId != null ? " join warehouses w on w.id = o.warehouse_id" : "")
                .append(" where o.status = 'PENDING_APPROVAL'")
                .append(branchId != null ? " and w.branch_id = ?" : "").append(")\n");
        if (branchId != null) {
            args.add(branchId);
        }
        sql.append("+ (select count(*) from stock_adjustments a")
                .append(branchId != null ? " join warehouses w on w.id = a.warehouse_id" : "")
                .append(" where a.status = 'PENDING_APPROVAL'")
                .append(branchId != null ? " and w.branch_id = ?" : "").append(")\n");
        if (branchId != null) {
            args.add(branchId);
        }
        sql.append("+ (select count(*) from sales_returns r")
                .append(branchId != null ? " join warehouses w on w.id = r.warehouse_id" : "")
                .append(" where r.status = 'PENDING_APPROVAL'")
                .append(branchId != null ? " and w.branch_id = ?" : "").append(")\n");
        if (branchId != null) {
            args.add(branchId);
        }
        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
        return count == null ? 0 : count;
    }

    public List<LowStockRow> lowStockAlerts(int limit, UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select b.id, w.code as warehouse_code, p.sku, p.name as product_name,
                       (b.on_hand_qty - b.reserved_qty) as available_qty, p.min_stock_level
                from stock_balances b
                join products p on p.id = b.product_id
                join warehouses w on w.id = b.warehouse_id
                where (b.on_hand_qty - b.reserved_qty) <= p.min_stock_level
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        sql.append("order by (b.on_hand_qty - b.reserved_qty - p.min_stock_level) asc\nlimit ?\n");
        args.add(limit);
        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new LowStockRow(
                rs.getObject("id", UUID.class),
                rs.getString("warehouse_code"),
                rs.getString("sku"),
                rs.getString("product_name"),
                scale(rs.getBigDecimal("available_qty")),
                scale(rs.getBigDecimal("min_stock_level"))), args.toArray());
    }

    public List<OverdueInvoiceRow> overdueInvoices(int limit, UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select i.id, i.invoice_no, c.name as customer_name, i.due_date,
                       (i.total_amount - i.paid_amount) as outstanding,
                       (current_date - i.due_date) as days_overdue
                from sales_invoices i
                join customers c on c.id = i.customer_id
                """);
        List<Object> args = new ArrayList<>();
        if (branchId != null) {
            sql.append("""
                    left join delivery_orders d on d.id = i.do_id
                    left join warehouses w on w.id = d.warehouse_id
                    """);
        }
        sql.append("""
                where i.status in ('POSTED', 'PARTIALLY_PAID')
                  and i.due_date < current_date and i.total_amount > i.paid_amount
                """);
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        sql.append("order by i.due_date asc\nlimit ?\n");
        args.add(limit);
        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new OverdueInvoiceRow(
                rs.getObject("id", UUID.class),
                rs.getString("invoice_no"),
                rs.getString("customer_name"),
                rs.getObject("due_date", LocalDate.class),
                scale(rs.getBigDecimal("outstanding")),
                rs.getInt("days_overdue")), args.toArray());
    }

    // ---------------------------------------------------------------- monthly trend

    /** Posted revenue (4010) and COGS (5010) grouped by calendar month (YYYY-MM). */
    public List<MonthFinancialsRow> monthlyRevenueAndCogs(LocalDate from, LocalDate to, UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select to_char(e.posting_date, 'YYYY-MM') as month,
                       coalesce(sum(case when a.code = '4010' then (l.credit - l.debit) else 0 end), 0) as revenue,
                       coalesce(sum(case when a.code = '5010' then (l.debit - l.credit) else 0 end), 0) as cogs
                from journal_lines l
                join journal_entries e on e.id = l.entry_id
                join accounts a on a.id = l.account_id
                """);
        List<Object> args = new ArrayList<>();
        args.add(from);
        args.add(to);
        if (branchId != null) {
            sql.append(JOURNAL_BRANCH_JOINS);
        }
        sql.append("""
                where e.status = 'POSTED' and a.code in ('4010', '5010')
                  and e.posting_date between ? and ?
                """);
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        sql.append("group by 1\norder by 1\n");
        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new MonthFinancialsRow(
                rs.getString("month"),
                scale(rs.getBigDecimal("revenue")),
                scale(rs.getBigDecimal("cogs"))), args.toArray());
    }

    /** Count of posted/paid sales invoices grouped by invoice month (YYYY-MM). */
    public List<MonthInvoiceCountRow> monthlyInvoiceCounts(LocalDate from, LocalDate to, UUID branchId) {
        StringBuilder sql = new StringBuilder("""
                select to_char(i.invoice_date, 'YYYY-MM') as month, count(*) as invoice_count
                from sales_invoices i
                """);
        List<Object> args = new ArrayList<>();
        args.add(from);
        args.add(to);
        if (branchId != null) {
            sql.append("""
                    left join delivery_orders d on d.id = i.do_id
                    left join warehouses w on w.id = d.warehouse_id
                    """);
        }
        sql.append("""
                where i.status in ('POSTED', 'PARTIALLY_PAID', 'PAID')
                  and i.invoice_date between ? and ?
                """);
        if (branchId != null) {
            sql.append("  and w.branch_id = ?\n");
            args.add(branchId);
        }
        sql.append("group by 1\norder by 1\n");
        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new MonthInvoiceCountRow(
                rs.getString("month"), rs.getLong("invoice_count")), args.toArray());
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

    public record LowStockRow(UUID id, String warehouseCode, String sku, String productName,
                              BigDecimal availableQty, BigDecimal minStockLevel) {
    }

    public record OverdueInvoiceRow(UUID id, String invoiceNo, String customerName,
                                    LocalDate dueDate, BigDecimal outstandingAmount,
                                    int daysOverdue) {
    }

    public record MonthFinancialsRow(String month, BigDecimal revenue, BigDecimal cogs) {
    }

    public record MonthInvoiceCountRow(String month, long invoiceCount) {
    }
}
