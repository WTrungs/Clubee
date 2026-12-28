import type { RoleScopeType } from './permissionCatalog'

export type RoleTemplateKey = 'PRESIDENT' | 'VICE_PRESIDENT' | 'TREASURER' | 'DEPARTMENT_HEAD' | 'DEPARTMENT_VICE_HEAD' | 'EVENT_LEAD' | 'SUBCOMMITTEE_LEAD' | 'JUDGE'
export type RoleColor = 'navy' | 'blue' | 'teal' | 'green' | 'amber' | 'orange' | 'rose' | 'violet' | 'slate'

export const ROLE_COLORS: RoleColor[] = ['navy', 'blue', 'teal', 'green', 'amber', 'orange', 'rose', 'violet', 'slate']

export interface RoleTemplate {
  key: RoleTemplateKey
  name: string
  level: number
  scopeType: RoleScopeType
  color: RoleColor
  permissions: string[]
}

const range = (module: string, from: number, to: number) => Array.from({ length: to - from + 1 }, (_, index) => `${module}-${String(from + index).padStart(2, '0')}`)

const BOARD_COMMON = [
  ...range('CLB', 1, 7),
  ...range('MEM', 1, 12),
  'ORG-01',
  'ORG-02',
  'ORG-03',
  'ORG-04',
  'ORG-11',
  'ORG-12',
  ...range('TERM', 1, 6),
  ...range('REC', 1, 8),
  ...range('ATT', 1, 8),
  ...range('EVT', 1, 13),
  ...range('TASK', 1, 7),
  'FIN-01',
  'FIN-04',
  'FIN-06',
  'FIN-07',
  'FIN-08',
  'FIN-13',
  'FIN-14',
  'FIN-15',
  ...range('AST', 1, 5),
  ...range('DOC', 1, 4),
  ...range('NOT', 1, 2),
  ...range('KPI', 1, 4),
  ...range('RPT', 1, 4),
]
const ROLE_ADMIN = range('ORG', 5, 10)
const LEDGER = ['FIN-02', 'FIN-03', 'FIN-05', 'FIN-09', 'FIN-10', 'FIN-11', 'FIN-12']
const DEPARTMENT_LEAD = ['MEM-01', 'MEM-04', ...range('TASK', 1, 7), ...range('ATT', 1, 8), 'NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'FIN-01', 'FIN-07', 'RPT-02']

export const ROLE_TEMPLATES: RoleTemplate[] = [
  { key: 'JUDGE', name: 'Giám khảo', level: 5, scopeType: 'RECRUITMENT', color: 'violet', permissions: ['REC-01'] },
  { key: 'PRESIDENT', name: 'Chủ nhiệm', level: 1, scopeType: 'CLUB', color: 'navy', permissions: [...BOARD_COMMON, ...ROLE_ADMIN] },
  { key: 'VICE_PRESIDENT', name: 'Phó chủ nhiệm', level: 2, scopeType: 'CLUB', color: 'blue', permissions: [...BOARD_COMMON, ...ROLE_ADMIN] },
  { key: 'TREASURER', name: 'Thủ quỹ', level: 2, scopeType: 'CLUB', color: 'green', permissions: [...BOARD_COMMON, ...LEDGER] },
  { key: 'DEPARTMENT_HEAD', name: 'Trưởng ban', level: 3, scopeType: 'DEPARTMENT', color: 'teal', permissions: DEPARTMENT_LEAD },
  { key: 'DEPARTMENT_VICE_HEAD', name: 'Phó ban', level: 3, scopeType: 'DEPARTMENT', color: 'slate', permissions: DEPARTMENT_LEAD },
  {
    key: 'EVENT_LEAD',
    name: 'Trưởng BTC',
    level: 3,
    scopeType: 'EVENT',
    color: 'amber',
    permissions: ['MEM-01', 'EVT-02', 'EVT-04', 'EVT-06', 'EVT-07', 'EVT-08', 'EVT-09', 'EVT-10', 'EVT-11', 'EVT-12', ...range('TASK', 1, 7), 'ATT-08', 'NOT-01', 'NOT-02', 'DOC-01', 'DOC-02', 'DOC-03', 'FIN-01', 'FIN-07', 'FIN-15', 'RPT-03'],
  },
  { key: 'SUBCOMMITTEE_LEAD', name: 'Trưởng tiểu ban', level: 4, scopeType: 'SUBCOMMITTEE', color: 'orange', permissions: ['EVT-07', ...range('TASK', 1, 7)] },
]

export const roleTemplateOf = (key: RoleTemplateKey) => ROLE_TEMPLATES.find((template) => template.key === key)
