import type { PersonRef } from '@/api/commonTypes'
import type { MembershipExit } from '@/features/member/model/memberTypes'

/** Suy ra từ giờ mở, giờ đóng và thao tác: Sắp mở, Đang nhận đơn, Đang xét, Đã có kết quả, Đã đóng. */
export type RecruitmentStatus = 'UPCOMING' | 'OPEN' | 'REVIEWING' | 'RESULTS' | 'CLOSED'

/** `EDIT`: sửa đợt chưa chốt; `VIEW_APPLICATIONS`: ban chủ nhiệm xem đơn (SRS 3.5); `REVIEW_ROUNDS`: xét vòng khi chưa chốt; `MANAGE_INTERVIEWS`: tạo, sửa, hủy ca phỏng vấn khi chưa chốt; `JUDGE`: giám khảo chấm phiếu khi chưa chốt; `FINALIZE`: chốt kết quả sau giờ đóng. */
export type RecruitmentAction = 'EARLY_CLOSE' | 'ASSIGN_JUDGES' | 'EDIT' | 'VIEW_APPLICATIONS' | 'REVIEW_ROUNDS' | 'MANAGE_INTERVIEWS' | 'JUDGE' | 'FINALIZE' | 'CALL_RESERVE' | 'CLOSE'

export interface RecruitmentQuota {
  departmentId: string
  departmentName: string
  quota: number
}

export interface RecruitmentRound {
  id: string
  name: string
}

export interface RecruitmentQuestion {
  id: string
  text: string
  required: boolean
}

export interface RecruitmentSummary {
  id: string
  name: string
  opensAt: string
  closesAt: string
  status: RecruitmentStatus
  quotaTotal: number
  roundCount: number
  applicationCount: number | null
  actionCount: number | null
}

export interface RecruitmentDetail extends RecruitmentSummary {
  description: string
  quotas: RecruitmentQuota[]
  rounds: RecruitmentRound[]
  questions: RecruitmentQuestion[]
  judges: PersonRef[]
  /** FR-REC-06: bộ tiêu chí chấm; rỗng thì phiếu có một tiêu chí Đánh giá chung tối đa 100. */
  criteria: ScoreCriterion[]
  /** Đã có phiếu chấm nên không đổi bộ tiêu chí được nữa. */
  criteriaLocked: boolean
  createdBy: PersonRef
  createdAt: string
  /** Đã tới giờ mở: vòng, câu hỏi và giờ mở không sửa được nữa. */
  structureLocked: boolean
  /** Số đơn theo vòng; chỉ ban chủ nhiệm (rỗng với người khác). */
  roundStats: RoundStat[]
  finalizedAt: string | null
  /** Số ngày ứng viên trúng tuyển được nhận kết quả, đặt khi chốt. */
  responseDays: number | null
  /** FR-REC-08: tình hình nhận kết quả theo ban; chỉ ban chủ nhiệm, sau khi chốt. */
  departmentResults: DepartmentResult[]
  closedAt: string | null
  allowedActions: RecruitmentAction[]
  version: number
}

/** `id` null là vòng hoặc câu hỏi mới thêm. */
export interface RecruitmentRequest {
  name: string
  description: string
  opensAt: string
  closesAt: string
  quotas: Array<{ departmentId: string; quota: number }>
  rounds: Array<{ id: string | null; name: string }>
  questions: Array<{ id: string | null; text: string; required: boolean }>
  judgeIds: string[]
  /** FR-REC-06: bỏ trống thì giữ bộ tiêu chí cũ (khi sửa) hoặc không có tiêu chí (khi tạo). */
  criteria?: Array<{ id: string | null; name: string; maxScore: number }>
}

export type UpdateRecruitmentRequest = Partial<RecruitmentRequest> & { version: number }

export interface JudgeCandidate {
  id: string
  fullName: string
  departmentName: string | null
}

/** ST-APP: Đã nộp → qua từng vòng (Bị loại) → Trúng tuyển / Dự bị / Trượt → Đã nhận / Từ chối nhận; Đã nộp → Đã rút. */
export type ApplicationStatus = 'SUBMITTED' | 'WITHDRAWN' | 'ELIMINATED' | 'ADMITTED' | 'RESERVE' | 'NOT_ADMITTED' | 'ACCEPTED' | 'DECLINED'

/** `WITHDRAW`: rút đơn Đã nộp khi đợt còn nhận đơn; `RESPOND`: nhận hoặc từ chối kết quả Trúng tuyển khi còn hạn (FR-REC-08); `BOOK_INTERVIEW`: chọn hoặc đổi ca phỏng vấn của vòng đang xét (FR-REC-05). */
export type ApplicationAction = 'WITHDRAW' | 'RESPOND' | 'BOOK_INTERVIEW'

export interface DepartmentChoice {
  departmentId: string
  departmentName: string
}

export interface ApplicationAnswer {
  questionId: string
  question: string
  text: string
}

/** Đợt đang nhận đơn ở mọi CLB (FR-REC-02); cần đăng nhập. */
export interface OpenRecruitment {
  id: string
  club: { id: string; name: string }
  name: string
  closesAt: string
  departments: Array<{ id: string; name: string; quota: number }>
}

/** FR-REC-07: kết quả cuối của đơn; có sau khi chốt. */
export interface ApplicationOutcome {
  departmentId: string | null
  departmentName: string | null
  /** Thứ tự dự bị trong ban; chỉ đơn Dự bị. */
  reserveOrder: number | null
  /** Hạn nhận kết quả; chỉ đơn Trúng tuyển. */
  respondBy: string | null
}

/** Đơn của chính người xem. */
export interface MyApplication {
  id: string
  recruitment: { id: string; name: string; clubId: string; clubName: string; closesAt: string; status: RecruitmentStatus }
  status: ApplicationStatus
  choices: DepartmentChoice[]
  answers: ApplicationAnswer[]
  studentId: string | null
  submittedAt: string
  withdrawnAt: string | null
  outcome: ApplicationOutcome | null
  /** FR-REC-05: ca đã chọn ở vòng đơn đang xét; null khi chưa chọn. */
  interview: InterviewBookingRef | null
  allowedActions: ApplicationAction[]
  version: number
}

/** Thông tin công khai của đợt cho ứng viên, kèm đơn của chính mình. */
export interface PublicRecruitment {
  id: string
  club: { id: string; name: string }
  name: string
  description: string
  opensAt: string
  closesAt: string
  status: RecruitmentStatus
  departments: Array<{ id: string; name: string; quota: number }>
  questions: RecruitmentQuestion[]
  collectsStudentId: boolean
  myApplication: MyApplication | null
  /** Vì sao chưa nộp được; null là nộp được (hoặc đã có đơn). */
  applyBlocker: string | null
}

/** `choices`: 1–3 ban khác nhau theo thứ tự nguyện vọng; `answers` theo thứ tự câu hỏi. */
export interface SubmitApplicationRequest {
  choices: string[]
  answers: Array<{ questionId: string; text: string }>
}

export type RoundResultValue = 'PASS' | 'FAIL'

/** FR-REC-03: kết quả một vòng; Đạt kèm điểm 0–100, Loại kèm nhận xét bắt buộc. */
export interface RoundResult {
  roundId: string
  roundName: string
  result: RoundResultValue
  score: number | null
  note: string
  by: PersonRef
  at: string
  /** Sửa được khi vòng sau chưa có kết quả và đợt chưa chốt. */
  editable: boolean
}

/** Đơn phía ban chủ nhiệm (SRS 3.5: chỉ ban chủ nhiệm xem đơn). */
export interface ApplicationSummary {
  id: string
  applicant: PersonRef
  status: ApplicationStatus
  choices: DepartmentChoice[]
  submittedAt: string
  /** Vòng đầu tiên chưa có kết quả khi các vòng trước đều Đạt; null khi đã bị loại, đã rút hoặc đã qua hết các vòng. */
  currentRoundId: string | null
  roundResults: RoundResult[]
  /** Tổng điểm các vòng Đạt. */
  totalScore: number
  outcome: ApplicationOutcome | null
  /** FR-REC-04: tóm tắt để gắn nhãn khi ứng viên từng nộp đơn hoặc từng là thành viên CLB này; null là ứng viên mới. */
  priorHistory: ApplicantPriorFlags | null
  /** FR-REC-05: ca phỏng vấn ứng viên đã chọn, theo vòng. */
  interviews: InterviewBookingRef[]
  version: number
  actionRequired: boolean
}

export interface ApplicantPriorFlags {
  /** Số đơn khác ở các đợt tuyển của CLB. */
  applications: number
  /** Từng bị loại: đơn bị Loại ở một vòng hoặc không trúng tuyển, bị đưa ra khỏi CLB, yêu cầu gia nhập bị từ chối. */
  eliminated: boolean
  formerMember: boolean
}

/** Một đơn cũ ở CLB này: kết quả từng vòng có điểm, nhận xét vòng bị Loại là lý do bị loại. */
export interface PriorApplication {
  id: string
  recruitment: { id: string; name: string }
  submittedAt: string
  status: ApplicationStatus
  roundResults: Array<{ roundName: string; result: 'PASS' | 'FAIL'; score: number | null; note: string }>
  totalScore: number
  eliminationNote: string | null
  outcome: ApplicationOutcome | null
}

/** Một lần từng là thành viên (hoặc từng xin gia nhập) đã kết thúc, kèm lý do. */
export interface PriorMembership {
  joinedOn: string | null
  leftOn: string | null
  exitKind: MembershipExit
  reason: string | null
}

export interface ApplicantHistory {
  applications: PriorApplication[]
  memberships: PriorMembership[]
}

/** `state`: Chờ xét (đang ở vòng này), Đạt, Loại ở vòng này. */
export type RoundState = 'PENDING' | 'PASSED' | 'FAILED'

/** Số đơn theo vòng để hiện ở chip lọc. */
export interface RoundStat {
  roundId: string
  pending: number
  passed: number
  failed: number
}

export interface RoundResultRequest {
  result: RoundResultValue
  score: number | null
  note: string
  version: number
}

export interface ApplicationDetail extends ApplicationSummary {
  /** FR-REC-04: đơn cũ, điểm cũ, lý do bị loại và tư cách cũ ở CLB này; chỉ ban chủ nhiệm xem. */
  history: ApplicantHistory
  answers: ApplicationAnswer[]
  studentId: string | null
  facultyName: string | null
  className: string | null
  withdrawnAt: string | null
}

export interface ApplicationQuery {
  status?: ApplicationStatus
  departmentId?: string
  /** Lọc theo vòng, cùng `roundState`. */
  roundId?: string
  roundState?: RoundState
  /** FR-REC-07: nhóm kết quả sau khi chốt; Trúng tuyển gồm cả người đã nhận hoặc từ chối nhận. */
  outcome?: FinalDecision
  q?: string
  page?: number
}

export type FinalDecision = 'ADMITTED' | 'RESERVE' | 'NOT_ADMITTED'

/** Một dòng đề xuất: hạng theo tổng điểm, kết quả và ban đề xuất. */
export interface ProposalRow {
  application: ApplicationSummary
  rank: number | null
  decision: FinalDecision
  departmentId: string | null
  reserveOrder: number | null
}

/** FR-REC-07: đề xuất kết quả theo điểm, nguyện vọng và chỉ tiêu; còn đơn chưa xét xong thì `blockers` có lý do. */
export interface ResultProposal {
  blockers: string[]
  quotas: Array<{ departmentId: string; departmentName: string; quota: number }>
  rows: ProposalRow[]
  defaultResponseDays: number
  version: number
}

export interface FinalizeRequest {
  decisions: Array<{ applicationId: string; decision: FinalDecision; departmentId: string | null; reserveOrder: number | null }>
  responseDays: number
  version: number
}

/** Chỗ trống = chỉ tiêu − (đang chờ trả lời + đã nhận). */
export interface DepartmentResult {
  departmentId: string
  departmentName: string
  quota: number
  pending: number
  accepted: number
  declined: number
  reserves: number
  freeSlots: number
}

export type AdmissionDecision = 'ACCEPT' | 'DECLINE'

export interface AdmissionResponseRequest {
  decision: AdmissionDecision
  version: number
}

/** FR-REC-05: ca ứng viên đã chọn, gọn để hiện cạnh đơn. */
export interface InterviewBookingRef {
  roundId: string
  roundName: string
  slotId: string
  startsAt: string
  endsAt: string
  location: string
}

export type InterviewSlotStatus = 'ACTIVE' | 'CANCELLED'

export type InterviewSlotAction = 'EDIT' | 'CANCEL'

/** FR-REC-05: ca phỏng vấn phía ban chủ nhiệm, kèm ứng viên đã chọn. */
export interface InterviewSlot {
  id: string
  roundId: string
  roundName: string
  startsAt: string
  endsAt: string
  location: string
  capacity: number
  booked: number
  judges: PersonRef[]
  status: InterviewSlotStatus
  bookings: Array<{ applicationId: string; applicant: PersonRef; bookedAt: string }>
  allowedActions: InterviewSlotAction[]
  version: number
}

/** `judgeIds` là tập con giám khảo của đợt. */
export interface InterviewSlotRequest {
  roundId: string
  startsAt: string
  endsAt: string
  location: string
  capacity: number
  judgeIds: string[]
}

export type UpdateInterviewSlotRequest = Omit<InterviewSlotRequest, 'roundId'> & { version: number }

/** Một ca phía ứng viên: không có tên người khác, chỉ số chỗ còn. */
export interface InterviewSlotOption {
  id: string
  startsAt: string
  endsAt: string
  location: string
  seatsLeft: number
  full: boolean
  /** Đã tới giờ bắt đầu: không chọn, không đổi, không bỏ được nữa. */
  started: boolean
  mine: boolean
}

/** FR-REC-05: ca của vòng đơn đang xét; `blocker` là lý do chưa chọn được (null là chọn được). */
export interface MyInterview {
  applicationId: string
  round: { id: string; name: string } | null
  slots: InterviewSlotOption[]
  booking: InterviewBookingRef | null
  canChange: boolean
  blocker: string | null
}

/** FR-REC-06: một tiêu chí chấm và điểm tối đa của nó. */
export interface ScoreCriterion {
  id: string
  name: string
  maxScore: number
}

export type JudgeConclusion = 'PASS' | 'CONSIDER' | 'FAIL'

/** Phiếu của một giám khảo cho một đơn ở một vòng; khai có quan hệ thì không có điểm. */
export interface Scorecard {
  id: string
  judge: PersonRef
  roundId: string
  roundName: string
  related: boolean
  relationNote: string
  scores: Array<{ criterionId: string; criterionName: string; score: number; maxScore: number }>
  /** Tổng điểm quy ra thang 0–100; null khi chưa chấm. */
  percent: number | null
  comment: string
  conclusion: JudgeConclusion | null
  submittedAt: string | null
  version: number
}

export type JudgingRowAction = 'DECLARE' | 'SCORE'

/** Một đơn đang ở vòng hiện tại, phía giám khảo: không có liên hệ, MSSV. */
export interface JudgingRow {
  application: { id: string; applicant: PersonRef; choices: DepartmentChoice[]; answers: ApplicationAnswer[] }
  roundId: string
  roundName: string
  /** null là chưa khai quan hệ. */
  related: boolean | null
  myScorecard: Scorecard | null
  allowedActions: JudgingRowAction[]
}

export interface JudgingBoard {
  criteria: ScoreCriterion[]
  rows: JudgingRow[]
}

export interface ConflictDeclarationRequest {
  related: boolean
  note: string
}

/** `version` null khi chấm lần đầu. */
export interface ScorecardRequest {
  scores: Array<{ criterionId: string; score: number }>
  comment: string
  conclusion: JudgeConclusion
  version: number | null
}

/** Phiếu theo vòng của một đơn; ban chủ nhiệm thấy hết, giám khảo chỉ thấy phiếu của mình. */
export interface ApplicationScorecards {
  criteria: ScoreCriterion[]
  rounds: Array<{ roundId: string; roundName: string; average: number | null; cards: Scorecard[] }>
}
