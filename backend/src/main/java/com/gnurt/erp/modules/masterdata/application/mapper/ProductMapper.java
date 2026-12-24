package com.gnurt.erp.modules.masterdata.application.mapper;

import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ProductResponse;
import com.gnurt.erp.modules.masterdata.domain.Product;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;

@Mapper(componentModel = "spring")
public interface ProductMapper {

    @Mapping(target = "id", source = "product.id")
    @Mapping(target = "sku", source = "product.sku")
    @Mapping(target = "barcode", source = "product.barcode")
    @Mapping(target = "name", source = "product.name")
    @Mapping(target = "categoryId", source = "product.categoryId")
    @Mapping(target = "categoryName", source = "categoryName")
    @Mapping(target = "uomId", source = "product.uomId")
    @Mapping(target = "uomCode", source = "uomCode")
    @Mapping(target = "defaultTaxId", source = "product.defaultTaxId")
    @Mapping(target = "defaultTaxCode", source = "defaultTaxCode")
    @Mapping(target = "standardCost", source = "standardCost")
    @Mapping(target = "salePrice", source = "product.salePrice")
    @Mapping(target = "minStockLevel", source = "product.minStockLevel")
    @Mapping(target = "imageUrl", source = "product.imageUrl")
    @Mapping(target = "isActive", source = "product.active")
    @Mapping(target = "version", source = "product.version")
    @Mapping(target = "createdAt", source = "product.createdAt")
    @Mapping(target = "updatedAt", source = "product.updatedAt")
    ProductResponse toResponse(Product product, String categoryName, String uomCode,
                               String defaultTaxCode, BigDecimal standardCost);
}
