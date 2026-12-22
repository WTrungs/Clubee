import { describe, expect, it } from 'vitest'
import { readEnum, readFlag, readList, readOptionalEnum, readPage, readText, writeFlag, writeList, writePage, writeText } from './queryParams'

const STATUSES = ['TODO', 'DOING', 'DONE'] as const

describe('đọc tham số trên URL', () => {
  it('giá trị lạ hoặc thiếu thì về mặc định', () => {
    const params = new URLSearchParams('layout=grid&prio=HIGH&page=abc&mine=yes')
    expect(readEnum(params, 'layout', ['board', 'list'], 'board')).toBe('board')
    expect(readOptionalEnum(params, 'prio', ['LOW', 'MEDIUM'])).toBe('')
    expect(readPage(params, 'page')).toBe(0)
    expect(readFlag(params, 'mine')).toBe(false)
    expect(readEnum(new URLSearchParams('layout=list'), 'layout', ['board', 'list'], 'board')).toBe('list')
  })

  it('số trang trên URL tính từ 1, trong code tính từ 0', () => {
    expect(readPage(new URLSearchParams('page=3'), 'page')).toBe(2)
    expect(readPage(new URLSearchParams('page=0'), 'page')).toBe(0)
    expect(readPage(new URLSearchParams('page=-2'), 'page')).toBe(0)
    const next = new URLSearchParams()
    writePage(next, 'page', 2)
    expect(next.get('page')).toBe('3')
    writePage(next, 'page', 0)
    expect(next.has('page')).toBe(false)
  })

  it('danh sách bỏ giá trị lạ, rỗng là không chọn gì, toàn giá trị lạ thì về mặc định', () => {
    expect(readList(new URLSearchParams('status=DONE,XYZ'), 'status', STATUSES, ['TODO'])).toEqual(['DONE'])
    expect(readList(new URLSearchParams('status='), 'status', STATUSES, ['TODO'])).toEqual([])
    expect(readList(new URLSearchParams('status=XYZ'), 'status', STATUSES, ['TODO'])).toEqual(['TODO'])
    expect(readList(new URLSearchParams(), 'status', STATUSES, ['TODO', 'DOING'])).toEqual(['TODO', 'DOING'])
  })

  it('ghi giá trị mặc định thì bỏ tham số để URL gọn', () => {
    const next = new URLSearchParams('status=DONE&q=abc&mine=1')
    writeList(next, 'status', ['DOING', 'TODO'], ['TODO', 'DOING'])
    writeText(next, 'q', '')
    writeFlag(next, 'mine', false)
    expect(next.toString()).toBe('')
    writeList(next, 'status', [], ['TODO'])
    writeText(next, 'q', 'đàn')
    writeFlag(next, 'mine', true)
    expect(next.get('status')).toBe('')
    expect(next.get('q')).toBe('đàn')
    expect(next.get('mine')).toBe('1')
  })

  it('chuỗi tìm kiếm quá dài bị cắt', () => {
    expect(readText(new URLSearchParams(`q=${'a'.repeat(300)}`), 'q')).toHaveLength(200)
  })
})
