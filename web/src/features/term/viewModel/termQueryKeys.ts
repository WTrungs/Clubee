import type { HandoverItemQuery } from '../model/handoverTypes'

export const termQueryKeys = {
  all: ['terms'] as const,
  ledger: (clubId: string, termId: string, page: number, size: number) => ['terms', 'ledger', clubId, termId, page, size] as const,
  list: (clubId: string) => ['terms', 'list', clubId] as const,
  detail: (clubId: string, termId: string) => ['terms', 'detail', clubId, termId] as const,
  overview: (clubId: string, termId: string) => ['terms', 'overview', clubId, termId] as const,
  appointments: (clubId: string, handoverId: string) => ['terms', 'appointments', clubId, handoverId] as const,
  handover: (clubId: string, handoverId: string) => ['terms', 'handover', clubId, handoverId] as const,
  handoverItems: (clubId: string, handoverId: string) => ['terms', 'handoverItems', clubId, handoverId] as const,
  handoverItemPage: (clubId: string, handoverId: string, query: HandoverItemQuery) => ['terms', 'handoverItems', clubId, handoverId, query] as const,
}
