package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.PaymentResponse;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.SavePaymentRequest;
import com.gnurt.erp.modules.accounting.application.PaymentService;
import com.gnurt.erp.modules.accounting.domain.PaymentStatus;
import com.gnurt.erp.modules.accounting.domain.PaymentType;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/payments")
@Tag(name = "Accounting - Payments (AR Receipts & AP Payments)")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('accounting:journal:read','accounting:payment:write')")
    @Operation(summary = "Server-paginated AR receipts and AP payments")
    public ApiResponse<PageResponse<PaymentResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) PaymentType paymentType,
            @RequestParam(required = false) PaymentStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(paymentService.list(search, paymentType, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('accounting:journal:read','accounting:payment:write')")
    @Operation(summary = "Get a payment with its allocations")
    public ApiResponse<PaymentResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(paymentService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:payment:write')")
    @Operation(summary = "Create a DRAFT receipt/payment (supports the Idempotency-Key header)")
    public ResponseEntity<ApiResponse<PaymentResponse>> create(
            @Valid @RequestBody SavePaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        UUID actorId = authentication == null ? null : UUID.fromString(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.ok(paymentService.create(request, actorId, idempotencyKey), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:payment:write')")
    @Operation(summary = "Update a DRAFT payment and its allocations")
    public ApiResponse<PaymentResponse> update(@PathVariable UUID id,
                                               @Valid @RequestBody SavePaymentRequest request) {
        return ApiResponse.ok(paymentService.update(id, request));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('accounting:payment:write')")
    @Operation(summary = "Post the payment: journal entry + invoice/bill allocation updates")
    public ApiResponse<PaymentResponse> post(@PathVariable UUID id) {
        return ApiResponse.ok(paymentService.post(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('accounting:payment:write')")
    @Operation(summary = "Cancel a DRAFT payment")
    public ApiResponse<PaymentResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(paymentService.cancel(id));
    }
}
