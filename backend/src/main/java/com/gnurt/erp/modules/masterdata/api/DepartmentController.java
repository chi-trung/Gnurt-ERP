package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateDepartmentRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateDepartmentRequest;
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

@RestController
@RequestMapping("/api/v1/masterdata/departments")
@Tag(name = "Master Data - Departments")
public class DepartmentController {

    private final IdentityFacade identityFacade;

    public DepartmentController(IdentityFacade identityFacade) {
        this.identityFacade = identityFacade;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('masterdata:warehouse:manage','masterdata:coa:manage','masterdata:product:read','masterdata:partner:read')")
    @Operation(summary = "List all departments")
    public ApiResponse<List<DepartmentResponse>> list() {
        return ApiResponse.ok(identityFacade.listDepartments());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Create a department")
    public ResponseEntity<ApiResponse<DepartmentResponse>> create(
            @Valid @RequestBody CreateDepartmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(identityFacade.createDepartment(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Update a department (partial update)")
    public ApiResponse<DepartmentResponse> update(@PathVariable UUID id,
                                                  @Valid @RequestBody UpdateDepartmentRequest request) {
        return ApiResponse.ok(identityFacade.updateDepartment(id, request));
    }
}
