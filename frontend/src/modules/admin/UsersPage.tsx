import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Check, Lock, Plus, RotateCcw, Search, Unlock, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi, type IdentityUserDto } from '@/api/identityApi'
import { masterdataApi } from '@/api/masterdataApi'
import type { ApiErrorDetail, ApiErrorResponse } from '@/api/types'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateBranchName, translateRoleName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

interface CreateUserFormState {
  email: string
  fullName: string
  password: string
  phone: string
  branchId: string
  departmentId: string
  roleCodes: string[]
}

const INITIAL_USER_FORM: CreateUserFormState = {
  email: '',
  fullName: '',
  password: '',
  phone: '',
  branchId: '',
  departmentId: '',
  roleCodes: [],
}

const INPUT_CLS =
  'h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none'

function extractApiErrorDetails(error: unknown): ApiErrorDetail[] {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    return error.response?.data?.error?.details ?? []
  }
  return []
}

export function UsersPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [targetUser, setTargetUser] = useState<IdentityUserDto | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [form, setForm] = useState<CreateUserFormState>(INITIAL_USER_FORM)
  const [formError, setFormError] = useState<string | null>(null)
  const [formFieldErrors, setFormFieldErrors] = useState<ApiErrorDetail[]>([])
  const [successMessage, setSuccessMessage] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['identity', 'users', { page, size, search, status }],
    queryFn: () =>
      identityApi.listUsers({
        page,
        size,
        search: search.trim() || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const rolesQuery = useQuery({
    queryKey: ['identity', 'roles'],
    queryFn: identityApi.listRoles,
    enabled: drawerOpen,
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
      identityApi.createUser({
        email: form.email.trim(),
        password: form.password,
        fullName: form.fullName.trim(),
        phone: form.phone.trim() || undefined,
        branchId: form.branchId || undefined,
        departmentId: form.departmentId || undefined,
        roleCodes: form.roleCodes,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['identity', 'users'] })
      setDrawerOpen(false)
      setForm(INITIAL_USER_FORM)
      setFormError(null)
      setFormFieldErrors([])
      setSuccessMessage(
        tr(`Đã tạo tài khoản ${created.email}.`, `Created account ${created.email}.`),
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
      setFormFieldErrors(extractApiErrorDetails(err))
    },
  })

  const openCreateDrawer = () => {
    setForm(INITIAL_USER_FORM)
    setFormError(null)
    setFormFieldErrors([])
    setDrawerOpen(true)
  }

  const toggleRole = (code: string) => {
    setForm((prev) => ({
      ...prev,
      roleCodes: prev.roleCodes.includes(code)
        ? prev.roleCodes.filter((r) => r !== code)
        : [...prev.roleCodes, code],
    }))
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    setFormFieldErrors([])

    if (!form.email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      setFormError(tr('Vui lòng nhập địa chỉ email hợp lệ.', 'Please enter a valid email address.'))
      return
    }
    if (!form.fullName.trim()) {
      setFormError(tr('Họ tên là bắt buộc.', 'Full name is required.'))
      return
    }
    if (form.password.length < 8) {
      setFormError(tr('Mật khẩu phải có ít nhất 8 ký tự.', 'Password must be at least 8 characters.'))
      return
    }
    if (form.roleCodes.length === 0) {
      setFormError(tr('Vui lòng chọn ít nhất một vai trò.', 'Please select at least one role.'))
      return
    }

    createMutation.mutate()
  }

  const activeBranches = (branchesQuery.data ?? []).filter((b) => b.isActive)
  const filteredDepartments = (departmentsQuery.data ?? []).filter(
    (d) => d.isActive && (!form.branchId || !d.branchId || d.branchId === form.branchId),
  )

  const statusMutation = useMutation({
    mutationFn: ({
      id,
      nextStatus,
      reason,
    }: {
      id: string
      nextStatus: 'ACTIVE' | 'LOCKED'
      reason?: string
    }) => identityApi.updateUserStatus(id, nextStatus, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['identity', 'users'] })
      setTargetUser(null)
    },
  })

  const columns = useMemo<ColumnDef<IdentityUserDto>[]>(
    () => [
      {
        accessorKey: 'email',
        header: 'Email',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] text-ink">{row.original.email}</span>
        ),
        meta: { minWidth: 210 },
      },
      {
        accessorKey: 'fullName',
        header: 'Full Name',
        cell: ({ row }) => (
          <span
            className="block max-w-[200px] truncate font-medium text-ink"
            title={row.original.fullName}
          >
            {row.original.fullName}
          </span>
        ),
        meta: { minWidth: 170 },
      },
      {
        accessorKey: 'branchCode',
        header: 'Branch',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.branchCode}
          </span>
        ),
        meta: { minWidth: 96 },
      },
      {
        id: 'roles',
        header: 'Roles',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {row.original.roles.map((r) => translateRoleName(r, r, locale)).join(', ') || '—'}
          </span>
        ),
        enableSorting: false,
        meta: { minWidth: 150 },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 100 },
      },
      {
        accessorKey: 'lastLoginAt',
        header: 'Last Login',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.lastLoginAt
              ? dayjs(row.original.lastLoginAt).format('YYYY-MM-DD HH:mm')
              : tr('Chưa từng', 'Never')}
          </span>
        ),
        meta: { minWidth: 140 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 110, align: 'right' },
        cell: ({ row }) => {
          const isLocked = row.original.status === 'LOCKED'
          return (
            <div className="flex items-center justify-end gap-1">
              <PermissionGate permission="identity:user:manage">
                <Button
                  size="xs"
                  variant={isLocked ? 'secondary' : 'dangerOutline'}
                  onClick={() => setTargetUser(row.original)}
                >
                  {isLocked ? (
                    <>
                      <Unlock className="h-3 w-3" strokeWidth={1.7} />
                      {tr('Mở khóa', 'Unlock')}
                    </>
                  ) : (
                    <>
                      <Lock className="h-3 w-3" strokeWidth={1.7} />
                      {tr('Khóa', 'Lock')}
                    </>
                  )}
                </Button>
              </PermissionGate>
            </div>
          )
        },
      },
    ],
    [tr, locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null
  const isLocking = targetUser?.status === 'ACTIVE'

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Quản lý người dùng', 'Users')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Quản lý tài khoản nhân viên, chi nhánh làm việc và trạng thái truy cập.',
              'Manage employee accounts, branch assignments, and access status.',
            )}
          </p>
        </div>

        <PermissionGate permission="identity:user:manage">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm người dùng', 'New User')}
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
            placeholder={tr('Tìm theo email hoặc họ tên...', 'Search email or full name...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
          aria-label={tr('Lọc theo trạng thái', 'Filter by status')}
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="ACTIVE">{tr('Đang hoạt động', 'Active')}</option>
          <option value="LOCKED">{tr('Đã khóa', 'Locked')}</option>
        </select>

        {(search || status) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setStatus('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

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
        emptyTitle={tr('Chưa có người dùng nào. Hãy kết nối máy chủ để tải tài khoản.', 'No users found. Connect the Identity API to load accounts.')}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: setPage,
          onPageSizeChange: (nextSize) => {
            setSize(nextSize)
            setPage(0)
          },
        }}
      />

      <ConfirmActionDialog
        open={Boolean(targetUser)}
        title={
          isLocking
            ? tr(`Khóa tài khoản ${targetUser?.email}?`, `Lock account ${targetUser?.email}?`)
            : tr(`Mở khóa tài khoản ${targetUser?.email}?`, `Unlock account ${targetUser?.email}?`)
        }
        impactSummary={
          isLocking
            ? tr(
                'Khóa tài khoản sẽ thu hồi ngay mọi phiên đăng nhập hiện tại và ngăn người dùng đăng nhập lại.',
                'Locking immediately revokes all active refresh tokens and prevents future sign-in.',
              )
            : tr(
                'Mở khóa cho phép nhân viên đăng nhập lại với các vai trò đã được gán.',
                'Unlocking restores this employee’s ability to sign in with their assigned roles.',
              )
        }
        confirmLabel={isLocking ? tr('Khóa tài khoản', 'Lock Account') : tr('Mở khóa tài khoản', 'Unlock Account')}
        tone={isLocking ? 'danger' : 'primary'}
        reasonRequired={isLocking}
        reasonOptional={!isLocking}
        loading={statusMutation.isPending}
        onCancel={() => setTargetUser(null)}
        onConfirm={({ reason }) => {
          if (!targetUser) return
          statusMutation.mutate({
            id: targetUser.id,
            nextStatus: isLocking ? 'LOCKED' : 'ACTIVE',
            reason,
          })
        }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        title={tr('Thêm người dùng mới', 'New User')}
        subtitle={tr(
          'Tạo tài khoản nhân viên và gán chi nhánh, phòng ban, vai trò.',
          'Create an employee account and assign branch, department, and roles.',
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
              form="create-user-form"
              variant="primary"
              loading={createMutation.isPending}
            >
              {tr('Tạo người dùng', 'Create User')}
            </Button>
          </>
        }
      >
        <form id="create-user-form" onSubmit={handleSubmit} className="space-y-4">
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
            <label htmlFor="user-email" className="block text-[12px] font-medium text-ink">
              Email <span className="text-status-danger">*</span>
            </label>
            <input
              id="user-email"
              type="email"
              required
              autoComplete="off"
              value={form.email}
              onChange={(e) => setForm((p) => ({ ...p, email: e.target.value }))}
              placeholder="name@gnurt.vn"
              className={INPUT_CLS}
            />
          </div>

          <div className="space-y-1.5">
            <label htmlFor="user-fullname" className="block text-[12px] font-medium text-ink">
              {tr('Họ và tên', 'Full Name')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="user-fullname"
              type="text"
              required
              value={form.fullName}
              onChange={(e) => setForm((p) => ({ ...p, fullName: e.target.value }))}
              placeholder={tr('Ví dụ: Nguyễn Văn An', 'e.g. Nguyen Van An')}
              className={INPUT_CLS}
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="user-password" className="block text-[12px] font-medium text-ink">
                {tr('Mật khẩu', 'Password')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="user-password"
                type="password"
                required
                minLength={8}
                autoComplete="new-password"
                value={form.password}
                onChange={(e) => setForm((p) => ({ ...p, password: e.target.value }))}
                placeholder={tr('Tối thiểu 8 ký tự', 'Minimum 8 characters')}
                className={INPUT_CLS}
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="user-phone" className="block text-[12px] font-medium text-ink">
                {tr('Số điện thoại', 'Phone')}
              </label>
              <input
                id="user-phone"
                type="text"
                value={form.phone}
                onChange={(e) => setForm((p) => ({ ...p, phone: e.target.value }))}
                placeholder="0901234567"
                className={INPUT_CLS}
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="user-branch" className="block text-[12px] font-medium text-ink">
                {tr('Chi nhánh', 'Branch')}
              </label>
              <select
                id="user-branch"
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
              <label htmlFor="user-department" className="block text-[12px] font-medium text-ink">
                {tr('Phòng ban', 'Department')}
              </label>
              <select
                id="user-department"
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

          <div className="space-y-1.5">
            <span className="block text-[12px] font-medium text-ink">
              {tr('Vai trò', 'Roles')} <span className="text-status-danger">*</span>
            </span>
            {rolesQuery.isLoading ? (
              <p className="text-[12px] text-ink-muted">
                {tr('Đang tải danh sách vai trò...', 'Loading roles...')}
              </p>
            ) : rolesQuery.isError ? (
              <p className="text-[12px] text-status-danger">
                {extractApiErrorMessage(rolesQuery.error).message}
              </p>
            ) : (
              <div className="grid grid-cols-1 gap-1.5 rounded-[3px] border border-border bg-surface-muted/40 p-2.5 sm:grid-cols-2">
                {(rolesQuery.data ?? []).map((role) => {
                  const checked = form.roleCodes.includes(role.code)
                  return (
                    <label
                      key={role.id}
                      className="flex cursor-pointer items-center gap-2 rounded-[2px] px-1.5 py-1 text-[12px] text-ink hover:bg-surface"
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleRole(role.code)}
                        className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
                      />
                      <span className="truncate">
                        {translateRoleName(role.code, role.name, locale)}
                      </span>
                    </label>
                  )
                })}
              </div>
            )}
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
