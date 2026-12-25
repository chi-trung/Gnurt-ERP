package com.gnurt.erp.modules.accounting.application;

import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.BudgetVsActualRowDto;
import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.DepartmentBudgetDto;
import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.SaveBudgetRequest;
import com.gnurt.erp.modules.accounting.domain.DepartmentBudget;
import com.gnurt.erp.modules.accounting.domain.FiscalPeriod;
import com.gnurt.erp.modules.accounting.infrastructure.DepartmentBudgetRepository;
import com.gnurt.erp.modules.accounting.infrastructure.FiscalPeriodRepository;
import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.AccountInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Departmental budget control & variance alerts (issue #107,
 * docs/design/issue-107-departmental-budgets.md).
 *
 * <p>actualAmount = SUM(debit - credit) of posted journal lines of the budget's account inside
 * the fiscal period; utilizationPct = actual / budget * 100; status is OK (&lt; threshold),
 * WARNING (&gt;= threshold and &lt;= 100) or EXCEEDED (&gt; 100).</p>
 */
@Service
public class DepartmentBudgetService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final DepartmentBudgetRepository budgetRepository;
    private final FiscalPeriodRepository fiscalPeriodRepository;
    private final IdentityFacade identityFacade;
    private final MasterDataFacade masterDataFacade;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public DepartmentBudgetService(DepartmentBudgetRepository budgetRepository,
                                   FiscalPeriodRepository fiscalPeriodRepository,
                                   IdentityFacade identityFacade,
                                   MasterDataFacade masterDataFacade,
                                   JdbcTemplate jdbcTemplate,
                                   ApplicationEventPublisher events) {
        this.budgetRepository = budgetRepository;
        this.fiscalPeriodRepository = fiscalPeriodRepository;
        this.identityFacade = identityFacade;
        this.masterDataFacade = masterDataFacade;
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<DepartmentBudgetDto> list(UUID fiscalPeriodId, UUID departmentId) {
        return budgetRepository.findAll(spec(fiscalPeriodId, departmentId)).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public DepartmentBudgetDto create(SaveBudgetRequest request) {
        validateReferences(request);
        budgetRepository.findByFiscalPeriodIdAndDepartmentIdAndAccountId(
                        request.fiscalPeriodId(), request.departmentId(), request.accountId())
                .ifPresent(existing -> {
                    throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                            "A budget already exists for this fiscal period, department and account");
                });
        DepartmentBudget budget = new DepartmentBudget(request.fiscalPeriodId(), request.departmentId(),
                request.accountId(), request.budgetAmount(), request.warningThresholdPct(), request.notes());
        DepartmentBudget saved = budgetRepository.saveAndFlush(budget);
        events.publishEvent(AuditLogEvent.of("BUDGET_CREATE", "DEPARTMENT_BUDGET", saved.getId(), null,
                null, Map.of("budgetAmount", saved.getBudgetAmount().toPlainString())));
        return toDto(saved);
    }

    @Transactional
    public DepartmentBudgetDto update(UUID id, SaveBudgetRequest request) {
        DepartmentBudget budget = budgetRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Budget not found: " + id));
        if (request.version() != null && request.version() != budget.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Budget was modified by another user (expected version " + request.version()
                            + ", current " + budget.getVersion() + ")");
        }
        validateReferences(request);
        Optional<DepartmentBudget> duplicate = budgetRepository
                .findByFiscalPeriodIdAndDepartmentIdAndAccountId(
                        request.fiscalPeriodId(), request.departmentId(), request.accountId());
        if (duplicate.isPresent() && !duplicate.get().getId().equals(id)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "A budget already exists for this fiscal period, department and account");
        }
        budget.update(request.fiscalPeriodId(), request.departmentId(), request.accountId(),
                request.budgetAmount(), request.warningThresholdPct(), request.notes());
        DepartmentBudget saved = budgetRepository.saveAndFlush(budget);
        events.publishEvent(AuditLogEvent.of("BUDGET_UPDATE", "DEPARTMENT_BUDGET", saved.getId(), null,
                null, Map.of("budgetAmount", saved.getBudgetAmount().toPlainString())));
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<BudgetVsActualRowDto> vsActual(UUID fiscalPeriodId, UUID departmentId) {
        List<DepartmentBudget> budgets = budgetRepository.findAll(spec(fiscalPeriodId, departmentId));
        Map<UUID, FiscalPeriod> periods = fiscalPeriodRepository.findAll().stream()
                .collect(Collectors.toMap(FiscalPeriod::getId, Function.identity()));
        Map<UUID, DepartmentResponse> departments = departmentsById();
        Map<UUID, AccountInfo> accounts = masterDataFacade.findAccounts(
                budgets.stream().map(DepartmentBudget::getAccountId).collect(Collectors.toSet()));

        List<BudgetVsActualRowDto> rows = new ArrayList<>();
        for (DepartmentBudget budget : budgets) {
            FiscalPeriod period = periods.get(budget.getFiscalPeriodId());
            BigDecimal actual = period == null ? zero()
                    : actualForAccount(budget.getAccountId(), period.getStartDate(), period.getEndDate());
            BigDecimal budgetAmount = budget.getBudgetAmount();
            BigDecimal remaining = budgetAmount.subtract(actual).setScale(4, RoundingMode.HALF_UP);
            BigDecimal utilization = budgetAmount.signum() == 0
                    ? (actual.signum() > 0 ? HUNDRED.setScale(4, RoundingMode.HALF_UP)
                    : zero())
                    : actual.multiply(HUNDRED).divide(budgetAmount, 4, RoundingMode.HALF_UP);
            String status;
            if (utilization.compareTo(HUNDRED) > 0) {
                status = "EXCEEDED";
            } else if (utilization.compareTo(budget.getWarningThresholdPct()) >= 0) {
                status = "WARNING";
            } else {
                status = "OK";
            }
            DepartmentResponse department = departments.get(budget.getDepartmentId());
            AccountInfo account = accounts.get(budget.getAccountId());
            rows.add(new BudgetVsActualRowDto(budget.getId(), budget.getFiscalPeriodId(),
                    period == null ? null : period.getCode(), budget.getDepartmentId(),
                    department == null ? null : department.code(),
                    department == null ? null : department.name(),
                    budget.getAccountId(),
                    account == null ? null : account.code(),
                    account == null ? null : account.name(),
                    budgetAmount, actual, remaining, utilization, budget.getWarningThresholdPct(),
                    status, budget.getNotes(), budget.getVersion()));
        }
        return rows;
    }

    // ---------------------------------------------------------------- helpers

    private org.springframework.data.jpa.domain.Specification<DepartmentBudget> spec(
            UUID fiscalPeriodId, UUID departmentId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (fiscalPeriodId != null) {
                predicates.add(cb.equal(root.get("fiscalPeriodId"), fiscalPeriodId));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("departmentId"), departmentId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private void validateReferences(SaveBudgetRequest request) {
        if (!fiscalPeriodRepository.existsById(request.fiscalPeriodId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Fiscal period not found: " + request.fiscalPeriodId());
        }
        if (!departmentsById().containsKey(request.departmentId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Department not found: " + request.departmentId());
        }
        if (masterDataFacade.findAccounts(List.of(request.accountId())).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Account not found: " + request.accountId());
        }
    }

    private Map<UUID, DepartmentResponse> departmentsById() {
        Map<UUID, DepartmentResponse> map = new HashMap<>();
        for (DepartmentResponse department : identityFacade.listDepartments()) {
            map.put(department.id(), department);
        }
        return map;
    }

    private BigDecimal actualForAccount(UUID accountId, java.time.LocalDate from, java.time.LocalDate to) {
        BigDecimal value = jdbcTemplate.queryForObject("""
                select coalesce(sum(l.debit - l.credit), 0)
                from journal_lines l
                join journal_entries e on e.id = l.entry_id
                where e.status = 'POSTED' and l.account_id = ?
                  and e.posting_date between ? and ?
                """, BigDecimal.class, accountId, from, to);
        return value == null ? zero() : value.setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    private DepartmentBudgetDto toDto(DepartmentBudget budget) {
        FiscalPeriod period = fiscalPeriodRepository.findById(budget.getFiscalPeriodId()).orElse(null);
        DepartmentResponse department = departmentsById().get(budget.getDepartmentId());
        AccountInfo account = masterDataFacade.findAccounts(List.of(budget.getAccountId())).get(budget.getAccountId());
        return new DepartmentBudgetDto(budget.getId(), budget.getFiscalPeriodId(),
                period == null ? null : period.getCode(), budget.getDepartmentId(),
                department == null ? null : department.code(),
                department == null ? null : department.name(),
                budget.getAccountId(),
                account == null ? null : account.code(),
                account == null ? null : account.name(),
                budget.getBudgetAmount(), budget.getWarningThresholdPct(), budget.getNotes(),
                budget.getVersion());
    }
}
