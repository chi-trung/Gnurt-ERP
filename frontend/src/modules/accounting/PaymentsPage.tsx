import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  accountingApi,
  type PaymentDto,
  type SavePaymentRequest,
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
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export function PaymentsPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<'RECEIPT' | 'PAYMENT'>('RECEIPT')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<PaymentDto | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [paymentType, setPaymentType] = useState<'RECEIPT' | 'PAYMENT'>('RECEIPT')
  const [partnerId, setPartnerId] = useState('')
  const [paymentDate, setPaymentDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [paymentMethod, setPaymentMethod] = useState<'CASH' | 'BANK_TRANSFER'>('BANK_TRANSFER')
  const [amount, setAmount] = useState('')
  const [referenceNote, setReferenceNote] = useState('')
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['accounting', 'payments', tab, { page, size }],
    queryFn: () => accountingApi.listPayments({ page, size, paymentType: tab }),
    retry: false,
  })

  const customersQuery = useQuery({
    queryKey: ['masterdata', 'customers', 'lookup-active'],
    queryFn: () => masterdataApi.listCustomers({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen && paymentType === 'RECEIPT',
    staleTime: 60_000,
  })

  const suppliersQuery = useQuery({
    queryKey: ['masterdata', 'suppliers', 'lookup-active'],
    queryFn: () => masterdataApi.listSuppliers({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen && paymentType === 'PAYMENT',
    staleTime: 60_000,
  })

  const partnerOptions =
    paymentType === 'RECEIPT'
      ? (customersQuery.data?.items ?? [])
      : (suppliersQuery.data?.items ?? [])
  const partnersLoading =
    paymentType === 'RECEIPT' ? customersQuery.isLoading : suppliersQuery.isLoading

  const createMutation = useMutation({
    mutationFn: (payload: SavePaymentRequest) => accountingApi.createPayment(payload),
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
    setPaymentType(tab)
    setPartnerId('')
    setPaymentDate(dayjs().format('YYYY-MM-DD'))
    setPaymentMethod('BANK_TRANSFER')
    setAmount('')
    setReferenceNote('')
    setFormError(null)
    setDrawerOpen(true)
  }

  const handleSubmitCreate = (e: FormEvent) => {
    e.preventDefault()
    if (!partnerId) {
      setFormError(
        paymentType === 'RECEIPT'
          ? tr('Vui lòng chọn khách hàng.', 'Please select a customer.')
          : tr('Vui lòng chọn nhà cung cấp.', 'Please select a supplier.'),
      )
      return
    }
    if (!paymentDate) {
      setFormError(tr('Vui lòng chọn ngày chứng từ.', 'Please select a payment date.'))
      return
    }
    const parsedAmount = Number(amount)
    if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
      setFormError(tr('Số tiền phải lớn hơn 0.', 'Amount must be greater than zero.'))
      return
    }

    setFormError(null)
    createMutation.mutate({
      paymentType,
      partnerType: paymentType === 'RECEIPT' ? 'CUSTOMER' : 'SUPPLIER',
      partnerId,
      paymentDate,
      paymentMethod,
      amount: parsedAmount,
      referenceNote: referenceNote.trim() || undefined,
    })
  }

  const postMutation = useMutation({
    mutationFn: (id: string) => accountingApi.postPayment(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<PaymentDto>[]>(
    () => [
      { accessorKey: 'paymentNo', header: 'No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.paymentNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'partnerName', header: tab === 'RECEIPT' ? 'Customer' : 'Supplier', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.partnerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'paymentMethod', header: 'Method', cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{translateEnum(row.original.paymentMethod, locale)}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'paymentDate', header: 'Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.paymentDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'amount', header: 'Amount (VND)', cell: ({ row }) => <CurrencyText value={row.original.amount} />, meta: { minWidth: 140, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 110 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 90, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="accounting:payment:write">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                {tr('Ghi sổ', 'Post')}
              </Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [tab, tr, locale],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Phiếu thu / chi công nợ', 'Payments & Receipts')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Quản lý thu tiền khách hàng và thanh toán nhà cung cấp kèm phân bổ hóa đơn.', 'Unified customer receipts and supplier payments with invoice allocations.')}
          </p>
        </div>
        <PermissionGate permission="accounting:payment:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tab === 'RECEIPT' ? tr('Lập phiếu thu', 'New Receipt') : tr('Lập phiếu chi', 'New Payment')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex items-center gap-1 border-b border-border">
        {(['RECEIPT', 'PAYMENT'] as const).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => { setTab(t); setPage(0) }}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium',
              tab === t ? 'border-brand text-brand' : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {t === 'RECEIPT' ? tr('Phiếu thu khách hàng', 'Customer Receipts') : tr('Phiếu chi nhà cung cấp', 'Supplier Payments')}
          </button>
        ))}
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có phiếu thu / chi nào.', 'No payments recorded.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="md"
        title={
          paymentType === 'RECEIPT'
            ? tr('Lập phiếu thu khách hàng', 'New Customer Receipt')
            : tr('Lập phiếu chi nhà cung cấp', 'New Supplier Payment')
        }
        subtitle={
          paymentType === 'RECEIPT'
            ? tr(
                'Tạo phiếu thu ở trạng thái Nháp (Nợ 1010/1020 / Có 1100 khi ghi sổ).',
                'Creates a DRAFT receipt (posts DR 1010/1020 / CR 1100 on post).',
              )
            : tr(
                'Tạo phiếu chi ở trạng thái Nháp (Nợ 2010 / Có 1010/1020 khi ghi sổ).',
                'Creates a DRAFT payment (posts DR 2010 / CR 1010/1020 on post).',
              )
        }
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button variant="secondary" disabled={createMutation.isPending} onClick={() => setDrawerOpen(false)}>
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button variant="primary" type="submit" form="payment-create-form" loading={createMutation.isPending}>
              {paymentType === 'RECEIPT'
                ? tr('Lưu phiếu thu', 'Save Receipt')
                : tr('Lưu phiếu chi', 'Save Payment')}
            </Button>
          </>
        }
      >
        <form id="payment-create-form" onSubmit={handleSubmitCreate} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="space-y-1">
            <label htmlFor="pay-partner" className="block text-[12px] font-medium text-ink">
              {paymentType === 'RECEIPT'
                ? tr('Khách hàng', 'Customer')
                : tr('Nhà cung cấp', 'Supplier')}{' '}
              <span className="text-status-danger">*</span>
            </label>
            <select
              id="pay-partner"
              required
              value={partnerId}
              onChange={(e) => setPartnerId(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
            >
              <option value="">
                {partnersLoading
                  ? tr('Đang tải danh sách...', 'Loading partners...')
                  : paymentType === 'RECEIPT'
                    ? tr('-- Chọn khách hàng --', '-- Select customer --')
                    : tr('-- Chọn nhà cung cấp --', '-- Select supplier --')}
              </option>
              {partnerOptions.map((partner) => (
                <option key={partner.id} value={partner.id}>
                  {partner.code} — {partner.name}
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <label htmlFor="pay-date" className="block text-[12px] font-medium text-ink">
                {tr('Ngày thu / chi', 'Payment Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="pay-date"
                type="date"
                required
                value={paymentDate}
                onChange={(e) => setPaymentDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="pay-method" className="block text-[12px] font-medium text-ink">
                {tr('Phương thức', 'Method')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="pay-method"
                value={paymentMethod}
                onChange={(e) => setPaymentMethod(e.target.value as 'CASH' | 'BANK_TRANSFER')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              >
                <option value="BANK_TRANSFER">{tr('Chuyển khoản (TK 1020)', 'Bank Transfer (1020)')}</option>
                <option value="CASH">{tr('Tiền mặt (TK 1010)', 'Cash (1010)')}</option>
              </select>
            </div>
          </div>

          <div className="space-y-1">
            <label htmlFor="pay-amount" className="block text-[12px] font-medium text-ink">
              {tr('Số tiền (VND)', 'Amount (VND)')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="pay-amount"
              type="number"
              min="0.0001"
              step="any"
              required
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              placeholder="0"
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[13px] tabular-nums text-ink focus:border-brand focus:outline-none"
            />
          </div>

          <div className="space-y-1">
            <label htmlFor="pay-note" className="block text-[12px] font-medium text-ink">
              {tr('Ghi chú / Tham chiếu', 'Reference Note')}
            </label>
            <input
              id="pay-note"
              type="text"
              value={referenceNote}
              onChange={(e) => setReferenceNote(e.target.value)}
              placeholder={tr('Số ủy nhiệm chi, nội dung chuyển khoản...', 'Wire reference or payment memo...')}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
            />
          </div>
        </form>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={
          target?.paymentType === 'RECEIPT'
            ? tr(`Ghi sổ phiếu thu ${target?.paymentNo}?`, `Post Receipt ${target?.paymentNo}?`)
            : tr(`Ghi sổ phiếu chi ${target?.paymentNo}?`, `Post Payment ${target?.paymentNo}?`)
        }
        impactSummary={
          target?.paymentType === 'RECEIPT'
            ? tr(
                'Cập nhật số tiền đã thu của hóa đơn bán hàng được phân bổ và ghi bút toán Nợ tiền mặt/ngân hàng (1010/1020) / Có phải thu khách hàng (1100).',
                'Updates allocated Sales Invoice paid status and posts DR 1010/1020 Cash or Bank / CR 1100 AR.',
              )
            : tr(
                'Cập nhật số tiền đã trả của hóa đơn nhà cung cấp được phân bổ và ghi bút toán Nợ phải trả nhà cung cấp (2010) / Có tiền mặt/ngân hàng (1010/1020).',
                'Updates allocated Supplier Bill paid status and posts DR 2010 AP / CR 1010/1020 Cash or Bank.',
              )
        }
        confirmLabel={tr('Ghi sổ', 'Post')}
        tone="primary"
        loading={postMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) postMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
