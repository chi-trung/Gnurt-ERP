package com.gnurt.erp.modules.approvals.api;

import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ActApprovalInstanceRequest;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalInstanceDto;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalRuleDto;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.InitiateApprovalRequest;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.SaveApprovalRuleRequest;
import com.gnurt.erp.modules.approvals.application.ApprovalInstanceService;
import com.gnurt.erp.modules.approvals.application.ApprovalRuleService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Multi-level approval rules engine endpoints (issue #108,
 * docs/design/issue-108-approval-rules-engine.md and frontend/src/api/phase7GovApi.ts).
 */
@RestController
@RequestMapping("/api/v1/approvals")
@Tag(name = "Approvals - Rules Engine")
public class ApprovalController {

    private final ApprovalRuleService ruleService;
    private final ApprovalInstanceService instanceService;

    public ApprovalController(ApprovalRuleService ruleService, ApprovalInstanceService instanceService) {
        this.ruleService = ruleService;
        this.instanceService = instanceService;
    }

    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('identity:role:manage')")
    @Operation(summary = "List all configurable approval rules with their ordered steps")
    public ApiResponse<List<ApprovalRuleDto>> listRules() {
        return ApiResponse.ok(ruleService.list());
    }

    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('identity:role:manage')")
    @Operation(summary = "Create an approval rule with one or more ordered approval steps")
    public ResponseEntity<ApiResponse<ApprovalRuleDto>> createRule(@Valid @RequestBody SaveApprovalRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(ruleService.create(request), "Created"));
    }

    @PutMapping("/rules/{id}")
    @PreAuthorize("hasAuthority('identity:role:manage')")
    @Operation(summary = "Update an approval rule and replace its steps")
    public ApiResponse<ApprovalRuleDto> updateRule(@PathVariable UUID id,
                                                   @Valid @RequestBody SaveApprovalRuleRequest request) {
        return ApiResponse.ok(ruleService.update(id, request));
    }

    @GetMapping("/instances")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List approval instances (optionally filtered by docType and docId) with their step timeline")
    public ApiResponse<List<ApprovalInstanceDto>> listInstances(
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) UUID docId) {
        return ApiResponse.ok(instanceService.list(docType, docId));
    }

    @GetMapping("/instances/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one approval instance with its full step timeline")
    public ApiResponse<ApprovalInstanceDto> getInstance(@PathVariable UUID id) {
        return ApiResponse.ok(instanceService.get(id));
    }

    @PostMapping("/instances/initiate")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Manually initiate the approval chain for a document if an active rule matches")
    public ApiResponse<ApprovalInstanceDto> initiate(@Valid @RequestBody InitiateApprovalRequest request) {
        var summary = instanceService.initiate(request.docType(), request.docId(), request.docNo(),
                request.amount());
        return summary.map(s -> ApiResponse.ok(instanceService.get(s.id())))
                .orElseGet(() -> ApiResponse.ok(null, "No active approval rule matched this document"));
    }

    @PostMapping("/instances/{id}/act")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Approve or reject the current step (caller must hold the step's required role or ADMIN)")
    public ApiResponse<ApprovalInstanceDto> act(@PathVariable UUID id,
                                                @Valid @RequestBody ActApprovalInstanceRequest request,
                                                Authentication authentication) {
        return ApiResponse.ok(instanceService.act(id, request.action(), request.reason(), authentication));
    }
}
