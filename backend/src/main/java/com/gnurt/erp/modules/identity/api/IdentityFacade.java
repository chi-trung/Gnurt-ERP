package com.gnurt.erp.modules.identity.api;

import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateBranchRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateDepartmentRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateBranchRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateDepartmentRequest;

import java.util.List;
import java.util.UUID;

/**
 * Public boundary of the identity module for other modules (AGENTS.md §1).
 * Other modules must never import identity entities or repositories.
 */
public interface IdentityFacade {

    List<BranchResponse> listBranches();

    BranchResponse createBranch(CreateBranchRequest request);

    BranchResponse updateBranch(UUID id, UpdateBranchRequest request);

    List<DepartmentResponse> listDepartments();

    DepartmentResponse createDepartment(CreateDepartmentRequest request);

    DepartmentResponse updateDepartment(UUID id, UpdateDepartmentRequest request);

    /** Branch lookup by id (used by documents that record a branch reference). */
    java.util.Optional<BranchResponse> findBranch(UUID id);

    /** Full name of a user (requester/approver display on cross-module documents). */
    java.util.Optional<String> findUserFullName(UUID userId);
}
