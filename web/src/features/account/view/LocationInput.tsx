import { useState } from 'react'
import { Input, NativeSelect } from '@/shared/ui/Input'
import { useSchoolLocations } from '../viewModel/useSchoolDirectory'

const OTHER = '__other__'

interface LocationInputProps {
  value: string
  onChange: (value: string) => void
  onBlur?: () => void
  maxLength?: number
  id?: string
  'aria-invalid'?: boolean
  'aria-describedby'?: string
  'aria-required'?: boolean
}

export function LocationInput({ value, onChange, onBlur, maxLength = 200, ...aria }: LocationInputProps) {
  const { locations, loading } = useSchoolLocations()
  const [choseOther, setChoseOther] = useState(false)
  const known = locations.some((location) => location.name === value)
  const other = !loading && (choseOther || (value !== '' && !known))
  const areas = [...new Set(locations.map((location) => location.area))]
  return (
    <div className="space-y-2">
      <NativeSelect
        {...aria}
        value={other ? OTHER : loading ? '' : value}
        disabled={loading}
        onBlur={onBlur}
        onChange={(event) => {
          const next = event.target.value
          setChoseOther(next === OTHER)
          onChange(next === OTHER ? '' : next)
        }}
      >
        <option value="">{loading ? 'Đang tải danh sách địa điểm…' : 'Chọn địa điểm'}</option>
        {areas.map((area) => (
          <optgroup key={area} label={area}>
            {locations
              .filter((location) => location.area === area)
              .map((location) => (
                <option key={location.id} value={location.name}>
                  {location.name}
                </option>
              ))}
          </optgroup>
        ))}
        <option value={OTHER}>Địa điểm khác</option>
      </NativeSelect>
      {other && (
        <Input
          aria-label="Địa điểm khác"
          aria-invalid={aria['aria-invalid']}
          aria-describedby={aria['aria-describedby']}
          placeholder="Nhập địa điểm"
          maxLength={maxLength}
          value={value}
          onBlur={onBlur}
          onChange={(event) => onChange(event.target.value)}
        />
      )}
    </div>
  )
}
