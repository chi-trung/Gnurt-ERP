package com.gnurt.erp.modules.reporting.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Read-only SQL aggregations backing the Excel exports (issue #33).
 * Every figure comes from live posted data — nothing is hardcoded.
 */
@Repository
public class ReportingExportQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReportingExportQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Posted invoices grouped per customer for the sales summary export. */
    public List<SalesSummaryRow> salesSummary(LocalDate from, LocalDate to, UUID warehouseId) {
        StringBuilder sql = new StringBuilder("""
                select c.code as customer_code, c.name as customer_name,
                       count(*) as invoice_count,
                       coalesce(sum(i.subtotal - i.discount_amount), 0) as net_revenue,
                       coalesce(sum(i.tax_amount), 0) as vat,
                       coalesce(sum(i.total_amount), 0) as gross_total,
                       coalesce(sum(i.paid_amount), 0) as paid,
                       coalesce(sum(i.total_amount - i.paid_amount), 0) as outstanding
                from sales_invoices i
                join customers c on c.id = i.customer_id
                left join delivery_orders d on d.id = i.do_id
                where i.status in ('POSTED', 'PARTIALLY_PAID', 'PAID')
                  and i.invoice_date between ? and ?
                """);
        List<Object> args = new ArrayList<>(List.of(from, to));
        if (warehouseId != null) {
            sql.append("  and d.warehouse_id = ?\n");
            args.add(warehouseId);
        }
        sql.append("group by c.code, c.name\norder by gross_total desc, c.code asc");

        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new SalesSummaryRow(
                rs.getString("customer_code"),
                rs.getString("customer_name"),
                rs.getLong("invoice_count"),
                scale(rs.getBigDecimal("net_revenue")),
                scale(rs.getBigDecimal("vat")),
                scale(rs.getBigDecimal("gross_total")),
                scale(rs.getBigDecimal("paid")),
                scale(rs.getBigDecimal("outstanding"))), args.toArray());
    }

    /** Current stock valuation per warehouse and product (moving average cost). */
    public List<InventoryValuationRow> inventoryValuation(UUID warehouseId) {
        StringBuilder sql = new StringBuilder("""
                select w.code as warehouse_code, w.name as warehouse_name,
                       p.sku, p.name as product_name, u.code as uom_code,
                       b.on_hand_qty, b.reserved_qty,
                       (b.on_hand_qty - b.reserved_qty) as available_qty,
                       b.moving_avg_cost,
                       (b.on_hand_qty * b.moving_avg_cost) as total_value
                from stock_balances b
                join warehouses w on w.id = b.warehouse_id
                join products p on p.id = b.product_id
                join uoms u on u.id = p.uom_id
                where 1 = 1
                """);
        List<Object> args = new ArrayList<>();
        if (warehouseId != null) {
            sql.append("  and b.warehouse_id = ?\n");
            args.add(warehouseId);
        }
        sql.append("order by w.code asc, p.sku asc");

        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new InventoryValuationRow(
                rs.getString("warehouse_code"),
                rs.getString("warehouse_name"),
                rs.getString("sku"),
                rs.getString("product_name"),
                rs.getString("uom_code"),
                scale(rs.getBigDecimal("on_hand_qty")),
                scale(rs.getBigDecimal("reserved_qty")),
                scale(rs.getBigDecimal("available_qty")),
                scale(rs.getBigDecimal("moving_avg_cost")),
                scale(rs.getBigDecimal("total_value"))), args.toArray());
    }

    /** Posted journal lines grouped per account for the trial balance export. */
    public List<TrialBalanceRow> trialBalance(LocalDate from, LocalDate to) {
        return jdbcTemplate.query("""
                select a.code as account_code, a.name as account_name, a.account_type,
                       coalesce(sum(l.debit), 0) as total_debit,
                       coalesce(sum(l.credit), 0) as total_credit
                from journal_lines l
                join journal_entries e on e.id = l.entry_id
                join accounts a on a.id = l.account_id
                where e.status = 'POSTED'
                  and e.posting_date between ? and ?
                group by a.code, a.name, a.account_type
                having sum(l.debit) <> 0 or sum(l.credit) <> 0
                order by a.code asc
                """, (rs, rowNum) -> new TrialBalanceRow(
                rs.getString("account_code"),
                rs.getString("account_name"),
                rs.getString("account_type"),
                scale(rs.getBigDecimal("total_debit")),
                scale(rs.getBigDecimal("total_credit"))), from, to);
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : value.setScale(4, RoundingMode.HALF_UP);
    }

    public record SalesSummaryRow(String customerCode, String customerName, long invoiceCount,
                                  BigDecimal netRevenue, BigDecimal vat, BigDecimal grossTotal,
                                  BigDecimal paid, BigDecimal outstanding) {
    }

    public record InventoryValuationRow(String warehouseCode, String warehouseName, String sku,
                                        String productName, String uomCode, BigDecimal onHandQty,
                                        BigDecimal reservedQty, BigDecimal availableQty,
                                        BigDecimal movingAvgCost, BigDecimal totalValue) {
    }

    public record TrialBalanceRow(String accountCode, String accountName, String accountType,
                                  BigDecimal totalDebit, BigDecimal totalCredit) {

        public BigDecimal netBalance() {
            return totalDebit.subtract(totalCredit);
        }
    }
}
