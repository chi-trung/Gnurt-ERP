package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.AccountInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.masterdata.domain.Product;
import com.gnurt.erp.modules.masterdata.domain.Uom;
import com.gnurt.erp.modules.masterdata.domain.Account;
import com.gnurt.erp.modules.masterdata.domain.Warehouse;
import com.gnurt.erp.modules.masterdata.infrastructure.AccountRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.CompanySettingsRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.CustomerRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.ProductRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.SupplierRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.UomRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MasterDataFacadeService implements MasterDataFacade {

    private final ProductRepository productRepository;
    private final UomRepository uomRepository;
    private final WarehouseRepository warehouseRepository;
    private final AccountRepository accountRepository;
    private final SupplierRepository supplierRepository;
    private final CustomerRepository customerRepository;
    private final CompanySettingsRepository companySettingsRepository;

    public MasterDataFacadeService(ProductRepository productRepository,
                                   UomRepository uomRepository,
                                   WarehouseRepository warehouseRepository,
                                   AccountRepository accountRepository,
                                   SupplierRepository supplierRepository,
                                   CustomerRepository customerRepository,
                                   CompanySettingsRepository companySettingsRepository) {
        this.companySettingsRepository = companySettingsRepository;
        this.productRepository = productRepository;
        this.uomRepository = uomRepository;
        this.warehouseRepository = warehouseRepository;
        this.accountRepository = accountRepository;
        this.supplierRepository = supplierRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<CustomerInfo> findCustomer(UUID customerId) {
        return customerRepository.findById(customerId).map(this::toCustomerInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CustomerInfo> findCustomers(Collection<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        return customerRepository.findAllById(customerIds).stream()
                .map(this::toCustomerInfo)
                .collect(Collectors.toMap(CustomerInfo::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<String> findCustomerPriceTier(UUID customerId) {
        return customerRepository.findById(customerId)
                .map(customer -> customer.getPriceTier() == null ? "RETAIL" : customer.getPriceTier());
    }

    private CustomerInfo toCustomerInfo(com.gnurt.erp.modules.masterdata.domain.Customer customer) {
        return new CustomerInfo(customer.getId(), customer.getCode(), customer.getName(),
                customer.getCreditLimit(), customer.getPaymentTermsDays(), customer.isActive());
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<SupplierInfo> findSupplier(UUID supplierId) {
        return supplierRepository.findById(supplierId).map(supplier -> new SupplierInfo(
                supplier.getId(), supplier.getCode(), supplier.getName(), supplier.isActive()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, SupplierInfo> findSuppliers(Collection<UUID> supplierIds) {
        if (supplierIds == null || supplierIds.isEmpty()) {
            return Map.of();
        }
        return supplierRepository.findAllById(supplierIds).stream()
                .map(supplier -> new SupplierInfo(supplier.getId(), supplier.getCode(), supplier.getName(),
                        supplier.isActive()))
                .collect(Collectors.toMap(SupplierInfo::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, AccountInfo> findAccounts(Collection<UUID> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return Map.of();
        }
        return accountRepository.findAllById(accountIds).stream()
                .map(this::toAccountInfo)
                .collect(Collectors.toMap(AccountInfo::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, UUID> findAccountIdsByCodes(Collection<String> accountCodes) {
        if (accountCodes == null || accountCodes.isEmpty()) {
            return Map.of();
        }
        Map<String, UUID> result = new LinkedHashMap<>();
        accountRepository.findAll().forEach(account -> {
            if (accountCodes.contains(account.getCode())) {
                result.put(account.getCode(), account.getId());
            }
        });
        return result;
    }

    private AccountInfo toAccountInfo(Account account) {
        return new AccountInfo(account.getId(), account.getCode(), account.getName(),
                account.getAccountType().name(), account.isActive());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProductInfo> findProduct(UUID productId) {
        return productRepository.findById(productId).map(this::toProductInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, ProductInfo> findProducts(Collection<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        return productRepository.findAllById(productIds).stream()
                .map(this::toProductInfo)
                .collect(Collectors.toMap(ProductInfo::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WarehouseInfo> findWarehouse(UUID warehouseId) {
        return warehouseRepository.findById(warehouseId).map(this::toWarehouseInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, WarehouseInfo> findWarehouses(Collection<UUID> warehouseIds) {
        if (warehouseIds == null || warehouseIds.isEmpty()) {
            return Map.of();
        }
        return warehouseRepository.findAllById(warehouseIds).stream()
                .map(this::toWarehouseInfo)
                .collect(Collectors.toMap(WarehouseInfo::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Set<UUID> findProductIdsMatching(String term) {
        if (term == null || term.isBlank()) {
            return java.util.Set.of();
        }
        return productRepository.findBySkuContainingIgnoreCaseOrNameContainingIgnoreCase(term.trim(), term.trim())
                .stream()
                .map(Product::getId)
                .collect(Collectors.toSet());
    }

    private ProductInfo toProductInfo(Product product) {
        String uomCode = uomRepository.findById(product.getUomId()).map(Uom::getCode).orElse(null);
        return new ProductInfo(product.getId(), product.getSku(), product.getName(), uomCode,
                product.getMinStockLevel(), product.isActive());
    }

    private WarehouseInfo toWarehouseInfo(Warehouse warehouse) {
        return new WarehouseInfo(warehouse.getId(), warehouse.getBranchId(), warehouse.getCode(),
                warehouse.getName(), warehouse.isActive());
    }

    @Override
    @Transactional(readOnly = true)
    public java.math.BigDecimal threeWayPriceTolerancePct() {
        return companySettingsRepository.findFirstByOrderByCreatedAtAsc()
                .map(settings -> settings.getThreeWayPriceTolerancePct())
                .orElse(new java.math.BigDecimal("2.0000"));
    }
}
