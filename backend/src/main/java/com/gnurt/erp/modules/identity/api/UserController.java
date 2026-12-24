package com.gnurt.erp.modules.identity.api;

import com.gnurt.erp.modules.identity.api.dto.UserDtos.CreateUserRequest;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UpdateUserRequest;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UpdateUserStatusRequest;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UserResponse;
import com.gnurt.erp.modules.identity.application.UserService;
import com.gnurt.erp.modules.identity.domain.UserStatus;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/identity/users")
@PreAuthorize("hasAuthority('identity:user:manage')")
@Tag(name = "Identity - Users", description = "RBAC user management")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Server-paginated user list with search, status and role filters")
    public ApiResponse<PageResponse<UserResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) UUID branchId,
            @PageableDefault(size = 20, sort = "email", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.ok(userService.list(search, status, roleCode, branchId, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single user")
    public ApiResponse<UserResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(userService.getById(id));
    }

    @PostMapping
    @Operation(summary = "Create a new user with role assignments")
    public ResponseEntity<ApiResponse<UserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(userService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update profile and role assignments")
    public ApiResponse<UserResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.ok(userService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activate or lock a user; locking revokes active refresh tokens")
    public ApiResponse<UserResponse> changeStatus(@PathVariable UUID id,
                                                  @Valid @RequestBody UpdateUserStatusRequest request) {
        return ApiResponse.ok(userService.changeStatus(id, request.status()));
    }
}
