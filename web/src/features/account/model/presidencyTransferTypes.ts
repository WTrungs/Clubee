export interface PresidencyTransferRequest {
  id: string
  clubId: string
  requestedBy: string
  reason: string
  status: 'PENDING' | 'COMPLETED'
  createdAt: string
  resolvedBy: string | null
  successorId: string | null
  resolvedAt: string | null
}

export interface PresidencyCandidate {
  accountId: string
  fullName: string
}
