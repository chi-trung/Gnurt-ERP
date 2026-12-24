package com.gnurt.erp.modules.accounting.application;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.AgingRowResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.GeneralLedgerRowResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.ProfitAndLossResponse;
import com.gnurt.erp.modules.accounting.domain.JournalLine;
import com.gnurt.erp.modules.accounting.infrastructure.JournalLineRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.AccountInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade;
import com.gnurt.erp.modules.sales.api.SalesFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Financial reports computed from POSTED journal lines and live receivables/payables
 * (docs/design/issue-28-financial-reports-api.md).
 */
@Service
public class FinancialReportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final String ACCOUNT_REVENUE = "4010";
    private static final String ACCOUNT_SALES_RETURNS = "4020";
    private static final String ACCOUNT_COGS = "5010";

    private final JournalLineRepository lineRepository;
    private final MasterDataFacade masterDataFacade;
    private final SalesFacade salesFacade;
    private final PurchasingFacade purchasingFacade;

    public FinancialReportService(JournalLineRepository lineRepository,
                                  MasterDataFacade masterDataFacade,
                                  SalesFacade salesFacade,
                                  PurchasingFacade purchasingFacade) {
        this.lineRepository = lineRepository;
        this.masterDataFacade = masterDataFacade;
        this.salesFacade = salesFacade;
        this.purchasingFacade = purchasingFacade;
    }

    /** Chronological posted lines with a running balance (debit − credit). */
    @Transactional(readOnly = true)
    public List<GeneralLedgerRowResponse> generalLedger(UUID accountId, LocalDate fromDate, LocalDate toDate) {
        List<JournalLine> lines = lineRepository.findPostedLinesChronologically();
        List<JournalLine> filtered = lines.stream()
                .filter(line -> accountId == null || line.getAccountId().equals(accountId))
                .filter(line -> fromDate == null || !line.getEntry().getPostingDate().isBefore(fromDate))
                .filter(line -> toDate == null || !line.getEntry().getPostingDate().isAfter(toDate))
                .toList();

        Set<UUID> accountIds = new HashSet<>();
        filtered.forEach(line -> accountIds.add(line.getAccountId()));
        Map<UUID, AccountInfo> accounts = masterDataFacade.findAccounts(accountIds);

        Map<UUID, BigDecimal> runningByAccount = new HashMap<>();
        List<GeneralLedgerRowResponse> rows = new ArrayList<>();
        for (JournalLine line : filtered) {
            BigDecimal delta = line.getDebit().subtract(line.getCredit());
            BigDecimal running = runningByAccount.getOrDefault(line.getAccountId(), ZERO).add(delta);
            runningByAccount.put(line.getAccountId(), running);
            AccountInfo account = accounts.get(line.getAccountId());
            rows.add(new GeneralLedgerRowResponse(
                    line.getEntry().getId(), line.getEntry().getEntryNo(),
                    line.getEntry().getPostingDate(), line.getAccountId(),
                    account != null ? account.code() : null,
                    account != null ? account.name() : null,
                    line.getEntry().getDescription(),
                    line.getDebit(), line.getCredit(), running.setScale(4, RoundingMode.HALF_UP)));
        }
        return rows;
    }

    /** Revenue − sales returns − COGS = gross profit; minus operating expenses = net profit. */
    @Transactional(readOnly = true)
    public ProfitAndLossResponse profitAndLoss(LocalDate fromDate, LocalDate toDate) {
        YearMonth currentMonth = YearMonth.now();
        LocalDate from = fromDate != null ? fromDate : currentMonth.atDay(1);
        LocalDate to = toDate != null ? toDate : currentMonth.atEndOfMonth();

        List<Object[]> sums = lineRepository.sumsBetween(from, to);
        Set<UUID> accountIds = new HashSet<>();
        sums.forEach(row -> accountIds.add((UUID) row[0]));
        Map<UUID, AccountInfo> accounts = masterDataFacade.findAccounts(accountIds);

        BigDecimal revenue = ZERO;
        BigDecimal salesReturns = ZERO;
        BigDecimal cogs = ZERO;
        BigDecimal operatingExpenses = ZERO;

        for (Object[] row : sums) {
            AccountInfo account = accounts.get((UUID) row[0]);
            if (account == null) {
                continue;
            }
            BigDecimal debit = (BigDecimal) row[1] == null ? ZERO : (BigDecimal) row[1];
            BigDecimal credit = (BigDecimal) row[2] == null ? ZERO : (BigDecimal) row[2];
            String code = account.code();
            if (ACCOUNT_REVENUE.equals(code)) {
                revenue = revenue.add(credit.subtract(debit));
            } else if (ACCOUNT_SALES_RETURNS.equals(code)) {
                salesReturns = salesReturns.add(debit.subtract(credit));
            } else if (ACCOUNT_COGS.equals(code)) {
                cogs = cogs.add(debit.subtract(credit));
            } else if ("EXPENSE".equals(account.accountType())) {
                operatingExpenses = operatingExpenses.add(debit.subtract(credit));
            }
        }

        BigDecimal grossProfit = revenue.subtract(salesReturns).subtract(cogs);
        BigDecimal netProfit = grossProfit.subtract(operatingExpenses);
        return new ProfitAndLossResponse(
                scale(revenue), scale(salesReturns), scale(cogs),
                scale(grossProfit), scale(operatingExpenses), scale(netProfit));
    }

    /** AR aging buckets: outstanding sales invoices grouped per customer by days past due. */
    @Transactional(readOnly = true)
    public List<AgingRowResponse> arAging() {
        List<SalesFacade.OpenReceivable> receivables = salesFacade.findOpenReceivables();
        Set<UUID> customerIds = new HashSet<>();
        receivables.forEach(receivable -> customerIds.add(receivable.customerId()));
        Map<UUID, CustomerInfo> customers = masterDataFacade.findCustomers(customerIds);
        Map<UUID, AgingBucket> buckets = new TreeMap<>();

        for (SalesFacade.OpenReceivable receivable : receivables) {
            buckets.computeIfAbsent(receivable.customerId(), id -> new AgingBucket()).add(
                    receivable.dueDate(), receivable.outstanding());
        }
        return toAgingRows(buckets, customers.keySet(), customers.keySet().stream()
                .map(id -> {
                    CustomerInfo c = customers.get(id);
                    return c != null ? new PartnerRef(id, c.code(), c.name()) : new PartnerRef(id, null, null);
                }).toList());
    }

    /** AP aging buckets: outstanding supplier bills grouped per supplier by days past due. */
    @Transactional(readOnly = true)
    public List<AgingRowResponse> apAging() {
        List<PurchasingFacade.OpenPayable> payables = purchasingFacade.findOpenPayables();
        Set<UUID> supplierIds = new HashSet<>();
        payables.forEach(payable -> supplierIds.add(payable.supplierId()));
        Map<UUID, SupplierInfo> suppliers = masterDataFacade.findSuppliers(supplierIds);
        Map<UUID, AgingBucket> buckets = new TreeMap<>();

        for (PurchasingFacade.OpenPayable payable : payables) {
            buckets.computeIfAbsent(payable.supplierId(), id -> new AgingBucket()).add(
                    payable.dueDate(), payable.outstanding());
        }
        return toAgingRows(buckets, suppliers.keySet(), suppliers.keySet().stream()
                .map(id -> {
                    SupplierInfo s = suppliers.get(id);
                    return new PartnerRef(id, s != null ? s.code() : null, s != null ? s.name() : null);
                }).toList());
    }

    // ---------------------------------------------------------------- helpers

    private List<AgingRowResponse> toAgingRows(Map<UUID, AgingBucket> buckets, Set<UUID> ids,
                                               List<PartnerRef> partners) {
        Map<UUID, PartnerRef> partnerById = new HashMap<>();
        partners.forEach(partner -> partnerById.put(partner.id(), partner));

        return buckets.entrySet().stream()
                .map(entry -> {
                    AgingBucket bucket = entry.getValue();
                    PartnerRef partner = partnerById.get(entry.getKey());
                    return new AgingRowResponse(entry.getKey(),
                            partner != null ? partner.code() : null,
                            partner != null ? partner.name() : null,
                            scale(bucket.current), scale(bucket.days1To30), scale(bucket.days31To60),
                            scale(bucket.days61To90), scale(bucket.days90Plus),
                            scale(bucket.total()));
                })
                .sorted(Comparator.comparing(AgingRowResponse::total).reversed())
                .toList();
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    private record PartnerRef(UUID id, String code, String name) {
    }

    private static final class AgingBucket {
        private BigDecimal current = ZERO;
        private BigDecimal days1To30 = ZERO;
        private BigDecimal days31To60 = ZERO;
        private BigDecimal days61To90 = ZERO;
        private BigDecimal days90Plus = ZERO;

        void add(LocalDate dueDate, BigDecimal amount) {
            long daysOverdue = ChronoUnit.DAYS.between(dueDate, LocalDate.now());
            if (daysOverdue <= 0) {
                current = current.add(amount);
            } else if (daysOverdue <= 30) {
                days1To30 = days1To30.add(amount);
            } else if (daysOverdue <= 60) {
                days31To60 = days31To60.add(amount);
            } else if (daysOverdue <= 90) {
                days61To90 = days61To90.add(amount);
            } else {
                days90Plus = days90Plus.add(amount);
            }
        }

        BigDecimal total() {
            return current.add(days1To30).add(days31To60).add(days61To90).add(days90Plus);
        }
    }
}
