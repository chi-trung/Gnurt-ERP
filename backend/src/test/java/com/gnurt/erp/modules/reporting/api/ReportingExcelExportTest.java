package com.gnurt.erp.modules.reporting.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReportingExcelExportTest extends PostgresTestSupport {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Test
    void salesSummaryExportReturnsTypedCellsBoldHeaderAndTotalsRow() throws Exception {
        String adminAuth = adminAuth();
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String accountant = "accountant@gnurt-erp.local";

        UUID customerId = createCustomer(adminAuth);
        String customerCode = findCustomerCode(adminAuth, customerId);
        createPostedInvoice(accountantAuth, customerId, "1000", "100");
        createPostedInvoice(accountantAuth, customerId, "500", "50");

        MvcResult result = mockMvc.perform(get("/api/v1/reporting/exports/sales-summary")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", XLSX_CONTENT_TYPE))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("sales-summary-")))
                .andReturn();

        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(body.length).isGreaterThan(1_000);
        assertThat(body[0]).isEqualTo((byte) 'P');
        assertThat(body[1]).isEqualTo((byte) 'K');

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(body))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(3);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Customer Code");
            assertThat(workbook.getFontAt(header.getCell(0).getCellStyle().getFontIndex()).getBold()).isTrue();

            // total row is the last row and must equal the sum of the data rows
            int lastRow = sheet.getLastRowNum();
            Row total = sheet.getRow(lastRow);
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("TOTAL");
            assertThat(total.getCell(5).getCellType()).isEqualTo(CellType.NUMERIC);

            BigDecimal sumGross = BigDecimal.ZERO;
            BigDecimal ourGross = null;
            for (int r = 4; r < lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                assertThat(row.getCell(5).getCellType()).isEqualTo(CellType.NUMERIC);
                BigDecimal gross = BigDecimal.valueOf(row.getCell(5).getNumericCellValue());
                sumGross = sumGross.add(gross);
                if (customerCode.equals(row.getCell(0).getStringCellValue())) {
                    ourGross = gross;
                }
            }
            assertThat(ourGross).isNotNull();
            assertThat(ourGross).isEqualByComparingTo("1650");
            assertThat(BigDecimal.valueOf(total.getCell(5).getNumericCellValue()))
                    .isEqualByComparingTo(sumGross);
        }
    }

    @Test
    void inventoryValuationExportUsesMovingAverageCostAndNumericTotals() throws Exception {
        String adminAuth = adminAuth();
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID warehouseId = createWarehouse(adminAuth);
        UUID productId = createProduct(adminAuth);
        String sku = findProductSku(adminAuth, productId);
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("10"), new BigDecimal("200"), MovementType.IN, "TEST", null, "RCV", null, null));

        MvcResult result = mockMvc.perform(get("/api/v1/reporting/exports/inventory-valuation")
                        .param("warehouseId", warehouseId.toString())
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", XLSX_CONTENT_TYPE))
                .andReturn();

        try (XSSFWorkbook workbook = new XSSFWorkbook(
                new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(3).getCell(2).getStringCellValue()).isEqualTo("SKU");
            boolean found = false;
            for (int r = 4; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || row.getCell(2) == null) {
                    continue;
                }
                if (sku.equals(row.getCell(2).getStringCellValue())) {
                    found = true;
                    assertThat(row.getCell(5).getCellType()).isEqualTo(CellType.NUMERIC);
                    assertThat(row.getCell(8).getCellType()).isEqualTo(CellType.NUMERIC);
                    assertThat(row.getCell(9).getCellType()).isEqualTo(CellType.NUMERIC);
                    assertThat(row.getCell(8).getNumericCellValue()).isEqualTo(200d);
                    assertThat(row.getCell(9).getNumericCellValue()).isEqualTo(2000d);
                }
            }
            assertThat(found).isTrue();
            Row total = sheet.getRow(sheet.getLastRowNum());
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("TOTAL");
            assertThat(total.getCell(9).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(total.getCell(9).getNumericCellValue()).isGreaterThanOrEqualTo(2000d);
        }
    }

    @Test
    void trialBalanceExportBalancesAndUsesNumericCells() throws Exception {
        String adminAuth = adminAuth();
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        UUID customerId = createCustomer(adminAuth);
        createPostedInvoice(accountantAuth, customerId, "2000", "200");

        LocalDate today = LocalDate.now();
        MvcResult result = mockMvc.perform(get("/api/v1/reporting/exports/trial-balance")
                        .param("fromDate", today.withDayOfMonth(1).toString())
                        .param("toDate", today.toString())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", XLSX_CONTENT_TYPE))
                .andReturn();

        try (XSSFWorkbook workbook = new XSSFWorkbook(
                new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(3);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Account Code");
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("Total Debit");

            int lastRow = sheet.getLastRowNum();
            Row total = sheet.getRow(lastRow);
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("TOTAL");
            assertThat(total.getCell(3).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(total.getCell(4).getCellType()).isEqualTo(CellType.NUMERIC);
            double debits = total.getCell(3).getNumericCellValue();
            double credits = total.getCell(4).getNumericCellValue();
            assertThat(debits).isGreaterThan(0d);
            assertThat(debits).isEqualTo(credits);

            for (int r = 4; r < lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                assertThat(row.getCell(3).getCellType()).isEqualTo(CellType.NUMERIC);
                assertThat(row.getCell(4).getCellType()).isEqualTo(CellType.NUMERIC);
            }
        }
    }

    @Test
    void invalidDateRangeAndRbacAreEnforced() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        LocalDate today = LocalDate.now();

        mockMvc.perform(get("/api/v1/reporting/exports/sales-summary")
                        .param("fromDate", today.toString())
                        .param("toDate", today.minusDays(1).toString())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("fromDate"));

        mockMvc.perform(get("/api/v1/reporting/exports/trial-balance"))
                .andExpect(status().isUnauthorized());

        // a role stripped of reporting:export:execute is forbidden
        String restrictedAuth = restrictedUserAuth();
        mockMvc.perform(get("/api/v1/reporting/exports/inventory-valuation")
                        .header("Authorization", restrictedAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    // ---------------------------------------------------------------- helpers

    private String restrictedUserAuth() throws Exception {
        String adminAuth = adminAuth();
        String roleCode = "RESTRICTED_" + suffix();
        mockMvc.perform(post("/api/v1/identity/roles")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", roleCode, "name", "Restricted Exporter", "description", "No permissions"))))
                .andExpect(status().isCreated());
        String email = "restricted-" + suffix().toLowerCase() + "@gnurt-erp.local";
        mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email, "password", ApiTestSupport.DEMO_PASSWORD,
                                "fullName", "Restricted User", "roleCodes", List.of(roleCode)))))
                .andExpect(status().isCreated());
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email,
                ApiTestSupport.DEMO_PASSWORD));
    }

    private void createPostedInvoice(String accountantAuth, UUID customerId, String net, String vat)
            throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", new BigDecimal(net),
                                        "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String invoiceId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
    }

    private String findCustomerCode(String adminAuth, UUID customerId) throws Exception {
        JsonNode data = objectMapper.readTree(mockMvc.perform(get("/api/v1/masterdata/customers")
                        .param("size", "200").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        for (JsonNode item : data.path("items")) {
            if (customerId.toString().equals(item.path("id").asText())) {
                return item.path("code").asText();
            }
        }
        throw new IllegalStateException("customer not found in list");
    }

    private String findProductSku(String adminAuth, UUID productId) throws Exception {
        JsonNode data = objectMapper.readTree(mockMvc.perform(get("/api/v1/masterdata/products")
                        .param("size", "200").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        for (JsonNode item : data.path("items")) {
            if (productId.toString().equals(item.path("id").asText())) {
                return item.path("sku").asText();
            }
        }
        throw new IllegalStateException("product not found in list");
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private UUID createWarehouse(String adminAuth) throws Exception {
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-EXP-" + suffix(),
                                "name", "Export Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createCustomer(String adminAuth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-EXP-" + suffix(),
                                "name", "Excel Export Customer " + suffix(),
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct(String adminAuth) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-EXP-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U-EXP-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-EXP-" + suffix(),
                                "name", "Dell Latitude 5440",
                                "categoryId", categoryId,
                                "uomId", uomId,
                                "standardCost", 100,
                                "salePrice", 150,
                                "minStockLevel", 2))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(product.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }
}
