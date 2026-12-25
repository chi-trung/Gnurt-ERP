import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, Download, Plus, RotateCcw, Search, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type PartnerDto } from '@/api/masterdataApi'
import type { ApiErrorDetail, ApiErrorResponse } from '@/api/types'
import {
  BulkActionBar,
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

type PartnerTab = 'CUSTOMERS' | 'SUPPLIERS'

interface CreatePartnerFormState {
  code: string
  name: string
  taxCode: string
  email: string
  phone: string
  address: string
  paymentTermsDays: string
  creditLimit: string
  isActive: boolean
}

const INITIAL_PARTNER_FORM: CreatePartnerFormState = {
  code: '',
  name: '',
  taxCode: '',
  email: '',
  phone: '',
  address: '',
  paymentTermsDays: '30',
  creditLimit: '0',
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

function escapeCsvCell(value: string | number | boolean | null | undefined): string {
  const str = value == null ? '' : String(value)
  if (/[",\r\n]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`
  }
  return str
}

export function PartnersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<PartnerTab>('CUSTOMERS')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [form, setForm] = useState<CreatePartnerFormState>(INITIAL_PARTNER_FORM)
  const [formError, setFormError] = useState<string | null>(null)
  const [formFieldErrors, setFormFieldErrors] = useState<ApiErrorDetail[]>([])
  const [successMessage, setSuccessMessage] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['masterdata', 'partners', tab, { page, size, search }],
    queryFn: () =>
      tab === 'CUSTOMERS'
        ? masterdataApi.listCustomers({
            page,
            size,
            search: search.trim() || undefined,
          })
        : masterdataApi.listSuppliers({
            page,
            size,
            search: search.trim() || undefined,
          }),
    retry: false,
  })

  const createMutation = useMutation({
    mutationFn: () => {
      const common = {
        code: form.code.trim().toUpperCase(),
        name: form.name.trim(),
        taxCode: form.taxCode.trim() || undefined,
        email: form.email.trim() || undefined,
        phone: form.phone.trim() || undefined,
        address: form.address.trim() || undefined,
        paymentTermsDays:
          form.paymentTermsDays.trim() !== '' ? Number(form.paymentTermsDays) : undefined,
        isActive: form.isActive,
      }
      if (tab === 'CUSTOMERS') {
        return masterdataApi.createCustomer({
          ...common,
          creditLimit:
            form.creditLimit.trim() !== '' ? Number(form.creditLimit) : undefined,
        })
      }
      return masterdataApi.createSupplier(common)
    },
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'partners', tab] })
      setDrawerOpen(false)
      setForm(INITIAL_PARTNER_FORM)
      setFormError(null)
      setFormFieldErrors([])
      setSuccessMessage(
        tab === 'CUSTOMERS'
          ? tr(`Đã tạo khách hàng ${created.code}.`, `Created customer ${created.code}.`)
          : tr(`Đã tạo nhà cung cấp ${created.code}.`, `Created supplier ${created.code}.`),
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
      setFormFieldErrors(extractApiErrorDetails(err))
    },
  })

  const openCreateDrawer = () => {
    setForm(INITIAL_PARTNER_FORM)
    setFormError(null)
    setFormFieldErrors([])
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    setFormFieldErrors([])

    const code = form.code.trim().toUpperCase()
    if (!code || !/^[A-Z0-9_-]+$/.test(code)) {
      setFormError(
        tr(
          'Mã đối tác chỉ được gồm chữ in hoa, số, dấu gạch ngang (-) hoặc gạch dưới (_).',
          'Code must contain only uppercase letters, digits, hyphens, or underscores.',
        ),
      )
      return
    }
    if (!form.name.trim()) {
      setFormError(
        tab === 'CUSTOMERS'
          ? tr('Tên khách hàng là bắt buộc.', 'Customer name is required.')
          : tr('Tên nhà cung cấp là bắt buộc.', 'Supplier name is required.'),
      )
      return
    }
    if (form.email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      setFormError(tr('Địa chỉ email không hợp lệ.', 'Email must be a valid address.'))
      return
    }
    if (form.paymentTermsDays.trim() !== '') {
      const days = Number(form.paymentTermsDays)
      if (!Number.isInteger(days) || days < 0 || days > 365) {
        setFormError(
          tr(
            'Điều khoản thanh toán phải là số nguyên từ 0 đến 365 ngày.',
            'Payment terms must be an integer between 0 and 365 days.',
          ),
        )
        return
      }
    }
    if (tab === 'CUSTOMERS' && form.creditLimit.trim() !== '') {
      const limit = Number(form.creditLimit)
      if (Number.isNaN(limit) || limit < 0) {
        setFormError(tr('Hạn mức công nợ phải >= 0.', 'Credit limit must be >= 0.'))
        return
      }
    }

    createMutation.mutate()
  }

  const handleExportSelectedCsv = () => {
    const items = query.data?.items ?? []
    const selectedRows = items.filter((item) => Boolean(rowSelection[item.id]))
    if (selectedRows.length === 0) return

    const headers =
      tab === 'CUSTOMERS'
        ? [
            tr('Mã', 'Code'),
            tr('Tên khách hàng', 'Customer Name'),
            tr('Mã số thuế', 'Tax Code'),
            'Email',
            tr('Số điện thoại', 'Phone'),
            tr('Địa chỉ', 'Address'),
            tr('Số ngày công nợ', 'Payment Terms (Days)'),
            tr('Hạn mức công nợ', 'Credit Limit'),
            tr('Trạng thái', 'Status'),
          ]
        : [
            tr('Mã', 'Code'),
            tr('Tên nhà cung cấp', 'Supplier Name'),
            tr('Mã số thuế', 'Tax Code'),
            'Email',
            tr('Số điện thoại', 'Phone'),
            tr('Địa chỉ', 'Address'),
            tr('Số ngày công nợ', 'Payment Terms (Days)'),
            tr('Trạng thái', 'Status'),
          ]

    const lines = [headers.map(escapeCsvCell).join(',')]
    for (const row of selectedRows) {
      const base = [
        row.code,
        row.name,
        row.taxCode ?? '',
        row.email ?? '',
        row.phone ?? '',
        row.address ?? '',
        row.paymentTermsDays,
      ]
      if (tab === 'CUSTOMERS') {
        base.push(row.creditLimit ?? 0)
      }
      base.push(row.isActive ? tr('Đang hoạt động', 'Active') : tr('Ngừng hoạt động', 'Inactive'))
      lines.push(base.map(escapeCsvCell).join(','))
    }

    const csvContent = `\uFEFF${lines.join('\r\n')}`
    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = tab === 'CUSTOMERS' ? 'customers-selected.csv' : 'suppliers-selected.csv'
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
  }

  const columns = useMemo<ColumnDef<PartnerDto>[]>(() => {
    const cols: ColumnDef<PartnerDto>[] = [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả đối tác', 'Select all partners')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(`Chọn ${row.original.code}`, `Select ${row.original.code}`)}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'code',
        header: 'Code',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'name',
        header: tab === 'CUSTOMERS' ? 'Customer Name' : 'Supplier Name',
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
        accessorKey: 'email',
        header: 'Email',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.email ?? '—'}
          </span>
        ),
        meta: { minWidth: 180 },
      },
      {
        accessorKey: 'paymentTermsDays',
        header: 'Terms',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">
            {tr(`${row.original.paymentTermsDays} ngày`, `Net ${row.original.paymentTermsDays}`)}
          </span>
        ),
        meta: { minWidth: 90 },
      },
    ]

    if (tab === 'CUSTOMERS') {
      cols.push({
        accessorKey: 'creditLimit',
        header: 'Credit Limit',
        cell: ({ row }) => <CurrencyText value={row.original.creditLimit} />,
        meta: { minWidth: 140, align: 'right' },
      })
    }

    cols.push({
      accessorKey: 'isActive',
      header: 'Status',
      cell: ({ row }) => (
        <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
      ),
      meta: { minWidth: 100 },
    })

    return cols
  }, [tab, tr])

  const selectedCount = Object.values(rowSelection).filter(Boolean).length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Khách hàng & nhà cung cấp', 'Customers & Suppliers')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Quản lý đối tác kinh doanh, điều khoản thanh toán và hạn mức công nợ.',
              'Manage B2B trading partners, payment terms, and customer credit limits.',
            )}
          </p>
        </div>

        <PermissionGate permission="masterdata:partner:write">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tab === 'CUSTOMERS'
              ? tr('Thêm khách hàng', 'New Customer')
              : tr('Thêm nhà cung cấp', 'New Supplier')}
          </Button>
        </PermissionGate>
      </div>

      {successMessage && (
        <div className="flex items-center justify-between gap-3 rounded-[4px] border border-status-success/40 bg-[#ecfdf5] px-3 py-2 text-[12.5px] text-status-success">
          <div className="flex items-center gap-2">
            <Check className="h-3.5 w-3.5 shrink-0" strokeWidth={2} />
            <span>{successMessage}</span>
          </div>
          <button
            type="button"
            onClick={() => setSuccessMessage(null)}
            className="rounded-[2px] p-0.5 hover:bg-status-success/10"
            aria-label={tr('Đóng thông báo', 'Dismiss notice')}
          >
            <X className="h-3.5 w-3.5" strokeWidth={1.8} />
          </button>
        </div>
      )}

      {/* Tabs */}
      <div className="flex items-center gap-1 border-b border-border">
        {(['CUSTOMERS', 'SUPPLIERS'] as PartnerTab[]).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => {
              setTab(t)
              setPage(0)
              setRowSelection({})
            }}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium transition-colors',
              tab === t
                ? 'border-brand text-brand'
                : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {t === 'CUSTOMERS'
              ? tr('Khách hàng (Phải thu)', 'Customers (AR)')
              : tr('Nhà cung cấp (Phải trả)', 'Suppliers (AP)')}
          </button>
        ))}
      </div>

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
            placeholder={
              tab === 'CUSTOMERS'
                ? tr('Tìm kiếm khách hàng...', 'Search customers...')
                : tr('Tìm kiếm nhà cung cấp...', 'Search suppliers...')
            }
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        {search && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedCount}
        onClear={() => setRowSelection({})}
        actions={
          <Button size="xs" variant="secondary" onClick={handleExportSelectedCsv}>
            <Download className="h-3 w-3" strokeWidth={1.7} />
            {tr('Xuất mục đã chọn', 'Export Selected')}
          </Button>
        }
      />

      <DataTable
        data={query.data?.items ?? []}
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
        emptyTitle={
          tab === 'CUSTOMERS'
            ? tr('Chưa có khách hàng nào.', 'No customers found.')
            : tr('Chưa có nhà cung cấp nào.', 'No suppliers found.')
        }
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (p) => {
            setPage(p)
            setRowSelection({})
          },
          onPageSizeChange: (s) => {
            setSize(s)
            setPage(0)
            setRowSelection({})
          },
        }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        title={
          tab === 'CUSTOMERS'
            ? tr('Thêm khách hàng mới', 'New Customer')
            : tr('Thêm nhà cung cấp mới', 'New Supplier')
        }
        subtitle={
          tab === 'CUSTOMERS'
            ? tr(
                'Khai báo thông tin khách hàng, điều khoản thanh toán và hạn mức công nợ.',
                'Enter customer profile, payment terms, and credit limit.',
              )
            : tr(
                'Khai báo thông tin nhà cung cấp và điều khoản thanh toán.',
                'Enter supplier profile and payment terms.',
              )
        }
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
              form="create-partner-form"
              variant="primary"
              loading={createMutation.isPending}
            >
              {tab === 'CUSTOMERS'
                ? tr('Tạo khách hàng', 'Create Customer')
                : tr('Tạo nhà cung cấp', 'Create Supplier')}
            </Button>
          </>
        }
      >
        <form id="create-partner-form" onSubmit={handleSubmit} className="space-y-4">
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
              <label htmlFor="partner-code" className="block text-[12px] font-medium text-ink">
                {tr('Mã đối tác', 'Code')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="partner-code"
                type="text"
                required
                maxLength={32}
                value={form.code}
                onChange={(e) => setForm((p) => ({ ...p, code: e.target.value.toUpperCase() }))}
                placeholder={tab === 'CUSTOMERS' ? 'CUST-001' : 'SUP-001'}
                className={`${INPUT_CLS} font-mono uppercase`}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="partner-tax" className="block text-[12px] font-medium text-ink">
                {tr('Mã số thuế', 'Tax Code')}
              </label>
              <input
                id="partner-tax"
                type="text"
                maxLength={64}
                value={form.taxCode}
                onChange={(e) => setForm((p) => ({ ...p, taxCode: e.target.value }))}
                placeholder="0312345678"
                className={`${INPUT_CLS} font-mono`}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="partner-name" className="block text-[12px] font-medium text-ink">
              {tab === 'CUSTOMERS'
                ? tr('Tên khách hàng', 'Customer Name')
                : tr('Tên nhà cung cấp', 'Supplier Name')}{' '}
              <span className="text-status-danger">*</span>
            </label>
            <input
              id="partner-name"
              type="text"
              required
              maxLength={255}
              value={form.name}
              onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
              placeholder={
                tab === 'CUSTOMERS'
                  ? tr('Công ty TNHH ABC', 'ABC Co., Ltd')
                  : tr('Công ty Phân phối XYZ', 'XYZ Distribution Corp')
              }
              className={INPUT_CLS}
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="partner-email" className="block text-[12px] font-medium text-ink">
                Email
              </label>
              <input
                id="partner-email"
                type="email"
                value={form.email}
                onChange={(e) => setForm((p) => ({ ...p, email: e.target.value }))}
                placeholder="contact@company.vn"
                className={INPUT_CLS}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="partner-phone" className="block text-[12px] font-medium text-ink">
                {tr('Số điện thoại', 'Phone')}
              </label>
              <input
                id="partner-phone"
                type="text"
                maxLength={32}
                value={form.phone}
                onChange={(e) => setForm((p) => ({ ...p, phone: e.target.value }))}
                placeholder="02838123456"
                className={INPUT_CLS}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="partner-address" className="block text-[12px] font-medium text-ink">
              {tr('Địa chỉ', 'Address')}
            </label>
            <input
              id="partner-address"
              type="text"
              maxLength={255}
              value={form.address}
              onChange={(e) => setForm((p) => ({ ...p, address: e.target.value }))}
              placeholder={tr('Số nhà, đường, quận/huyện, tỉnh/thành', 'Street, district, city')}
              className={INPUT_CLS}
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="partner-terms" className="block text-[12px] font-medium text-ink">
                {tr('Điều khoản thanh toán (ngày)', 'Payment Terms (Days)')}
              </label>
              <input
                id="partner-terms"
                type="number"
                min={0}
                max={365}
                step={1}
                value={form.paymentTermsDays}
                onChange={(e) => setForm((p) => ({ ...p, paymentTermsDays: e.target.value }))}
                className={`${INPUT_CLS} tabular-nums`}
              />
            </div>

            {tab === 'CUSTOMERS' && (
              <div className="space-y-1.5">
                <label htmlFor="partner-credit" className="block text-[12px] font-medium text-ink">
                  {tr('Hạn mức công nợ', 'Credit Limit')}
                </label>
                <input
                  id="partner-credit"
                  type="number"
                  min={0}
                  step="any"
                  value={form.creditLimit}
                  onChange={(e) => setForm((p) => ({ ...p, creditLimit: e.target.value }))}
                  className={`${INPUT_CLS} tabular-nums`}
                />
              </div>
            )}
          </div>

          <label className="flex cursor-pointer items-center gap-2 text-[12.5px] text-ink">
            <input
              type="checkbox"
              checked={form.isActive}
              onChange={(e) => setForm((p) => ({ ...p, isActive: e.target.checked }))}
              className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
            />
            <span>{tr('Đang hoạt động', 'Active')}</span>
          </label>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
