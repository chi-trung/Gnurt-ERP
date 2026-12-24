package com.gnurt.erp.modules.identity.application.mapper;

import com.gnurt.erp.modules.identity.api.dto.AuthDtos.UserProfileResponse;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UserResponse;
import com.gnurt.erp.modules.identity.domain.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "branchId", source = "branch.id")
    @Mapping(target = "branchCode", source = "branch.code")
    @Mapping(target = "departmentId", source = "department.id")
    @Mapping(target = "status", expression = "java(user.getStatus().name())")
    @Mapping(target = "roles", expression = "java(user.getRoleCodes())")
    @Mapping(target = "permissions", expression = "java(user.getPermissionCodes())")
    UserResponse toResponse(User user);

    @Mapping(target = "branchId", source = "branch.id")
    @Mapping(target = "branchCode", source = "branch.code")
    @Mapping(target = "departmentId", source = "department.id")
    @Mapping(target = "status", expression = "java(user.getStatus().name())")
    @Mapping(target = "roles", expression = "java(user.getRoleCodes())")
    @Mapping(target = "permissions", expression = "java(user.getPermissionCodes())")
    UserProfileResponse toProfile(User user);
}
