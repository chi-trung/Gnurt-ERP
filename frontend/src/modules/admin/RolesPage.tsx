import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Save } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi, type PermissionDto } from '@/api/identityApi'
import { ConfirmActionDialog, PermissionGate } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

export function RolesPage() {
  const tr = useTr()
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

  const parsedError = rolesQuery.error
    ? extractApiErrorMessage(rolesQuery.error)
    : permsQuery.error
      ? extractApiErrorMessage(permsQuery.error)
      : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Vai trò & phân quyền', 'Roles & Permissions')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Thiết lập chi tiết quyền truy cập theo từng module và chức năng.', 'Configure granular RBAC permissions for each role.')}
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

      {parsedError && (
        <div className="flex items-center gap-2 rounded-[4px] border border-status-danger/30 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
          <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.7} />
          <span>
            <strong className="mr-1 font-mono text-[11px]">[{parsedError.code}]</strong>
            {parsedError.message}
          </span>
        </div>
      )}

      <div className="grid min-w-0 grid-cols-1 gap-4 lg:grid-cols-[260px_1fr]">
        {/* Role List */}
        <div className="rounded-[4px] border border-border bg-surface">
          <div className="border-b border-border bg-canvas px-3 py-2 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
            Roles ({roles.length})
          </div>
          <div className="divide-y divide-border">
            {roles.length === 0 ? (
              <div className="px-3 py-6 text-center text-[12px] text-ink-muted">
                No roles loaded yet. Connect RBAC API (#20).
              </div>
            ) : (
              roles.map((role) => (
                <button
                  key={role.id}
                  type="button"
                  onClick={() => setSelectedRoleId(role.id)}
                  className={cn(
                    'flex w-full flex-col gap-0.5 px-3 py-2.5 text-left transition-colors',
                    selectedRole?.id === role.id
                      ? 'bg-brand-subtle text-brand'
                      : 'hover:bg-canvas/70',
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-[12px] font-semibold">
                      {role.code}
                    </span>
                    <span className="tabular-nums text-[11px] text-ink-muted">
                      {role.permissionCodes.length}
                    </span>
                  </div>
                  <span className="truncate text-[12px] text-ink-secondary">
                    {role.name}
                  </span>
                </button>
              ))
            )}
          </div>
        </div>

        {/* Permission Matrix */}
        <div className="min-w-0 rounded-[4px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-canvas px-3 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {selectedRole
                ? `Permissions — ${selectedRole.code}`
                : 'Permissions Matrix'}
            </span>
            {selectedRole && (
              <span className="tabular-nums text-[11px] text-ink-muted">
                {draftPerms.size} selected
              </span>
            )}
          </div>

          <div className="divide-y divide-border">
            {groupedPermissions.length === 0 ? (
              <div className="px-4 py-10 text-center text-[12.5px] text-ink-muted">
                Permissions will appear here once Identity RBAC API (#20) is available.
              </div>
            ) : (
              groupedPermissions.map(([moduleName, perms]) => (
                <div key={moduleName} className="p-3">
                  <div className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                    {moduleName}
                  </div>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-3">
                    {perms.map((perm) => (
                      <label
                        key={perm.code}
                        className="flex cursor-pointer items-start gap-2 rounded-[3px] border border-border px-2.5 py-2 hover:bg-canvas/70"
                      >
                        <input
                          type="checkbox"
                          checked={draftPerms.has(perm.code)}
                          onChange={() => togglePerm(perm.code)}
                          className="mt-0.5 h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
                        />
                        <div className="min-w-0">
                          <div className="truncate font-mono text-[11.5px] font-medium text-ink">
                            {perm.code}
                          </div>
                          <div className="truncate text-[11px] text-ink-muted">
                            {perm.description}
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
        title={`Update permissions for ${selectedRole?.code}?`}
        impactSummary="Permission changes affect all users assigned to this role on their next token refresh or request."
        confirmLabel="Save Permissions"
        tone="primary"
        loading={saveMutation.isPending}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={() => saveMutation.mutate()}
      />
    </div>
  )
}
