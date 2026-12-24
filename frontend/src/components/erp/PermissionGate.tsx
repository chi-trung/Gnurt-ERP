import type { ReactNode } from 'react'
import { useAuthStore } from '@/stores/authStore'

interface PermissionGateProps {
  permission: string
  /** Optional fallback when user lacks permission (defaults to null / hidden). */
  fallback?: ReactNode
  children: ReactNode
}

/**
 * Declarative client-side RBAC gate.
 * Note: Backend always re-enforces authorization via @PreAuthorize.
 */
export function PermissionGate({
  permission,
  fallback = null,
  children,
}: PermissionGateProps) {
  const hasPermission = useAuthStore((state) => state.hasPermission)
  return hasPermission(permission) ? <>{children}</> : <>{fallback}</>
}
