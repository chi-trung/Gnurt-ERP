package com.gnurt.erp.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the demo dataset under the {@code demo} profile: realistic breadth of documents,
 * balanced journal entries, and idempotency when the seeder runs twice.
 *
 * <p>Uses its own PostgreSQL container so the 6-month demo dataset never pollutes the clean
 * database used by the other integration tests.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DemoDataSeederTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> DEMO_POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gnurt_erp_demo")
            .withUsername("gnurt")
            .withPassword("gnurt");

    static {
        DEMO_POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", DEMO_POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", DEMO_POSTGRES::getUsername);
        registry.add("spring.datasource.password", DEMO_POSTGRES::getPassword);
    }

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void demoDatasetIsRealisticBalancedAndIdempotent() throws Exception {
        assertCounts();
        assertBalancedJournal();
        assertStockValuation();

        Map<String, Long> before = snapshotCounts();

        // second and third run must not create duplicates
        demoDataSeeder.seed();
        demoDataSeeder.seed();

        Map<String, Long> after = snapshotCounts();
        assertThat(after).isEqualTo(before);
    }

    private void assertCounts() {
        assertThat(count("warehouses where code in ('WH-HCM-01','WH-HCM-02','WH-HN-01')")).isEqualTo(3);
        assertThat(count("categories where code in ('CAT-LAP','CAT-MON','CAT-ACC','CAT-OFF')")).isEqualTo(4);
        assertThat(count("products where sku like 'SKU-%'")).isGreaterThanOrEqualTo(24);
        assertThat(count("customers where code like 'CUS-%'")).isGreaterThanOrEqualTo(12);
        assertThat(count("suppliers where code like 'SUP-%'")).isGreaterThanOrEqualTo(6);
        assertThat(count("employees")).isGreaterThanOrEqualTo(15);
        assertThat(count("attendance_records")).isGreaterThanOrEqualTo(150);
        assertThat(count("leave_requests")).isGreaterThanOrEqualTo(4);

        assertThat(count("purchase_requisitions")).isGreaterThanOrEqualTo(12);
        assertThat(count("purchase_orders")).isGreaterThanOrEqualTo(12);
        assertThat(count("goods_receipt_notes where status = 'CONFIRMED'")).isGreaterThanOrEqualTo(12);
        assertThat(count("supplier_bills where status = 'PAID'")).isGreaterThanOrEqualTo(12);
        assertThat(count("quotations where status = 'CONVERTED_TO_SO'")).isGreaterThanOrEqualTo(12);
        assertThat(count("sales_orders where status = 'DELIVERED'")).isGreaterThanOrEqualTo(12);
        assertThat(count("delivery_orders where status = 'CONFIRMED'")).isGreaterThanOrEqualTo(12);
        assertThat(count("sales_invoices where status = 'PAID'")).isGreaterThanOrEqualTo(12);
        assertThat(count("sales_returns where status = 'RECEIVED'")).isGreaterThanOrEqualTo(1);
        assertThat(count("stock_transfers where status = 'COMPLETED'")).isGreaterThanOrEqualTo(2);
        assertThat(count("stock_adjustments where status = 'APPROVED'")).isGreaterThanOrEqualTo(2);
        assertThat(count("payments where status = 'POSTED'")).isGreaterThanOrEqualTo(24);
        assertThat(count("payroll_runs where status = 'PAID'")).isGreaterThanOrEqualTo(1);
        assertThat(count("journal_entries where status = 'POSTED'")).isGreaterThanOrEqualTo(50);
        // 6 months of stock movement history
        assertThat(count("stock_ledger")).isGreaterThanOrEqualTo(40);

        // ---- Sprint v1.1 enrichment: departments, overdue invoices and pending approvals
        assertThat(count("departments")).isGreaterThanOrEqualTo(12);
        assertThat(count("departments where code like 'HN-%'")).isGreaterThanOrEqualTo(6);
        assertThat(count("sales_invoices where status in ('POSTED', 'PARTIALLY_PAID')"
                + " and due_date < current_date and total_amount > paid_amount")).isGreaterThanOrEqualTo(3);
        assertThat(count("sales_invoices where status = 'PARTIALLY_PAID'"
                + " and due_date < current_date and total_amount > paid_amount")).isGreaterThanOrEqualTo(1);
        assertThat(count("purchase_requisitions where status = 'PENDING_APPROVAL'")).isGreaterThanOrEqualTo(2);
        assertThat(count("purchase_orders where status = 'PENDING_APPROVAL'")).isGreaterThanOrEqualTo(2);
        assertThat(count("sales_orders where status = 'PENDING_APPROVAL'")).isGreaterThanOrEqualTo(2);
        assertThat(count("stock_adjustments where status = 'PENDING_APPROVAL'")).isGreaterThanOrEqualTo(1);
        assertThat(count("leave_requests where status = 'PENDING'")).isGreaterThanOrEqualTo(2);
    }

    private void assertBalancedJournal() {
        // every posted journal entry must have equal debits and credits
        BigDecimal unbalanced = jdbcTemplate.queryForObject("""
                select count(*) from (
                    select e.id
                    from journal_entries e
                    join journal_lines l on l.entry_id = e.id
                    where e.status = 'POSTED'
                    group by e.id
                    having sum(l.debit) <> sum(l.credit) or count(*) < 2
                ) bad
                """, BigDecimal.class);
        assertThat(unbalanced).isEqualByComparingTo(BigDecimal.ZERO);

        BigDecimal totalDebit = jdbcTemplate.queryForObject("""
                select coalesce(sum(l.debit), 0) from journal_lines l
                join journal_entries e on e.id = l.entry_id where e.status = 'POSTED'
                """, BigDecimal.class);
        BigDecimal totalCredit = jdbcTemplate.queryForObject("""
                select coalesce(sum(l.credit), 0) from journal_lines l
                join journal_entries e on e.id = l.entry_id where e.status = 'POSTED'
                """, BigDecimal.class);
        assertThat(totalDebit).isEqualByComparingTo(totalCredit);
        assertThat(totalDebit).isGreaterThan(BigDecimal.ZERO);
    }

    private void assertStockValuation() {
        BigDecimal negative = jdbcTemplate.queryForObject("""
                select coalesce(max(0), 0) from stock_balances where on_hand_qty < 0 or reserved_qty < 0
                """, BigDecimal.class);
        assertThat(negative).isEqualByComparingTo(BigDecimal.ZERO);
        Integer violations = jdbcTemplate.queryForObject("""
                select count(*) from stock_balances where on_hand_qty < reserved_qty
                """, Integer.class);
        assertThat(violations).isZero();
    }

    private long count(String fromAndWhere) {
        Long value = jdbcTemplate.queryForObject("select count(*) from " + fromAndWhere, Long.class);
        return value == null ? 0 : value;
    }

    private Map<String, Long> snapshotCounts() {
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (String table : new String[]{"warehouses", "products", "customers", "suppliers", "employees",
                "departments",
                "attendance_records", "leave_requests", "purchase_requisitions", "purchase_orders",
                "goods_receipt_notes", "supplier_bills", "quotations", "sales_orders", "delivery_orders",
                "sales_invoices", "sales_returns", "stock_transfers", "stock_adjustments", "payments",
                "payroll_runs", "journal_entries", "stock_ledger"}) {
            counts.put(table, count(table));
        }
        return counts;
    }
}
