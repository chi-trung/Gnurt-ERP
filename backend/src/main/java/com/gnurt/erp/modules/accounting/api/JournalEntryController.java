package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.CreateJournalEntryRequest;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.JournalEntryResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.ReverseJournalEntryRequest;
import com.gnurt.erp.modules.accounting.application.AccountingService;
import com.gnurt.erp.modules.accounting.domain.JournalEntryStatus;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/journal-entries")
@Tag(name = "Accounting - Journal Entries")
public class JournalEntryController {

    private final AccountingService accountingService;

    public JournalEntryController(AccountingService accountingService) {
        this.accountingService = accountingService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:journal:read')")
    @Operation(summary = "Server-paginated journal entries with search, status and date filters")
    public ApiResponse<PageResponse<JournalEntryResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) JournalEntryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "postingDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(accountingService.list(search, status, fromDate, toDate, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:journal:read')")
    @Operation(summary = "Get a journal entry with its lines")
    public ApiResponse<JournalEntryResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(accountingService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:journal:write')")
    @Operation(summary = "Create a DRAFT double-entry journal entry (balance enforced on save)")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> create(
            @Valid @RequestBody CreateJournalEntryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(accountingService.createManual(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:journal:write')")
    @Operation(summary = "Update a DRAFT journal entry")
    public ApiResponse<JournalEntryResponse> update(@PathVariable UUID id,
                                                    @Valid @RequestBody CreateJournalEntryRequest request) {
        return ApiResponse.ok(accountingService.update(id, request));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('accounting:journal:post')")
    @Operation(summary = "Post a DRAFT journal entry (rejects closed fiscal periods)")
    public ApiResponse<JournalEntryResponse> post(@PathVariable UUID id) {
        return ApiResponse.ok(accountingService.post(id));
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("hasAuthority('accounting:journal:post')")
    @Operation(summary = "Reverse a POSTED entry by creating a new opposite posted entry")
    public ApiResponse<JournalEntryResponse> reverse(@PathVariable UUID id,
                                                     @Valid @RequestBody ReverseJournalEntryRequest request) {
        return ApiResponse.ok(accountingService.reverse(id, request.reason()));
    }
}
