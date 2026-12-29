import { httpClient } from '@/api/httpClient'
import type { Page } from '@/api/pagination'
import type {
  AdmissionResponseRequest,
  ApplicationDetail,
  ApplicationScorecards,
  ConflictDeclarationRequest,
  ApplicationQuery,
  ApplicationSummary,
  FinalizeRequest,
  InterviewSlot,
  InterviewSlotRequest,
  JudgeCandidate,
  JudgingBoard,
  MyApplication,
  MyInterview,
  OpenRecruitment,
  PublicRecruitment,
  RecruitmentDetail,
  RecruitmentRequest,
  RecruitmentSummary,
  ResultProposal,
  RoundResultRequest,
  Scorecard,
  ScorecardRequest,
  SubmitApplicationRequest,
  UpdateInterviewSlotRequest,
  UpdateRecruitmentRequest,
} from './recruitmentTypes'

const recruitments = (clubId: string) => `/clubs/${encodeURIComponent(clubId)}/recruitments`
const slots = (clubId: string, recruitmentId: string) => `${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/interview-slots`

export const recruitmentRepository = {
  /** FR-REC-01: chỉ người có quyền Quản lý thành viên. */
  list: (clubId: string, page = 0) => httpClient.get<Page<RecruitmentSummary>>(recruitments(clubId), { query: { page } }),
  get: (clubId: string, recruitmentId: string) => httpClient.get<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}`),
  create: (clubId: string, request: RecruitmentRequest) => httpClient.post<RecruitmentDetail>(recruitments(clubId), request),
  /** Sau giờ mở: giờ mở, vòng, câu hỏi khóa (422 `RECRUITMENT_STARTED`); giờ đóng chỉ lùi. */
  update: (clubId: string, recruitmentId: string, request: UpdateRecruitmentRequest) =>
    httpClient.patch<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}`, request),
  /** FR-REC-02: ban chủ nhiệm xem đơn của đợt (SRS 3.5). */
  applications: (clubId: string, recruitmentId: string, query: ApplicationQuery) =>
    httpClient.get<Page<ApplicationSummary>>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications`, {
      query: { status: query.status, departmentId: query.departmentId, roundId: query.roundId, roundState: query.roundState, outcome: query.outcome, q: query.q, page: query.page },
    }),
  application: (clubId: string, recruitmentId: string, applicationId: string) =>
    httpClient.get<ApplicationDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications/${encodeURIComponent(applicationId)}`),
  /** FR-REC-03: ghi hoặc sửa kết quả một vòng; Đạt kèm điểm 0–100, Loại kèm nhận xét. */
  reviewRound: (clubId: string, recruitmentId: string, applicationId: string, roundId: string, request: RoundResultRequest) =>
    httpClient.put<ApplicationDetail>(
      `${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications/${encodeURIComponent(applicationId)}/rounds/${encodeURIComponent(roundId)}`,
      request,
    ),
  /** FR-REC-07: đề xuất kết quả theo điểm, nguyện vọng, chỉ tiêu. */
  proposal: (clubId: string, recruitmentId: string) => httpClient.get<ResultProposal>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/result-proposal`),
  /** FR-REC-07: chốt kết quả; vượt chỉ tiêu 422 `QUOTA_EXCEEDED`, còn đơn chưa xét xong 422 `ROUNDS_INCOMPLETE`. */
  finalize: (clubId: string, recruitmentId: string, request: FinalizeRequest) =>
    httpClient.post<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/finalization`, request),
  /** FR-REC-08: gọi người dự bị kế tiếp của một ban còn chỗ trống. */
  callReserve: (clubId: string, recruitmentId: string, departmentId: string, version: number) =>
    httpClient.post<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/reserve-calls`, { departmentId, version }),
  /** FR-REC-08: đóng đợt; còn người trúng tuyển chưa trả lời thì 422 `RESPONSES_PENDING`. */
  earlyClose: (clubId: string, recruitmentId: string, version: number, reason: string) => httpClient.post<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/transitions`, { action: 'EARLY_CLOSE', version, reason }),
  close: (clubId: string, recruitmentId: string, version: number) => httpClient.post<RecruitmentDetail>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/closure`, { version }),
  /** FR-REC-08: ứng viên nhận hoặc từ chối kết quả Trúng tuyển khi còn hạn. */
  respond: (applicationId: string, request: AdmissionResponseRequest) => httpClient.post<MyApplication>(`/me/applications/${encodeURIComponent(applicationId)}/response`, request),
  /** FR-REC-02: đợt đang nhận đơn ở mọi CLB; cần đăng nhập. */
  openRecruitments: (q?: string, page = 0) => httpClient.get<Page<OpenRecruitment>>('/recruitments/open', { query: { q, page } }),
  publicRecruitment: (recruitmentId: string) => httpClient.get<PublicRecruitment>(`/recruitments/${encodeURIComponent(recruitmentId)}`),
  /** Mỗi đợt một đơn, tính cả đơn đã rút (409 `ALREADY_APPLIED`); đang có tư cách ở CLB thì 422 `ALREADY_MEMBER`. */
  apply: (recruitmentId: string, request: SubmitApplicationRequest) => httpClient.post<MyApplication>(`/recruitments/${encodeURIComponent(recruitmentId)}/applications`, request),
  myApplications: () => httpClient.get<MyApplication[]>('/me/applications'),
  withdraw: (applicationId: string, version: number) => httpClient.post<MyApplication>(`/me/applications/${encodeURIComponent(applicationId)}/withdrawal`, { version }),
  /** FR-REC-05: ca phỏng vấn phía ban chủ nhiệm, kèm ứng viên đã chọn. */
  interviewSlots: (clubId: string, recruitmentId: string, roundId?: string) => httpClient.get<InterviewSlot[]>(slots(clubId, recruitmentId), { query: { roundId } }),
  createInterviewSlot: (clubId: string, recruitmentId: string, request: InterviewSlotRequest) => httpClient.post<InterviewSlot>(slots(clubId, recruitmentId), request),
  /** Sức chứa không nhỏ hơn số đã chọn (422 `CAPACITY_BELOW_BOOKED`); ca đã bắt đầu thì 422 `SLOT_STARTED`. */
  updateInterviewSlot: (clubId: string, recruitmentId: string, slotId: string, request: UpdateInterviewSlotRequest) =>
    httpClient.patch<InterviewSlot>(`${slots(clubId, recruitmentId)}/${encodeURIComponent(slotId)}`, request),
  cancelInterviewSlot: (clubId: string, recruitmentId: string, slotId: string, version: number) =>
    httpClient.post<InterviewSlot>(`${slots(clubId, recruitmentId)}/${encodeURIComponent(slotId)}/cancellation`, { version }),
  /** FR-REC-05: ca của vòng đơn tôi đang xét. */
  myInterview: (recruitmentId: string) => httpClient.get<MyInterview>(`/recruitments/${encodeURIComponent(recruitmentId)}/interview-slots`),
  /** Ca đủ chỗ 422 `SLOT_FULL`, đã bắt đầu 422 `SLOT_STARTED`. */
  bookInterview: (applicationId: string, slotId: string) => httpClient.put<MyInterview>(`/me/applications/${encodeURIComponent(applicationId)}/interview-booking`, { slotId }),
  cancelInterviewBooking: (applicationId: string) => httpClient.post<MyInterview>(`/me/applications/${encodeURIComponent(applicationId)}/interview-booking/cancellation`, {}),
  /** FR-REC-06: đơn đang ở một vòng mà giám khảo cần chấm. */
  judging: (clubId: string, recruitmentId: string) => httpClient.get<JudgingBoard>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/judging`),
  /** Khai một lần; có quan hệ thì không chấm đơn đó. */
  declareConflict: (clubId: string, recruitmentId: string, applicationId: string, roundId: string, request: ConflictDeclarationRequest) =>
    httpClient.put<Scorecard>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications/${encodeURIComponent(applicationId)}/rounds/${encodeURIComponent(roundId)}/conflict-declaration`, request),
  /** Sửa được tới khi ban chủ nhiệm ghi kết quả vòng (422 `ROUND_DECIDED`). */
  submitScorecard: (clubId: string, recruitmentId: string, applicationId: string, roundId: string, request: ScorecardRequest) =>
    httpClient.put<Scorecard>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications/${encodeURIComponent(applicationId)}/rounds/${encodeURIComponent(roundId)}/my-scorecard`, request),
  /** Ban chủ nhiệm thấy mọi phiếu và điểm trung bình; giám khảo chỉ thấy phiếu của mình. */
  scorecards: (clubId: string, recruitmentId: string, applicationId: string) =>
    httpClient.get<ApplicationScorecards>(`${recruitments(clubId)}/${encodeURIComponent(recruitmentId)}/applications/${encodeURIComponent(applicationId)}/scorecards`),
  judgeCandidates: (clubId: string, q?: string) =>
    httpClient.get<JudgeCandidate[]>(`/clubs/${encodeURIComponent(clubId)}/recruitment-judge-candidates`, { query: { q } }),
}
