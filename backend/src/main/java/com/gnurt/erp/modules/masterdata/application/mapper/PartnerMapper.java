package com.gnurt.erp.modules.masterdata.application.mapper;

import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CustomerResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.SupplierResponse;
import com.gnurt.erp.modules.masterdata.domain.Customer;
import com.gnurt.erp.modules.masterdata.domain.Supplier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PartnerMapper {

    @Mapping(target = "isActive", source = "customer.active")
    @Mapping(target = "version", source = "customer.version")
    @Mapping(target = "createdAt", source = "customer.createdAt")
    @Mapping(target = "updatedAt", source = "customer.updatedAt")
    CustomerResponse toResponse(Customer customer);

    @Mapping(target = "isActive", source = "supplier.active")
    @Mapping(target = "version", source = "supplier.version")
    @Mapping(target = "createdAt", source = "supplier.createdAt")
    @Mapping(target = "updatedAt", source = "supplier.updatedAt")
    SupplierResponse toResponse(Supplier supplier);
}
