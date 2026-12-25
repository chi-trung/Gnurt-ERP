import { useEffect, useMemo, useRef, useState, type ChangeEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import {
  CheckCheck,
  FileSpreadsheet,
  Info,
  RotateCcw,
  Upload,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  isEndpointUnavailable,
  phase7GovApi,
  type BankMatchStatus,
  type BankStatementLineDto,
} from '@/api/phase7GovApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { toast } from '@/stores/toastStore'
import { cn } from '@/lib/utils'

type StatusFilter = 'ALL' | BankMatchStatus

const MATCH_STATUS_META: Record<
  BankMatchStatus,
  { vi: string; en: string; dotClass: string; textClass: string }
> = {
  UNMATCHED: {
    vi: 'Chưa khớp',
    en: 'Unmatched',
    dotClass: 'bg-status-draft',
    textClass: 'text-ink-secondary',
  },
  SUGGESTED: {
    vi: 'Gợi ý khớp',
    en: 'Suggested',
    dotClass: 'bg-status-warning',
    textClass: 'text-ink',
  },
  RECONCILED: {
    vi: 'Đã đối chiếu',
    en: 'Reconciled',
    dotClass: 'bg-status-success',
    textClass: 'text-ink',
  },
  IGNORED: {
    vi: 'Bỏ qua',
    en: 'Ignored',
    dotClass: 'bg-border-strong',
    textClass: 'text-ink-muted',
  },
}

function normalizeConfidence(value: string | number | null | undefined): number | null {
  if (value === null || value === undefined || value === '') return null
  const num = typeof value === 'string' ? Number(value) : value
  if (!Number.isFinite(num)) return null
  // Backend stores NUMERIC(5,2) as 0..1 (e.g. 1.00, 0.75) or 0..100
  return num <= 1 ? Math.round(num * 100) : Math.round(num)
}

function canSelectForReconcile(line: BankStatementLineDto): boolean {
  return line.matchStatus === 'SUGGESTED' && Boolean(line.suggestedDocId)
}

export function BankReconciliationPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const fileInputRef = useRef<HTMLInputElement | null>(null)

  const [accountCode, setAccountCode] = useState('1020')
  const [selectedStatementId, setSelectedStatementId] = useState<string | null>(null)
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [confirmOpen, setConfirmOpen] = useState(false)

  const statementsQuery = useQuery({
    queryKey: ['accounting', 'bank-reconciliation', 'statements'],
    queryFn: phase7GovApi.listBankStatements,
    retry: false,
  })

  const statements = statementsQuery.data ?? []
  const activeStatement =
    statements.find((s) => s.id === selectedStatementId) ?? statements[0] ?? null

  useEffect(() => {
    if (activeStatement && activeStatement.id !== selectedStatementId) {
      setSelectedStatementId(activeStatement.id)
    }
  }, [activeStatement, selectedStatementId])

  useEffect(() => {
    setRowSelection({})
  }, [selectedStatementId])

  const linesQuery = useQuery({
    queryKey: ['accounting', 'bank-reconciliation', 'lines', activeStatement?.id],
    queryFn: () => {
      if (!activeStatement) return Promise.resolve([])
      return phase7GovApi.listBankStatementLines(activeStatement.id)
    },
    enabled: Boolean(activeStatement?.id),
    retry: false,
  })

  const allLines = linesQuery.data ?? []

  const filteredLines = useMemo(() => {
    if (statusFilter === 'ALL') return allLines
    return allLines.filter((line) => line.matchStatus === statusFilter)
  }, [allLines, statusFilter])

  const summary = useMemo(() => {
    let suggested = 0
    let unmatched = 0
    let reconciled = 0
    for (const line of allLines) {
      if (line.matchStatus === 'SUGGESTED') suggested += 1
      else if (line.matchStatus === 'UNMATCHED') unmatched += 1
      else if (line.matchStatus === 'RECONCILED') reconciled += 1
    }
    return { total: allLines.length, suggested, unmatched, reconciled }
  }, [allLines])

  const selectedLines = useMemo(
    () => allLines.filter((line) => Boolean(rowSelection[line.id]) && canSelectForReconcile(line)),
    [allLines, rowSelection],
  )

  const selectedNetAmount = useMemo(
    () => selectedLines.reduce((acc, line) => acc + Number(line.amount || 0), 0),
    [selectedLines],
  )

  const importMutation = useMutation({
    mutationFn: (file: File) => phase7GovApi.importBankStatementCsv(file, accountCode),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['accounting', 'bank-reconciliation'] })
      if (created?.id) setSelectedStatementId(created.id)
      toast.success(
        tr('Nhập sao kê thành công', 'Statement imported'),
        created.statementNo,
      )
    },
    onError: (err) => {
      const parsed = extractApiErrorMessage(err)
      toast.error(
        isEndpointUnavailable(err)
          ? tr('API đối chiếu ngân hàng chưa sẵn sàng', 'Bank reconciliation API unavailable')
          : tr('Nhập sao kê thất bại', 'CSV import failed'),
        parsed.message,
      )
    },
  })

  const reconcileMutation = useMutation({
    mutationFn: (lineIds: string[]) => phase7GovApi.reconcileBankLines({ lineIds }),
    onSuccess: (result) => {
      queryClient.invalidateQueries({ queryKey: ['accounting', 'bank-reconciliation'] })
      queryClient.invalidateQueries({ queryKey: ['accounting', 'payments'] })
      setRowSelection({})
      setConfirmOpen(false)
      const count = result.reconciledCount ?? selectedLines.length
      toast.success(
        tr('Đối chiếu thành công', 'Reconciliation completed'),
        tr(
          `Đã ghi sổ ${count} giao dịch thanh toán.`,
          `Posted ${count} payment transaction(s).`,
        ),
      )
    },
    onError: (err) => {
      const parsed = extractApiErrorMessage(err)
      toast.error(
        isEndpointUnavailable(err)
          ? tr('API đối chiếu ngân hàng chưa sẵn sàng', 'Bank reconciliation API unavailable')
          : tr('Đối chiếu thất bại', 'Reconciliation failed'),
        parsed.message,
      )
    },
  })

  const handleFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    importMutation.mutate(file)
  }

  const selectableFilteredIds = useMemo(
    () => filteredLines.filter(canSelectForReconcile).map((l) => l.id),
    [filteredLines],
  )
  const allFilteredSuggestedSelected =
    selectableFilteredIds.length > 0 &&
    selectableFilteredIds.every((id) => Boolean(rowSelection[id]))

  const toggleAllSuggested = (checked: boolean) => {
    setRowSelection((prev) => {
      const next = { ...prev }
      for (const id of selectableFilteredIds) {
        if (checked) next[id] = true
        else delete next[id]
      }
      return next
    })
  }

  const toggleSingleLine = (lineId: string, checked: boolean) => {
    setRowSelection((prev) => {
      const next = { ...prev }
      if (checked) next[lineId] = true
      else delete next[lineId]
      return next
    })
  }

  const columns = useMemo<ColumnDef<BankStatementLineDto>[]>(
    () => [
      {
        id: 'select',
        enableSorting: false,
        meta: { minWidth: 40, align: 'center' },
        header: () => (
          <input
            type="checkbox"
            checked={allFilteredSuggestedSelected}
            disabled={selectableFilteredIds.length === 0}
            onChange={(e) => toggleAllSuggested(e.target.checked)}
            aria-label={tr('Chọn tất cả dòng gợi ý khớp', 'Select all suggested lines')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand disabled:opacity-40"
          />
        ),
        cell: ({ row }) => {
          const selectable = canSelectForReconcile(row.original)
          return (
            <input
              type="checkbox"
              checked={Boolean(rowSelection[row.original.id])}
              disabled={!selectable}
              onChange={(e) => toggleSingleLine(row.original.id, e.target.checked)}
              aria-label={tr('Chọn dòng sao kê', 'Select statement line')}
              className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand disabled:opacity-35"
            />
          )
        },
      },
      {
        accessorKey: 'txDate',
        header: () => tr('Ngày GD', 'Tx Date'),
        meta: { minWidth: 100 },
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-[12px] text-ink-secondary">
            {dayjs(row.original.txDate).isValid()
              ? dayjs(row.original.txDate).format('YYYY-MM-DD')
              : row.original.txDate}
          </span>
        ),
      },
      {
        id: 'reference',
        header: () => tr('Tham chiếu & Diễn giải', 'Reference & Description'),
        meta: { minWidth: 230 },
        cell: ({ row }) => {
          const refText = row.original.reference?.trim()
          const descText = row.original.description?.trim()
          return (
            <div className="min-w-0 max-w-[280px]">
              <div
                className="truncate text-[12px] font-medium text-ink"
                title={refText || undefined}
              >
                {refText || '—'}
              </div>
              {descText && (
                <div
                  className="truncate text-[11px] text-ink-muted"
                  title={descText}
                >
                  {descText}
                </div>
              )}
            </div>
          )
        },
      },
      {
        accessorKey: 'amount',
        header: () => tr('Số tiền (VND)', 'Amount (VND)'),
        meta: { minWidth: 135, align: 'right' },
        cell: ({ row }) => {
          const num = Number(row.original.amount || 0)
          return (
            <CurrencyText
              value={num}
              className={cn(
                'font-medium',
                num > 0 ? 'text-status-success' : num < 0 ? 'text-status-danger' : 'text-ink',
              )}
            />
          )
        },
      },
      {
        accessorKey: 'matchStatus',
        header: () => tr('Trạng thái', 'Status'),
        meta: { minWidth: 120 },
        cell: ({ row }) => {
          const meta = MATCH_STATUS_META[row.original.matchStatus] ?? MATCH_STATUS_META.UNMATCHED
          return (
            <span
              className={cn(
                'inline-flex items-center gap-1.5 whitespace-nowrap text-[12px]',
                meta.textClass,
              )}
            >
              <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', meta.dotClass)} />
              <span>{tr(meta.vi, meta.en)}</span>
            </span>
          )
        },
      },
      {
        id: 'suggestedDoc',
        header: () => tr('Chứng từ gợi ý', 'Suggested Document'),
        meta: { minWidth: 155 },
        cell: ({ row }) => {
          if (!row.original.suggestedDocNo) {
            return <span className="text-[12px] text-ink-muted">—</span>
          }
          return (
            <div className="min-w-0">
              <div className="truncate font-mono text-[12px] font-medium text-brand">
                {row.original.suggestedDocNo}
              </div>
              {row.original.suggestedDocType && (
                <div className="text-[10.5px] uppercase tracking-wide text-ink-muted">
                  {row.original.suggestedDocType.replace(/_/g, ' ')}
                </div>
              )}
            </div>
          )
        },
      },
      {
        id: 'confidence',
        header: () => tr('Độ tin cậy', 'Confidence'),
        meta: { minWidth: 105, align: 'right' },
        cell: ({ row }) => {
          const pct = normalizeConfidence(row.original.confidence)
          if (pct === null) {
            return <span className="text-[12px] text-ink-muted">—</span>
          }
          const barColor =
            pct >= 95
              ? 'bg-status-success'
              : pct >= 70
                ? 'bg-status-warning'
                : 'bg-status-draft'
          return (
            <div className="inline-flex items-center justify-end gap-2">
              <div className="h-1.5 w-12 overflow-hidden rounded-[2px] bg-surface-muted">
                <div
                  className={cn('h-full rounded-[2px]', barColor)}
                  style={{ width: `${Math.min(Math.max(pct, 0), 100)}%` }}
                />
              </div>
              <span className="w-9 text-right text-[11.5px] font-medium tabular-nums text-ink">
                {pct}%
              </span>
            </div>
          )
        },
      },
    ],
    [allFilteredSuggestedSelected, selectableFilteredIds.length, rowSelection, tr],
  )

  const rawError = statementsQuery.error ?? linesQuery.error
  const errorUnavailable = rawError ? isEndpointUnavailable(rawError) : false
  const parsedError = rawError ? extractApiErrorMessage(rawError) : null

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Đối chiếu sao kê ngân hàng', 'Bank Reconciliation')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Nhập file sao kê CSV, tự động ghép nối hóa đơn phải thu / phải trả và ghi sổ phiếu thu chi hàng loạt.',
              'Import CSV bank statements, auto-match open AR invoices and AP bills, and post reconciled payments atomically.',
            )}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            value={accountCode}
            onChange={(e) => setAccountCode(e.target.value)}
            aria-label={tr('Tài khoản ngân hàng', 'Bank account')}
            className="h-[30px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] text-ink focus:border-brand focus:outline-none"
          >
            <option value="1020">{tr('TK 1020 — Ngân hàng', '1020 — Bank Account')}</option>
            <option value="1010">{tr('TK 1010 — Tiền mặt', '1010 — Cash')}</option>
          </select>

          <PermissionGate permission="accounting:payment:write">
            <>
              <input
                ref={fileInputRef}
                type="file"
                accept=".csv,text/csv"
                className="hidden"
                onChange={handleFileChange}
              />
              <Button
                variant="primary"
                loading={importMutation.isPending}
                onClick={() => fileInputRef.current?.click()}
              >
                <Upload className="h-3.5 w-3.5" strokeWidth={1.8} />
                {tr('Nhập sao kê CSV', 'Import CSV')}
              </Button>
            </>
          </PermissionGate>
        </div>
      </div>

      {/* Calm Sapphire Notice when API is not yet live */}
      {parsedError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-[#c8dcf3] bg-[#f4f8fd] px-3.5 py-2.5 text-[12px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-[#1d4e89]" strokeWidth={1.7} />
            <span className="min-w-0">
              <strong className="font-medium text-ink">
                {errorUnavailable
                  ? tr(
                      'Dịch vụ đối chiếu sao kê ngân hàng đang được kích hoạt.',
                      'Bank reconciliation service is not yet available on this environment.',
                    )
                  : parsedError.message}
              </strong>
              {errorUnavailable && (
                <span className="ml-1.5 text-ink-secondary">
                  {tr(
                    'Endpoint /api/v1/accounting/bank-reconciliation/* chưa phản hồi (404 / Offline). Vui lòng thử lại sau khi triển khai backend.',
                    'Endpoint /api/v1/accounting/bank-reconciliation/* is unreachable (404 / Offline). Retry once the backend slice is deployed.',
                  )}
                </span>
              )}
            </span>
          </div>
          <Button
            size="xs"
            variant="secondary"
            onClick={() => {
              statementsQuery.refetch()
              if (activeStatement) linesQuery.refetch()
            }}
          >
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Split Panel */}
      <div className="grid min-w-0 grid-cols-1 gap-4 lg:grid-cols-[300px_1fr]">
        {/* Left: Statements List */}
        <section className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-canvas px-3.5 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {tr(`Bảng sao kê (${statements.length})`, `Statements (${statements.length})`)}
            </span>
            <span className="text-[10.5px] font-medium uppercase tracking-wide text-ink-muted">
              CSV
            </span>
          </div>

          <div className="erp-scroll max-h-[560px] divide-y divide-border overflow-y-auto">
            {statementsQuery.isLoading ? (
              Array.from({ length: 4 }).map((_, idx) => (
                <div key={idx} className="space-y-1.5 px-3.5 py-3">
                  <div className="h-3.5 w-2/3 animate-pulse rounded-[2px] bg-surface-muted" />
                  <div className="h-3 w-1/2 animate-pulse rounded-[2px] bg-surface-muted" />
                </div>
              ))
            ) : statements.length === 0 ? (
              <div className="px-4 py-10 text-center">
                <FileSpreadsheet
                  className="mx-auto mb-2 h-6 w-6 text-ink-muted/70"
                  strokeWidth={1.5}
                />
                <p className="text-[12.5px] text-ink-secondary">
                  {tr('Chưa có sao kê nào được nhập.', 'No bank statements imported yet.')}
                </p>
                <p className="mt-1 text-[11.5px] text-ink-muted">
                  {tr(
                    'Định dạng cột: transaction_date, reference, description, amount.',
                    'Expected CSV columns: transaction_date, reference, description, amount.',
                  )}
                </p>
              </div>
            ) : (
              statements.map((stmt) => {
                const isSelected = activeStatement?.id === stmt.id
                const pct =
                  stmt.totalLines > 0
                    ? Math.round((stmt.matchedLines / stmt.totalLines) * 100)
                    : 0
                return (
                  <button
                    key={stmt.id}
                    type="button"
                    onClick={() => setSelectedStatementId(stmt.id)}
                    className={cn(
                      'flex w-full flex-col gap-1.5 px-3.5 py-3 text-left transition-colors',
                      isSelected
                        ? 'border-l-2 border-l-brand bg-brand-subtle/70'
                        : 'border-l-2 border-l-transparent hover:bg-canvas/70',
                    )}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate font-mono text-[12px] font-semibold text-brand">
                        {stmt.statementNo}
                      </span>
                      <span className="shrink-0 rounded-[2px] border border-border bg-surface px-1.5 py-0.5 text-[10px] font-medium tabular-nums text-ink-secondary">
                        {stmt.accountCode}
                      </span>
                    </div>
                    <div
                      className="truncate text-[12px] text-ink"
                      title={stmt.fileName}
                    >
                      {stmt.fileName}
                    </div>
                    <div className="flex items-center justify-between gap-2 text-[11px] text-ink-muted tabular-nums">
                      <span>
                        {dayjs(stmt.importedAt).isValid()
                          ? dayjs(stmt.importedAt).format('DD/MM/YYYY HH:mm')
                          : stmt.importedAt}
                      </span>
                      <span>
                        {stmt.matchedLines}/{stmt.totalLines} {tr('đã khớp', 'matched')}
                      </span>
                    </div>
                    <div className="h-1 w-full overflow-hidden rounded-[2px] bg-surface-muted">
                      <div
                        className={cn(
                          'h-full rounded-[2px]',
                          pct === 100 ? 'bg-status-success' : 'bg-brand',
                        )}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </button>
                )
              })
            )}
          </div>
        </section>

        {/* Right: Auto-Match Reconciliation View */}
        <section className="min-w-0 space-y-3">
          {/* Summary + Action Toolbar */}
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-[12px] tabular-nums">
              <div>
                <span className="text-ink-muted">{tr('Tổng dòng:', 'Total:')} </span>
                <strong className="font-semibold text-ink">{summary.total}</strong>
              </div>
              <div className="flex items-center gap-1.5">
                <span className="h-1.5 w-1.5 rounded-[1px] bg-status-warning" />
                <span className="text-ink-muted">{tr('Gợi ý:', 'Suggested:')}</span>
                <strong className="font-semibold text-ink">{summary.suggested}</strong>
              </div>
              <div className="flex items-center gap-1.5">
                <span className="h-1.5 w-1.5 rounded-[1px] bg-status-draft" />
                <span className="text-ink-muted">{tr('Chưa khớp:', 'Unmatched:')}</span>
                <strong className="font-semibold text-ink">{summary.unmatched}</strong>
              </div>
              <div className="flex items-center gap-1.5">
                <span className="h-1.5 w-1.5 rounded-[1px] bg-status-success" />
                <span className="text-ink-muted">{tr('Đã đối chiếu:', 'Reconciled:')}</span>
                <strong className="font-semibold text-ink">{summary.reconciled}</strong>
              </div>
            </div>

            <PermissionGate permission="accounting:payment:write">
              <Button
                variant="primary"
                disabled={selectedLines.length === 0}
                onClick={() => setConfirmOpen(true)}
              >
                <CheckCheck className="h-3.5 w-3.5" strokeWidth={1.8} />
                {tr(
                  `Đối chiếu đã chọn (${selectedLines.length})`,
                  `Reconcile Selected (${selectedLines.length})`,
                )}
              </Button>
            </PermissionGate>
          </div>

          {/* Filter Tabs */}
          <div className="flex flex-wrap items-center gap-1 border-b border-border">
            {(
              [
                { id: 'ALL', vi: 'Tất cả', en: 'All' },
                { id: 'SUGGESTED', vi: 'Gợi ý khớp', en: 'Suggested' },
                { id: 'UNMATCHED', vi: 'Chưa khớp', en: 'Unmatched' },
                { id: 'RECONCILED', vi: 'Đã đối chiếu', en: 'Reconciled' },
                { id: 'IGNORED', vi: 'Bỏ qua', en: 'Ignored' },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setStatusFilter(tab.id)}
                className={cn(
                  '-mb-px border-b-2 px-3 py-1.5 text-[12px] font-medium transition-colors',
                  statusFilter === tab.id
                    ? 'border-brand text-brand'
                    : 'border-transparent text-ink-secondary hover:text-ink',
                )}
              >
                {tr(tab.vi, tab.en)}
              </button>
            ))}
          </div>

          <DataTable
            data={filteredLines}
            columns={columns}
            loading={linesQuery.isLoading}
            emptyTitle={
              activeStatement
                ? tr(
                    'Không có dòng giao dịch nào khớp bộ lọc hiện tại.',
                    'No statement lines match the current filter.',
                  )
                : tr(
                    'Chọn hoặc nhập một bảng sao kê CSV để bắt đầu đối chiếu.',
                    'Select or import a CSV statement to review auto-match results.',
                  )
            }
          />
        </section>
      </div>

      {/* Confirm Reconcile Dialog */}
      <ConfirmActionDialog
        open={confirmOpen}
        title={tr(
          `Xác nhận đối chiếu ${selectedLines.length} giao dịch?`,
          `Confirm reconciliation of ${selectedLines.length} line(s)?`,
        )}
        impactSummary={
          <div className="space-y-1.5 text-[12.5px]">
            <p>
              {tr(
                `Hệ thống sẽ tự động tạo và ghi sổ ${selectedLines.length} phiếu thu/chi (POSTED) gắn với chứng từ gợi ý tương ứng và đánh dấu dòng sao kê là Đã đối chiếu.`,
                `This atomically creates and posts ${selectedLines.length} payment record(s) linked to the suggested invoices/bills and marks each bank line as Reconciled.`,
              )}
            </p>
            <div className="flex items-center justify-between border-t border-border pt-1.5 text-[12px]">
              <span className="text-ink-secondary">
                {tr('Tổng biến động ròng:', 'Net transaction amount:')}
              </span>
              <CurrencyText value={selectedNetAmount} className="font-semibold" />
            </div>
            <p className="text-[11px] text-ink-muted">
              {tr(
                'Sử dụng Idempotency-Key theo từng dòng (bank-recon-{lineId}) để tránh ghi sổ trùng lặp.',
                'Uses deterministic Idempotency-Key (bank-recon-{lineId}) to prevent duplicate postings.',
              )}
            </p>
          </div>
        }
        confirmLabel={tr('Xác nhận đối chiếu', 'Reconcile & Post')}
        tone="primary"
        loading={reconcileMutation.isPending}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={() => {
          reconcileMutation.mutate(selectedLines.map((l) => l.id))
        }}
      />
    </div>
  )
}
