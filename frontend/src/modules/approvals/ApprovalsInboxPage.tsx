import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { reportingApi, type ApprovalItemDto } from '@/api/reportingApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  MAX_BULK_SELECTION,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateEnum } from '@/i18n/messages'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

export function ApprovalsInboxPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)
  const [batchResult, setBatchResult] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['reporting', 'approvals', 'pending'],
    queryFn: reportingApi.listPendingApprovals,
    retry: false,
  })

  const items = query.data ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const exceedsCap = selectedRows.length > MAX_BULK_SELECTION

  const batchMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: 'approve' | 'reject'; reason?: string }) => {
      const results = await Promise.allSettled(
        selectedRows.map((item) => reportingApi.processApproval(item, mode, reason)),
      )
      const succeeded = results.filter((r) => r.status === 'fulfilled').length
      const failed = results.length - succeeded
      return { succeeded, failed }
    },
    onSuccess: ({ succeeded, failed }) => {
      setBatchResult(
        tr(
          `Đã xử lý hàng loạt: ${succeeded} thành công, ${failed} thất bại.`,
          `Batch completed: ${succeeded} succeeded, ${failed} failed.`,
        ),
      )
      setRowSelection({})
      setBulkMode(null)
      queryClient.invalidateQueries({ queryKey: ['reporting', 'approvals'] })
    },
  })

  const columns = useMemo<ColumnDef<ApprovalItemDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input type="checkbox" checked={table.getIsAllPageRowsSelected()} onChange={table.getToggleAllPageRowsSelectedHandler()} aria-label={tr('Chọn tất cả hồ sơ duyệt', 'Select all approvals')} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        cell: ({ row }) => (
          <input type="checkbox" checked={row.getIsSelected()} onChange={row.getToggleSelectedHandler()} aria-label={tr(`Chọn ${row.original.docNo}`, `Select ${row.original.docNo}`)} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'docType', header: 'Type', cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{translateEnum(row.original.docType, locale)}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'docNo', header: 'Document No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.docNo}</span>, meta: { minWidth: 135 } },
      { accessorKey: 'requesterOrPartner', header: 'Requester / Partner', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.requesterOrPartner}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'submittedDate', header: 'Submitted', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.submittedDate}</span>, meta: { minWidth: 115 } },
      { accessorKey: 'amount', header: 'Amount (VND)', cell: ({ row }) => <CurrencyText value={row.original.amount} />, meta: { minWidth: 135, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 145 } },
    ],
    [tr, locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Hộp thư phê duyệt', 'Approvals Inbox')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr(
            'Tổng hợp toàn bộ đề xuất, đơn hàng, điều chỉnh kho và nghỉ phép đang chờ duyệt.',
            'Unified queue for pending requisitions, orders, stock adjustments, returns, and leave requests.',
          )}
        </p>
      </div>

      {batchResult && (
        <div className="flex items-center justify-between rounded-[4px] border border-border-strong bg-surface px-3 py-2 text-[12px] text-ink">
          <span>{batchResult}</span>
          <button type="button" onClick={() => setBatchResult(null)} className="text-ink-muted hover:text-ink">
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      <BulkActionBar
        selectedCount={selectedRows.length}
        onClear={() => setRowSelection({})}
        actions={
          <>
            <Button size="xs" variant="primary" disabled={exceedsCap} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Duyệt hàng loạt (${selectedRows.length})`, `Bulk Approve (${selectedRows.length})`)}
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={exceedsCap} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Từ chối hàng loạt (${selectedRows.length})`, `Bulk Reject (${selectedRows.length})`)}
            </Button>
          </>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Không có hồ sơ chờ phê duyệt.', 'No pending approvals.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${selectedRows.length} hồ sơ?`, `Approve ${selectedRows.length} item(s)?`)
            : tr(`Từ chối ${selectedRows.length} hồ sơ?`, `Reject ${selectedRows.length} item(s)?`)
        }
        impactSummary={
          bulkMode === 'approve'
            ? tr(
                'Thực hiện phê duyệt các chứng từ đã chọn theo phân quyền của bạn và báo cáo kết quả từng mục.',
                'Executes approval for each selected document matching your permissions and reports per-item outcomes.',
              )
            : tr(
                'Từ chối các chứng từ đã chọn và ghi lý do vào nhật ký của từng chứng từ.',
                'Rejects selected documents and records your reason in each document audit log.',
              )
        }
        confirmLabel={
          bulkMode === 'approve'
            ? tr('Duyệt các mục đã chọn', 'Approve Selected')
            : tr('Từ chối các mục đã chọn', 'Reject Selected')
        }
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        reasonOptional={bulkMode === 'approve'}
        loading={batchMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) => {
          if (bulkMode) batchMutation.mutate({ mode: bulkMode, reason })
        }}
      />
    </div>
  )
}
