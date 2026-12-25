import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface ProductDto {
  id: string
  sku: string
  barcode?: string
  name: string
  categoryName: string
  uomCode: string
  standardCost?: string | number
  salePrice: string | number
  minStockLevel: string | number
  isActive: boolean
  version: number
}

export interface PartnerDto {
  id: string
  code: string
  name: string
  taxCode?: string
  email?: string
  phone?: string
  address?: string
  paymentTermsDays: number
  creditLimit?: string | number
  isActive: boolean
  version: number
}

export interface WarehouseDto {
  id: string
  branchId?: string
  branchCode: string
  branchName: string
  code: string
  name: string
  address?: string
  isActive: boolean
}

export interface BranchDto {
  id: string
  code: string
  name: string
  address?: string
  phone?: string
  isActive: boolean
}

export interface DepartmentDto {
  id: string
  branchId?: string
  branchCode?: string
  branchName?: string
  code: string
  name: string
  managerId?: string
  isActive: boolean
}

export interface CreateProductPayload {
  sku: string
  barcode?: string
  name: string
  categoryId: string
  uomId: string
  defaultTaxId?: string
  standardCost?: number
  salePrice: number
  minStockLevel?: number
  imageUrl?: string
  isActive?: boolean
}

export interface ProductImportResult {
  totalRows: number
  created: number
  updated: number
  skipped: number
  errors: string[]
}

export interface CreateCustomerPayload {
  code: string
  name: string
  taxCode?: string
  email?: string
  phone?: string
  address?: string
  paymentTermsDays?: number
  creditLimit?: number
  isActive?: boolean
}

export interface CreateSupplierPayload {
  code: string
  name: string
  taxCode?: string
  email?: string
  phone?: string
  address?: string
  paymentTermsDays?: number
  isActive?: boolean
}

export interface CreateWarehousePayload {
  branchId: string
  code: string
  name: string
  address?: string
  isActive?: boolean
}

export interface SimpleMasterDto {
  id: string
  code: string
  name: string
  rate?: string | number
  isDefault?: boolean
  isActive: boolean
}

export interface AccountDto {
  id: string
  code: string
  name: string
  accountType: 'ASSET' | 'LIABILITY' | 'EQUITY' | 'REVENUE' | 'EXPENSE'
  normalBalance: 'DEBIT' | 'CREDIT'
  isPostable: boolean
  isActive: boolean
}

export interface ListParams {
  page: number
  size: number
  search?: string
  isActive?: boolean
}

export const masterdataApi = {
  async listProducts(params: ListParams): Promise<PageResponse<ProductDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<ProductDto>>>(
      '/masterdata/products',
      { params },
    )
    return data.data
  },

  async bulkUpdateProductsStatus(ids: string[], isActive: boolean, reason?: string): Promise<void> {
    await Promise.all(
      ids.map((id) =>
        http.put(`/masterdata/products/${id}`, { isActive, reason }),
      ),
    )
  },

  async createProduct(payload: CreateProductPayload): Promise<ProductDto> {
    const { data } = await http.post<ApiResponse<ProductDto>>('/masterdata/products', payload)
    return data.data
  },

  async exportProductsExcel(): Promise<Blob> {
    const { data } = await http.get<Blob>('/masterdata/products/export-excel', {
      responseType: 'blob',
    })
    return data
  },

  async importProductsExcel(file: File): Promise<ProductImportResult> {
    const formData = new FormData()
    formData.append('file', file)
    const { data } = await http.post<ApiResponse<ProductImportResult>>(
      '/masterdata/products/import-excel',
      formData,
      {
        headers: { 'Content-Type': 'multipart/form-data' },
      },
    )
    return data.data
  },

  async listCustomers(params: ListParams): Promise<PageResponse<PartnerDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PartnerDto>>>(
      '/masterdata/customers',
      { params },
    )
    return data.data
  },

  async createCustomer(payload: CreateCustomerPayload): Promise<PartnerDto> {
    const { data } = await http.post<ApiResponse<PartnerDto>>('/masterdata/customers', payload)
    return data.data
  },

  async listSuppliers(params: ListParams): Promise<PageResponse<PartnerDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PartnerDto>>>(
      '/masterdata/suppliers',
      { params },
    )
    return data.data
  },

  async createSupplier(payload: CreateSupplierPayload): Promise<PartnerDto> {
    const { data } = await http.post<ApiResponse<PartnerDto>>('/masterdata/suppliers', payload)
    return data.data
  },

  async listWarehouses(): Promise<WarehouseDto[]> {
    const { data } = await http.get<ApiResponse<WarehouseDto[]>>('/masterdata/warehouses')
    return data.data
  },

  async createWarehouse(payload: CreateWarehousePayload): Promise<WarehouseDto> {
    const { data } = await http.post<ApiResponse<WarehouseDto>>('/masterdata/warehouses', payload)
    return data.data
  },

  async listBranches(): Promise<BranchDto[]> {
    const { data } = await http.get<ApiResponse<BranchDto[]>>('/masterdata/branches')
    return data.data
  },

  async listDepartments(): Promise<DepartmentDto[]> {
    const { data } = await http.get<ApiResponse<DepartmentDto[]>>('/masterdata/departments')
    return data.data
  },

  async listCategories(): Promise<SimpleMasterDto[]> {
    const { data } = await http.get<ApiResponse<SimpleMasterDto[]>>('/masterdata/categories')
    return data.data
  },

  async listUoms(): Promise<SimpleMasterDto[]> {
    const { data } = await http.get<ApiResponse<SimpleMasterDto[]>>('/masterdata/uoms')
    return data.data
  },

  async listTaxes(): Promise<SimpleMasterDto[]> {
    const { data } = await http.get<ApiResponse<SimpleMasterDto[]>>('/masterdata/taxes')
    return data.data
  },

  async listAccounts(): Promise<AccountDto[]> {
    const { data } = await http.get<ApiResponse<AccountDto[]>>('/masterdata/accounts')
    return data.data
  },
}
