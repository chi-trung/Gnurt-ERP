import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Download, Eye, RotateCcw, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi, type AuditLogDto } from '@/api/identityApi'
import { DataTable } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateAuditAction, translateEntityType } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { exportRowsToCsv } from '@/lib/csvExport'
import { useLocaleStore } from '@/stores/localeStore'

/**
 * Immutable Audit Logs viewer — intentionally NO delete/edit checkboxes.
 * Ref: docs/05-frontend-spec.md#4
 */
export function AuditLogsPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [entityType, setEntityType] = useState('')
  const [fromDate, setFromDate] = useState('')
  const [toDate, setToDate] = useState('')
  const [selectedLog, setSelectedLog] = useState<AuditLogDto | null>(null)

  const query = useQuery({
    queryKey: ['identity', 'audit-logs', { page, size, entityType, fromDate, toDate }],
    queryFn: () =>
      identityApi.listAuditLogs({
        page,
        size,
        entityType: entityType || undefined,
        fromDate: fromDate || undefined,
        toDate: toDate || undefined,
      }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<AuditLogDto>[]>(
    () => [
      {
        accessorKey: 'createdAt',
        header: 'Timestamp (UTC)',
        cell: ({ row }) => (
          <span className="whitespace-nowrap font-mono text-[11.5px] tabular-nums text-ink-secondary">
            {dayjs(row.original.createdAt).format('YYYY-MM-DD HH:mm:ss')}
          </span>
        ),
        meta: { minWidth: 160 },
      },
      {
        accessorKey: 'actorEmail',
        header: 'Actor',
        cell: ({ row }) => (
          <span className="block max-w-[180px] truncate text-[12px] text-ink">
            {row.original.actorEmail}
          </span>
        ),
        meta: { minWidth: 170 },
      },
      {
        accessorKey: 'action',
        header: 'Action',
        cell: ({ row }) => (
          <span className="text-[12px] font-medium text-brand">
            {translateAuditAction(row.original.action, locale)}
          </span>
        ),
        meta: { minWidth: 140 },
      },
      {
        accessorKey: 'entityType',
        header: 'Entity',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {translateEntityType(row.original.entityType, locale)}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'entityNo',
        header: 'Reference No.',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink">
            {row.original.entityNo ?? row.original.entityId.slice(0, 8)}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'ipAddress',
        header: 'IP',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-muted">
            {row.original.ipAddress ?? '—'}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        id: 'inspect',
        header: 'Diff',
        enableSorting: false,
        meta: { minWidth: 80, align: 'right' },
        cell: ({ row }) => (
          <Button
            size="xs"
            variant="ghost"
            onClick={() => setSelectedLog(row.original)}
          >
            <Eye className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Xem', 'View')}
          </Button>
        ),
      },
    ],
    [tr, locale],
  )

  const auditRows = query.data?.items ?? []
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  const handleExportCsv = () => {
    if (auditRows.length === 0) return
    exportRowsToCsv(`audit-logs-${dayjs().format('YYYYMMDD-HHmm')}.csv`, auditRows, [
      { header: tr('Thời gian (UTC)', 'Timestamp (UTC)'), value: (r) => dayjs(r.createdAt).format('YYYY-MM-DD HH:mm:ss') },
      { header: tr('Người thao tác', 'Actor'), value: (r) => r.actorEmail },
      { header: tr('Hành động', 'Action'), value: (r) => translateAuditAction(r.action, locale) },
      { header: tr('Đối tượng', 'Entity'), value: (r) => translateEntityType(r.entityType, locale) },
      { header: tr('Mã chứng từ', 'Reference No.'), value: (r) => r.entityNo ?? r.entityId },
      { header: 'IP', value: (r) => r.ipAddress ?? '' },
      { header: tr('Trước', 'Before'), value: (r) => (r.beforeJson ? JSON.stringify(r.beforeJson) : '') },
      { header: tr('Sau', 'After'), value: (r) => (r.afterJson ? JSON.stringify(r.afterJson) : '') },
    ])
  }

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Nhật ký hệ thống', 'Audit Logs')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Lịch sử thao tác, phê duyệt và thay đổi dữ liệu bất biến.', 'Tamper-proof trail of system mutations, approvals, and state transitions.')}
          </p>
        </div>

        <Button variant="secondary" disabled={auditRows.length === 0} onClick={handleExportCsv}>
          <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
          {tr('Xuất Excel', 'Export Excel')}
        </Button>
      </div>

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <select
          value={entityType}
          onChange={(e) => {
            setEntityType(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
          aria-label={tr('Lọc theo loại đối tượng', 'Filter by entity type')}
        >
          <option value="">{tr('Tất cả loại đối tượng', 'All entity types')}</option>
          <option value="SALES_ORDER">{tr('Đơn đặt bán hàng', 'SALES_ORDER')}</option>
          <option value="PURCHASE_ORDER">{tr('Đơn đặt mua hàng', 'PURCHASE_ORDER')}</option>
          <option value="GRN">{tr('Phiếu nhập kho', 'GRN')}</option>
          <option value="DELIVERY_ORDER">{tr('Phiếu xuất kho', 'DELIVERY_ORDER')}</option>
          <option value="JOURNAL_ENTRY">{tr('Bút toán kế toán', 'JOURNAL_ENTRY')}</option>
          <option value="USER">{tr('Người dùng', 'USER')}</option>
        </select>

        <input
          type="date"
          value={fromDate}
          onChange={(e) => {
            setFromDate(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] tabular-nums text-ink focus:border-brand focus:outline-none"
          aria-label={tr('Từ ngày', 'From date')}
        />

        <input
          type="date"
          value={toDate}
          onChange={(e) => {
            setToDate(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] tabular-nums text-ink focus:border-brand focus:outline-none"
          aria-label={tr('Đến ngày', 'To date')}
        />

        {(entityType || fromDate || toDate) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setEntityType('')
              setFromDate('')
              setToDate('')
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
        emptyTitle={tr('Chưa có nhật ký nào.', 'No audit events found.')}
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

      {/* Inspect JSON Diff Drawer */}
      {selectedLog && (
        <div
          className="fixed inset-0 z-50 flex justify-end bg-ink/35"
          onClick={() => setSelectedLog(null)}
        >
          <div
            className="flex h-full w-full max-w-[540px] flex-col border-l border-border-strong bg-surface"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between border-b border-border px-4 py-3">
              <div className="min-w-0">
                <h2 className="truncate text-[14px] font-semibold text-ink">
                  {translateAuditAction(selectedLog.action, locale)}
                </h2>
                <div className="text-[11px] text-ink-muted">
                  {translateEntityType(selectedLog.entityType, locale)} · {selectedLog.entityNo ?? selectedLog.entityId}
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSelectedLog(null)}
                className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-ink"
              >
                <X className="h-4 w-4" strokeWidth={1.7} />
              </button>
            </div>

            <div className="erp-scroll flex-1 space-y-4 overflow-y-auto p-4">
              <div>
                <div className="mb-1 text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                  {tr('Trạng thái trước', 'Before State')}
                </div>
                <pre className="erp-scroll overflow-x-auto rounded-[3px] border border-border bg-canvas p-3 font-mono text-[11.5px] text-ink">
                  {JSON.stringify(selectedLog.beforeJson ?? null, null, 2)}
                </pre>
              </div>
              <div>
                <div className="mb-1 text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                  {tr('Trạng thái sau', 'After State')}
                </div>
                <pre className="erp-scroll overflow-x-auto rounded-[3px] border border-border bg-canvas p-3 font-mono text-[11.5px] text-ink">
                  {JSON.stringify(selectedLog.afterJson ?? null, null, 2)}
                </pre>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
