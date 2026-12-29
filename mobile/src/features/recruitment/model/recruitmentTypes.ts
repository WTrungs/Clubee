export type RecruitmentStatus = 'UPCOMING' | 'OPEN' | 'REVIEWING' | 'RESULTS' | 'CLOSED'

export type ApplicationStatus = 'SUBMITTED' | 'WITHDRAWN' | 'ELIMINATED' | 'ADMITTED' | 'RESERVE' | 'NOT_ADMITTED' | 'ACCEPTED' | 'DECLINED'

export type ApplicationAction = 'WITHDRAW' | 'RESPOND'

export interface DepartmentChoice {
  departmentId: string
  departmentName: string
}

export interface ApplicationAnswer {
  questionId: string
  question: string
  text: string
}

export interface ApplicationOutcome {
  departmentId: string | null
  departmentName: string | null
  reserveOrder: number | null
  respondBy: string | null
}

export interface MyApplication {
  id: string
  recruitment: {
    id: string
    name: string
    clubId: string
    clubName: string
    closesAt: string
    status: RecruitmentStatus
  }
  status: ApplicationStatus
  choices: DepartmentChoice[]
  answers: ApplicationAnswer[]
  studentId: string | null
  submittedAt: string
  withdrawnAt: string | null
  outcome: ApplicationOutcome | null
  allowedActions: ApplicationAction[]
  version: number
}

export interface AdmissionResponseRequest {
  decision: 'ACCEPT' | 'DECLINE'
  version: number
}
