package com.gnurt.erp.modules.hrm.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrmEmployeesTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void employeeCrudEnforcesUniqueCodeAndEmail() throws Exception {
        String hrAuth = bearer("hr@gnurt-erp.local");
        String code = "NV-" + suffix();
        String email = "employee-" + suffix().toLowerCase() + "@gnurt-erp.local";

        MvcResult created = mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", code,
                                "fullName", "Nguyen Van An",
                                "email", email,
                                "positionTitle", "Sales Executive",
                                "hireDate", "2024-03-01",
                                "baseSalary", 18000000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.employeeCode").value(code))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.baseSalary").value(1.8E7))
                .andReturn();
        UUID employeeId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // duplicate code → 409
        mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", code,
                                "fullName", "Duplicate Code",
                                "email", "other-" + suffix().toLowerCase() + "@gnurt-erp.local",
                                "baseSalary", 1000))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // duplicate email → 409
        mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", "NV-" + suffix(),
                                "fullName", "Duplicate Email",
                                "email", email,
                                "baseSalary", 1000))))
                .andExpect(status().isConflict());

        // update salary + status
        mockMvc.perform(put("/api/v1/hrm/employees/" + employeeId)
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "positionTitle", "Senior Sales Executive",
                                "baseSalary", 20000000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.positionTitle").value("Senior Sales Executive"))
                .andExpect(jsonPath("$.data.baseSalary").value(2.0E7));

        // list with search
        mockMvc.perform(get("/api/v1/hrm/employees").param("search", code).header("Authorization", hrAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].employeeCode").value(code));

        // recruiter-less roles cannot write employees (accountant has read only)
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/hrm/employees").header("Authorization", accountantAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", "NV-" + suffix(),
                                "fullName", "Forbidden",
                                "email", "forbidden-" + suffix().toLowerCase() + "@gnurt-erp.local",
                                "baseSalary", 1000))))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvedLeaveBlocksConflictingAttendanceAndRejectNeedsReason() throws Exception {
        String hrAuth = bearer("hr@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID employeeId = createEmployee(hrAuth);

        LocalDate leaveStart = LocalDate.now().plusDays(10);
        LocalDate leaveEnd = leaveStart.plusDays(1);
        MvcResult created = mockMvc.perform(post("/api/v1/hrm/leave-requests")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "leaveType", "UNPAID",
                                "startDate", leaveStart.toString(),
                                "endDate", leaveEnd.toString(),
                                "reason", "Personal trip"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.totalDays").value(2.0))
                .andExpect(jsonPath("$.data.employeeCode").isNotEmpty())
                .andReturn();
        UUID leaveId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/hrm/leave-requests/" + leaveId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // attendance on the approved leave date is rejected
        mockMvc.perform(post("/api/v1/hrm/attendance")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "workDate", leaveStart.toString(),
                                "status", "PRESENT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // attendance on another date is recorded and listed
        LocalDate workDate = LocalDate.now().minusDays(1);
        mockMvc.perform(post("/api/v1/hrm/attendance")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "workDate", workDate.toString(),
                                "status", "PRESENT"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PRESENT"))
                .andExpect(jsonPath("$.data.employeeCode").isNotEmpty());

        mockMvc.perform(get("/api/v1/hrm/attendance")
                        .param("employeeId", employeeId.toString())
                        .header("Authorization", hrAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // reject requires a reason
        MvcResult second = mockMvc.perform(post("/api/v1/hrm/leave-requests")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "leaveType", "ANNUAL",
                                "startDate", LocalDate.now().plusDays(20).toString(),
                                "endDate", LocalDate.now().plusDays(21).toString(),
                                "reason", "Family event"))))
                .andExpect(status().isCreated()).andReturn();
        UUID secondId = UUID.fromString(objectMapper.readTree(second.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/hrm/leave-requests/" + secondId + "/reject")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/hrm/leave-requests/" + secondId + "/reject")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Peak season"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        // pending leave requests appear in the approvals inbox for approvers
        MvcResult third = mockMvc.perform(post("/api/v1/hrm/leave-requests")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "leaveType", "SICK",
                                "startDate", LocalDate.now().plusDays(30).toString(),
                                "endDate", LocalDate.now().plusDays(30).toString(),
                                "reason", "Medical appointment"))))
                .andExpect(status().isCreated()).andReturn();
        UUID thirdId = UUID.fromString(objectMapper.readTree(third.getResponse().getContentAsString())
                .path("data").path("id").asText());

        MvcResult inbox = mockMvc.perform(get("/api/v1/reporting/approvals/pending")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk()).andReturn();
        boolean found = false;
        for (JsonNode item : objectMapper.readTree(inbox.getResponse().getContentAsString()).path("data")) {
            if ("LEAVE_REQUEST".equals(item.path("docType").asText()) && thirdId.toString().equals(item.path("id").asText())) {
                found = true;
            }
        }
        assertThat(found).isTrue();

        // leave approval requires hrm:leave:approve
        mockMvc.perform(post("/api/v1/hrm/leave-requests/" + thirdId + "/approve")
                        .header("Authorization", bearer("accountant@gnurt-erp.local")))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private UUID createEmployee(String hrAuth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", "NV-" + suffix(),
                                "fullName", "Tran Thi Bich",
                                "email", "emp-" + suffix().toLowerCase() + "@gnurt-erp.local",
                                "positionTitle", "Warehouse Keeper",
                                "baseSalary", 15000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
