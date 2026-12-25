package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.infrastructure.ReportingExportQueryRepository;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingExportQueryRepository.InventoryValuationRow;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingExportQueryRepository.SalesSummaryRow;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingExportQueryRepository.TrialBalanceRow;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Builds the three formatted .xlsx exports (issue #33): sales summary, inventory valuation and
 * trial balance. Headers are bold, amounts/quantities are real numeric cells and every workbook
 * ends with a numeric TOTAL row so auditors can re-sum the sheet.
 */
@Service
public class ExcelExportService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'");

    private final ReportingExportQueryRepository queryRepository;

    public ExcelExportService(ReportingExportQueryRepository queryRepository) {
        this.queryRepository = queryRepository;
    }

    @Transactional(readOnly = true)
    public WorkbookExport salesSummary(LocalDate from, LocalDate to, UUID warehouseId) {
        validateRange(from, to);
        List<SalesSummaryRow> rows = queryRepository.salesSummary(from, to, warehouseId);
        String subtitle = rangeSubtitle("Sales Summary", from, to)
                + (warehouseId == null ? "" : " | warehouse " + warehouseId);

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet("Sales Summary");
            List<String> headers = List.of("Customer Code", "Customer Name", "Invoice Count", "Net Revenue",
                    "VAT", "Gross Total", "Paid", "Outstanding");
            int rowIdx = writeTitle(sheet, styles, "SALES SUMMARY", subtitle, headers.size());
            rowIdx = writeHeader(sheet, styles, rowIdx, headers);

            long invoiceCount = 0;
            BigDecimal net = BigDecimal.ZERO;
            BigDecimal vat = BigDecimal.ZERO;
            BigDecimal gross = BigDecimal.ZERO;
            BigDecimal paid = BigDecimal.ZERO;
            BigDecimal outstanding = BigDecimal.ZERO;
            for (SalesSummaryRow row : rows) {
                Row data = sheet.createRow(rowIdx++);
                text(data, 0, row.customerCode(), styles.text, sheet);
                text(data, 1, row.customerName(), styles.text, sheet);
                number(data, 2, BigDecimal.valueOf(row.invoiceCount()), styles.qty, sheet);
                money(data, 3, row.netRevenue(), styles.money, sheet);
                money(data, 4, row.vat(), styles.money, sheet);
                money(data, 5, row.grossTotal(), styles.money, sheet);
                money(data, 6, row.paid(), styles.money, sheet);
                money(data, 7, row.outstanding(), styles.money, sheet);
                invoiceCount += row.invoiceCount();
                net = net.add(row.netRevenue());
                vat = vat.add(row.vat());
                gross = gross.add(row.grossTotal());
                paid = paid.add(row.paid());
                outstanding = outstanding.add(row.outstanding());
            }
            Row total = sheet.createRow(rowIdx);
            text(total, 0, "TOTAL", styles.totalLabel, sheet);
            text(total, 1, "", styles.totalLabel, sheet);
            number(total, 2, BigDecimal.valueOf(invoiceCount), styles.totalQty, sheet);
            money(total, 3, net, styles.totalMoney, sheet);
            money(total, 4, vat, styles.totalMoney, sheet);
            money(total, 5, gross, styles.totalMoney, sheet);
            money(total, 6, paid, styles.totalMoney, sheet);
            money(total, 7, outstanding, styles.totalMoney, sheet);

            return finish(workbook, "sales-summary-" + from + "_" + to + ".xlsx");
        } catch (IOException ex) {
            throw exportFailure(ex);
        }
    }

    @Transactional(readOnly = true)
    public WorkbookExport inventoryValuation(LocalDate asOfDate, UUID warehouseId) {
        List<InventoryValuationRow> rows = queryRepository.inventoryValuation(warehouseId);
        String subtitle = "As of " + DATE_FORMAT.format(asOfDate)
                + (warehouseId == null ? "" : " | warehouse " + warehouseId);

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet("Inventory Valuation");
            List<String> headers = List.of("Warehouse Code", "Warehouse Name", "SKU", "Product Name", "UoM",
                    "On Hand", "Reserved", "Available", "Avg Unit Cost", "Total Value");
            int rowIdx = writeTitle(sheet, styles, "INVENTORY VALUATION", subtitle, headers.size());
            rowIdx = writeHeader(sheet, styles, rowIdx, headers);

            BigDecimal onHandTotal = BigDecimal.ZERO;
            BigDecimal availableTotal = BigDecimal.ZERO;
            BigDecimal valueTotal = BigDecimal.ZERO;
            for (InventoryValuationRow row : rows) {
                Row data = sheet.createRow(rowIdx++);
                text(data, 0, row.warehouseCode(), styles.text, sheet);
                text(data, 1, row.warehouseName(), styles.text, sheet);
                text(data, 2, row.sku(), styles.text, sheet);
                text(data, 3, row.productName(), styles.text, sheet);
                text(data, 4, row.uomCode(), styles.text, sheet);
                number(data, 5, row.onHandQty(), styles.qty, sheet);
                number(data, 6, row.reservedQty(), styles.qty, sheet);
                number(data, 7, row.availableQty(), styles.qty, sheet);
                money(data, 8, row.movingAvgCost(), styles.money, sheet);
                BigDecimal totalValue = row.onHandQty().multiply(row.movingAvgCost())
                        .setScale(2, RoundingMode.HALF_UP);
                money(data, 9, totalValue, styles.money, sheet);
                onHandTotal = onHandTotal.add(row.onHandQty());
                availableTotal = availableTotal.add(row.availableQty());
                valueTotal = valueTotal.add(totalValue);
            }
            Row total = sheet.createRow(rowIdx);
            text(total, 0, "TOTAL", styles.totalLabel, sheet);
            for (int col = 1; col <= 4; col++) {
                text(total, col, "", styles.totalLabel, sheet);
            }
            number(total, 5, onHandTotal, styles.totalQty, sheet);
            number(total, 6, BigDecimal.ZERO, styles.totalQty, sheet);
            number(total, 7, availableTotal, styles.totalQty, sheet);
            money(total, 8, BigDecimal.ZERO, styles.totalMoney, sheet);
            money(total, 9, valueTotal, styles.totalMoney, sheet);

            return finish(workbook, "inventory-valuation-" + asOfDate + ".xlsx");
        } catch (IOException ex) {
            throw exportFailure(ex);
        }
    }

    @Transactional(readOnly = true)
    public WorkbookExport trialBalance(LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<TrialBalanceRow> rows = queryRepository.trialBalance(from, to);
        String subtitle = rangeSubtitle("Trial Balance", from, to);

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet("Trial Balance");
            List<String> headers = List.of("Account Code", "Account Name", "Account Type",
                    "Total Debit", "Total Credit", "Net Balance");
            int rowIdx = writeTitle(sheet, styles, "TRIAL BALANCE", subtitle, headers.size());
            rowIdx = writeHeader(sheet, styles, rowIdx, headers);

            BigDecimal debitTotal = BigDecimal.ZERO;
            BigDecimal creditTotal = BigDecimal.ZERO;
            for (TrialBalanceRow row : rows) {
                Row data = sheet.createRow(rowIdx++);
                text(data, 0, row.accountCode(), styles.text, sheet);
                text(data, 1, row.accountName(), styles.text, sheet);
                text(data, 2, row.accountType(), styles.text, sheet);
                money(data, 3, row.totalDebit(), styles.money, sheet);
                money(data, 4, row.totalCredit(), styles.money, sheet);
                money(data, 5, row.netBalance(), styles.money, sheet);
                debitTotal = debitTotal.add(row.totalDebit());
                creditTotal = creditTotal.add(row.totalCredit());
            }
            Row total = sheet.createRow(rowIdx);
            text(total, 0, "TOTAL", styles.totalLabel, sheet);
            for (int col = 1; col <= 2; col++) {
                text(total, col, "", styles.totalLabel, sheet);
            }
            money(total, 3, debitTotal, styles.totalMoney, sheet);
            money(total, 4, creditTotal, styles.totalMoney, sheet);
            money(total, 5, debitTotal.subtract(creditTotal), styles.totalMoney, sheet);

            return finish(workbook, "trial-balance-" + from + "_" + to + ".xlsx");
        } catch (IOException ex) {
            throw exportFailure(ex);
        }
    }

    // ---------------------------------------------------------------- sheet helpers

    private int writeTitle(Sheet sheet, Styles styles, String title, String subtitle, int columnCount) {
        Row titleRow = sheet.createRow(0);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(title);
        titleCell.setCellStyle(styles.title);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, columnCount - 1));

        Row subtitleRow = sheet.createRow(1);
        Cell subtitleCell = subtitleRow.createCell(0);
        subtitleCell.setCellValue(subtitle + " | generated "
                + TIMESTAMP_FORMAT.format(OffsetDateTime.now(java.time.ZoneOffset.UTC)));
        subtitleCell.setCellStyle(styles.subtitle);
        sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, columnCount - 1));
        return 3;
    }

    private int writeHeader(Sheet sheet, Styles styles, int rowIdx, List<String> headers) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < headers.size(); i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers.get(i));
            cell.setCellStyle(styles.header);
            trackWidth(sheet, i, headers.get(i));
        }
        sheet.createFreezePane(0, rowIdx + 1);
        return rowIdx + 1;
    }

    private void text(Row row, int col, String value, CellStyle style, Sheet sheet) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
        trackWidth(sheet, col, value);
    }

    private void money(Row row, int col, BigDecimal value, CellStyle style, Sheet sheet) {
        number(row, col, value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP), style, sheet);
    }

    private void number(Row row, int col, BigDecimal value, CellStyle style, Sheet sheet) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value == null ? 0d : value.doubleValue());
        cell.setCellStyle(style);
        trackWidth(sheet, col, value == null ? "" : value.toPlainString());
    }

    private void trackWidth(Sheet sheet, int col, String text) {
        int length = text == null ? 0 : text.length();
        int width = Math.min(45, Math.max(12, length + 4)) * 256;
        if (sheet.getColumnWidth(col) < width) {
            sheet.setColumnWidth(col, width);
        }
    }

    private WorkbookExport finish(XSSFWorkbook workbook, String fileName) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.write(out);
            return new WorkbookExport(out.toByteArray(), fileName);
        }
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "fromDate must be on or before toDate",
                    List.of(new AppException.FieldIssue("fromDate", "Must not be after toDate")));
        }
    }

    private String rangeSubtitle(String label, LocalDate from, LocalDate to) {
        return label + " | " + DATE_FORMAT.format(from) + " to " + DATE_FORMAT.format(to);
    }

    private AppException exportFailure(IOException ex) {
        return new AppException(ErrorCode.INTERNAL_ERROR, "Failed to build the Excel workbook: " + ex.getMessage());
    }

    public record WorkbookExport(byte[] content, String fileName) {
    }

    /** Cell styles created once per workbook. */
    private static final class Styles {
        private final CellStyle title;
        private final CellStyle subtitle;
        private final CellStyle header;
        private final CellStyle text;
        private final CellStyle money;
        private final CellStyle qty;
        private final CellStyle totalLabel;
        private final CellStyle totalMoney;
        private final CellStyle totalQty;

        private Styles(XSSFWorkbook workbook) {
            DataFormat dataFormat = workbook.createDataFormat();

            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            title = workbook.createCellStyle();
            title.setFont(titleFont);

            Font subtitleFont = workbook.createFont();
            subtitleFont.setItalic(true);
            subtitleFont.setFontHeightInPoints((short) 9);
            subtitleFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            subtitle = workbook.createCellStyle();
            subtitle.setFont(subtitleFont);

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            header = workbook.createCellStyle();
            header.setFont(headerFont);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setBorderBottom(BorderStyle.THIN);

            text = workbook.createCellStyle();

            money = workbook.createCellStyle();
            money.setDataFormat(dataFormat.getFormat("#,##0.00"));

            qty = workbook.createCellStyle();
            qty.setDataFormat(dataFormat.getFormat("#,##0.####"));

            Font totalFont = workbook.createFont();
            totalFont.setBold(true);
            totalLabel = workbook.createCellStyle();
            totalLabel.setFont(totalFont);
            totalLabel.setBorderTop(BorderStyle.THIN);

            totalMoney = workbook.createCellStyle();
            totalMoney.setFont(totalFont);
            totalMoney.setDataFormat(dataFormat.getFormat("#,##0.00"));
            totalMoney.setBorderTop(BorderStyle.THIN);

            totalQty = workbook.createCellStyle();
            totalQty.setFont(totalFont);
            totalQty.setDataFormat(dataFormat.getFormat("#,##0.####"));
            totalQty.setBorderTop(BorderStyle.THIN);
        }
    }
}
