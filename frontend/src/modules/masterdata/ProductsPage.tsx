import { useMemo, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { AlertCircle, Check, Download, Plus, RotateCcw, Search, Upload, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type ProductDto } from '@/api/masterdataApi'
import type { ApiErrorDetail, ApiErrorResponse } from '@/api/types'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateCategoryName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useAuthStore } from '@/stores/authStore'
import { useLocaleStore } from '@/stores/localeStore'

interface CreateProductFormState {
  sku: string
  barcode: string
  name: string
  categoryId: string
  uomId: string
  defaultTaxId: string
  standardCost: string
  salePrice: string
  minStockLevel: string
  imageUrl: string
  isActive: boolean
}

const INITIAL_PRODUCT_FORM: CreateProductFormState = {
  sku: '',
  barcode: '',
  name: '',
  categoryId: '',
  uomId: '',
  defaultTaxId: '',
  standardCost: '0',
  salePrice: '',
  minStockLevel: '0',
  imageUrl: '',
  isActive: true,
}

const INPUT_CLS =
  'h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none'

function extractApiErrorDetails(error: unknown): ApiErrorDetail[] {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    return error.response?.data?.error?.details ?? []
  }
  return []
}

async function extractBlobErrorMessage(error: unknown): Promise<string> {
  if (axios.isAxiosError(error) && error.response?.data instanceof Blob) {
    try {
      const text = await error.response.data.text()
      const parsed = JSON.parse(text) as Partial<ApiErrorResponse>
      if (parsed.error?.message) return parsed.error.message
    } catch {
      // Fallback to standard message extractor below
    }
  }
  return extractApiErrorMessage(error).message
}

export function ProductsPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const hasPermission = useAuthStore((s) => s.hasPermission)
  const canReadCost = hasPermission('inventory:cost:read')

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'activate' | 'deactivate' | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [form, setForm] = useState<CreateProductFormState>(INITIAL_PRODUCT_FORM)
  const [formError, setFormError] = useState<string | null>(null)
  const [formFieldErrors, setFormFieldErrors] = useState<ApiErrorDetail[]>([])
  const [notice, setNotice] = useState<{
    tone: 'success' | 'error'
    message: string
    details?: ApiErrorDetail[]
  } | null>(null)
  const [isExporting, setIsExporting] = useState(false)
  const fileInputRef = useRef<HTMLInputElement | null>(null)

  const query = useQuery({
    queryKey: ['masterdata', 'products', { page, size, search, statusFilter }],
    queryFn: () =>
      masterdataApi.listProducts({
        page,
        size,
        search: search.trim() || undefined,
        isActive: statusFilter === '' ? undefined : statusFilter === 'ACTIVE',
      }),
    retry: false,
  })

  const categoriesQuery = useQuery({
    queryKey: ['masterdata', 'categories'],
    queryFn: masterdataApi.listCategories,
    enabled: drawerOpen,
    retry: false,
  })

  const uomsQuery = useQuery({
    queryKey: ['masterdata', 'uoms'],
    queryFn: masterdataApi.listUoms,
    enabled: drawerOpen,
    retry: false,
  })

  const taxesQuery = useQuery({
    queryKey: ['masterdata', 'taxes'],
    queryFn: masterdataApi.listTaxes,
    enabled: drawerOpen,
    retry: false,
  })

  const createMutation = useMutation({
    mutationFn: () =>
      masterdataApi.createProduct({
        sku: form.sku.trim().toUpperCase(),
        barcode: form.barcode.trim() || undefined,
        name: form.name.trim(),
        categoryId: form.categoryId,
        uomId: form.uomId,
        defaultTaxId: form.defaultTaxId || undefined,
        standardCost:
          canReadCost && form.standardCost.trim() !== ''
            ? Number(form.standardCost)
            : undefined,
        salePrice: Number(form.salePrice),
        minStockLevel:
          form.minStockLevel.trim() !== '' ? Number(form.minStockLevel) : undefined,
        imageUrl: form.imageUrl.trim() || undefined,
        isActive: form.isActive,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'products'] })
      setDrawerOpen(false)
      setForm(INITIAL_PRODUCT_FORM)
      setFormError(null)
      setFormFieldErrors([])
      setNotice({
        tone: 'success',
        message: tr(
          `Đã tạo sản phẩm ${created.sku} — ${created.name}.`,
          `Created product ${created.sku} — ${created.name}.`,
        ),
      })
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
      setFormFieldErrors(extractApiErrorDetails(err))
    },
  })

  const importMutation = useMutation({
    mutationFn: (file: File) => masterdataApi.importProductsExcel(file),
    onSuccess: (result) => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'products'] })
      setNotice({
        tone: 'success',
        message: tr(
          `Nhập Excel thành công: ${result.totalRows} dòng (${result.created} thêm mới, ${result.updated} cập nhật, ${result.skipped} bỏ qua).`,
          `Excel import complete: ${result.totalRows} row(s) (${result.created} created, ${result.updated} updated, ${result.skipped} skipped).`,
        ),
      })
    },
    onError: (err) => {
      setNotice({
        tone: 'error',
        message: extractApiErrorMessage(err).message,
        details: extractApiErrorDetails(err),
      })
    },
  })

  const handleExportExcel = async () => {
    setIsExporting(true)
    setNotice(null)
    try {
      const blob = await masterdataApi.exportProductsExcel()
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = 'products.xlsx'
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
      URL.revokeObjectURL(url)
    } catch (err) {
      const message = await extractBlobErrorMessage(err)
      setNotice({ tone: 'error', message })
    } finally {
      setIsExporting(false)
    }
  }

  const handleImportFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    setNotice(null)
    importMutation.mutate(file)
  }

  const openCreateDrawer = () => {
    setForm(INITIAL_PRODUCT_FORM)
    setFormError(null)
    setFormFieldErrors([])
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    setFormFieldErrors([])

    const sku = form.sku.trim().toUpperCase()
    if (!sku || !/^[A-Z0-9_-]+$/.test(sku)) {
      setFormError(
        tr(
          'Mã SKU chỉ được gồm chữ in hoa, số, dấu gạch ngang (-) hoặc gạch dưới (_).',
          'SKU must contain only uppercase letters, digits, hyphens, or underscores.',
        ),
      )
      return
    }
    if (!form.name.trim()) {
      setFormError(tr('Tên sản phẩm là bắt buộc.', 'Product name is required.'))
      return
    }
    if (!form.categoryId) {
      setFormError(tr('Vui lòng chọn danh mục.', 'Please select a category.'))
      return
    }
    if (!form.uomId) {
      setFormError(tr('Vui lòng chọn đơn vị tính.', 'Please select a unit of measure.'))
      return
    }
    const salePrice = Number(form.salePrice)
    if (form.salePrice.trim() === '' || Number.isNaN(salePrice) || salePrice < 0) {
      setFormError(tr('Giá bán phải là số >= 0.', 'Sale price must be a number >= 0.'))
      return
    }
    if (canReadCost && form.standardCost.trim() !== '') {
      const stdCost = Number(form.standardCost)
      if (Number.isNaN(stdCost) || stdCost < 0) {
        setFormError(tr('Giá vốn phải là số >= 0.', 'Standard cost must be a number >= 0.'))
        return
      }
    }
    if (form.minStockLevel.trim() !== '') {
      const minStock = Number(form.minStockLevel)
      if (Number.isNaN(minStock) || minStock < 0) {
        setFormError(tr('Tồn tối thiểu phải là số >= 0.', 'Min stock level must be a number >= 0.'))
        return
      }
    }

    createMutation.mutate()
  }

  const activeCategories = (categoriesQuery.data ?? []).filter((c) => c.isActive)
  const activeUoms = (uomsQuery.data ?? []).filter((u) => u.isActive)
  const activeTaxes = (taxesQuery.data ?? []).filter((t) => t.isActive)

  const items = query.data?.items ?? []
  const selectedIds = useMemo(
    () => Object.keys(rowSelection).filter((id) => rowSelection[id]),
    [rowSelection],
  )

  const bulkMutation = useMutation({
    mutationFn: ({ isActive, reason }: { isActive: boolean; reason?: string }) =>
      masterdataApi.bulkUpdateProductsStatus(selectedIds, isActive, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'products'] })
      setRowSelection({})
      setBulkMode(null)
    },
  })

  const columns = useMemo<ColumnDef<ProductDto>[]>(() => {
    const base: ColumnDef<ProductDto>[] = [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả sản phẩm', 'Select all products')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(`Chọn ${row.original.sku}`, `Select ${row.original.sku}`)}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'sku',
        header: 'SKU',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.sku}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'name',
        header: 'Product Name',
        cell: ({ row }) => (
          <span
            className="block max-w-[260px] truncate font-medium text-ink"
            title={row.original.name}
          >
            {row.original.name}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'categoryName',
        header: 'Category',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {translateCategoryName(row.original.categoryName, locale)}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'uomCode',
        header: 'UoM',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.uomCode}
          </span>
        ),
        meta: { minWidth: 70 },
      },
    ]

    if (canReadCost) {
      base.push({
        accessorKey: 'standardCost',
        header: 'Std. Cost',
        cell: ({ row }) => <CurrencyText value={row.original.standardCost} />,
        meta: { minWidth: 130, align: 'right' },
      })
    }

    base.push(
      {
        accessorKey: 'salePrice',
        header: 'Sale Price',
        cell: ({ row }) => <CurrencyText value={row.original.salePrice} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'minStockLevel',
        header: 'Min Stock',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">
            {row.original.minStockLevel}
          </span>
        ),
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'isActive',
        header: 'Status',
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 100 },
      },
    )

    return base
  }, [canReadCost, tr, locale])

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Danh sách sản phẩm', 'Products & SKUs')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Danh mục thiết bị công nghệ & văn phòng. Giá vốn tự ẩn với nhân viên kinh doanh.',
              'IT & office equipment catalog. Cost price is hidden for SALES role.',
            )}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="secondary"
            loading={isExporting}
            onClick={handleExportExcel}
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Xuất Excel', 'Export Excel')}
          </Button>
          <PermissionGate permission="masterdata:product:write">
            <input
              ref={fileInputRef}
              type="file"
              accept=".xlsx,.xls"
              onChange={handleImportFileChange}
              className="hidden"
              aria-label={tr('Chọn tệp Excel nhập sản phẩm', 'Choose Excel file to import products')}
            />
            <Button
              variant="secondary"
              loading={importMutation.isPending}
              onClick={() => fileInputRef.current?.click()}
            >
              <Upload className="h-3.5 w-3.5" strokeWidth={1.7} />
              {tr('Nhập Excel', 'Import Excel')}
            </Button>
            <Button variant="primary" onClick={openCreateDrawer}>
              <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
              {tr('Thêm sản phẩm', 'New Product')}
            </Button>
          </PermissionGate>
        </div>
      </div>

      {notice && (
        <div
          className={
            notice.tone === 'success'
              ? 'flex items-start justify-between gap-3 rounded-[4px] border border-status-success/40 bg-[#ecfdf5] px-3 py-2 text-[12.5px] text-status-success'
              : 'flex items-start justify-between gap-3 rounded-[4px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12.5px] text-status-danger'
          }
        >
          <div className="min-w-0 flex-1 space-y-1">
            <div className="flex items-center gap-2">
              {notice.tone === 'success' ? (
                <Check className="h-3.5 w-3.5 shrink-0" strokeWidth={2} />
              ) : (
                <AlertCircle className="h-3.5 w-3.5 shrink-0" strokeWidth={2} />
              )}
              <span className="font-medium">{notice.message}</span>
            </div>
            {notice.details && notice.details.length > 0 && (
              <ul className="max-h-40 list-disc space-y-0.5 overflow-y-auto pl-6 text-[11.5px]">
                {notice.details.map((d, idx) => (
                  <li key={`${d.field}-${idx}`}>
                    <span className="font-mono font-medium">{d.field}</span>: {d.message}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="shrink-0 rounded-[2px] p-0.5 hover:bg-black/5"
            aria-label={tr('Đóng thông báo', 'Dismiss notice')}
          >
            <X className="h-3.5 w-3.5" strokeWidth={1.8} />
          </button>
        </div>
      )}

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search
            className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted"
            strokeWidth={1.7}
          />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(0)
            }}
            placeholder={tr('Tìm mã SKU hoặc tên sản phẩm...', 'Search SKU or product name...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
          aria-label={tr('Lọc theo trạng thái', 'Filter by status')}
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="ACTIVE">{tr('Đang hoạt động', 'Active')}</option>
          <option value="INACTIVE">{tr('Ngừng hoạt động', 'Inactive')}</option>
        </select>

        {(search || statusFilter) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setStatusFilter('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedIds.length}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="masterdata:product:write">
            <Button
              size="xs"
              variant="secondary"
              onClick={() => setBulkMode('activate')}
            >
              <Check className="h-3 w-3" strokeWidth={1.8} />
              {tr('Kích hoạt', 'Activate')}
            </Button>
            <Button
              size="xs"
              variant="dangerOutline"
              onClick={() => setBulkMode('deactivate')}
            >
              <X className="h-3 w-3" strokeWidth={1.8} />
              {tr('Ngừng kinh doanh', 'Deactivate')}
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? {
                code: parsedError.code,
                message: parsedError.message,
                traceId: parsedError.traceId,
                onRetry: () => query.refetch(),
              }
            : null
        }
        emptyTitle={tr('Chưa có sản phẩm nào.', 'No products found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (nextPage) => {
            setPage(nextPage)
            setRowSelection({})
          },
          onPageSizeChange: (nextSize) => {
            setSize(nextSize)
            setPage(0)
            setRowSelection({})
          },
        }}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'activate'
            ? tr(`Kích hoạt ${selectedIds.length} sản phẩm?`, `Activate ${selectedIds.length} product(s)?`)
            : tr(`Ngừng kinh doanh ${selectedIds.length} sản phẩm?`, `Deactivate ${selectedIds.length} product(s)?`)
        }
        impactSummary={
          bulkMode === 'activate'
            ? tr(
                'Các sản phẩm đã chọn sẽ có thể chọn lại trên báo giá, đơn mua và đơn bán mới.',
                'Selected products will become selectable on new Quotations, POs, and SOs.',
              )
            : tr(
                'Các sản phẩm đã chọn sẽ được ẩn khỏi danh sách chọn khi lập chứng từ mới. Dữ liệu lịch sử vẫn giữ nguyên.',
                'Selected products will be hidden from new document pickers. Historical records remain untouched.',
              )
        }
        confirmLabel={bulkMode === 'activate' ? tr('Kích hoạt', 'Activate') : tr('Ngừng kinh doanh', 'Deactivate')}
        tone={bulkMode === 'deactivate' ? 'danger' : 'primary'}
        reasonOptional
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) =>
          bulkMutation.mutate({
            isActive: bulkMode === 'activate',
            reason,
          })
        }
      />

      <SlideOverDrawer
        open={drawerOpen}
        title={tr('Thêm sản phẩm mới', 'New Product')}
        subtitle={tr(
          'Khai báo mã SKU, danh mục, đơn vị tính, thuế và giá bán.',
          'Define SKU code, category, unit of measure, tax, and pricing.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button
              variant="secondary"
              disabled={createMutation.isPending}
              onClick={() => setDrawerOpen(false)}
            >
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              type="submit"
              form="create-product-form"
              variant="primary"
              loading={createMutation.isPending}
            >
              {tr('Tạo sản phẩm', 'Create Product')}
            </Button>
          </>
        }
      >
        <form id="create-product-form" onSubmit={handleSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              <p className="font-medium">{formError}</p>
              {formFieldErrors.length > 0 && (
                <ul className="mt-1 list-disc space-y-0.5 pl-4">
                  {formFieldErrors.map((d, idx) => (
                    <li key={`${d.field}-${idx}`}>
                      <span className="font-mono text-[11px]">{d.field}</span>: {d.message}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="prod-sku" className="block text-[12px] font-medium text-ink">
                SKU <span className="text-status-danger">*</span>
              </label>
              <input
                id="prod-sku"
                type="text"
                required
                maxLength={64}
                value={form.sku}
                onChange={(e) => setForm((p) => ({ ...p, sku: e.target.value.toUpperCase() }))}
                placeholder="LAP-DELL-5440"
                className={`${INPUT_CLS} font-mono uppercase`}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="prod-barcode" className="block text-[12px] font-medium text-ink">
                {tr('Mã vạch', 'Barcode')}
              </label>
              <input
                id="prod-barcode"
                type="text"
                maxLength={64}
                value={form.barcode}
                onChange={(e) => setForm((p) => ({ ...p, barcode: e.target.value }))}
                placeholder="8934567890123"
                className={`${INPUT_CLS} font-mono`}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="prod-name" className="block text-[12px] font-medium text-ink">
              {tr('Tên sản phẩm', 'Product Name')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="prod-name"
              type="text"
              required
              maxLength={255}
              value={form.name}
              onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
              placeholder={tr('Ví dụ: Laptop Dell Latitude 5440', 'e.g. Dell Latitude 5440 Laptop')}
              className={INPUT_CLS}
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="prod-category" className="block text-[12px] font-medium text-ink">
                {tr('Danh mục', 'Category')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="prod-category"
                required
                value={form.categoryId}
                onChange={(e) => setForm((p) => ({ ...p, categoryId: e.target.value }))}
                className={INPUT_CLS}
              >
                <option value="">{tr('— Chọn danh mục —', '— Select category —')}</option>
                {activeCategories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {translateCategoryName(c.name, locale)} ({c.code})
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="prod-uom" className="block text-[12px] font-medium text-ink">
                {tr('Đơn vị tính', 'Unit of Measure')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="prod-uom"
                required
                value={form.uomId}
                onChange={(e) => setForm((p) => ({ ...p, uomId: e.target.value }))}
                className={INPUT_CLS}
              >
                <option value="">{tr('— Chọn đơn vị tính —', '— Select UoM —')}</option>
                {activeUoms.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.code} — {u.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="prod-tax" className="block text-[12px] font-medium text-ink">
              {tr('Thuế suất mặc định', 'Default Tax')}
            </label>
            <select
              id="prod-tax"
              value={form.defaultTaxId}
              onChange={(e) => setForm((p) => ({ ...p, defaultTaxId: e.target.value }))}
              className={INPUT_CLS}
            >
              <option value="">{tr('— Không áp dụng —', '— None —')}</option>
              {activeTaxes.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.code} — {t.name} ({t.rate ?? 0}%)
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            {canReadCost && (
              <div className="space-y-1.5">
                <label htmlFor="prod-cost" className="block text-[12px] font-medium text-ink">
                  {tr('Giá vốn', 'Std. Cost')}
                </label>
                <input
                  id="prod-cost"
                  type="number"
                  min={0}
                  step="any"
                  value={form.standardCost}
                  onChange={(e) => setForm((p) => ({ ...p, standardCost: e.target.value }))}
                  className={`${INPUT_CLS} tabular-nums`}
                />
              </div>
            )}

            <div className="space-y-1.5">
              <label htmlFor="prod-price" className="block text-[12px] font-medium text-ink">
                {tr('Giá bán', 'Sale Price')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="prod-price"
                type="number"
                required
                min={0}
                step="any"
                value={form.salePrice}
                onChange={(e) => setForm((p) => ({ ...p, salePrice: e.target.value }))}
                className={`${INPUT_CLS} tabular-nums`}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="prod-minstock" className="block text-[12px] font-medium text-ink">
                {tr('Tồn tối thiểu', 'Min Stock')}
              </label>
              <input
                id="prod-minstock"
                type="number"
                min={0}
                step="any"
                value={form.minStockLevel}
                onChange={(e) => setForm((p) => ({ ...p, minStockLevel: e.target.value }))}
                className={`${INPUT_CLS} tabular-nums`}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="prod-image" className="block text-[12px] font-medium text-ink">
              {tr('URL hình ảnh', 'Image URL')}
            </label>
            <input
              id="prod-image"
              type="url"
              maxLength={512}
              value={form.imageUrl}
              onChange={(e) => setForm((p) => ({ ...p, imageUrl: e.target.value }))}
              placeholder="https://..."
              className={INPUT_CLS}
            />
          </div>

          <label className="flex cursor-pointer items-center gap-2 text-[12.5px] text-ink">
            <input
              type="checkbox"
              checked={form.isActive}
              onChange={(e) => setForm((p) => ({ ...p, isActive: e.target.checked }))}
              className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
            />
            <span>{tr('Đang kinh doanh', 'Active')}</span>
          </label>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
