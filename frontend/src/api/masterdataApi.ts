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
  branchCode: string
  branchName: string
  code: string
  name: string
  address?: string
  isActive: boolean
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

  async listCustomers(params: ListParams): Promise<PageResponse<PartnerDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PartnerDto>>>(
      '/masterdata/customers',
      { params },
    )
    return data.data
  },

  async listSuppliers(params: ListParams): Promise<PageResponse<PartnerDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PartnerDto>>>(
      '/masterdata/suppliers',
      { params },
    )
    return data.data
  },

  async listWarehouses(): Promise<WarehouseDto[]> {
    const { data } = await http.get<ApiResponse<WarehouseDto[]>>('/masterdata/warehouses')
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
