package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ImportResult;
import com.gnurt.erp.modules.masterdata.domain.Category;
import com.gnurt.erp.modules.masterdata.domain.Product;
import com.gnurt.erp.modules.masterdata.domain.Tax;
import com.gnurt.erp.modules.masterdata.domain.Uom;
import com.gnurt.erp.modules.masterdata.infrastructure.CategoryRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.ProductRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.TaxRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.UomRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Excel import / export for products (Apache POI, docs/design/issue-22-masterdata-partners-api.md §4).
 *
 * <p>Import validates every row first and writes nothing if any row is invalid, so a bad
 * spreadsheet never corrupts existing data.</p>
 */
@Service
public class ProductExcelService {

    static final String[] HEADERS = {
            "SKU", "Barcode", "Name", "Category Code", "UoM Code", "Tax Code",
            "Standard Cost", "Sale Price", "Min Stock Level"
    };

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UomRepository uomRepository;
    private final TaxRepository taxRepository;
    private final ApplicationEventPublisher events;

    public ProductExcelService(ProductRepository productRepository,
                               CategoryRepository categoryRepository,
                               UomRepository uomRepository,
                               TaxRepository taxRepository,
                               ApplicationEventPublisher events) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.uomRepository = uomRepository;
        this.taxRepository = taxRepository;
        this.events = events;
    }

    // ---------------------------------------------------------------- import

    @Transactional
    public ImportResult importProducts(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Excel file is required",
                    List.of(new AppException.FieldIssue("file", "Upload a non-empty .xlsx file")));
        }

        List<ParsedRow> parsedRows = new ArrayList<>();
        List<AppException.FieldIssue> issues = new ArrayList<>();

        try (Workbook workbook = new XSSFWorkbook(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();

            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || isBlank(row, formatter)) {
                    continue;
                }
                int humanRow = rowIndex + 1;
                String sku = text(row, 0, formatter);
                String barcode = text(row, 1, formatter);
                String name = text(row, 2, formatter);
                String categoryCode = text(row, 3, formatter);
                String uomCode = text(row, 4, formatter);
                String taxCode = text(row, 5, formatter);

                boolean rowHasError = false;
                if (sku == null) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].sku", "SKU is required"));
                    rowHasError = true;
                }
                if (name == null) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].name", "Name is required"));
                    rowHasError = true;
                }

                Category category = null;
                if (categoryCode == null) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].categoryCode",
                            "Category code is required"));
                    rowHasError = true;
                } else {
                    Optional<Category> found = categoryRepository.findByCodeIgnoreCase(categoryCode);
                    if (found.isEmpty()) {
                        issues.add(new AppException.FieldIssue("rows[" + humanRow + "].categoryCode",
                                "Unknown category code '" + categoryCode + "'"));
                        rowHasError = true;
                    } else {
                        category = found.get();
                    }
                }

                Uom uom = null;
                if (uomCode == null) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].uomCode",
                            "UoM code is required"));
                    rowHasError = true;
                } else {
                    Optional<Uom> found = uomRepository.findByCodeIgnoreCase(uomCode);
                    if (found.isEmpty()) {
                        issues.add(new AppException.FieldIssue("rows[" + humanRow + "].uomCode",
                                "Unknown UoM code '" + uomCode + "'"));
                        rowHasError = true;
                    } else {
                        uom = found.get();
                    }
                }

                Tax tax = null;
                if (taxCode != null) {
                    Optional<Tax> found = taxRepository.findByCodeIgnoreCase(taxCode);
                    if (found.isEmpty()) {
                        issues.add(new AppException.FieldIssue("rows[" + humanRow + "].taxCode",
                                "Unknown tax code '" + taxCode + "'"));
                        rowHasError = true;
                    } else {
                        tax = found.get();
                    }
                }

                BigDecimal standardCost = null;
                BigDecimal salePrice = null;
                BigDecimal minStockLevel = null;
                try {
                    standardCost = number(row, 6, formatter);
                    salePrice = number(row, 7, formatter);
                    minStockLevel = number(row, 8, formatter);
                } catch (NumberFormatException ex) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].numbers",
                            "Cost, price and stock level must be numeric values"));
                    rowHasError = true;
                }
                if (!rowHasError && (negative(standardCost) || negative(salePrice) || negative(minStockLevel))) {
                    issues.add(new AppException.FieldIssue("rows[" + humanRow + "].numbers",
                            "Cost, price and stock level must be >= 0"));
                    rowHasError = true;
                }

                if (!rowHasError) {
                    parsedRows.add(new ParsedRow(sku, barcode, name, category.getId(), uom.getId(),
                            tax != null ? tax.getId() : null,
                            standardCost, salePrice, minStockLevel));
                }
            }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof AppException appException) {
                throw appException;
            }
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unreadable Excel file",
                    List.of(new AppException.FieldIssue("file", "File must be a valid .xlsx workbook")));
        }

        if (!issues.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Import failed: " + issues.size() + " invalid value(s)", issues);
        }

        Map<String, ParsedRow> deduplicated = new LinkedHashMap<>();
        for (ParsedRow row : parsedRows) {
            deduplicated.put(row.sku().toUpperCase(Locale.ROOT), row);
        }

        int created = 0;
        int updated = 0;
        for (ParsedRow row : deduplicated.values()) {
            Optional<Product> existing = productRepository.findBySkuIgnoreCase(row.sku());
            if (existing.isPresent()) {
                Product product = existing.get();
                Map<String, Object> before = productSnapshot(product);
                product.update(row.barcode(), row.name(), row.categoryId(), row.uomId(), row.taxId(),
                        row.standardCost(), row.salePrice(), row.minStockLevel(), null, null);
                events.publishEvent(AuditLogEvent.of("PRODUCT_UPDATE", "PRODUCT", product.getId(),
                        product.getSku(), before, productSnapshot(product)));
                updated++;
            } else {
                Product product = new Product(row.sku().toUpperCase(Locale.ROOT), row.name(),
                        row.categoryId(), row.uomId());
                product.update(row.barcode(), null, null, null, row.taxId(),
                        row.standardCost(), row.salePrice(), row.minStockLevel(), null, null);
                Product saved = productRepository.save(product);
                events.publishEvent(AuditLogEvent.of("PRODUCT_CREATE", "PRODUCT", saved.getId(), saved.getSku(),
                        null, productSnapshot(saved)));
                created++;
            }
        }

        int skipped = parsedRows.size() - deduplicated.size();
        return new ImportResult(parsedRows.size(), created, updated, skipped, List.of());
    }

    // ---------------------------------------------------------------- export

    @Transactional(readOnly = true)
    public byte[] exportProducts() {
        Map<UUID, String> categoryCodes = new LinkedHashMap<>();
        Map<UUID, String> uomCodes = new LinkedHashMap<>();
        Map<UUID, String> taxCodes = new LinkedHashMap<>();
        categoryRepository.findAll().forEach(c -> categoryCodes.put(c.getId(), c.getCode()));
        uomRepository.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        taxRepository.findAll().forEach(t -> taxCodes.put(t.getId(), t.getCode()));

        boolean includeCost = CostVisibility.canReadCost();

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Products");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowNumber = 1;
            for (Product product : productRepository.findAllByOrderBySkuAsc()) {
                Row row = sheet.createRow(rowNumber++);
                row.createCell(0).setCellValue(product.getSku());
                row.createCell(1).setCellValue(product.getBarcode() == null ? "" : product.getBarcode());
                row.createCell(2).setCellValue(product.getName());
                row.createCell(3).setCellValue(categoryCodes.getOrDefault(product.getCategoryId(), ""));
                row.createCell(4).setCellValue(uomCodes.getOrDefault(product.getUomId(), ""));
                row.createCell(5).setCellValue(product.getDefaultTaxId() == null ? ""
                        : taxCodes.getOrDefault(product.getDefaultTaxId(), ""));
                if (includeCost) {
                    row.createCell(6).setCellValue(product.getStandardCost().doubleValue());
                } else {
                    row.createCell(6).setCellValue("");
                }
                row.createCell(7).setCellValue(product.getSalePrice().doubleValue());
                row.createCell(8).setCellValue(product.getMinStockLevel().doubleValue());
            }

            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Failed to generate product export");
        }
    }

    // ---------------------------------------------------------------- helpers

    private boolean isBlank(Row row, DataFormatter formatter) {
        for (int i = 0; i < HEADERS.length; i++) {
            if (text(row, i, formatter) != null) {
                return false;
            }
        }
        return true;
    }

    private String text(Row row, int index, DataFormatter formatter) {
        Cell cell = row.getCell(index);
        if (cell == null) {
            return null;
        }
        String value = formatter.formatCellValue(cell);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private BigDecimal number(Row row, int index, DataFormatter formatter) {
        String raw = text(row, index, formatter);
        if (raw == null) {
            BigDecimal fallback = BigDecimal.ZERO;
            return fallback.setScale(4, RoundingMode.HALF_UP);
        }
        BigDecimal parsed = new BigDecimal(raw.replace(",", ""));
        if (parsed.signum() < 0) {
            return parsed;
        }
        return parsed.setScale(4, RoundingMode.HALF_UP);
    }

    private boolean negative(BigDecimal value) {
        return value != null && value.signum() < 0;
    }

    private Map<String, Object> productSnapshot(Product product) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("sku", product.getSku());
        snapshot.put("name", product.getName());
        snapshot.put("salePrice", product.getSalePrice().toPlainString());
        snapshot.put("minStockLevel", product.getMinStockLevel().toPlainString());
        snapshot.put("isActive", product.isActive());
        return snapshot;
    }

    private record ParsedRow(String sku, String barcode, String name, UUID categoryId, UUID uomId, UUID taxId,
                             BigDecimal standardCost, BigDecimal salePrice, BigDecimal minStockLevel) {
    }
}
