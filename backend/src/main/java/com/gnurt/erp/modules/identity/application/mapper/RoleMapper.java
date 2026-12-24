package com.gnurt.erp.modules.identity.application.mapper;

import com.gnurt.erp.modules.identity.api.dto.RoleDtos.PermissionResponse;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.RoleResponse;
import com.gnurt.erp.modules.identity.domain.Permission;
import com.gnurt.erp.modules.identity.domain.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {

    @Mapping(target = "isSystem", source = "role.system")
    @Mapping(target = "permissionCodes", expression = "java(role.getPermissions().stream()"
            + ".map(com.gnurt.erp.modules.identity.domain.Permission::getCode)"
            + ".collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new)))")
    @Mapping(target = "userCount", source = "userCount")
    RoleResponse toResponse(Role role, long userCount);

    PermissionResponse toResponse(Permission permission);
}
