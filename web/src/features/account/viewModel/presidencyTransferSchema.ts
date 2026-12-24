import { z } from 'zod'

export const presidencyTransferSchema = z.object({
  reason: z.string().trim().min(5, 'Lý do cần từ 5 đến 500 ký tự.').max(500, 'Lý do cần từ 5 đến 500 ký tự.'),
})

export const presidencyTransferQueryKeys = {
  all: ['presidencyTransfers'] as const,
  list: ['presidencyTransfers', 'list'] as const,
  candidates: (id: string) => ['presidencyTransfers', 'candidates', id] as const,
}
