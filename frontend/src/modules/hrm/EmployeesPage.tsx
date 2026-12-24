import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { hrmApi, type EmployeeDto } from '@/api/hrmApi'
import { CurrencyText, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function EmployeesPage() {
  const tr = useTr()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')

  const query = useQuery({
    queryKey: ['hrm', 'employees', { page, size, search }],
    queryFn: () => hrmApi.listEmployees({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<EmployeeDto>[]>(
    () => [
      { accessorKey: 'employeeCode', header: 'Code', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.employeeCode}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'fullName', header: 'Full Name', cell: ({ row }) => <span className="font-medium text-ink">{row.original.fullName}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'departmentName', header: 'Department', cell: ({ row }) => <span className="text-ink-secondary">{row.original.departmentName}</span>, meta: { minWidth: 140 } },
      { accessorKey: 'positionTitle', header: 'Position', cell: ({ row }) => <span className="text-ink-secondary">{row.original.positionTitle}</span>, meta: { minWidth: 150 } },
      { accessorKey: 'branchCode', header: 'Branch', cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.branchCode}</span>, meta: { minWidth: 96 } },
      { accessorKey: 'baseSalary', header: 'Base Salary', cell: ({ row }) => <CurrencyText value={row.original.baseSalary} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 100 } },
    ],
    [],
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
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm nhân viên', 'New Employee')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input type="text" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder="Search employee code or name..." className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none" />
        </div>
        {search && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />Reset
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
    </div>
  )
}
