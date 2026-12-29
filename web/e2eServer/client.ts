import { expect, type Browser, type Page } from '@playwright/test'
import type { accountRepository } from '@/features/account/model/accountRepository'
import type { presidencyTransferRepository } from '@/features/account/model/presidencyTransferRepository'
import type { assetRepository } from '@/features/asset/model/assetRepository'
import type { attendanceRepository } from '@/features/attendance/model/attendanceRepository'
import type { sessionRepository } from '@/features/attendance/model/sessionRepository'
import type { calendarRepository } from '@/features/calendar/model/calendarRepository'
import type { clubRepository } from '@/features/club/model/clubRepository'
import type { contributionRepository } from '@/features/contribution/model/contributionRepository'
import type { documentRepository } from '@/features/document/model/documentRepository'
import type { eventRepository } from '@/features/event/model/eventRepository'
import type { publicEventRepository } from '@/features/event/model/publicEventRepository'
import type { advanceRepository } from '@/features/finance/model/advanceRepository'
import type { duesRepository } from '@/features/finance/model/duesRepository'
import type { financeReportRepository } from '@/features/finance/model/financeReportRepository'
import type { financeRepository } from '@/features/finance/model/financeRepository'
import type { memberRepository } from '@/features/member/model/memberRepository'
import type { newsRepository } from '@/features/news/model/newsRepository'
import type { notificationRepository } from '@/features/notification/model/notificationRepository'
import type { orgRepository } from '@/features/org/model/orgRepository'
import type { roleRepository } from '@/features/org/model/roleRepository'
import type { recruitmentRepository } from '@/features/recruitment/model/recruitmentRepository'
import type { auditLogRepository } from '@/features/report/model/auditLogRepository'
import type { clubReportRepository } from '@/features/report/model/clubReportRepository'
import type { myReportRepository } from '@/features/report/model/myReportRepository'
import type { taskRepository } from '@/features/task/model/taskRepository'
import type { termRepository } from '@/features/term/model/termRepository'

const MODULES = {
  accountRepository: 'account',
  presidencyTransferRepository: 'account',
  assetRepository: 'asset',
  attendanceRepository: 'attendance',
  sessionRepository: 'attendance',
  calendarRepository: 'calendar',
  clubRepository: 'club',
  contributionRepository: 'contribution',
  documentRepository: 'document',
  eventRepository: 'event',
  publicEventRepository: 'event',
  advanceRepository: 'finance',
  duesRepository: 'finance',
  financeReportRepository: 'finance',
  financeRepository: 'finance',
  memberRepository: 'member',
  newsRepository: 'news',
  notificationRepository: 'notification',
  orgRepository: 'org',
  roleRepository: 'org',
  recruitmentRepository: 'recruitment',
  auditLogRepository: 'report',
  clubReportRepository: 'report',
  myReportRepository: 'report',
  taskRepository: 'task',
  termRepository: 'term',
} as const

interface Repositories {
  accountRepository: typeof accountRepository
  presidencyTransferRepository: typeof presidencyTransferRepository
  assetRepository: typeof assetRepository
  attendanceRepository: typeof attendanceRepository
  sessionRepository: typeof sessionRepository
  calendarRepository: typeof calendarRepository
  clubRepository: typeof clubRepository
  contributionRepository: typeof contributionRepository
  documentRepository: typeof documentRepository
  eventRepository: typeof eventRepository
  publicEventRepository: typeof publicEventRepository
  advanceRepository: typeof advanceRepository
  duesRepository: typeof duesRepository
  financeReportRepository: typeof financeReportRepository
  financeRepository: typeof financeRepository
  memberRepository: typeof memberRepository
  newsRepository: typeof newsRepository
  notificationRepository: typeof notificationRepository
  orgRepository: typeof orgRepository
  roleRepository: typeof roleRepository
  recruitmentRepository: typeof recruitmentRepository
  auditLogRepository: typeof auditLogRepository
  clubReportRepository: typeof clubReportRepository
  myReportRepository: typeof myReportRepository
  taskRepository: typeof taskRepository
  termRepository: typeof termRepository
}

type RepositoryName = keyof Repositories
type MethodName<R extends RepositoryName> = keyof Repositories[R] & string
type AsyncMethod<T> = T extends (...args: infer A) => Promise<infer V> ? { args: A; value: V } : never
type Args<R extends RepositoryName, M extends MethodName<R>> = AsyncMethod<Repositories[R][M]>['args']
type Value<R extends RepositoryName, M extends MethodName<R>> = AsyncMethod<Repositories[R][M]>['value']

export interface Failure {
  status: number
  code: string
  message: string
  fields: string[]
}

type Outcome = { ok: true; value: unknown } | { ok: false; error: Failure }

const REAL_FILE = '__file'

export function textFile(name: string, type: string, text: string): File {
  return { [REAL_FILE]: { name, type, text } } as unknown as File
}

export const pdfFile = (name: string) => textFile(name, 'application/pdf', '%PDF-1.7\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF')

export function serverPassword(): string {
  const password = process.env.E2E_PASSWORD
  if (!password) throw new Error('Cần đặt E2E_PASSWORD bằng mật khẩu dữ liệu mẫu của server')
  return password
}

export class Member {
  readonly email: string
  readonly page: Page
  id = ''
  name = ''

  constructor(email: string, page: Page) {
    this.email = email
    this.page = page
  }

  private async run(repository: RepositoryName, method: string, args: unknown[]): Promise<Outcome> {
    const path = `/src/features/${MODULES[repository]}/model/${repository}.ts`
    return this.page.evaluate(
      async ({ path, repository, method, args, marker }) => {
        const revive = (value: unknown): unknown => {
          if (Array.isArray(value)) return value.map(revive)
          if (value === null || typeof value !== 'object') return value
          const file = (value as Record<string, unknown>)[marker] as { name: string; type: string; text: string } | undefined
          if (file) return new File([file.text], file.name, { type: file.type })
          return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, revive(item)]))
        }
        const module = (await import(path)) as Record<string, Record<string, (...input: unknown[]) => Promise<unknown>>>
        const target = module[repository]?.[method]
        if (!target) throw new Error(`Không có hàm ${repository}.${method}`)
        try {
          const value = await target(...args.map(revive))
          if (value instanceof Blob) return { ok: true as const, value: { size: value.size, type: value.type } }
          const wrapped = value as { blob?: unknown } | null | undefined
          if (wrapped?.blob instanceof Blob) return { ok: true as const, value: { ...wrapped, blob: { size: wrapped.blob.size, type: wrapped.blob.type } } }
          return { ok: true as const, value }
        } catch (caught) {
          const error = caught as { status?: number; code?: string; message?: string; fieldErrors?: Array<{ field: string }> }
          if (error.status === undefined) throw caught
          return { ok: false as const, error: { status: error.status, code: error.code ?? '', message: error.message ?? '', fields: (error.fieldErrors ?? []).map((item) => item.field) } }
        }
      },
      { path, repository, method, args, marker: REAL_FILE },
    )
  }

  async do<R extends RepositoryName, M extends MethodName<R>>(repository: R, method: M, ...args: Args<R, M>): Promise<Value<R, M>> {
    const outcome = await this.run(repository, method, args)
    if (!outcome.ok) throw new Error(`${this.email} ${repository}.${method}: ${outcome.error.status} ${outcome.error.code} ${outcome.error.message} [${outcome.error.fields.join(', ')}]`)
    return outcome.value as Value<R, M>
  }

  async refused<R extends RepositoryName, M extends MethodName<R>>(code: string, repository: R, method: M, ...args: Args<R, M>): Promise<Failure> {
    const outcome = await this.run(repository, method, args)
    expect(outcome.ok, `${this.email} ${repository}.${method} phải bị từ chối bằng ${code}`).toBe(false)
    if (outcome.ok) throw new Error('unreachable')
    expect(outcome.error.code, `${this.email} ${repository}.${method}: ${outcome.error.message}`).toBe(code)
    return outcome.error
  }
}

export async function signIn(browser: Browser, name: string): Promise<Member> {
  const context = await browser.newContext()
  const page = await context.newPage()
  await page.goto('/login')
  await expect(page.getByRole('button', { name: 'Đăng nhập' })).toBeVisible()
  const member = new Member(`${name}@demo.test`, page)
  await member.do('accountRepository', 'login', { email: member.email, password: serverPassword() })
  await page.goto(name === 'admin' ? '/admin' : '/clubs')
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  const me = await member.do('accountRepository', 'getMe')
  member.id = me.id
  member.name = me.fullName
  return member
}

export async function visitor(browser: Browser): Promise<Member> {
  const context = await browser.newContext()
  const page = await context.newPage()
  await page.goto('/explore')
  return new Member('khách', page)
}

export const inMinutes = (minutes: number) => new Date(Date.now() + minutes * 60_000).toISOString()
export const inSeconds = (seconds: number) => new Date(Date.now() + seconds * 1000).toISOString()

export const vnDay = (offset = 0) => new Date(Date.now() + offset * 86_400_000).toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' })

export const uniqueName = (label: string) => `${label} ${Date.now().toString(36)}${Math.random().toString(36).slice(2, 5)}`

export interface TestClub {
  id: string
  name: string
  president: Member
}

export async function foundClub(president: Member, label = 'CLB Thử nghiệm'): Promise<TestClub> {
  const club = await president.do('clubRepository', 'create', { name: uniqueName(label), shortName: 'CTN', field: 'Học thuật', description: 'Câu lạc bộ dùng để kiểm tra luồng nghiệp vụ.' })
  expect(club.allowedActions).toContain('ASSIGN_TASK')
  return { id: club.id, name: club.name, president }
}

export async function admit(club: TestClub, members: Member[], departmentId?: string): Promise<string> {
  const home = departmentId ?? (await club.president.do('orgRepository', 'createDepartment', club.id, { name: uniqueName('Ban chung'), description: '' })).id
  const invitation = await club.president.do('memberRepository', 'createInvitation', club.id, { kind: 'LINK' })
  for (const member of members) {
    await member.do('memberRepository', 'requestToJoin', club.id, { introduction: 'Em muốn tham gia câu lạc bộ.', invitationToken: invitation.token })
    const requests = await club.president.do('memberRepository', 'joinRequests', club.id, { size: 50 })
    const request = requests.content.find((item) => item.applicant.id === member.id)
    if (!request) throw new Error(`Không thấy yêu cầu gia nhập của ${member.name}`)
    await club.president.do('memberRepository', 'transition', club.id, request.membershipId, { action: 'APPROVE_ACTIVE', version: request.version, departmentId: home })
  }
  return home
}

export async function membershipOf(club: TestClub, member: Member) {
  const page = await club.president.do('memberRepository', 'list', club.id, { q: member.name })
  const row = page.content.find((item) => item.person.id === member.id)
  if (!row) throw new Error(`${member.name} không có trong danh sách thành viên`)
  return row
}

export async function sampleClub(president: Member): Promise<TestClub & { generalFundId: string }> {
  const clubs = await president.do('clubRepository', 'directory', { q: 'Guitar' })
  const row = clubs.content.find((item) => item.shortName === 'GSV')
  if (!row) throw new Error('Thiếu CLB mẫu GSV')
  const club = await president.do('clubRepository', 'getClub', row.id)
  expect(club.generalFundId).not.toBe('')
  return { id: club.id, name: club.name, president, generalFundId: club.generalFundId }
}
