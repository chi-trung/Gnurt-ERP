package com.gnurt.erp.modules.hrm.application;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves department names and branch codes for employee DTOs through {@code IdentityFacade}
 * (no cross-module entity/repository imports).
 */
@Component
public class HrmDirectory {

    private final IdentityFacade identityFacade;

    public HrmDirectory(IdentityFacade identityFacade) {
        this.identityFacade = identityFacade;
    }

    @Transactional(readOnly = true)
    public Map<UUID, DepartmentResponse> departments() {
        return identityFacade.listDepartments().stream()
                .collect(Collectors.toMap(DepartmentResponse::id, Function.identity(), (a, b) -> a));
    }

    @Transactional(readOnly = true)
    public Map<UUID, BranchResponse> branches() {
        return identityFacade.listBranches().stream()
                .collect(Collectors.toMap(BranchResponse::id, Function.identity(), (a, b) -> a));
    }
}
