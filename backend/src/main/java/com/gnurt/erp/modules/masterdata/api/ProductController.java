package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.CreateProductRequest;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ImportResult;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ProductResponse;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.UpdateProductRequest;
import com.gnurt.erp.modules.masterdata.application.ProductExcelService;
import com.gnurt.erp.modules.masterdata.application.ProductService;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/masterdata/products")
@Tag(name = "Master Data - Products")
public class ProductController {

    private final ProductService productService;
    private final ProductExcelService productExcelService;

    public ProductController(ProductService productService, ProductExcelService productExcelService) {
        this.productService = productService;
        this.productExcelService = productExcelService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('masterdata:product:read')")
    @Operation(summary = "Server-paginated product list (standardCost hidden without inventory:cost:read)")
    public ApiResponse<PageResponse<ProductResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) UUID categoryId,
            @PageableDefault(size = 20, sort = "sku", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.ok(productService.list(search, isActive, categoryId, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:product:read')")
    @Operation(summary = "Get a single product")
    public ApiResponse<ProductResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(productService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:product:write')")
    @Operation(summary = "Create a product")
    public ResponseEntity<ApiResponse<ProductResponse>> create(@Valid @RequestBody CreateProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(productService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:product:write')")
    @Operation(summary = "Update or soft-deactivate a product (partial update, optimistic version check)")
    public ApiResponse<ProductResponse> update(@PathVariable UUID id,
                                               @Valid @RequestBody UpdateProductRequest request) {
        return ApiResponse.ok(productService.update(id, request));
    }

    @PostMapping(path = "/import-excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('masterdata:product:write')")
    @Operation(summary = "Import products from an .xlsx workbook (all-or-nothing validation)")
    public ApiResponse<ImportResult> importExcel(@RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(productExcelService.importProducts(file));
    }

    @GetMapping("/export-excel")
    @PreAuthorize("hasAuthority('masterdata:product:read')")
    @Operation(summary = "Export products to an .xlsx workbook")
    public ResponseEntity<byte[]> exportExcel() {
        byte[] workbook = productExcelService.exportProducts();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=products.xlsx")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(workbook);
    }
}
