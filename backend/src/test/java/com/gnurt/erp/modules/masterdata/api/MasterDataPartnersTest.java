package com.gnurt.erp.modules.masterdata.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MasterDataPartnersTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void salesNeverSeesStandardCostOnProductsOrExport() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        String accountantAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "accountant@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        String sku = "SKU-LAP-" + unique();
        createProduct(adminAuth, sku, "Dell Latitude 5440", "18500000", "21900000");

        // SALES: standardCost key must be omitted entirely
        String salesBody = mockMvc.perform(get("/api/v1/masterdata/products").param("search", sku)
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(salesBody).doesNotContain("standardCost");
        assertThat(salesBody).contains("Dell Latitude 5440");

        // ADMIN & ACCOUNTANT: standardCost present
        for (String auth : List.of(adminAuth, accountantAuth)) {
            String body = mockMvc.perform(get("/api/v1/masterdata/products").param("search", sku)
                            .header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).contains("standardCost");
            assertThat(body).contains("18500000");
        }

        // Export: SALES gets a blank Standard Cost cell, ADMIN gets the value
        byte[] salesExport = mockMvc.perform(get("/api/v1/masterdata/products/export-excel")
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        BigDecimal salesCost = exportedCostForSku(salesExport, sku);
        assertThat(salesCost).isNull();

        byte[] adminExport = mockMvc.perform(get("/api/v1/masterdata/products/export-excel")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(exportedCostForSku(adminExport, sku)).isEqualByComparingTo("18500000");
    }

    @Test
    void productUpdateHonoursOptimisticVersionAndDuplicateSkuIsRejected() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String sku = "SKU-MON-" + unique();

        MvcResult created = createProduct(adminAuth, sku, "Dell UltraSharp U2723QE", "9500000", "11500000");
        UUID productId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(put("/api/v1/masterdata/products/" + productId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "salePrice", 11900000, "version", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.salePrice").value(11900000.0));

        mockMvc.perform(put("/api/v1/masterdata/products/" + productId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "salePrice", 12000000, "version", 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", sku,
                                "name", "Duplicate SKU",
                                "categoryId", categoryId(adminAuth),
                                "uomId", uomId(adminAuth),
                                "salePrice", 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void excelImportRejectsInvalidRowsWithoutWritingAnything() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String validSku = "SKU-IMP-" + unique();
        String invalidSku = "SKU-IMP-" + unique();

        byte[] workbook = productWorkbook(List.of(
                new String[]{validSku, "", "Logitech MX Keys", categoryCode(adminAuth), uomCode(adminAuth), "", "2500000", "3200000", "10"},
                new String[]{invalidSku, "", "Unknown Category Product", "CAT-NOPE", uomCode(adminAuth), "", "100", "200", "1"}));

        MockMultipartFile file = new MockMultipartFile("file", "products.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook);

        mockMvc.perform(multipart("/api/v1/masterdata/products/import-excel").file(file)
                        .header("Authorization", adminAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("rows[3].categoryCode"));

        mockMvc.perform(get("/api/v1/masterdata/products").param("search", validSku)
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void excelImportCreatesThenUpdatesProductsAndExportContainsHeaders() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String skuA = "SKU-ACC-" + unique();
        String skuB = "SKU-ACC-" + unique();

        byte[] workbook = productWorkbook(List.of(
                new String[]{skuA, "893000000001", "Logitech M330 Mouse", categoryCode(adminAuth), uomCode(adminAuth), "", "180000", "290000", "20"},
                new String[]{skuB, "", "USB-C Dock Station", categoryCode(adminAuth), uomCode(adminAuth), "", "2100000", "2950000", "5"}));

        MockMultipartFile file = new MockMultipartFile("file", "products.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook);
        mockMvc.perform(multipart("/api/v1/masterdata/products/import-excel").file(file)
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.updated").value(0))
                .andExpect(jsonPath("$.data.errors.length()").value(0));

        // Re-import updates by SKU
        MockMultipartFile reimport = new MockMultipartFile("file", "products.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook);
        mockMvc.perform(multipart("/api/v1/masterdata/products/import-excel").file(reimport)
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.updated").value(2));

        byte[] export = mockMvc.perform(get("/api/v1/masterdata/products/export-excel")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(export))) {
            Row header = wb.getSheetAt(0).getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("SKU");
            assertThat(header.getCell(6).getStringCellValue()).isEqualTo("Standard Cost");
        }
    }

    @Test
    void customersSupportCreditLimitArSummaryAndStaleVersionConflict() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String code = "CUS-" + unique();

        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Saigon Tech Solutions JSC",
                                "email", "purchasing@saigontech.vn",
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.creditLimit").value(5.0E8))
                .andExpect(jsonPath("$.data.version").value(0))
                .andReturn();
        UUID customerId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(get("/api/v1/masterdata/customers/" + customerId + "/ar-summary")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerCode").value(code))
                .andExpect(jsonPath("$.data.totalReceivable").value(0.0))
                .andExpect(jsonPath("$.data.openInvoices").value(0))
                .andExpect(jsonPath("$.data.availableCredit").value(5.0E8));

        mockMvc.perform(put("/api/v1/masterdata/customers/" + customerId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("creditLimit", 750000000, "version", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1));

        mockMvc.perform(put("/api/v1/masterdata/customers/" + customerId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("creditLimit", 800000000, "version", 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", code, "name", "Duplicate"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(get("/api/v1/masterdata/customers/" + UUID.randomUUID() + "/ar-summary")
                        .header("Authorization", adminAuth))
                .andExpect(status().isNotFound());
    }

    @Test
    void suppliersSupportApSummaryAndPermissionGuards() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String code = "SUP-" + unique();

        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Dell Technologies Vietnam",
                                "paymentTermsDays", 45))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.paymentTermsDays").value(45))
                .andReturn();
        UUID supplierId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(get("/api/v1/masterdata/suppliers/" + supplierId + "/ap-summary")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.supplierCode").value(code))
                .andExpect(jsonPath("$.data.totalPayable").value(0.0))
                .andExpect(jsonPath("$.data.openBills").value(0));

        // Warehouse keeper can read partners but cannot write them
        String warehouseAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "warehouse@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        mockMvc.perform(get("/api/v1/masterdata/suppliers").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "SUP-NO", "name", "Forbidden"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // Sales can create customers (partner:write) but cannot write products
        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-S-" + unique(), "name", "Sales Created Customer"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-S-" + unique(),
                                "name", "Forbidden Product",
                                "categoryId", categoryId(adminAuth),
                                "uomId", uomId(adminAuth),
                                "salePrice", 1))))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String unique() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private MvcResult createProduct(String auth, String sku, String name, String cost, String price) throws Exception {
        return mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", sku,
                                "name", name,
                                "categoryId", categoryId(auth),
                                "uomId", uomId(auth),
                                "standardCost", new BigDecimal(cost),
                                "salePrice", new BigDecimal(price),
                                "minStockLevel", 5))))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private String categoryId(String auth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-T" + unique(), "name", "Test Category"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText();
    }

    private String categoryCode(String auth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-I" + unique(), "name", "Import Category"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("code").asText();
    }

    private String uomId(String auth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U" + unique(), "name", "Piece"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText();
    }

    private String uomCode(String auth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "P" + unique(), "name", "Piece Import"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("code").asText();
    }

    private byte[] productWorkbook(List<String[]> rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Products");
            Row header = sheet.createRow(0);
            String[] headers = {"SKU", "Barcode", "Name", "Category Code", "UoM Code", "Tax Code",
                    "Standard Cost", "Sale Price", "Min Stock Level"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            int rowIndex = 1;
            for (String[] values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < values.length; i++) {
                    if (i >= 6) {
                        if (values[i] == null || values[i].isBlank()) {
                            row.createCell(i).setBlank();
                        } else {
                            row.createCell(i).setCellValue(Double.parseDouble(values[i]));
                        }
                    } else {
                        row.createCell(i).setCellValue(values[i]);
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private BigDecimal exportedCostForSku(byte[] workbookBytes, String sku) throws Exception {
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(workbookBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null && sku.equals(row.getCell(0).getStringCellValue())) {
                    var cell = row.getCell(6);
                    if (cell == null) {
                        return null;
                    }
                    String raw = new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(cell);
                    return raw.isBlank() ? null : new BigDecimal(raw);
                }
            }
        }
        return null;
    }
}
