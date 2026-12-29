import { httpClient } from '@/api/httpClient'
import type {
  CreateJoinRequest,
  InvitationPreview,
  JoinRequestReceipt,
  MyMembership,
  MyMembershipTransitionRequest,
} from './memberTypes'

const club = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}`

export const memberRepository = {
  /** FR-MEM-02 */
  requestToJoin: (clubId: string, request: CreateJoinRequest) =>
    httpClient.post<JoinRequestReceipt>(`${club(clubId)}/join-requests`, request),
  invitationPreview: (token: string) => httpClient.get<InvitationPreview>(`/invitations/${encodeURIComponent(token)}`),
  /** FR-MEM-07 */
  myMembership: (clubId: string) => httpClient.get<MyMembership>(`${club(clubId)}/my-membership`),
  requestLeave: (clubId: string, reason: string) =>
    httpClient.post<MyMembership>(`${club(clubId)}/my-membership/leave-requests`, { reason }),
  withdrawLeave: (clubId: string, requestId: string, version: number) =>
    httpClient.post<MyMembership>(`${club(clubId)}/my-membership/leave-requests/${encodeURIComponent(requestId)}/withdrawal`, { version }),
  transitionMine: (clubId: string, request: MyMembershipTransitionRequest) =>
    httpClient.post<MyMembership>(`${club(clubId)}/my-membership/transitions`, request),
}
