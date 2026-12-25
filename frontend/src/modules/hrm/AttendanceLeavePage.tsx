import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { hrmApi, type LeaveRequestDto } from '@/api/hrmApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateEnum } from '@/i18n/messages'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

export function AttendanceLeavePage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)

  const query = useQuery({
    queryKey: ['hrm', 'leave-requests', { page, size }],
    queryFn: () => hrmApi.listLeaveRequests({ page, size }),
    retry: false,
  })

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleRows = selectedRows.filter((r) => r.status === 'PENDING')
  const skippedCount = selectedRows.length - eligibleRows.length

  const bulkMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: 'approve' | 'reject'; reason?: string }) => {
      await Promise.allSettled(
        eligibleRows.map((row) =>
          mode === 'approve' ? hrmApi.approveLeave(row.id) : hrmApi.rejectLeave(row.id, reason ?? ''),
        ),
      )
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['hrm', 'leave-requests'] })
      setRowSelection({})
      setBulkMode(null)
    },
  })

  const columns = useMemo<ColumnDef<LeaveRequestDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input type="checkbox" checked={table.getIsAllPageRowsSelected()} onChange={table.getToggleAllPageRowsSelectedHandler()} aria-label={tr('Chọn tất cả đơn nghỉ phép', 'Select all leave requests')} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        cell: ({ row }) => (
          <input type="checkbox" checked={row.getIsSelected()} onChange={row.getToggleSelectedHandler()} aria-label={tr(`Chọn ${row.original.employeeCode}`, `Select ${row.original.employeeCode}`)} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'employeeCode', header: 'Emp Code', cell: ({ row }) => <span className="font-mono text-[12px] text-brand">{row.original.employeeCode}</span>, meta: { minWidth: 105 } },
      { accessorKey: 'employeeName', header: 'Employee', cell: ({ row }) => <span className="font-medium text-ink">{row.original.employeeName}</span>, meta: { minWidth: 170 } },
      { accessorKey: 'leaveType', header: 'Type', cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{translateEnum(row.original.leaveType, locale)}</span>, meta: { minWidth: 100 } },
      { accessorKey: 'startDate', header: 'From', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.startDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'endDate', header: 'To', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.endDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'totalDays', header: 'Days', cell: ({ row }) => <span className="tabular-nums">{row.original.totalDays}</span>, meta: { minWidth: 70, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 120 } },
    ],
    [tr, locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Chấm công & đơn nghỉ phép', 'Attendance & Leave Requests')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr('Ngày nghỉ không lương đã duyệt sẽ tự động khấu trừ khi lập bảng lương tháng.', 'Approved unpaid leave days automatically deduct during monthly Payroll Run generation.')}
        </p>
      </div>

      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={tr(
          `${eligibleRows.length} hợp lệ${skippedCount > 0 ? `, ${skippedCount} bỏ qua` : ''}`,
          `${eligibleRows.length} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`,
        )}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="hrm:leave:approve">
            <Button size="xs" variant="primary" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />{tr('Duyệt hàng loạt', 'Bulk Approve')}
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />{tr('Từ chối hàng loạt', 'Bulk Reject')}
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có đơn nghỉ phép nào.', 'No leave requests loaded.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleRows.length} đơn nghỉ phép?`, `Approve ${eligibleRows.length} leave request(s)?`)
            : tr(`Từ chối ${eligibleRows.length} đơn nghỉ phép?`, `Reject ${eligibleRows.length} leave request(s)?`)
        }
        impactSummary={
          bulkMode === 'approve'
            ? tr(
                'Đơn nghỉ đã duyệt sẽ chặn việc chấm công trùng ngày.',
                'Approved leave blocks conflicting daily attendance entries on the same dates.',
              )
            : tr(
                'Đơn nghỉ bị từ chối sẽ thông báo cho nhân viên kèm lý do đã ghi nhận.',
                'Rejected leave requests notify the employee with your reason logged.',
              )
        }
        confirmLabel={bulkMode === 'approve' ? tr('Phê duyệt', 'Approve') : tr('Từ chối', 'Reject')}
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) => {
          if (bulkMode) bulkMutation.mutate({ mode: bulkMode, reason })
        }}
      />
    </div>
  )
}
