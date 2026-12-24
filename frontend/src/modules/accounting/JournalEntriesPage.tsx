import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Download, Plus, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { accountingApi, type JournalEntryDto } from '@/api/accountingApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

/**
 * Immutable posted Journal Entries — NO delete checkboxes.
 */
export function JournalEntriesPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [target, setTarget] = useState<{ row: JournalEntryDto; mode: 'post' | 'reverse' } | null>(null)

  const query = useQuery({
    queryKey: ['accounting', 'journals', { page, size, search }],
    queryFn: () => accountingApi.listJournals({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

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
      { accessorKey: 'sourceType', header: 'Source', cell: ({ row }) => <span className="font-mono text-[11px] text-ink-secondary">{row.original.sourceType}{row.original.sourceNo ? ` · ${row.original.sourceNo}` : ''}</span>, meta: { minWidth: 150 } },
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
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, mode: 'post' })}>Post</Button>
            ) : !row.original.reversedById ? (
              <Button size="xs" variant="dangerOutline" onClick={() => setTarget({ row: row.original, mode: 'reverse' })}>Reverse</Button>
            ) : null}
          </PermissionGate>
        ),
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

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
          <Button variant="secondary" disabled={(query.data?.items.length ?? 0) === 0}>
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />{tr('Xuất Excel', 'Export')}
          </Button>
          <PermissionGate permission="accounting:journal:write">
            <Button variant="primary"><Plus className="h-3.5 w-3.5" strokeWidth={1.8} />{tr('Lập bút toán mới', 'New Manual JE')}</Button>
          </PermissionGate>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input type="text" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder="Search entry no. or description..." className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none" />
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
        emptyTitle={tr('Chưa có bút toán nào.', 'No journal entries found.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={target?.mode === 'post' ? `Post Journal Entry ${target.row.entryNo}?` : `Reverse Journal Entry ${target?.row.entryNo}?`}
        impactSummary={
          target?.mode === 'post'
            ? 'Posts this balanced entry permanently to the General Ledger. It cannot be edited or deleted afterwards.'
            : 'Creates a new opposite balanced Journal Entry neutralizing every debit/credit line of this entry.'
        }
        confirmLabel={target?.mode === 'post' ? 'Post Entry' : 'Reverse Entry'}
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
