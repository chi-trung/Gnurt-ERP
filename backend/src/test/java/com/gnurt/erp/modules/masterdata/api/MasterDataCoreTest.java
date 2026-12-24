package com.gnurt.erp.modules.masterdata.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.masterdata.application.seed.MasterDataSeedData;
import com.gnurt.erp.modules.masterdata.application.seed.MasterDataSeeder;
import com.gnurt.erp.modules.masterdata.infrastructure.AccountRepository;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MasterDataCoreTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MasterDataSeeder masterDataSeeder;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void chartOfAccountsIsSeededIdempotentlyFromEmptyDatabase() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);

        MvcResult result = mockMvc.perform(get("/api/v1/masterdata/accounts")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode accounts = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");

        Set<String> codes = new HashSet<>();
        accounts.forEach(account -> codes.add(account.path("code").asText()));
        assertThat(codes).containsAll(List.of("1010", "1020", "1100", "1200", "1310", "2010", "2020", "2110",
                "2210", "3010", "3020", "4010", "4020", "5010", "5020", "5030", "5110", "5190"));

        long before = accountRepository.count();
        masterDataSeeder.seed();
        masterDataSeeder.seed();
        assertThat(accountRepository.count()).isEqualTo(before);
        assertThat(accountRepository.findByCode("5030").orElseThrow().getAccountType().name()).isEqualTo("REVENUE");
        assertThat(MasterDataSeedData.CHART_OF_ACCOUNTS).hasSize(18);
    }

    @Test
    void companySettingsAreSeededAndUpdatable() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);

        mockMvc.perform(get("/api/v1/masterdata/company-settings").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.baseCurrency").value("VND"))
                .andExpect(jsonPath("$.data.companyName").value("Gnurt Distribution Co., Ltd."));

        mockMvc.perform(put("/api/v1/masterdata/company-settings")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", "+84-28-3944-0000"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phone").value("+84-28-3944-0000"))
                .andExpect(jsonPath("$.data.companyName").value("Gnurt Distribution Co., Ltd."));
    }

    @Test
    void duplicateWarehouseCodeReturns409AndSoftDeactivateKeepsRow() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String branchId = firstBranchId(adminAuth);
        String code = "WH-TEST-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", code,
                                "name", "Test Warehouse",
                                "address", "Thu Duc City"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.branchCode").value("BR-HCM"))
                .andExpect(jsonPath("$.data.isActive").value(true))
                .andReturn();
        UUID warehouseId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", code,
                                "name", "Duplicate"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(put("/api/v1/masterdata/warehouses/" + warehouseId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isActive", false, "reason", "closed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false))
                .andExpect(jsonPath("$.data.name").value("Test Warehouse"));

        mockMvc.perform(get("/api/v1/masterdata/warehouses").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code=='" + code + "')].isActive").value(false));
    }

    @Test
    void salesCanReadMasterDataButCannotWrite() throws Exception {
        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        mockMvc.perform(get("/api/v1/masterdata/warehouses").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/masterdata/categories").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/masterdata/taxes").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/masterdata/accounts").header("Authorization", salesAuth))
                .andExpect(status().isOk());

        String branchId = firstBranchId(salesAuth);
        mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-FORBIDDEN",
                                "name", "Should fail"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void accountantManagesAccountsButDirectorCannot() throws Exception {
        String accountantAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "accountant@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        String directorAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "director@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        String code = "52" + UUID.randomUUID().toString().substring(0, 2);

        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/accounts")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Office Supplies Expense",
                                "accountType", "EXPENSE",
                                "normalBalance", "DEBIT"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isPostable").value(true))
                .andReturn();
        assertThat(created.getResponse().getContentAsString()).contains(code);

        mockMvc.perform(post("/api/v1/masterdata/accounts")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Duplicate",
                                "accountType", "EXPENSE",
                                "normalBalance", "DEBIT"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(post("/api/v1/masterdata/accounts")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "53" + UUID.randomUUID().toString().substring(0, 2),
                                "name", "Forbidden Account",
                                "accountType", "EXPENSE",
                                "normalBalance", "DEBIT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void defaultTaxIsExclusiveAndValidationErrorsReturnFieldDetails() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String firstCode = "VAT" + UUID.randomUUID().toString().substring(0, 3).toUpperCase();
        String secondCode = "VAT" + UUID.randomUUID().toString().substring(0, 3).toUpperCase();

        MvcResult first = mockMvc.perform(post("/api/v1/masterdata/taxes")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", firstCode, "name", "VAT 10%", "rate", 10, "isDefault", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rate").value(10.0))
                .andReturn();
        UUID firstId = UUID.fromString(objectMapper.readTree(first.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/masterdata/taxes")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", secondCode, "name", "VAT 8%", "rate", 8, "isDefault", true))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/masterdata/taxes").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code=='" + firstCode + "')].isDefault").value(false));

        mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "pcs", "name", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[?(@.field=='name')]").exists());

        mockMvc.perform(put("/api/v1/masterdata/uoms/" + firstId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Renamed"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void branchesAndDepartmentsAreManagedThroughIdentityFacade() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);

        mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code=='BR-HCM')].name").value("Ho Chi Minh City Branch"))
                .andExpect(jsonPath("$.data[?(@.code=='BR-HN')]").exists());

        String branchId = firstBranchId(adminAuth);
        String code = "DEP-" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/departments")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId, "code", code, "name", "Sales Department"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchCode").value("BR-HCM"))
                .andReturn();
        UUID departmentId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(put("/api/v1/masterdata/departments/" + departmentId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isActive", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false));
    }

    private String firstBranchId(String authorization) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/masterdata/branches")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
    }
}
