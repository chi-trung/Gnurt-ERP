import { useMemo, useState } from 'react'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, Lock, X } from 'lucide-react'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  StatusIndicator,
  type DocumentStatus,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'

interface SampleRow {
  id: string
  docNo: string
  partner: string
  warehouse: string
  orderDate: string
  totalAmount: number
  status: DocumentStatus
}

const SAMPLE_ROWS: SampleRow[] = [
  {
    id: '1',
    docNo: 'SO-2026-00012',
    partner: 'VietTech Office Solutions JSC',
    warehouse: 'WH-HCM-01',
    orderDate: '2026-12-22',
    totalAmount: 184500000,
    status: 'PENDING_APPROVAL',
  },
  {
    id: '2',
    docNo: 'SO-2026-00013',
    partner: 'Alpha Education Group Co., Ltd.',
    warehouse: 'WH-HN-01',
    orderDate: '2026-12-23',
    totalAmount: 92400000,
    status: 'PENDING_APPROVAL',
  },
  {
    id: '3',
    docNo: 'SO-2026-00014',
    partner: 'Saigon Digital Retail Co., Ltd.',
    warehouse: 'WH-HCM-02',
    orderDate: '2026-12-23',
    totalAmount: 61200000,
    status: 'APPROVED',
  },
  {
    id: '4',
    docNo: 'SO-2026-00015',
    partner: 'Mekong Business Systems Ltd.',
    warehouse: 'WH-HCM-01',
    orderDate: '2026-12-24',
    totalAmount: 245000000,
    status: 'PARTIALLY_DELIVERED',
  },
  {
    id: '5',
    docNo: 'SO-2026-00016',
    partner: 'Red River Tech Trading Co.',
    warehouse: 'WH-HN-01',
    orderDate: '2026-12-24',
    totalAmount: 38900000,
    status: 'OVERDUE',
  },
]

type DialogMode = 'approve' | 'reject' | 'closePeriod' | null

export function PrimitivesPreviewPage() {
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [dialogMode, setDialogMode] = useState<DialogMode>(null)
  const [feedback, setFeedback] = useState<string | null>(null)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)

  const selectedRows = useMemo(
    () => SAMPLE_ROWS.filter((row) => Boolean(rowSelection[row.id])),
    [rowSelection],
  )
  const eligibleCount = selectedRows.filter(
    (row) => row.status === 'PENDING_APPROVAL',
  ).length
  const skippedCount = selectedRows.length - eligibleCount

  const columns = useMemo<ColumnDef<SampleRow>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label="Select all rows"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.docNo}`}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'docNo',
        header: 'Document No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.docNo}
          </span>
        ),
        meta: { minWidth: 140 },
      },
      {
        accessorKey: 'partner',
        header: 'Customer',
        cell: ({ row }) => (
          <span className="block max-w-[280px] truncate" title={row.original.partner}>
            {row.original.partner}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'warehouse',
        header: 'Warehouse',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.warehouse}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'orderDate',
        header: 'Order Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.orderDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'totalAmount',
        header: 'Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />,
        meta: { minWidth: 140, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 160 },
      },
    ],
    [],
  )

  return (
    <div className="min-w-0 space-y-4">
      {/* Page Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-[20px] font-semibold tracking-tight text-ink">
              Shared ERP Primitives
            </h1>
            <StatusIndicator status="OPEN" variant="header" />
          </div>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            Phase 0 interactive preview for Gnurt Distribution Co., Ltd. (replaced by live KPIs in Issue #14).
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="secondary"
            onClick={() => setDialogMode('closePeriod')}
          >
            <Lock className="h-3.5 w-3.5" strokeWidth={1.7} />
            Test Close Period Dialog
          </Button>
        </div>
      </div>

      {feedback && (
        <div className="flex items-center justify-between rounded-[4px] border border-border-strong bg-surface px-3 py-2 text-[12px] text-ink">
          <span>{feedback}</span>
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="text-ink-muted hover:text-ink"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {/* Bulk Action Bar */}
      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={`${eligibleCount} eligible for Approve/Reject${
          skippedCount > 0 ? `, ${skippedCount} skipped` : ''
        }`}
        onClear={() => setRowSelection({})}
        actions={
          <>
            <Button
              size="xs"
              variant="primary"
              disabled={eligibleCount === 0}
              onClick={() => setDialogMode('approve')}
            >
              <Check className="h-3 w-3" strokeWidth={1.8} />
              Bulk Approve ({eligibleCount})
            </Button>
            <Button
              size="xs"
              variant="dangerOutline"
              disabled={eligibleCount === 0}
              onClick={() => setDialogMode('reject')}
            >
              <X className="h-3 w-3" strokeWidth={1.8} />
              Bulk Reject ({eligibleCount})
            </Button>
          </>
        }
      />

      {/* Enterprise DataTable */}
      <DataTable
        data={SAMPLE_ROWS}
        columns={columns}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: SAMPLE_ROWS.length,
          totalPages: 1,
          onPageChange: setPage,
          onPageSizeChange: setSize,
        }}
      />

      {/* Status Reference Strip */}
      <div className="rounded-[4px] border border-border bg-surface p-4">
        <div className="mb-2 text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
          Status Indicator Reference (Dot + Text — No Pastel Pills)
        </div>
        <div className="flex flex-wrap gap-x-5 gap-y-2">
          {(
            [
              'DRAFT',
              'PENDING_APPROVAL',
              'APPROVED',
              'PARTIALLY_DELIVERED',
              'DELIVERED',
              'OVERDUE',
              'CANCELLED',
              'CLOSED',
            ] as DocumentStatus[]
          ).map((st) => (
            <StatusIndicator key={st} status={st} />
          ))}
        </div>
      </div>

      {/* Confirmation Dialogs */}
      <ConfirmActionDialog
        open={dialogMode === 'approve'}
        title={`Approve ${eligibleCount} Sales Order(s)?`}
        impactSummary={
          <>
            Approving reserves available stock for{' '}
            <strong className="font-semibold">{eligibleCount}</strong> pending
            order(s). {skippedCount > 0 && `${skippedCount} ineligible row(s) will be skipped.`}
          </>
        }
        confirmLabel={`Approve ${eligibleCount}`}
        tone="primary"
        reasonOptional
        onCancel={() => setDialogMode(null)}
        onConfirm={({ reason }) => {
          setFeedback(
            `Preview confirmed: Bulk Approve (${eligibleCount} eligible, ${skippedCount} skipped)${
              reason ? ` — reason: "${reason}"` : ''
            }.`,
          )
          setRowSelection({})
          setDialogMode(null)
        }}
      />

      <ConfirmActionDialog
        open={dialogMode === 'reject'}
        title={`Reject ${eligibleCount} Sales Order(s)?`}
        impactSummary="Selected pending orders will transition to Rejected and your reason will be recorded in the audit log."
        confirmLabel={`Reject ${eligibleCount}`}
        tone="danger"
        reasonRequired
        onCancel={() => setDialogMode(null)}
        onConfirm={({ reason }) => {
          setFeedback(
            `Preview confirmed: Bulk Reject (${eligibleCount} eligible) — reason: "${reason}".`,
          )
          setRowSelection({})
          setDialogMode(null)
        }}
      />

      <ConfirmActionDialog
        open={dialogMode === 'closePeriod'}
        title="Close Fiscal Period 2026-12?"
        impactSummary="Closing period 2026-12 permanently blocks all GRN, DO, Invoice, Bill, Payment, and Journal postings dated inside this month."
        confirmLabel="Close Period"
        tone="danger"
        reasonRequired
        typedConfirmValue="2026-12"
        onCancel={() => setDialogMode(null)}
        onConfirm={({ reason }) => {
          setFeedback(
            `Preview confirmed: Close Period 2026-12 — reason: "${reason}".`,
          )
          setDialogMode(null)
        }}
      />
    </div>
  )
}
