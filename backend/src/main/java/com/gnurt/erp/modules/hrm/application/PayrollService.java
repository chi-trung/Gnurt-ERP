package com.gnurt.erp.modules.hrm.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.GeneratePayrollRequest;
import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.PayrollLineResponse;
import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.PayrollRunResponse;
import com.gnurt.erp.modules.hrm.domain.Employee;
import com.gnurt.erp.modules.hrm.domain.EmploymentStatus;
import com.gnurt.erp.modules.hrm.domain.LeaveRequest;
import com.gnurt.erp.modules.hrm.domain.LeaveStatus;
import com.gnurt.erp.modules.hrm.domain.LeaveType;
import com.gnurt.erp.modules.hrm.domain.PayrollLine;
import com.gnurt.erp.modules.hrm.domain.PayrollRun;
import com.gnurt.erp.modules.hrm.infrastructure.EmployeeRepository;
import com.gnurt.erp.modules.hrm.infrastructure.LeaveRequestRepository;
import com.gnurt.erp.modules.hrm.infrastructure.PayrollRunRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.sequence.DocumentSequenceService;
import com.gnurt.erp.shared.sequence.DocumentType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Monthly payroll run generation and GL postings (docs/02-business-flows.md §1.4, issue #35).
 *
 * <p>Simplified Vietnamese payroll rules (documented in the PR):
 * employee insurance 10.5% (BHXH 8% + BHYT 1.5% + BHTN 1%) on a capped insurable salary
 * (20 × 1,800,000 = 36,000,000), employer insurance 21.5%, personal deduction 11,000,000 and a
 * flat 10% PIT on the remaining taxable income.</p>
 */
@Service
public class PayrollService {

    private static final String ACCOUNT_SALARY_EXPENSE = "5110";
    private static final String ACCOUNT_SALARY_PAYABLE = "2210";
    private static final String ACCOUNT_INSURANCE_PAYABLE = "2220";
    private static final String ACCOUNT_BANK = "1020";

    private static final BigDecimal INSURANCE_CAP = new BigDecimal("36000000");
    private static final BigDecimal EMPLOYEE_INSURANCE_RATE = new BigDecimal("0.105");
    private static final BigDecimal EMPLOYER_INSURANCE_RATE = new BigDecimal("0.215");
    private static final BigDecimal PERSONAL_DEDUCTION = new BigDecimal("11000000");
    private static final BigDecimal PIT_RATE = new BigDecimal("0.10");

    private final PayrollRunRepository payrollRunRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AccountingFacade accountingFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public PayrollService(PayrollRunRepository payrollRunRepository,
                          EmployeeRepository employeeRepository,
                          LeaveRequestRepository leaveRequestRepository,
                          AccountingFacade accountingFacade,
                          DocumentSequenceService documentSequenceService,
                          ApplicationEventPublisher events) {
        this.payrollRunRepository = payrollRunRepository;
        this.employeeRepository = employeeRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.accountingFacade = accountingFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<PayrollRunResponse> list() {
        Map<UUID, Employee> employees = employeeMap();
        return payrollRunRepository.findAllByOrderByPeriodMonthDesc().stream()
                .map(run -> toResponse(run, employees))
                .toList();
    }

    @Transactional(readOnly = true)
    public PayrollRunResponse get(UUID id) {
        return toResponse(findRun(id), employeeMap());
    }

    /**
     * Generates a DRAFT payroll run for the given month: unpaid leave days are deducted from the
     * base salary and employee insurance + PIT are withheld.
     */
    @Transactional
    public PayrollRunResponse generate(GeneratePayrollRequest request) {
        YearMonth month = YearMonth.parse(request.periodMonth());
        String periodMonth = month.toString();
        if (payrollRunRepository.existsByPeriodMonth(periodMonth)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "A payroll run already exists for " + periodMonth);
        }

        LocalDate firstDay = month.atDay(1);
        LocalDate lastDay = month.atEndOfMonth();
        BigDecimal workingDays = BigDecimal.valueOf(countWeekdays(firstDay, lastDay)).setScale(2, RoundingMode.HALF_UP);

        List<Employee> activeEmployees = employeeRepository.findByStatusOrderByEmployeeCodeAsc(EmploymentStatus.ACTIVE);
        List<PayrollLine> lines = new ArrayList<>();
        for (Employee employee : activeEmployees) {
            BigDecimal unpaidDays = unpaidLeaveDays(employee.getId(), firstDay, lastDay);
            PayrollLine line = buildLine(employee, workingDays, unpaidDays);
            lines.add(line);
        }

        PayrollRun run = new PayrollRun(
                documentSequenceService.nextNumber(DocumentType.PAYROLL_RUN), periodMonth);
        run.replaceLines(lines);
        PayrollRun saved = payrollRunRepository.saveAndFlush(run);
        events.publishEvent(AuditLogEvent.of("PAYROLL_RUN_GENERATE", "PAYROLL_RUN", saved.getId(),
                saved.getPayrollNo(), null, snapshot(saved)));
        return toResponse(saved, employeeMap());
    }

    @Transactional
    public PayrollRunResponse approve(UUID id, UUID actorId) {
        PayrollRun run = findRun(id);
        run.approve(actorId);
        payrollRunRepository.saveAndFlush(run);
        events.publishEvent(AuditLogEvent.of("PAYROLL_RUN_APPROVE", "PAYROLL_RUN", run.getId(),
                run.getPayrollNo(), null, snapshot(run)));
        return toResponse(run, employeeMap());
    }

    /**
     * Posts the salary accrual: DR 5110 (gross + employer insurance), CR 2210 (net salary),
     * CR 2220 (employee deductions + employer insurance).
     */
    @Transactional
    public PayrollRunResponse post(UUID id) {
        PayrollRun run = findRun(id);
        if (!run.getStatus().canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payroll run must be APPROVED before posting (status " + run.getStatus() + ")");
        }

        BigDecimal employerInsurance = run.getLines().stream()
                .map(line -> insurableSalary(line.getBaseSalary()).multiply(EMPLOYER_INSURANCE_RATE)
                        .setScale(4, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        BigDecimal grossExpense = run.getTotalGross().add(employerInsurance)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal insurancePayable = run.getTotalDeduction().add(employerInsurance)
                .setScale(4, RoundingMode.HALF_UP);

        LocalDate postingDate = YearMonth.parse(run.getPeriodMonth()).atEndOfMonth();
        List<JournalLineCommand> journalLines = new ArrayList<>();
        journalLines.add(new JournalLineCommand(ACCOUNT_SALARY_EXPENSE, null, null,
                grossExpense, BigDecimal.ZERO, "Payroll expense " + run.getPayrollNo()));
        if (run.getTotalNet().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_SALARY_PAYABLE, null, null,
                    BigDecimal.ZERO, run.getTotalNet(), "Net salary payable " + run.getPayrollNo()));
        }
        if (insurancePayable.signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_INSURANCE_PAYABLE, null, null,
                    BigDecimal.ZERO, insurancePayable, "Insurance & PIT payable " + run.getPayrollNo()));
        }

        JournalEntryResult entry = accountingFacade.postEntry(new JournalEntryCommand(
                postingDate, "Payroll accrual " + run.getPayrollNo(), JournalSourceType.PAYROLL,
                run.getId(), run.getPayrollNo(), journalLines));

        run.markPosted(entry.entryId());
        payrollRunRepository.saveAndFlush(run);
        events.publishEvent(AuditLogEvent.of("PAYROLL_RUN_POST", "PAYROLL_RUN", run.getId(),
                run.getPayrollNo(), null, snapshot(run)));
        return toResponse(run, employeeMap());
    }

    /** Pays the net salary: DR 2210 Salaries Payable / CR 1020 Bank Account. */
    @Transactional
    public PayrollRunResponse pay(UUID id) {
        PayrollRun run = findRun(id);
        if (!run.getStatus().canPay()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payroll run must be POSTED before paying (status " + run.getStatus() + ")");
        }
        if (run.getTotalNet().signum() > 0) {
            accountingFacade.postEntry(new JournalEntryCommand(
                    LocalDate.now(), "Payroll payout " + run.getPayrollNo(), JournalSourceType.PAYROLL,
                    run.getId(), run.getPayrollNo(),
                    List.of(new JournalLineCommand(ACCOUNT_SALARY_PAYABLE, null, null,
                                    run.getTotalNet(), BigDecimal.ZERO, "Salaries payable settled"),
                            new JournalLineCommand(ACCOUNT_BANK, null, null,
                                    BigDecimal.ZERO, run.getTotalNet(), "Bank transfer to employees"))));
        }
        run.markPaid();
        payrollRunRepository.saveAndFlush(run);
        events.publishEvent(AuditLogEvent.of("PAYROLL_RUN_PAY", "PAYROLL_RUN", run.getId(),
                run.getPayrollNo(), null, snapshot(run)));
        return toResponse(run, employeeMap());
    }

    // ---------------------------------------------------------------- calculation helpers

    private PayrollLine buildLine(Employee employee, BigDecimal workingDays, BigDecimal unpaidDays) {
        BigDecimal baseSalary = employee.getBaseSalary().setScale(4, RoundingMode.HALF_UP);
        BigDecimal dailyRate = baseSalary.divide(workingDays.signum() == 0 ? BigDecimal.ONE : workingDays,
                4, RoundingMode.HALF_UP);
        BigDecimal unpaidDeduction = dailyRate.multiply(unpaidDays).setScale(4, RoundingMode.HALF_UP);
        BigDecimal gross = baseSalary.subtract(unpaidDeduction).setScale(4, RoundingMode.HALF_UP);

        BigDecimal employeeInsurance = insurableSalary(baseSalary)
                .multiply(EMPLOYEE_INSURANCE_RATE).setScale(4, RoundingMode.HALF_UP);
        BigDecimal taxableIncome = gross.subtract(employeeInsurance).subtract(PERSONAL_DEDUCTION);
        BigDecimal pit = taxableIncome.signum() > 0
                ? taxableIncome.multiply(PIT_RATE).setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal deduction = employeeInsurance.add(pit).setScale(4, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(deduction).setScale(4, RoundingMode.HALF_UP);

        return new PayrollLine(employee.getId(), baseSalary, workingDays, unpaidDays,
                BigDecimal.ZERO, deduction, net);
    }

    private BigDecimal insurableSalary(BigDecimal baseSalary) {
        return baseSalary.compareTo(INSURANCE_CAP) > 0 ? INSURANCE_CAP : baseSalary;
    }

    private BigDecimal unpaidLeaveDays(UUID employeeId, LocalDate firstDay, LocalDate lastDay) {
        List<LeaveRequest> leaves = leaveRequestRepository
                .findByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        employeeId, LeaveStatus.APPROVED, lastDay, firstDay);
        long total = 0;
        for (LeaveRequest leave : leaves) {
            if (leave.getLeaveType() != LeaveType.UNPAID) {
                continue;
            }
            LocalDate start = leave.getStartDate().isBefore(firstDay) ? firstDay : leave.getStartDate();
            LocalDate end = leave.getEndDate().isAfter(lastDay) ? lastDay : leave.getEndDate();
            if (!end.isBefore(start)) {
                total += java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1;
            }
        }
        return BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP);
    }

    private int countWeekdays(LocalDate firstDay, LocalDate lastDay) {
        int count = 0;
        for (LocalDate date = firstDay; !date.isAfter(lastDay); date = date.plusDays(1)) {
            DayOfWeek day = date.getDayOfWeek();
            if (day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------- mapping helpers

    private PayrollRun findRun(UUID id) {
        return payrollRunRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Payroll run not found: " + id));
    }

    private Map<UUID, Employee> employeeMap() {
        Map<UUID, Employee> map = new HashMap<>();
        employeeRepository.findAll().forEach(employee -> map.put(employee.getId(), employee));
        return map;
    }

    private PayrollRunResponse toResponse(PayrollRun run, Map<UUID, Employee> employees) {
        List<PayrollLineResponse> lines = run.getLines().stream()
                .map(line -> {
                    Employee employee = employees.get(line.getEmployeeId());
                    return new PayrollLineResponse(line.getId(), line.getEmployeeId(),
                            employee != null ? employee.getEmployeeCode() : null,
                            employee != null ? employee.getFullName() : null,
                            line.getBaseSalary(), line.getWorkingDays(), line.getUnpaidLeaveDays(),
                            line.getAllowanceAmount(), line.getDeductionAmount(), line.getNetSalary(),
                            line.grossSalary());
                })
                .toList();

        return new PayrollRunResponse(run.getId(), run.getPayrollNo(), run.getPeriodMonth(),
                run.getStatus().name(), run.getTotalGross(), run.getTotalDeduction(), run.getTotalNet(),
                run.getApprovedBy(), run.getPaidAt(), run.getJournalEntryId(), run.getVersion(), lines);
    }

    private Map<String, Object> snapshot(PayrollRun run) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("payrollNo", run.getPayrollNo());
        snapshot.put("periodMonth", run.getPeriodMonth());
        snapshot.put("status", run.getStatus().name());
        snapshot.put("totalGross", run.getTotalGross().toPlainString());
        snapshot.put("totalNet", run.getTotalNet().toPlainString());
        return snapshot;
    }
}
