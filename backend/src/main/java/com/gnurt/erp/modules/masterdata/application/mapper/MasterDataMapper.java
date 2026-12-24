package com.gnurt.erp.modules.masterdata.application.mapper;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.AccountResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CategoryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CompanySettingsResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.TaxResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UomResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.WarehouseResponse;
import com.gnurt.erp.modules.masterdata.domain.Account;
import com.gnurt.erp.modules.masterdata.domain.Category;
import com.gnurt.erp.modules.masterdata.domain.CompanySettings;
import com.gnurt.erp.modules.masterdata.domain.Tax;
import com.gnurt.erp.modules.masterdata.domain.Uom;
import com.gnurt.erp.modules.masterdata.domain.Warehouse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface MasterDataMapper {

    CompanySettingsResponse toResponse(CompanySettings settings);

    @Mapping(target = "isActive", source = "warehouse.active")
    @Mapping(target = "branchCode", source = "branchCode")
    @Mapping(target = "branchName", source = "branchName")
    WarehouseResponse toResponse(Warehouse warehouse, String branchCode, String branchName);

    @Mapping(target = "isActive", source = "active")
    CategoryResponse toResponse(Category category);

    @Mapping(target = "isActive", source = "active")
    UomResponse toResponse(Uom uom);

    @Mapping(target = "isDefault", source = "defaultTax")
    @Mapping(target = "isActive", source = "active")
    TaxResponse toResponse(Tax tax);

    @Mapping(target = "isPostable", source = "postable")
    @Mapping(target = "isActive", source = "active")
    AccountResponse toResponse(Account account);
}
