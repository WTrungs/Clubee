import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { AttentionText } from './AttentionDot'

describe('AttentionText', () => {
  it('giữ chữ cuối và chấm trên cùng một dòng', () => {
    render(<p><AttentionText text="Đặt phòng hội trường" attention /></p>)
    const tail = screen.getByText('trường')
    expect(tail).toHaveClass('whitespace-nowrap')
    expect(tail).toContainElement(screen.getByText('Cần bạn xử lý'))
  })

  it('từ cuối quá dài thì để chấm ngoài khối không xuống dòng', () => {
    const long = 'Bàn giao tài-liệu-hướng-dẫn-sử-dụng-thiết-bị-âm-thanh'
    const { container } = render(<p><AttentionText text={long} attention /></p>)
    expect(container.querySelector('.whitespace-nowrap')).toBeNull()
    expect(screen.getByText('Cần bạn xử lý')).toBeInTheDocument()
  })

  it('chuỗi không có dấu cách vẫn có chấm', () => {
    render(<p><AttentionText text="Teaser" attention /></p>)
    expect(screen.getByText('Teaser')).toContainElement(screen.getByText('Cần bạn xử lý'))
  })

  it('không cần xử lý thì chỉ có chữ', () => {
    render(<p><AttentionText text="Đặt phòng hội trường" attention={false} /></p>)
    expect(screen.getByText('Đặt phòng hội trường')).toBeInTheDocument()
    expect(screen.queryByText('Cần bạn xử lý')).not.toBeInTheDocument()
  })
})
