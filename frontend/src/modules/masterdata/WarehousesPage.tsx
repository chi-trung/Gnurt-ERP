import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import type { ColumnDef } from '@tanstack/react-table'
import { Check, Plus, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type WarehouseDto } from '@/api/masterdataApi'
import type { ApiErrorDetail, ApiErrorResponse } from '@/api/types'
import {
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateBranchName, translateWarehouseName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

interface CreateWarehouseFormState {
  branchId: string
  code: string
  name: string
  address: string
  isActive: boolean
}

const INITIAL_WAREHOUSE_FORM: CreateWarehouseFormState = {
  branchId: '',
  code: '',
  name: '',
  address: '',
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

export function WarehousesPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [form, setForm] = useState<CreateWarehouseFormState>(INITIAL_WAREHOUSE_FORM)
  const [formError, setFormError] = useState<string | null>(null)
  const [formFieldErrors, setFormFieldErrors] = useState<ApiErrorDetail[]>([])
  const [successMessage, setSuccessMessage] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['masterdata', 'warehouses'],
    queryFn: masterdataApi.listWarehouses,
    retry: false,
  })

  const branchesQuery = useQuery({
    queryKey: ['masterdata', 'branches'],
    queryFn: masterdataApi.listBranches,
    enabled: drawerOpen,
    retry: false,
  })

  const createMutation = useMutation({
    mutationFn: () =>
      masterdataApi.createWarehouse({
        branchId: form.branchId,
        code: form.code.trim().toUpperCase(),
        name: form.name.trim(),
        address: form.address.trim() || undefined,
        isActive: form.isActive,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'warehouses'] })
      setDrawerOpen(false)
      setForm(INITIAL_WAREHOUSE_FORM)
      setFormError(null)
      setFormFieldErrors([])
      setSuccessMessage(
        tr(`Đã tạo kho hàng ${created.code} — ${created.name}.`, `Created warehouse ${created.code} — ${created.name}.`),
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
      setFormFieldErrors(extractApiErrorDetails(err))
    },
  })

  const openCreateDrawer = () => {
    setForm(INITIAL_WAREHOUSE_FORM)
    setFormError(null)
    setFormFieldErrors([])
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    setFormFieldErrors([])

    if (!form.branchId) {
      setFormError(tr('Vui lòng chọn chi nhánh.', 'Please select a branch.'))
      return
    }
    const code = form.code.trim().toUpperCase()
    if (!code || !/^[A-Z0-9_-]+$/.test(code)) {
      setFormError(
        tr(
          'Mã kho chỉ được gồm chữ in hoa, số, dấu gạch ngang (-) hoặc gạch dưới (_).',
          'Warehouse code must contain only uppercase letters, digits, hyphens, or underscores.',
        ),
      )
      return
    }
    if (!form.name.trim()) {
      setFormError(tr('Tên kho hàng là bắt buộc.', 'Warehouse name is required.'))
      return
    }

    createMutation.mutate()
  }

  const activeBranches = (branchesQuery.data ?? []).filter((b) => b.isActive)

  const columns = useMemo<ColumnDef<WarehouseDto>[]>(
    () => [
      {
        accessorKey: 'code',
        header: 'Code',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'name',
        header: 'Warehouse Name',
        cell: ({ row }) => (
          <span className="font-medium text-ink">
            {translateWarehouseName(row.original.code, row.original.name, locale)}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'branchCode',
        header: 'Branch',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {translateBranchName(row.original.branchCode, row.original.branchCode, locale)}
          </span>
        ),
        meta: { minWidth: 100 },
      },
      {
        accessorKey: 'address',
        header: 'Address',
        cell: ({ row }) => (
          <span className="block max-w-[300px] truncate text-ink-secondary">
            {row.original.address ?? '—'}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'isActive',
        header: 'Status',
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 100 },
      },
    ],
    [locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Danh sách kho hàng', 'Warehouses')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Hệ thống kho thuộc các chi nhánh TP.HCM và Hà Nội.', 'Multi-branch storage locations across HCMC and Hanoi.')}
          </p>
        </div>

        <PermissionGate permission="masterdata:warehouse:manage">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm kho hàng', 'New Warehouse')}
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

      <DataTable
        data={query.data ?? []}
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
        emptyTitle={tr('Chưa có kho hàng nào.', 'No warehouses loaded.')}
      />

      <SlideOverDrawer
        open={drawerOpen}
        title={tr('Thêm kho hàng mới', 'New Warehouse')}
        subtitle={tr(
          'Tạo địa điểm lưu trữ mới gắn với một chi nhánh.',
          'Create a new storage location assigned to a branch.',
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
              form="create-warehouse-form"
              variant="primary"
              loading={createMutation.isPending}
            >
              {tr('Tạo kho hàng', 'Create Warehouse')}
            </Button>
          </>
        }
      >
        <form id="create-warehouse-form" onSubmit={handleSubmit} className="space-y-4">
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

          <div className="space-y-1.5">
            <label htmlFor="wh-branch" className="block text-[12px] font-medium text-ink">
              {tr('Chi nhánh', 'Branch')} <span className="text-status-danger">*</span>
            </label>
            <select
              id="wh-branch"
              required
              value={form.branchId}
              onChange={(e) => setForm((p) => ({ ...p, branchId: e.target.value }))}
              className={INPUT_CLS}
            >
              <option value="">{tr('— Chọn chi nhánh —', '— Select branch —')}</option>
              {activeBranches.map((b) => (
                <option key={b.id} value={b.id}>
                  {translateBranchName(b.code, b.name, locale)} ({b.code})
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="wh-code" className="block text-[12px] font-medium text-ink">
              {tr('Mã kho', 'Warehouse Code')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="wh-code"
              type="text"
              required
              maxLength={32}
              value={form.code}
              onChange={(e) => setForm((p) => ({ ...p, code: e.target.value.toUpperCase() }))}
              placeholder="WH-HCM-03"
              className={`${INPUT_CLS} font-mono uppercase`}
            />
          </div>

          <div className="space-y-1.5">
            <label htmlFor="wh-name" className="block text-[12px] font-medium text-ink">
              {tr('Tên kho hàng', 'Warehouse Name')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="wh-name"
              type="text"
              required
              maxLength={128}
              value={form.name}
              onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
              placeholder={tr('Ví dụ: Kho Bình Dương', 'e.g. Binh Duong Warehouse')}
              className={INPUT_CLS}
            />
          </div>

          <div className="space-y-1.5">
            <label htmlFor="wh-address" className="block text-[12px] font-medium text-ink">
              {tr('Địa chỉ', 'Address')}
            </label>
            <input
              id="wh-address"
              type="text"
              maxLength={255}
              value={form.address}
              onChange={(e) => setForm((p) => ({ ...p, address: e.target.value }))}
              placeholder={tr('Số nhà, đường, quận/huyện, tỉnh/thành', 'Street, district, city')}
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
            <span>{tr('Đang hoạt động', 'Active')}</span>
          </label>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
