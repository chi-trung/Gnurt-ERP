package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.AccountResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateAccountRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateAccountRequest;
import com.gnurt.erp.modules.masterdata.application.AccountService;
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
@RequestMapping("/api/v1/masterdata/accounts")
@Tag(name = "Master Data - Chart of Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('masterdata:warehouse:manage','masterdata:coa:manage','masterdata:product:read','masterdata:partner:read')")
    @Operation(summary = "List the Chart of Accounts")
    public ApiResponse<List<AccountResponse>> list() {
        return ApiResponse.ok(accountService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:coa:manage')")
    @Operation(summary = "Create an account")
    public ResponseEntity<ApiResponse<AccountResponse>> create(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(accountService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:coa:manage')")
    @Operation(summary = "Update or soft-deactivate an account (partial update)")
    public ApiResponse<AccountResponse> update(@PathVariable UUID id,
                                               @Valid @RequestBody UpdateAccountRequest request) {
        return ApiResponse.ok(accountService.update(id, request));
    }
}
