import { create } from 'zustand'

export type ToastTone = 'success' | 'error' | 'info'

export interface ToastItem {
  id: string
  tone: ToastTone
  title: string
  message?: string
}

interface ToastState {
  items: ToastItem[]
  push: (tone: ToastTone, title: string, message?: string) => void
  dismiss: (id: string) => void
}

let counter = 0

export const useToastStore = create<ToastState>((set) => ({
  items: [],

  push: (tone, title, message) => {
    const id = `toast-${++counter}-${Date.now()}`
    set((state) => ({
      items: [...state.items.slice(-4), { id, tone, title, message }],
    }))
    if (typeof window !== 'undefined') {
      window.setTimeout(() => {
        set((state) => ({
          items: state.items.filter((t) => t.id !== id),
        }))
      }, tone === 'error' ? 5000 : 3500)
    }
  },

  dismiss: (id) =>
    set((state) => ({
      items: state.items.filter((t) => t.id !== id),
    })),
}))

export const toast = {
  success: (title: string, message?: string) =>
    useToastStore.getState().push('success', title, message),
  error: (title: string, message?: string) =>
    useToastStore.getState().push('error', title, message),
  info: (title: string, message?: string) =>
    useToastStore.getState().push('info', title, message),
}
