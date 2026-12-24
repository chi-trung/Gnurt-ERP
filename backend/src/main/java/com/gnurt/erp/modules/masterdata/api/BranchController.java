package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateBranchRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateBranchRequest;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Branches are owned by the identity module and exposed here through {@link IdentityFacade}.
 */
@RestController
@RequestMapping("/api/v1/masterdata/branches")
@Tag(name = "Master Data - Branches")
public class BranchController {

    private final IdentityFacade identityFacade;

    public BranchController(IdentityFacade identityFacade) {
        this.identityFacade = identityFacade;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('masterdata:warehouse:manage','masterdata:coa:manage','masterdata:product:read','masterdata:partner:read')")
    @Operation(summary = "List all branches")
    public ApiResponse<List<BranchResponse>> list() {
        return ApiResponse.ok(identityFacade.listBranches());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Create a branch")
    public ResponseEntity<ApiResponse<BranchResponse>> create(@Valid @RequestBody CreateBranchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(identityFacade.createBranch(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Update a branch (partial update)")
    public ApiResponse<BranchResponse> update(@PathVariable UUID id,
                                              @Valid @RequestBody UpdateBranchRequest request) {
        return ApiResponse.ok(identityFacade.updateBranch(id, request));
    }
}
