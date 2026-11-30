import { httpClient } from '@/api/httpClient'
export interface MyDuesItem {
  id: string; campaign: { id: string; clubId: string; clubName: string; name: string; amount: number; dueOn: string; status: 'OPEN' | 'CLOSED' }
  amountDue: number; paidAmount: number; remaining: number; status: 'UNPAID' | 'PARTIAL' | 'PAID' | 'EXEMPT'; overdue: boolean
  exemption: { kind: 'EXEMPT' | 'REDUCED'; reason: string } | null
  payments: Array<{ id: string; amount: number; paidOn: string; confirmedBy: { id: string; fullName: string }; confirmedAt: string; transactionId: string }>
}
export const duesRepository = { mine: (clubId: string) => httpClient.get<MyDuesItem[]>('/me/dues', { query: { clubId } }) }
