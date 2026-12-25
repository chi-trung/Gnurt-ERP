import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Download, Plus, RotateCcw, Search, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  accountingApi,
  type CreateJournalEntryRequest,
  type JournalEntryDto,
} from '@/api/accountingApi'
import { masterdataApi } from '@/api/masterdataApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateEnum } from '@/i18n/messages'
import { translateAccountName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { exportRowsToCsv } from '@/lib/csvExport'
import { useLocaleStore } from '@/stores/localeStore'

interface JournalLineDraft {
  key: string
  accountId: string
  debit: string
  credit: string
  lineNote: string
}

function makeJournalLineKey(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function createEmptyJournalLine(): JournalLineDraft {
  return {
    key: makeJournalLineKey(),
    accountId: '',
    debit: '',
    credit: '',
    lineNote: '',
  }
}

function toScaledUnits(value: string): number {
  const num = Number(value)
  if (!Number.isFinite(num) || num <= 0) return 0
  return Math.round(num * 10000)
}

/**
 * Immutable posted Journal Entries — NO delete checkboxes.
 */
export function JournalEntriesPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [target, setTarget] = useState<{ row: JournalEntryDto; mode: 'post' | 'reverse' } | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [postingDate, setPostingDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [description, setDescription] = useState('')
  const [sourceNo, setSourceNo] = useState('')
  const [lines, setLines] = useState<JournalLineDraft[]>(() => [
    createEmptyJournalLine(),
    createEmptyJournalLine(),
  ])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['accounting', 'journals', { page, size, search }],
    queryFn: () => accountingApi.listJournals({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

  const accountsQuery = useQuery({
    queryKey: ['masterdata', 'accounts', 'lookup'],
    queryFn: masterdataApi.listAccounts,
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const postableAccounts = useMemo(() => {
    const all = accountsQuery.data ?? []
    const activePostable = all.filter((a) => a.isActive && a.isPostable)
    return activePostable.length > 0 ? activePostable : all.filter((a) => a.isActive)
  }, [accountsQuery.data])

  const createMutation = useMutation({
    mutationFn: (payload: CreateJournalEntryRequest) => accountingApi.createJournal(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting'] })
      setDrawerOpen(false)
      setFormError(null)
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const handleOpenCreate = () => {
    setPostingDate(dayjs().format('YYYY-MM-DD'))
    setDescription('')
    setSourceNo('')
    setLines([createEmptyJournalLine(), createEmptyJournalLine()])
    setFormError(null)
    setDrawerOpen(true)
  }

  const updateLine = (key: string, patch: Partial<JournalLineDraft>) => {
    setLines((prev) => prev.map((line) => (line.key === key ? { ...line, ...patch } : line)))
  }

  const balance = useMemo(() => {
    let debitUnits = 0
    let creditUnits = 0
    for (const line of lines) {
      debitUnits += toScaledUnits(line.debit)
      creditUnits += toScaledUnits(line.credit)
    }
    const diffUnits = debitUnits - creditUnits
    return {
      totalDebit: debitUnits / 10000,
      totalCredit: creditUnits / 10000,
      diff: Math.abs(diffUnits) / 10000,
      isBalanced: debitUnits > 0 && creditUnits > 0 && diffUnits === 0,
    }
  }, [lines])

  const handleSubmitCreate = (e: FormEvent) => {
    e.preventDefault()
    if (!postingDate) {
      setFormError(tr('Vui lòng chọn ngày hạch toán.', 'Please select a posting date.'))
      return
    }
    if (!description.trim()) {
      setFormError(tr('Vui lòng nhập diễn giải bút toán.', 'Please enter a journal description.'))
      return
    }
    if (lines.length < 2) {
      setFormError(tr('Bút toán phải có ít nhất 2 dòng Nợ / Có.', 'At least two journal lines are required.'))
      return
    }

    const parsedLines: CreateJournalEntryRequest['lines'] = []
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i]
      const debit = line.debit === '' ? 0 : Number(line.debit)
      const credit = line.credit === '' ? 0 : Number(line.credit)
      if (!line.accountId) {
        setFormError(tr(`Dòng ${i + 1}: chưa chọn tài khoản.`, `Line ${i + 1}: please select an account.`))
        return
      }
      if (!Number.isFinite(debit) || debit < 0 || !Number.isFinite(credit) || credit < 0) {
        setFormError(tr(`Dòng ${i + 1}: số tiền Nợ/Có phải >= 0.`, `Line ${i + 1}: debit/credit must be >= 0.`))
        return
      }
      if (debit > 0 && credit > 0) {
        setFormError(tr(`Dòng ${i + 1}: chỉ nhập bên Nợ hoặc bên Có trên một dòng.`, `Line ${i + 1}: enter either Debit or Credit, not both.`))
        return
      }
      if (debit === 0 && credit === 0) {
        setFormError(tr(`Dòng ${i + 1}: số tiền Nợ hoặc Có phải lớn hơn 0.`, `Line ${i + 1}: either Debit or Credit must be > 0.`))
        return
      }
      parsedLines.push({
        accountId: line.accountId,
        debit,
        credit,
        lineNote: line.lineNote.trim() || undefined,
      })
    }

    if (!balance.isBalanced) {
      setFormError(
        tr(
          'Bút toán chưa cân bằng! Tổng Nợ phải bằng Tổng Có và lớn hơn 0.',
          'Journal entry is out of balance. Total Debit must equal Total Credit and be > 0.',
        ),
      )
      return
    }

    setFormError(null)
    createMutation.mutate({
      postingDate,
      description: description.trim(),
      sourceType: 'MANUAL',
      sourceNo: sourceNo.trim() || undefined,
      lines: parsedLines,
    })
  }

  const mutation = useMutation({
    mutationFn: async ({ id, mode, reason }: { id: string; mode: 'post' | 'reverse'; reason?: string }) =>
      mode === 'post' ? accountingApi.postJournal(id) : accountingApi.reverseJournal(id, reason ?? ''),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<JournalEntryDto>[]>(
    () => [
      { accessorKey: 'entryNo', header: 'Entry No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.entryNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'postingDate', header: 'Posting Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.postingDate}</span>, meta: { minWidth: 115 } },
      { accessorKey: 'sourceType', header: 'Source', cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{translateEnum(row.original.sourceType, locale)}{row.original.sourceNo ? ` · ${row.original.sourceNo}` : ''}</span>, meta: { minWidth: 150 } },
      { accessorKey: 'description', header: 'Description', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink" title={row.original.description}>{row.original.description}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'totalDebit', header: 'Total Debit', cell: ({ row }) => <CurrencyText value={row.original.totalDebit} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'totalCredit', header: 'Total Credit', cell: ({ row }) => <CurrencyText value={row.original.totalCredit} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 100 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 100, align: 'right' },
        cell: ({ row }) => (
          <PermissionGate permission="accounting:journal:post">
            {row.original.status === 'DRAFT' ? (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, mode: 'post' })}>
                {tr('Ghi sổ', 'Post')}
              </Button>
            ) : !row.original.reversedById ? (
              <Button size="xs" variant="dangerOutline" onClick={() => setTarget({ row: row.original, mode: 'reverse' })}>
                {tr('Đảo bút toán', 'Reverse')}
              </Button>
            ) : null}
          </PermissionGate>
        ),
      },
    ],
    [tr, locale],
  )

  const journalRows = query.data?.items ?? []
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  const handleExportCsv = () => {
    if (journalRows.length === 0) return
    exportRowsToCsv(`journal-entries-${dayjs().format('YYYYMMDD-HHmm')}.csv`, journalRows, [
      { header: tr('Số bút toán', 'Entry No.'), value: (r) => r.entryNo },
      { header: tr('Ngày hạch toán', 'Posting Date'), value: (r) => r.postingDate },
      { header: tr('Nguồn', 'Source'), value: (r) => translateEnum(r.sourceType, locale) },
      { header: tr('Chứng từ gốc', 'Source No.'), value: (r) => r.sourceNo ?? '' },
      { header: tr('Diễn giải', 'Description'), value: (r) => r.description },
      { header: tr('Tổng Nợ (VND)', 'Total Debit (VND)'), value: (r) => r.totalDebit },
      { header: tr('Tổng Có (VND)', 'Total Credit (VND)'), value: (r) => r.totalCredit },
      { header: tr('Trạng thái', 'Status'), value: (r) => translateEnum(r.status, locale) },
    ])
  }

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Bút toán Nợ / Có', 'Journal Entries')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Sổ cái kép luôn cân bằng (Tổng Nợ = Tổng Có). Bút toán đã ghi sổ chỉ sửa bằng phiếu đảo.',
              'Balanced double-entry ledger. Posted entries are immutable — corrections use Reversal.',
            )}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="secondary" disabled={journalRows.length === 0} onClick={handleExportCsv}>
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />{tr('Xuất Excel', 'Export')}
          </Button>
          <PermissionGate permission="accounting:journal:write">
            <Button variant="primary" onClick={handleOpenCreate}>
              <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />{tr('Lập bút toán mới', 'New Manual JE')}
            </Button>
          </PermissionGate>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input type="text" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder={tr('Tìm số bút toán hoặc diễn giải...', 'Search entry no. or description...')} className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none" />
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
        emptyTitle={tr('Chưa có bút toán nào.', 'No journal entries found.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={tr('Lập bút toán thủ công', 'New Manual Journal Entry')}
        subtitle={tr(
          'Tối thiểu 2 dòng hạch toán và phải cân bằng Tổng Nợ = Tổng Có.',
          'Minimum 2 lines required; Total Debit must equal Total Credit.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button variant="secondary" disabled={createMutation.isPending} onClick={() => setDrawerOpen(false)}>
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              variant="primary"
              type="submit"
              form="journal-create-form"
              loading={createMutation.isPending}
              disabled={!balance.isBalanced || lines.length < 2}
            >
              {tr('Lưu bút toán Nháp', 'Save Draft Entry')}
            </Button>
          </>
        }
      >
        <form id="journal-create-form" onSubmit={handleSubmitCreate} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <label htmlFor="je-posting-date" className="block text-[12px] font-medium text-ink">
                {tr('Ngày hạch toán', 'Posting Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="je-posting-date"
                type="date"
                required
                value={postingDate}
                onChange={(e) => setPostingDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="je-source-no" className="block text-[12px] font-medium text-ink">
                {tr('Số chứng từ tham chiếu', 'Reference No.')}
              </label>
              <input
                id="je-source-no"
                type="text"
                value={sourceNo}
                onChange={(e) => setSourceNo(e.target.value)}
                placeholder={tr('Ví dụ: PKT-2026-01', 'e.g., REF-2026-01')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1 sm:col-span-2">
              <label htmlFor="je-description" className="block text-[12px] font-medium text-ink">
                {tr('Diễn giải', 'Description')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="je-description"
                type="text"
                required
                maxLength={255}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder={tr('Nội dung nghiệp vụ kinh tế phát sinh...', 'Describe the accounting transaction...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[12px] font-semibold text-ink">
                {tr('Dòng hạch toán Nợ / Có', 'Debit / Credit Lines')} <span className="text-status-danger">*</span>
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, createEmptyJournalLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2">
              {lines.map((line, idx) => (
                <div key={line.key} className="space-y-2 rounded-[3px] border border-border bg-canvas/50 p-2.5">
                  <div className="flex items-center gap-2">
                    <span className="w-5 shrink-0 font-mono text-[11px] text-ink-muted">#{idx + 1}</span>
                    <select
                      aria-label={tr(`Tài khoản dòng ${idx + 1}`, `Line ${idx + 1} account`)}
                      value={line.accountId}
                      onChange={(e) => updateLine(line.key, { accountId: e.target.value })}
                      className="h-[32px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] text-ink focus:border-brand focus:outline-none"
                    >
                      <option value="">
                        {accountsQuery.isLoading
                          ? tr('Đang tải tài khoản...', 'Loading accounts...')
                          : tr('-- Chọn tài khoản --', '-- Select account --')}
                      </option>
                      {postableAccounts.map((acc) => (
                        <option key={acc.id} value={acc.id}>
                          {acc.code} — {translateAccountName(acc.code, acc.name, locale)}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      disabled={lines.length <= 2}
                      onClick={() => setLines((prev) => prev.filter((item) => item.key !== line.key))}
                      aria-label={tr(`Xóa dòng ${idx + 1}`, `Remove line ${idx + 1}`)}
                      className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.7} />
                    </button>
                  </div>

                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Bên Nợ (VND)', 'Debit (VND)')}</span>
                      <input
                        type="number"
                        min="0"
                        step="any"
                        placeholder="0"
                        value={line.debit}
                        onChange={(e) => {
                          const val = e.target.value
                          updateLine(line.key, Number(val) > 0 ? { debit: val, credit: '' } : { debit: val })
                        }}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Bên Có (VND)', 'Credit (VND)')}</span>
                      <input
                        type="number"
                        min="0"
                        step="any"
                        placeholder="0"
                        value={line.credit}
                        onChange={(e) => {
                          const val = e.target.value
                          updateLine(line.key, Number(val) > 0 ? { credit: val, debit: '' } : { credit: val })
                        }}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Ghi chú dòng', 'Line Note')}</span>
                      <input
                        type="text"
                        value={line.lineNote}
                        onChange={(e) => updateLine(line.key, { lineNote: e.target.value })}
                        placeholder={tr('Tùy chọn', 'Optional')}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                      />
                    </label>
                  </div>
                </div>
              ))}
            </div>

            <div
              className={
                balance.isBalanced
                  ? 'space-y-1.5 rounded-[3px] border border-status-success/40 bg-[#f0fdf4] px-3 py-2.5 text-[12px]'
                  : 'space-y-1.5 rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2.5 text-[12px]'
              }
            >
              <div className="flex justify-between">
                <span className="text-ink-secondary">{tr('Tổng Nợ', 'Total Debit')}</span>
                <CurrencyText value={balance.totalDebit} className="font-semibold" />
              </div>
              <div className="flex justify-between">
                <span className="text-ink-secondary">{tr('Tổng Có', 'Total Credit')}</span>
                <CurrencyText value={balance.totalCredit} className="font-semibold" />
              </div>
              <div className="flex items-center justify-between border-t border-border pt-1.5 font-semibold">
                <span className={balance.isBalanced ? 'text-status-success' : 'text-status-danger'}>
                  {balance.isBalanced
                    ? tr('Đã cân bằng (Nợ = Có)', 'Balanced (Debit = Credit)')
                    : tr('Chênh lệch chưa cân bằng', 'Out of balance')}
                </span>
                <CurrencyText
                  value={balance.diff}
                  className={balance.isBalanced ? 'text-status-success' : 'text-status-danger'}
                />
              </div>
            </div>
          </div>
        </form>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={
          target?.mode === 'post'
            ? tr(`Ghi sổ bút toán ${target.row.entryNo}?`, `Post Journal Entry ${target.row.entryNo}?`)
            : tr(`Đảo bút toán ${target?.row.entryNo}?`, `Reverse Journal Entry ${target?.row.entryNo}?`)
        }
        impactSummary={
          target?.mode === 'post'
            ? tr(
                'Ghi sổ vĩnh viễn bút toán cân bằng này vào sổ cái. Sau khi ghi sổ không thể chỉnh sửa hoặc xóa.',
                'Posts this balanced entry permanently to the General Ledger. It cannot be edited or deleted afterwards.',
              )
            : tr(
                'Tạo một bút toán mới đối ứng ngược lại để triệt tiêu toàn bộ dòng Nợ / Có của bút toán này.',
                'Creates a new opposite balanced Journal Entry neutralizing every debit/credit line of this entry.',
              )
        }
        confirmLabel={
          target?.mode === 'post' ? tr('Ghi sổ bút toán', 'Post Entry') : tr('Đảo bút toán', 'Reverse Entry')
        }
        tone={target?.mode === 'reverse' ? 'danger' : 'primary'}
        reasonRequired={target?.mode === 'reverse'}
        loading={mutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={({ reason }) => {
          if (!target) return
          mutation.mutate({ id: target.row.id, mode: target.mode, reason })
        }}
      />
    </div>
  )
}
