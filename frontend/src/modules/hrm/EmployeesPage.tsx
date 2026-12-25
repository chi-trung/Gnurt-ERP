import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import type { ColumnDef } from '@tanstack/react-table'
import { Check, Plus, RotateCcw, Search, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { hrmApi, type EmployeeDto } from '@/api/hrmApi'
import { masterdataApi } from '@/api/masterdataApi'
import type { ApiErrorDetail, ApiErrorResponse } from '@/api/types'
import {
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateBranchName, translatePosition } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

interface CreateEmployeeFormState {
  employeeCode: string
  fullName: string
  email: string
  phone: string
  branchId: string
  departmentId: string
  positionTitle: string
  hireDate: string
  baseSalary: string
  status: 'ACTIVE' | 'INACTIVE' | 'TERMINATED'
}

const INITIAL_EMPLOYEE_FORM: CreateEmployeeFormState = {
  employeeCode: '',
  fullName: '',
  email: '',
  phone: '',
  branchId: '',
  departmentId: '',
  positionTitle: '',
  hireDate: '',
  baseSalary: '',
  status: 'ACTIVE',
}

const INPUT_CLS =
  'h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none'

function extractApiErrorDetails(error: unknown): ApiErrorDetail[] {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    return error.response?.data?.error?.details ?? []
  }
  return []
}

export function EmployeesPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [form, setForm] = useState<CreateEmployeeFormState>(INITIAL_EMPLOYEE_FORM)
  const [formError, setFormError] = useState<string | null>(null)
  const [formFieldErrors, setFormFieldErrors] = useState<ApiErrorDetail[]>([])
  const [successMessage, setSuccessMessage] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['hrm', 'employees', { page, size, search }],
    queryFn: () => hrmApi.listEmployees({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

  const branchesQuery = useQuery({
    queryKey: ['masterdata', 'branches'],
    queryFn: masterdataApi.listBranches,
    enabled: drawerOpen,
    retry: false,
  })

  const departmentsQuery = useQuery({
    queryKey: ['masterdata', 'departments'],
    queryFn: masterdataApi.listDepartments,
    enabled: drawerOpen,
    retry: false,
  })

  const createMutation = useMutation({
    mutationFn: () =>
      hrmApi.createEmployee({
        employeeCode: form.employeeCode.trim().toUpperCase(),
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phone: form.phone.trim() || undefined,
        branchId: form.branchId || undefined,
        departmentId: form.departmentId || undefined,
        positionTitle: form.positionTitle.trim() || undefined,
        hireDate: form.hireDate || undefined,
        baseSalary: Number(form.baseSalary),
        status: form.status,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['hrm', 'employees'] })
      setDrawerOpen(false)
      setForm(INITIAL_EMPLOYEE_FORM)
      setFormError(null)
      setFormFieldErrors([])
      setSuccessMessage(
        tr(
          `Đã tạo nhân viên ${created.employeeCode} — ${created.fullName}.`,
          `Created employee ${created.employeeCode} — ${created.fullName}.`,
        ),
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
      setFormFieldErrors(extractApiErrorDetails(err))
    },
  })

  const openCreateDrawer = () => {
    setForm(INITIAL_EMPLOYEE_FORM)
    setFormError(null)
    setFormFieldErrors([])
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    setFormFieldErrors([])

    const code = form.employeeCode.trim().toUpperCase()
    if (!code || !/^[A-Z0-9_-]+$/.test(code)) {
      setFormError(
        tr(
          'Mã nhân viên chỉ được gồm chữ in hoa, số, dấu gạch ngang (-) hoặc gạch dưới (_).',
          'Employee code must contain only uppercase letters, digits, hyphens, or underscores.',
        ),
      )
      return
    }
    if (!form.fullName.trim()) {
      setFormError(tr('Họ và tên là bắt buộc.', 'Full name is required.'))
      return
    }
    if (!form.email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      setFormError(tr('Vui lòng nhập địa chỉ email hợp lệ.', 'Please enter a valid email address.'))
      return
    }
    const salary = Number(form.baseSalary)
    if (form.baseSalary.trim() === '' || Number.isNaN(salary) || salary < 0) {
      setFormError(tr('Lương cơ bản phải là số >= 0.', 'Base salary must be a number >= 0.'))
      return
    }

    createMutation.mutate()
  }

  const activeBranches = (branchesQuery.data ?? []).filter((b) => b.isActive)
  const filteredDepartments = (departmentsQuery.data ?? []).filter(
    (d) => d.isActive && (!form.branchId || !d.branchId || d.branchId === form.branchId),
  )

  const columns = useMemo<ColumnDef<EmployeeDto>[]>(
    () => [
      { accessorKey: 'employeeCode', header: 'Code', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.employeeCode}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'fullName', header: 'Full Name', cell: ({ row }) => <span className="font-medium text-ink">{row.original.fullName}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'departmentName', header: 'Department', cell: ({ row }) => <span className="text-ink-secondary">{row.original.departmentName}</span>, meta: { minWidth: 140 } },
      { accessorKey: 'positionTitle', header: 'Position', cell: ({ row }) => <span className="text-ink-secondary">{translatePosition(row.original.positionTitle, locale)}</span>, meta: { minWidth: 150 } },
      { accessorKey: 'branchCode', header: 'Branch', cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.branchCode}</span>, meta: { minWidth: 96 } },
      { accessorKey: 'baseSalary', header: 'Base Salary', cell: ({ row }) => <CurrencyText value={row.original.baseSalary} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 100 } },
    ],
    [locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Danh sách nhân viên', 'Employees')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Nhân sự Công ty TNHH Phân phối Gnurt tại TP.HCM và Hà Nội.',
              'Directory of Gnurt Distribution staff across HCM and Hanoi branches.',
            )}
          </p>
        </div>
        <PermissionGate permission="hrm:employee:write">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm nhân viên', 'New Employee')}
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

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input type="text" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder={tr('Tìm mã hoặc tên nhân viên...', 'Search employee code or name...')} className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none" />
        </div>
        {search && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />{tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có nhân viên nào.', 'No employees loaded.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        title={tr('Thêm nhân viên mới', 'New Employee')}
        subtitle={tr(
          'Tạo hồ sơ nhân sự, phân công chi nhánh, phòng ban và lương cơ bản.',
          'Create an employee record with branch, department, and base salary.',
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
              form="create-employee-form"
              variant="primary"
              loading={createMutation.isPending}
            >
              {tr('Tạo nhân viên', 'Create Employee')}
            </Button>
          </>
        }
      >
        <form id="create-employee-form" onSubmit={handleSubmit} className="space-y-4">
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
              <label htmlFor="emp-code" className="block text-[12px] font-medium text-ink">
                {tr('Mã nhân viên', 'Employee Code')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="emp-code"
                type="text"
                required
                maxLength={32}
                value={form.employeeCode}
                onChange={(e) =>
                  setForm((p) => ({ ...p, employeeCode: e.target.value.toUpperCase() }))
                }
                placeholder="EMP-010"
                className={`${INPUT_CLS} font-mono uppercase`}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="emp-status" className="block text-[12px] font-medium text-ink">
                {tr('Trạng thái', 'Status')}
              </label>
              <select
                id="emp-status"
                value={form.status}
                onChange={(e) =>
                  setForm((p) => ({
                    ...p,
                    status: e.target.value as 'ACTIVE' | 'INACTIVE' | 'TERMINATED',
                  }))
                }
                className={INPUT_CLS}
              >
                <option value="ACTIVE">{tr('Đang làm việc', 'Active')}</option>
                <option value="INACTIVE">{tr('Tạm nghỉ', 'Inactive')}</option>
                <option value="TERMINATED">{tr('Đã nghỉ việc', 'Terminated')}</option>
              </select>
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="emp-fullname" className="block text-[12px] font-medium text-ink">
              {tr('Họ và tên', 'Full Name')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="emp-fullname"
              type="text"
              required
              maxLength={128}
              value={form.fullName}
              onChange={(e) => setForm((p) => ({ ...p, fullName: e.target.value }))}
              placeholder={tr('Ví dụ: Trần Minh Quân', 'e.g. Tran Minh Quan')}
              className={INPUT_CLS}
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="emp-email" className="block text-[12px] font-medium text-ink">
                Email <span className="text-status-danger">*</span>
              </label>
              <input
                id="emp-email"
                type="email"
                required
                value={form.email}
                onChange={(e) => setForm((p) => ({ ...p, email: e.target.value }))}
                placeholder="name@gnurt.vn"
                className={INPUT_CLS}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="emp-phone" className="block text-[12px] font-medium text-ink">
                {tr('Số điện thoại', 'Phone')}
              </label>
              <input
                id="emp-phone"
                type="text"
                maxLength={32}
                value={form.phone}
                onChange={(e) => setForm((p) => ({ ...p, phone: e.target.value }))}
                placeholder="0901234567"
                className={INPUT_CLS}
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="emp-branch" className="block text-[12px] font-medium text-ink">
                {tr('Chi nhánh', 'Branch')}
              </label>
              <select
                id="emp-branch"
                value={form.branchId}
                onChange={(e) =>
                  setForm((p) => ({ ...p, branchId: e.target.value, departmentId: '' }))
                }
                className={INPUT_CLS}
              >
                <option value="">{tr('— Chưa gán —', '— Unassigned —')}</option>
                {activeBranches.map((b) => (
                  <option key={b.id} value={b.id}>
                    {translateBranchName(b.code, b.name, locale)} ({b.code})
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="emp-department" className="block text-[12px] font-medium text-ink">
                {tr('Phòng ban', 'Department')}
              </label>
              <select
                id="emp-department"
                value={form.departmentId}
                onChange={(e) => setForm((p) => ({ ...p, departmentId: e.target.value }))}
                className={INPUT_CLS}
              >
                <option value="">{tr('— Chưa gán —', '— Unassigned —')}</option>
                {filteredDepartments.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.name} ({d.code})
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="emp-position" className="block text-[12px] font-medium text-ink">
                {tr('Chức danh', 'Position')}
              </label>
              <input
                id="emp-position"
                type="text"
                maxLength={128}
                value={form.positionTitle}
                onChange={(e) => setForm((p) => ({ ...p, positionTitle: e.target.value }))}
                placeholder={tr('Ví dụ: Nhân viên kinh doanh', 'e.g. Sales Executive')}
                className={INPUT_CLS}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="emp-hiredate" className="block text-[12px] font-medium text-ink">
                {tr('Ngày vào làm', 'Hire Date')}
              </label>
              <input
                id="emp-hiredate"
                type="date"
                value={form.hireDate}
                onChange={(e) => setForm((p) => ({ ...p, hireDate: e.target.value }))}
                className={INPUT_CLS}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="emp-salary" className="block text-[12px] font-medium text-ink">
              {tr('Lương cơ bản', 'Base Salary')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="emp-salary"
              type="number"
              required
              min={0}
              step="any"
              value={form.baseSalary}
              onChange={(e) => setForm((p) => ({ ...p, baseSalary: e.target.value }))}
              placeholder="15000000"
              className={`${INPUT_CLS} tabular-nums`}
            />
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
