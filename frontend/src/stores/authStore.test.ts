import { beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from './authStore'
import type { AuthUser } from '@/api/types'

const salesUser: AuthUser = {
  id: 'u-sales-1',
  email: 'sales@gnurt-erp.local',
  fullName: 'Nguyen Van A',
  branchId: 'b-hcm',
  branchCode: 'BR-HCM',
  branchName: 'Ho Chi Minh Branch',
  roles: ['SALES'],
  permissions: ['sales:order:read', 'sales:order:write'],
}

const adminUser: AuthUser = {
  ...salesUser,
  id: 'u-admin-1',
  email: 'admin@gnurt-erp.local',
  roles: ['ADMIN'],
  permissions: [],
}

describe('authStore RBAC invariants', () => {
  beforeEach(() => {
    useAuthStore.getState().clearSession()
  })

  it('denies all protected permissions when unauthenticated', () => {
    expect(useAuthStore.getState().hasPermission('sales:order:read')).toBe(false)
    expect(useAuthStore.getState().hasPermission('inventory:cost:read')).toBe(false)
  })

  it('grants only explicitly assigned permissions for non-admin roles', () => {
    useAuthStore.getState().setSession('acc-1', 'ref-1', salesUser)
    expect(useAuthStore.getState().hasPermission('sales:order:read')).toBe(true)
    expect(useAuthStore.getState().hasPermission('sales:order:approve')).toBe(false)
    expect(useAuthStore.getState().hasPermission('inventory:cost:read')).toBe(false)
  })

  it('grants full access to ADMIN role and clears state on logout', () => {
    useAuthStore.getState().setSession('acc-2', 'ref-2', adminUser)
    expect(useAuthStore.getState().hasPermission('accounting:period:manage')).toBe(true)

    useAuthStore.getState().clearSession()
    expect(useAuthStore.getState().accessToken).toBeNull()
    expect(useAuthStore.getState().user).toBeNull()
    expect(useAuthStore.getState().hasPermission('accounting:period:manage')).toBe(false)
  })
})
