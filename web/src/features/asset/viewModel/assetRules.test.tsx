import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { clubRepository } from '@/features/club/model/clubRepository'
import { ClubContext } from '@/features/club/viewModel/clubContext'
import { createTestWrapper, signInAs } from '@/testUtils'
import { assetRepository } from '../model/assetRepository'
import type { AssetRequest } from '../model/assetTypes'
import { availabilityText, conditionParts } from './assetDisplay'
import { quantitiesChanged, toAssetFormValues, toAssetRequest } from './assetFormSchema'
import { useAssetFormViewModel } from './useAssetViewModels'

const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)

const request: AssetRequest = {
  name: 'Bộ đèn sân khấu',
  category: 'AUDIO_LIGHTING',
  unitValue: 800_000,
  location: 'Kho hậu cần',
  custodianId: null,
  note: '',
  quantities: { good: 4, damaged: 0, lost: 0, disposed: 0 },
}

async function clubHost(clubId: string) {
  const club = await clubRepository.getClub(clubId)
  const { wrapper: Base } = createTestWrapper()
  return ({ children }: { children: ReactNode }) => (
    <Base>
      <ClubContext.Provider value={{ clubId, club }}>{children}</ClubContext.Provider>
    </Base>
  )
}

describe('danh mục tài sản (FR-AST-01, BR-AST-01)', () => {
  it('thành viên xem danh mục, số mượn được, nhưng không thấy giá trị và lịch sử', async () => {
    signInAs('u-ha')
    const page = await assetRepository.list('c-guitar', {})
    const guitar = page.content.find((asset) => asset.id === 'ast-guitar')
    expect(guitar).toMatchObject({ total: 6, onLoan: 2, available: 3, custodian: { id: 'u-kiet' }, allowedActions: ['REQUEST_LOAN'] })
    const detail = await assetRepository.get('c-guitar', 'ast-guitar')
    expect(detail).toMatchObject({ unitValue: null, totalValue: null, history: [] })
    expect((await assetRepository.list('c-guitar', { category: 'COSTUME' })).content.map((asset) => asset.id)).toEqual(['ast-shirt'])
    expect((await assetRepository.list('c-guitar', { q: 'micro' })).content.map((asset) => asset.id)).toEqual(['ast-mic'])
    expect(await fail(assetRepository.create('c-guitar', request))).toMatchObject({ status: 403 })
    signInAs('u-tu')
    expect(await fail(assetRepository.list('c-guitar', {}))).toMatchObject({ status: 403, code: 'NOT_A_MEMBER' })
  })

  it('ban chủ nhiệm thêm, sửa tài sản; đổi số chiếc cần lý do và ghi lịch sử; version cũ 409', async () => {
    signInAs('u-anh')
    const created = await assetRepository.create('c-guitar', request)
    expect(created).toMatchObject({ total: 4, available: 4, unitValue: 800_000, totalValue: 3_200_000, allowedActions: ['EDIT', 'REQUEST_LOAN', 'RECORD_INCIDENT'] })
    expect(created.history).toHaveLength(1)
    const moved = { ...request, quantities: { good: 3, damaged: 1, lost: 0, disposed: 0 } }
    expect(await fail(assetRepository.update('c-guitar', created.id, { ...moved, changeNote: null, version: created.version }))).toMatchObject({ status: 400 })
    const edited = await assetRepository.update('c-guitar', created.id, { ...moved, custodianId: 'u-kiet', changeNote: 'Một bộ bị chập dây.', version: created.version })
    expect(edited.history.map((entry) => entry.kind)).toEqual(expect.arrayContaining(['CONDITION', 'CUSTODIAN', 'CREATED']))
    expect(edited.history.find((entry) => entry.kind === 'CONDITION')).toMatchObject({ summary: 'Tốt 4 → 3, Hỏng 0 → 1', note: 'Một bộ bị chập dây.' })
    expect(await fail(assetRepository.update('c-guitar', created.id, { ...moved, changeNote: null, version: created.version }))).toMatchObject({ status: 409 })
  })

  it('số chiếc Tốt không được ít hơn số đang cho mượn (422)', async () => {
    signInAs('u-anh')
    const guitar = await assetRepository.get('c-guitar', 'ast-guitar')
    const body = { name: guitar.name, category: guitar.category, unitValue: guitar.unitValue, location: guitar.location, custodianId: 'u-kiet', note: guitar.note }
    const error = await fail(assetRepository.update('c-guitar', 'ast-guitar', { ...body, quantities: { good: 1, damaged: 5, lost: 0, disposed: 0 }, changeNote: 'Đổi số chiếc thử.', version: guitar.version }))
    expect(error).toMatchObject({ status: 422, code: 'QUANTITY_BELOW_ON_LOAN' })
  })

  it('kiểm thông tin: tên, vị trí, ít nhất một chiếc, người giữ là thành viên', async () => {
    signInAs('u-anh')
    const error = await fail(assetRepository.create('c-guitar', { ...request, name: 'A', location: '', custodianId: 'u-yen', quantities: { good: 0, damaged: 0, lost: 0, disposed: 0 } }))
    expect(error?.fieldErrors.map((field) => field.field).sort()).toEqual(['custodianId', 'location', 'name'])
    const empty = await fail(assetRepository.create('c-guitar', { ...request, quantities: { good: 0, damaged: 0, lost: 0, disposed: 0 } }))
    expect(empty?.fieldErrors).toEqual([{ field: 'quantities.good', message: 'Tài sản cần ít nhất một chiếc.' }])
  })

  it('người có quyền Quản lý tài sản theo bảng phân quyền; tắt ở Thủ quỹ thì Thủ quỹ không thêm được', async () => {
    db.permissionOverrides.push({ clubId: 'c-guitar', role: 'TREASURER', permission: 'MANAGE_ASSETS', enabled: false, updatedBy: 'u-anh', updatedAt: new Date().toISOString() })
    signInAs('u-mai')
    expect(await fail(assetRepository.create('c-guitar', request))).toMatchObject({ status: 403 })
    expect((await clubRepository.getClub('c-guitar')).allowedActions).not.toContain('MANAGE_ASSETS')
  })
})

describe('hiển thị và form tài sản', () => {
  it('ghép tình trạng và câu số mượn được', () => {
    expect(conditionParts({ good: 5, damaged: 1, lost: 0, disposed: 2 }).map((part) => `${part.label} ${part.count}`)).toEqual(['Tốt 5', 'Hỏng 1', 'Đã thanh lý 2'])
    expect(availabilityText(3, 5, 2)).toBe('Còn 3/5 chiếc mượn được, 2 đang cho mượn')
    expect(availabilityText(0, 2, 2)).toBe('Đã cho mượn hết 2 chiếc')
    expect(availabilityText(0, 0, 0)).toBe('Không còn chiếc nào dùng được')
  })

  it('đổi số chiếc so với lúc mở thì cần lý do; chuyển form sang request', () => {
    const values = toAssetFormValues(null)
    expect(quantitiesChanged(values)).toBe(false)
    const editing = { ...values, baseline: { good: 5, damaged: 1, lost: 0, disposed: 0 }, good: '5', damaged: '1' }
    expect(quantitiesChanged(editing)).toBe(false)
    expect(quantitiesChanged({ ...editing, good: '4', damaged: '2' })).toBe(true)
    expect(toAssetRequest({ ...values, name: ' Loa ', category: 'AUDIO_LIGHTING', unitValue: '1.500.000', location: 'Kho', good: '2' })).toMatchObject({ name: 'Loa', unitValue: 1_500_000, custodianId: null, quantities: { good: 2, damaged: 0 } })
  })

  it('form sửa bắt lý do khi đổi số chiếc rồi lưu được', async () => {
    signInAs('u-anh')
    const wrapper = await clubHost('c-guitar')
    const guitar = await assetRepository.get('c-guitar', 'ast-guitar')
    let saved = false
    const { result } = renderHook(() => useAssetFormViewModel(true, guitar, () => (saved = true)), { wrapper })
    await waitFor(() => expect(result.current.custodians.length).toBeGreaterThan(0))
    act(() => {
      result.current.form.reset(toAssetFormValues(guitar))
      result.current.form.setValue('damaged', '0')
      result.current.form.setValue('good', '6')
    })
    expect(result.current.needsChangeNote).toBe(true)
    await act(() => result.current.submit())
    expect(result.current.form.getFieldState('changeNote').error?.message).toMatch(/lý do/)
    act(() => result.current.form.setValue('changeNote', 'Sửa xong chiếc đàn hỏng.'))
    await act(() => result.current.submit())
    await waitFor(() => expect(saved).toBe(true))
    expect(db.assets.find((asset) => asset.id === 'ast-guitar')?.quantities).toEqual({ good: 6, damaged: 0, lost: 0, disposed: 0 })
  })
})
