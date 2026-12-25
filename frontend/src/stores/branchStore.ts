import { create } from 'zustand'

export type BranchScope = 'ALL' | 'BR-HCM' | 'BR-HN'

const STORAGE_KEY = 'gnurt-erp-branch-scope'

function loadInitialBranch(): BranchScope {
  if (typeof window === 'undefined') return 'ALL'
  const raw = window.localStorage.getItem(STORAGE_KEY)
  if (raw === 'BR-HCM' || raw === 'BR-HN' || raw === 'ALL') return raw
  return 'ALL'
}

interface BranchState {
  branchScope: BranchScope
  setBranchScope: (scope: BranchScope) => void
}

export const useBranchStore = create<BranchState>((set) => ({
  branchScope: loadInitialBranch(),

  setBranchScope: (scope) => {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(STORAGE_KEY, scope)
    }
    set({ branchScope: scope })
  },
}))
