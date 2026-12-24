import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Lock, Plus, RotateCcw, Search, Unlock } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi, type IdentityUserDto } from '@/api/identityApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function UsersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [targetUser, setTargetUser] = useState<IdentityUserDto | null>(null)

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
            {row.original.roles.join(', ') || '—'}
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
              : 'Never'}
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
                      Unlock
                    </>
                  ) : (
                    <>
                      <Lock className="h-3 w-3" strokeWidth={1.7} />
                      Lock
                    </>
                  )}
                </Button>
              </PermissionGate>
            </div>
          )
        },
      },
    ],
    [],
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
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm người dùng', 'New User')}
          </Button>
        </PermissionGate>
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
            placeholder="Search email or full name..."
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
          aria-label="Filter by status"
        >
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="LOCKED">Locked</option>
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
            Reset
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
        emptyTitle="No users found. Connect the Identity API (#4 / #20) to load accounts."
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
            ? `Lock account ${targetUser?.email}?`
            : `Unlock account ${targetUser?.email}?`
        }
        impactSummary={
          isLocking
            ? 'Locking immediately revokes all active refresh tokens and prevents future sign-in.'
            : 'Unlocking restores this employee’s ability to sign in with their assigned roles.'
        }
        confirmLabel={isLocking ? 'Lock Account' : 'Unlock Account'}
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
    </div>
  )
}
