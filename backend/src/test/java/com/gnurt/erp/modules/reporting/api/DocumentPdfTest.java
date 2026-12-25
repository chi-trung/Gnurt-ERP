package com.gnurt.erp.modules.reporting.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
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
class DocumentPdfTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void allFiveDocumentsStreamValidPdfFiles() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        // ---- purchase order
        MvcResult poCreated = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDate", LocalDate.now().plusDays(7).toString(),
                                "notes", "Deliver to dock 2 <urgent> & call first",
                                "lines", List.of(Map.of("productId", productId, "orderedQty", 10,
                                        "unitPrice", 100, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode poData = objectMapper.readTree(poCreated.getResponse().getContentAsString()).path("data");
        String poId = poData.path("id").asText();
        String poNo = poData.path("poNo").asText();
        String poLineId = poData.path("lines").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit").header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isOk());

        // ---- goods receipt note for all 10 units
        MvcResult grnCreated = mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode grnData = objectMapper.readTree(grnCreated.getResponse().getContentAsString()).path("data");
        String grnId = grnData.path("id").asText();
        String grnNo = grnData.path("grnNo").asText();
        mockMvc.perform(post("/api/v1/inventory/grns/" + grnId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        // ---- sales order → delivery order
        MvcResult soCreated = mockMvc.perform(post("/api/v1/sales/orders")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", 4,
                                        "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode soData = objectMapper.readTree(soCreated.getResponse().getContentAsString()).path("data");
        String soId = soData.path("id").asText();
        String soNo = soData.path("soNo").asText();
        String soLineId = soData.path("lines").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isOk());

        MvcResult doCreated = mockMvc.perform(post("/api/v1/inventory/dos")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "soId", soId,
                                "deliveryDate", LocalDate.now().toString(),
                                "shippingAddress", "123 Nguyen Hue, District 1, HCMC",
                                "lines", List.of(Map.of("soLineId", soLineId, "deliveredQty", 4))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode doData = objectMapper.readTree(doCreated.getResponse().getContentAsString()).path("data");
        String doId = doData.path("id").asText();
        String doNo = doData.path("doNo").asText();
        mockMvc.perform(post("/api/v1/inventory/dos/" + doId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        // ---- sales invoice
        MvcResult invoiceCreated = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440 (Vietnamese: Máy tính xách tay)",
                                        "qty", 4, "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode invoiceData = objectMapper.readTree(invoiceCreated.getResponse().getContentAsString()).path("data");
        String invoiceId = invoiceData.path("id").asText();
        String invoiceNo = invoiceData.path("invoiceNo").asText();
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post").header("Authorization", accountantAuth))
                .andExpect(status().isOk());

        // ---- all five PDFs
        assertPdf("/api/v1/purchasing/orders/" + poId + "/pdf", purchasingAuth, poNo);
        assertPdf("/api/v1/inventory/grns/" + grnId + "/pdf", warehouseAuth, grnNo);
        assertPdf("/api/v1/inventory/dos/" + doId + "/pdf", warehouseAuth, doNo);
        assertPdf("/api/v1/sales/orders/" + soId + "/pdf", salesAuth, soNo);
        assertPdf("/api/v1/sales/invoices/" + invoiceId + "/pdf", accountantAuth, invoiceNo);
    }

    @Test
    void unknownDocumentReturnsNotFoundEnvelope() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/purchasing/orders/" + UUID.randomUUID() + "/pdf")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void pdfEndpointsEnforceRbacAndAuthentication() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        UUID anyId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/purchasing/orders/" + anyId + "/pdf"))
                .andExpect(status().isUnauthorized());

        // sales role holds no purchasing:po:read authority
        mockMvc.perform(get("/api/v1/purchasing/orders/" + anyId + "/pdf")
                        .header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // sales role holds no inventory:grn:write authority
        mockMvc.perform(get("/api/v1/inventory/grns/" + anyId + "/pdf")
                        .header("Authorization", salesAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private void assertPdf(String url, String auth, String expectedDocNo) throws Exception {
        MvcResult result = mockMvc.perform(get(url).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString(expectedDocNo)))
                .andReturn();
        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(new String(body, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        assertThat(body.length).isGreaterThan(1_000);
        try (PDDocument document = PDDocument.load(body)) {
            assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(1);
        }
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private UUID createWarehouse(String auth) throws Exception {
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-PDF-" + suffix(),
                                "name", "PDF Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-PDF-" + suffix(),
                                "name", "Dell Technologies Vietnam",
                                "taxCode", "0312345678",
                                "address", "Quan 7, Ho Chi Minh City",
                                "phone", "028 1234 5678",
                                "paymentTermsDays", 30))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createCustomer(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-PDF-" + suffix(),
                                "name", "Saigon Tech Solutions JSC",
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct(String auth) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-PDF-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U-PDF-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-PDF-" + suffix(),
                                "name", "Dell Latitude 5440",
                                "categoryId", categoryId,
                                "uomId", uomId,
                                "standardCost", 100,
                                "salePrice", 150,
                                "minStockLevel", 5))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }
}
