import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { FilterBar, FilterSection, FilterSelect, type ActiveFilter } from './FilterMenu'
import { FilterChip } from './ListControls'

function Harness({ withPeriod = false }: { withPeriod?: boolean }) {
  const [status, setStatus] = useState('')
  const [department, setDepartment] = useState('')
  const active: ActiveFilter[] = [
    ...(withPeriod ? [{ key: 'period', label: 'Tháng 11/2026' }] : []),
    ...(status ? [{ key: 'status', label: status, onRemove: () => setStatus('') }] : []),
    ...(department ? [{ key: 'department', label: `Ban ${department}`, onRemove: () => setDepartment('') }] : []),
  ]
  return (
    <FilterBar
      active={active}
      onClear={() => {
        setStatus('')
        setDepartment('')
      }}
    >
      <FilterSection title="Trạng thái">
        <FilterChip label="Tạm nghỉ" selected={status === 'Tạm nghỉ'} onToggle={() => setStatus(status ? '' : 'Tạm nghỉ')} />
      </FilterSection>
      <FilterSelect label="Ban" value={department} onValueChange={setDepartment}>
        <option value="">Mọi ban</option>
        <option value="Hậu cần">Hậu cần</option>
      </FilterSelect>
    </FilterBar>
  )
}

describe('FilterBar', () => {
  it('mở bảng lọc, chọn thì hiện chip và số bộ lọc trên nút', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    expect(screen.queryByRole('dialog', { name: 'Bộ lọc' })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Bộ lọc' }))
    const panel = screen.getByRole('dialog', { name: 'Bộ lọc' })
    await user.click(within(panel).getByRole('button', { name: 'Tạm nghỉ' }))
    await user.selectOptions(within(panel).getByRole('combobox', { name: 'Ban' }), 'Hậu cần')
    await user.click(within(panel).getByRole('button', { name: 'Xong' }))
    expect(screen.queryByRole('dialog', { name: 'Bộ lọc' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Bộ lọc, 2 đang bật' })).toBeInTheDocument()
    const chips = screen.getByRole('group', { name: 'Bộ lọc đang bật' })
    expect(within(chips).getByText('Ban Hậu cần')).toBeInTheDocument()
  })

  it('gỡ từng chip, xóa tất cả khi có từ hai bộ lọc', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    await user.click(screen.getByRole('button', { name: 'Bộ lọc' }))
    const panel = screen.getByRole('dialog', { name: 'Bộ lọc' })
    await user.click(within(panel).getByRole('button', { name: 'Tạm nghỉ' }))
    await user.selectOptions(within(panel).getByRole('combobox', { name: 'Ban' }), 'Hậu cần')
    await user.keyboard('{Escape}')
    await user.click(screen.getByRole('button', { name: 'Bỏ lọc Tạm nghỉ' }))
    expect(screen.queryByText('Tạm nghỉ')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Xóa tất cả' })).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Bỏ lọc Ban Hậu cần' }))
    expect(screen.queryByRole('group', { name: 'Bộ lọc đang bật' })).toBeNull()
  })

  it('bộ lọc bắt buộc hiện chip không có nút gỡ và không tính vào số trên nút', () => {
    render(<Harness withPeriod />)
    expect(screen.getByText('Tháng 11/2026')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Bỏ lọc Tháng/ })).toBeNull()
    expect(screen.getByRole('button', { name: 'Bộ lọc' })).toBeInTheDocument()
  })

  it('không có bộ lọc nào thì không hiện nút Lọc', () => {
    const onClear = vi.fn()
    render(
      <FilterBar active={[]} onClear={onClear} search={<input aria-label="Tìm" />}>
        {false}
      </FilterBar>,
    )
    expect(screen.queryByRole('button', { name: /Bộ lọc/ })).toBeNull()
  })
})
