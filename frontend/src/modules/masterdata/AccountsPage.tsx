import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type AccountDto } from '@/api/masterdataApi'
import { DataTable, StatusIndicator } from '@/components/erp'
import { translateEnum } from '@/i18n/messages'
import { translateAccountName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'

export function AccountsPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const query = useQuery({
    queryKey: ['masterdata', 'accounts'],
    queryFn: masterdataApi.listAccounts,
    retry: false,
  })

  const columns = useMemo<ColumnDef<AccountDto>[]>(
    () => [
      {
        accessorKey: 'code',
        header: 'Account Code',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-semibold text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'name',
        header: 'Account Name',
        cell: ({ row }) => (
          <span className="font-medium text-ink">
            {translateAccountName(row.original.code, row.original.name, locale)}
          </span>
        ),
        meta: { minWidth: 240 },
      },
      {
        accessorKey: 'accountType',
        header: 'Type',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {translateEnum(row.original.accountType, locale)}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'normalBalance',
        header: 'Normal Balance',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {translateEnum(row.original.normalBalance, locale)}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'isPostable',
        header: 'Postable',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {row.original.isPostable ? tr('Có', 'Yes') : tr('Tài khoản tổng', 'Header')}
          </span>
        ),
        meta: { minWidth: 90 },
      },
      {
        accessorKey: 'isActive',
        header: 'Status',
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 100 },
      },
    ],
    [tr, locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Hệ thống tài khoản kế toán', 'Chart of Accounts')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr('Hệ thống tài khoản chuẩn dùng để hạch toán tự động các bút toán Nợ / Có.', 'Standard double-entry accounts used for automated GL postings.')}
        </p>
      </div>

      <DataTable
        data={query.data ?? []}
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
        emptyTitle={tr('Chưa có tài khoản kế toán nào.', 'Chart of Accounts not loaded.')}
      />
    </div>
  )
}
