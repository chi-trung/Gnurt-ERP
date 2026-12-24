import { useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Plus, Trash2 } from 'lucide-react'
import { purchasingApi, type PurchaseOrderLineDto } from '@/api/purchasingApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DocumentStepper,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { cn } from '@/lib/utils'

const PO_STEPS = ['Draft', 'Pending Approval', 'Approved', 'Received']

function stepIndexFor(status: string): number {
  switch (status) {
    case 'DRAFT':
      return 0
    case 'PENDING_APPROVAL':
    case 'REJECTED':
      return 1
    case 'APPROVED':
    case 'PARTIALLY_RECEIVED':
      return 2
    case 'RECEIVED':
    case 'CLOSED':
      return 3
    default:
      return 0
  }
}

type ActionDialog = 'submit' | 'approve' | 'reject' | 'cancel' | null
type DetailTab = 'linked' | 'journal' | 'audit'

export function PurchaseOrderFormPage() {
  const { id } = useParams<{ id: string }>()
  const isNew = !id || id === 'new'
  const queryClient = useQueryClient()

  const [lines, setLines] = useState<PurchaseOrderLineDto[]>([
    { productId: '', sku: '', productName: '', orderedQty: 1, unitPrice: 0, discountRate: 0, taxRate: 10 },
  ])
  const [notes, setNotes] = useState('')
  const [dialog, setDialog] = useState<ActionDialog>(null)
  const [tab, setTab] = useState<DetailTab>('linked')

  const poQuery = useQuery({
    queryKey: ['purchasing', 'orders', id],
    queryFn: () => purchasingApi.getOrder(id!),
    enabled: !isNew,
    retry: false,
  })

  const po = poQuery.data
  const status = po?.status ?? 'DRAFT'
  const isEditable = isNew || status === 'DRAFT' || status === 'REJECTED'
  const activeLines = po?.lines ?? lines

  const totals = useMemo(() => {
    let subtotal = 0
    let discount = 0
    let tax = 0
    for (const line of activeLines) {
      const gross = line.orderedQty * line.unitPrice
      const disc = gross * (line.discountRate / 100)
      const net = gross - disc
      subtotal += gross
      discount += disc
      tax += net * (line.taxRate / 100)
    }
    return { subtotal, discount, tax, total: subtotal - discount + tax }
  }, [activeLines])

  const actionMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: ActionDialog; reason?: string }) => {
      if (!id || isNew) return
      if (mode === 'submit') return purchasingApi.submitOrder(id)
      if (mode === 'approve') return purchasingApi.approveOrder(id, reason)
      if (mode === 'reject') return purchasingApi.rejectOrder(id, reason ?? '')
      if (mode === 'cancel') return purchasingApi.cancelOrder(id, reason ?? '')
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setDialog(null)
    },
  })

  const updateLine = (idx: number, patch: Partial<PurchaseOrderLineDto>) => {
    setLines((prev) => prev.map((row, i) => (i === idx ? { ...row, ...patch } : row)))
  }

  return (
    <div className="min-w-0 space-y-4">
      {/* Sticky Document Header Bar */}
      <div className="sticky top-0 z-20 -mx-4 -mt-4 border-b border-border bg-surface px-4 py-3 lg:-mx-5 lg:-mt-5 lg:px-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="min-w-0 space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <Link
                to="/purchasing/orders"
                className="inline-flex items-center gap-1 text-[12px] text-ink-secondary hover:text-ink"
              >
                <ArrowLeft className="h-3.5 w-3.5" strokeWidth={1.7} />
                PO List
              </Link>
              <span className="text-border-strong">/</span>
              <h1 className="font-mono text-[16px] font-semibold text-ink">
                {isNew ? 'NEW PURCHASE ORDER' : (po?.poNo ?? id)}
              </h1>
              <StatusIndicator status={status} variant="header" />
            </div>
            <DocumentStepper
              steps={PO_STEPS}
              currentStep={stepIndexFor(status)}
              isErrorState={status === 'REJECTED' || status === 'CANCELLED'}
            />
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            {isEditable && (
              <>
                <Button variant="secondary">Save Draft</Button>
                {!isNew && (
                  <Button variant="primary" onClick={() => setDialog('submit')}>
                    Submit for Approval
                  </Button>
                )}
              </>
            )}
            {status === 'PENDING_APPROVAL' && (
              <PermissionGate permission="purchasing:po:approve">
                <Button variant="dangerOutline" onClick={() => setDialog('reject')}>
                  Reject
                </Button>
                <Button variant="primary" onClick={() => setDialog('approve')}>
                  Approve
                </Button>
              </PermissionGate>
            )}
            {(status === 'DRAFT' || status === 'PENDING_APPROVAL' || status === 'APPROVED') && !isNew && (
              <Button variant="dangerOutline" onClick={() => setDialog('cancel')}>
                Cancel PO
              </Button>
            )}
          </div>
        </div>
      </div>

      {/* Metadata Grid */}
      <div className="grid grid-cols-1 gap-4 rounded-[4px] border border-border bg-surface p-4 md:grid-cols-2 xl:grid-cols-3">
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            Supplier
          </label>
          <input
            type="text"
            disabled={!isEditable}
            defaultValue={po?.supplierName ?? ''}
            placeholder="Select supplier..."
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] disabled:bg-canvas"
          />
        </div>
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            Receiving Warehouse
          </label>
          <select
            disabled={!isEditable}
            defaultValue={po?.warehouseCode ?? 'WH-HCM-01'}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] disabled:bg-canvas"
          >
            <option value="WH-HCM-01">WH-HCM-01 — Tan Binh Main</option>
            <option value="WH-HCM-02">WH-HCM-02 — District 7</option>
            <option value="WH-HN-01">WH-HN-01 — Cau Giay</option>
          </select>
        </div>
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            Expected Delivery Date
          </label>
          <input
            type="date"
            disabled={!isEditable}
            defaultValue={po?.expectedDate ?? ''}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums disabled:bg-canvas"
          />
        </div>
        <div className="md:col-span-2 xl:col-span-3">
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            Notes
          </label>
          <input
            type="text"
            disabled={!isEditable}
            value={po?.notes ?? notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Delivery instructions or supplier reference..."
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] disabled:bg-canvas"
          />
        </div>
      </div>

      {/* Line Items Table */}
      <div className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
        <div className="flex items-center justify-between border-b border-border bg-canvas px-3 py-2">
          <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
            Order Lines ({activeLines.length})
          </span>
          {isEditable && (
            <Button
              size="xs"
              variant="secondary"
              onClick={() =>
                setLines((prev) => [
                  ...prev,
                  { productId: '', sku: '', productName: '', orderedQty: 1, unitPrice: 0, discountRate: 0, taxRate: 10 },
                ])
              }
            >
              <Plus className="h-3 w-3" strokeWidth={1.8} />
              Add Line
            </Button>
          )}
        </div>

        <div className="erp-scroll overflow-x-auto">
          <table className="w-full border-collapse text-left">
            <thead className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              <tr>
                <th className="min-w-[220px] px-3 py-2">Product / SKU</th>
                <th className="min-w-[90px] px-3 py-2 text-right">Qty</th>
                <th className="min-w-[130px] px-3 py-2 text-right">Unit Price</th>
                <th className="min-w-[90px] px-3 py-2 text-right">Disc %</th>
                <th className="min-w-[80px] px-3 py-2 text-right">VAT %</th>
                <th className="min-w-[140px] px-3 py-2 text-right">Line Total</th>
                {isEditable && <th className="w-[44px] px-2 py-2" />}
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {activeLines.map((line, idx) => {
                const net = line.orderedQty * line.unitPrice * (1 - line.discountRate / 100)
                const lineTotal = net * (1 + line.taxRate / 100)
                return (
                  <tr key={line.id ?? idx} className="h-[42px]">
                    <td className="px-3 py-1.5">
                      <input
                        type="text"
                        disabled={!isEditable}
                        value={line.sku ?? line.productName ?? ''}
                        onChange={(e) => updateLine(idx, { sku: e.target.value })}
                        placeholder="SKU-LAP-001"
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 font-mono text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={1}
                        disabled={!isEditable}
                        value={line.orderedQty}
                        onChange={(e) => updateLine(idx, { orderedQty: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0}
                        disabled={!isEditable}
                        value={line.unitPrice}
                        onChange={(e) => updateLine(idx, { unitPrice: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0}
                        max={100}
                        disabled={!isEditable}
                        value={line.discountRate}
                        onChange={(e) => updateLine(idx, { discountRate: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0}
                        max={100}
                        disabled={!isEditable}
                        value={line.taxRate}
                        onChange={(e) => updateLine(idx, { taxRate: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5 text-right">
                      <CurrencyText value={line.lineTotal ?? lineTotal} />
                    </td>
                    {isEditable && (
                      <td className="px-2 py-1.5 text-center">
                        <button
                          type="button"
                          disabled={activeLines.length <= 1}
                          onClick={() => setLines((prev) => prev.filter((_, i) => i !== idx))}
                          className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                          aria-label="Remove line"
                        >
                          <Trash2 className="h-3.5 w-3.5" strokeWidth={1.6} />
                        </button>
                      </td>
                    )}
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>

        {/* Right-aligned Totals Panel */}
        <div className="border-t border-border bg-canvas/40 p-4">
          <div className="ml-auto w-full space-y-1.5 text-[12.5px] md:w-[320px]">
            <div className="flex justify-between">
              <span className="text-ink-secondary">Subtotal</span>
              <CurrencyText value={po?.subtotal ?? totals.subtotal} />
            </div>
            <div className="flex justify-between">
              <span className="text-ink-secondary">Discount</span>
              <CurrencyText value={-(Number(po?.discountAmount ?? totals.discount))} />
            </div>
            <div className="flex justify-between">
              <span className="text-ink-secondary">VAT</span>
              <CurrencyText value={po?.taxAmount ?? totals.tax} />
            </div>
            <div className="flex justify-between border-t border-border-strong pt-2 text-[14px] font-semibold">
              <span className="text-ink">Grand Total</span>
              <CurrencyText value={po?.totalAmount ?? totals.total} />
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Tabs */}
      <div className="rounded-[4px] border border-border bg-surface">
        <div className="flex items-center gap-1 border-b border-border px-2">
          {(['linked', 'journal', 'audit'] as DetailTab[]).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              className={cn(
                '-mb-px border-b-2 px-3 py-2 text-[12px] font-medium',
                tab === t ? 'border-brand text-brand' : 'border-transparent text-ink-secondary hover:text-ink',
              )}
            >
              {t === 'linked' ? 'Linked Documents (GRN / Bills)' : t === 'journal' ? 'Journal Entries' : 'Audit History'}
            </button>
          ))}
        </div>
        <div className="p-4 text-[12.5px] text-ink-muted">
          {tab === 'linked' && 'Linked GRNs and Supplier Bills appear here once created against this PO.'}
          {tab === 'journal' && 'Balanced double-entry lines (DR 1200 Inventory / CR 2020 GRNI) appear once GRNs are confirmed.'}
          {tab === 'audit' && 'State transitions, approver, and rejection/cancellation reasons appear here.'}
        </div>
      </div>

      <ConfirmActionDialog
        open={dialog !== null}
        title={
          dialog === 'submit'
            ? 'Submit PO for approval?'
            : dialog === 'approve'
              ? 'Approve this Purchase Order?'
              : dialog === 'reject'
                ? 'Reject this Purchase Order?'
                : 'Cancel this Purchase Order?'
        }
        impactSummary={
          dialog === 'submit'
            ? 'This PO will be locked for editing while awaiting Director approval.'
            : dialog === 'approve'
              ? 'Authorizes Warehouse to receive goods (GRN) against this PO.'
              : dialog === 'reject'
                ? 'PO returns to Rejected state with your reason logged.'
                : 'Cancelling is blocked once any GRN has been confirmed.'
        }
        confirmLabel={
          dialog === 'submit' ? 'Submit' : dialog === 'approve' ? 'Approve' : dialog === 'reject' ? 'Reject' : 'Cancel PO'
        }
        tone={dialog === 'reject' || dialog === 'cancel' ? 'danger' : 'primary'}
        reasonRequired={dialog === 'reject' || dialog === 'cancel'}
        reasonOptional={dialog === 'approve'}
        loading={actionMutation.isPending}
        onCancel={() => setDialog(null)}
        onConfirm={({ reason }) => actionMutation.mutate({ mode: dialog, reason })}
      />
    </div>
  )
}
