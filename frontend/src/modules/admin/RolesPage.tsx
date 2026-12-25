import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Info, RotateCcw, Save } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi, type PermissionDto } from '@/api/identityApi'
import { ConfirmActionDialog, PermissionGate } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { UI_TEXT } from '@/i18n/messages'
import {
  translateModule,
  translatePermissionDesc,
  translateRoleDesc,
  translateRoleName,
} from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export function RolesPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const t = UI_TEXT[locale]
  const queryClient = useQueryClient()
  const [selectedRoleId, setSelectedRoleId] = useState<string | null>(null)
  const [draftPerms, setDraftPerms] = useState<Set<string>>(new Set())
  const [confirmOpen, setConfirmOpen] = useState(false)

  const rolesQuery = useQuery({
    queryKey: ['identity', 'roles'],
    queryFn: identityApi.listRoles,
    retry: false,
  })

  const permsQuery = useQuery({
    queryKey: ['identity', 'permissions'],
    queryFn: identityApi.listPermissions,
    retry: false,
  })

  const roles = rolesQuery.data ?? []
  const selectedRole =
    roles.find((r) => r.id === selectedRoleId) ?? roles[0] ?? null

  useEffect(() => {
    if (selectedRole) {
      setSelectedRoleId(selectedRole.id)
      setDraftPerms(new Set(selectedRole.permissionCodes))
    }
  }, [selectedRole?.id, selectedRole?.permissionCodes])

  const groupedPermissions = useMemo(() => {
    const groups = new Map<string, PermissionDto[]>()
    for (const perm of permsQuery.data ?? []) {
      const list = groups.get(perm.module) ?? []
      list.push(perm)
      groups.set(perm.module, list)
    }
    return Array.from(groups.entries()).sort(([a], [b]) => a.localeCompare(b))
  }, [permsQuery.data])

  const hasChanges = useMemo(() => {
    if (!selectedRole) return false
    const orig = new Set(selectedRole.permissionCodes)
    if (orig.size !== draftPerms.size) return true
    for (const code of draftPerms) {
      if (!orig.has(code)) return true
    }
    return false
  }, [selectedRole, draftPerms])

  const saveMutation = useMutation({
    mutationFn: () => {
      if (!selectedRole) throw new Error('No role selected')
      return identityApi.updateRolePermissions(
        selectedRole.id,
        Array.from(draftPerms).sort(),
      )
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['identity', 'roles'] })
      setConfirmOpen(false)
    },
  })

  const togglePerm = (code: string) => {
    setDraftPerms((prev) => {
      const next = new Set(prev)
      if (next.has(code)) next.delete(code)
      else next.add(code)
      return next
    })
  }

  const rawError = rolesQuery.error ?? permsQuery.error
  const parsedError = rawError ? extractApiErrorMessage(rawError) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Vai trò & phân quyền', 'Roles & Permissions')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Thiết lập chi tiết quyền truy cập theo từng phân hệ và chức năng.',
              'Configure granular RBAC permissions for each role.',
            )}
          </p>
        </div>

        <PermissionGate permission="identity:role:manage">
          <Button
            variant="primary"
            disabled={!selectedRole || !hasChanges}
            onClick={() => setConfirmOpen(true)}
          >
            <Save className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Lưu phân quyền', 'Save Permissions')}
          </Button>
        </PermissionGate>
      </div>

      {/* Calm offline/error notice (no harsh red [NETWORK_ERROR]!) */}
      {parsedError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[5px] border border-[#c8dcf3] bg-[#f4f8fd] px-3.5 py-2 text-[12px] text-ink-secondary">
          <div className="flex items-center gap-2">
            <Info className="h-3.5 w-3.5 shrink-0 text-[#1d4e89]" strokeWidth={1.8} />
            <span>
              <strong className="font-medium text-ink">
                {parsedError.code === 'NETWORK_ERROR' ? t.apiOfflineTitle : parsedError.message}
              </strong>
              {parsedError.code === 'NETWORK_ERROR' && ` · ${t.apiOfflineHint}`}
            </span>
          </div>
          <Button
            size="xs"
            variant="secondary"
            onClick={() => {
              rolesQuery.refetch()
              permsQuery.refetch()
            }}
          >
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {t.retry}
          </Button>
        </div>
      )}

      <div className="grid min-w-0 grid-cols-1 gap-4 lg:grid-cols-[260px_1fr]">
        {/* Role List */}
        <div className="overflow-hidden rounded-[5px] border border-border bg-surface">
          <div className="border-b border-border bg-surface-muted px-3.5 py-2 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
            {tr(`Vai trò (${roles.length})`, `Roles (${roles.length})`)}
          </div>
          <div className="divide-y divide-border">
            {roles.length === 0 ? (
              <div className="px-3.5 py-8 text-center text-[12.5px] text-ink-muted">
                {tr('Chưa có vai trò nào.', 'No roles loaded yet.')}
              </div>
            ) : (
              roles.map((role) => (
                <button
                  key={role.id}
                  type="button"
                  onClick={() => setSelectedRoleId(role.id)}
                  className={cn(
                    'flex w-full flex-col gap-0.5 px-3.5 py-2.5 text-left transition-colors',
                    selectedRole?.id === role.id
                      ? 'bg-brand-subtle text-brand'
                      : 'hover:bg-surface-muted/70',
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[12.5px] font-semibold">
                      {role.code}
                    </span>
                    <span className="tabular-nums text-[11px] text-ink-muted">
                      {role.permissionCodes.length}
                    </span>
                  </div>
                  <span className="truncate text-[12px] text-ink-secondary">
                    {translateRoleName(role.code, role.name, locale)}
                  </span>
                  <span className="line-clamp-1 text-[10.5px] text-ink-muted">
                    {translateRoleDesc(role.code, role.description ?? '', locale)}
                  </span>
                </button>
              ))
            )}
          </div>
        </div>

        {/* Permission Matrix */}
        <div className="min-w-0 overflow-hidden rounded-[5px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-surface-muted px-3.5 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {selectedRole
                ? tr(`Quyền của ${selectedRole.code}`, `Permissions — ${selectedRole.code}`)
                : tr('Ma trận phân quyền', 'Permissions Matrix')}
            </span>
            {selectedRole && (
              <span className="tabular-nums text-[11px] text-ink-muted">
                {tr(`Đã chọn ${draftPerms.size}`, `${draftPerms.size} selected`)}
              </span>
            )}
          </div>

          <div className="divide-y divide-border">
            {groupedPermissions.length === 0 ? (
              <div className="px-4 py-12 text-center text-[12.5px] text-ink-muted">
                {tr(
                  'Danh sách quyền sẽ hiển thị khi kết nối máy chủ.',
                  'Permissions will appear here once connected.',
                )}
              </div>
            ) : (
              groupedPermissions.map(([moduleName, perms]) => (
                <div key={moduleName} className="p-3.5">
                  <div className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                    {translateModule(moduleName, locale)}
                  </div>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-3">
                    {perms.map((perm) => (
                      <label
                        key={perm.code}
                        className="flex cursor-pointer items-start gap-2 rounded-[4px] border border-border px-2.5 py-2 hover:bg-surface-muted/70"
                      >
                        <input
                          type="checkbox"
                          checked={draftPerms.has(perm.code)}
                          onChange={() => togglePerm(perm.code)}
                          className="mt-0.5 h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
                        />
                        <div className="min-w-0">
                          <div className="truncate text-[12px] font-medium text-ink">
                            {translatePermissionDesc(perm.code, perm.description, locale)}
                          </div>
                          <div className="truncate text-[10.5px] text-ink-muted">
                            {perm.code}
                          </div>
                        </div>
                      </label>
                    ))}
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      <ConfirmActionDialog
        open={confirmOpen}
        title={tr(
          `Cập nhật phân quyền cho ${selectedRole?.code}?`,
          `Update permissions for ${selectedRole?.code}?`,
        )}
        impactSummary={tr(
          'Thay đổi quyền sẽ áp dụng cho toàn bộ người dùng thuộc vai trò này ở lần làm mới phiên kế tiếp.',
          'Permission changes affect all users assigned to this role on their next token refresh.',
        )}
        confirmLabel={tr('Lưu phân quyền', 'Save Permissions')}
        tone="primary"
        loading={saveMutation.isPending}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={() => saveMutation.mutate()}
      />
    </div>
  )
}
