import { useQuery } from '@tanstack/react-query'
import { getErrorMessage } from '@/api/apiError'
import { Button } from '@/shared/ui/Button'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { SelectField } from '@/shared/ui/SelectField'
import { schoolRepository } from '../model/schoolRepository'

type StudentField = 'studentId' | 'facultyId' | 'className'

interface StudentInfoFieldsProps {
  values: Record<StudentField, string>
  errors: Partial<Record<StudentField, { message?: string }>>
  onChange: (field: StudentField, value: string) => void
}

/** MSSV, khoa, lớp: bắt buộc với tài khoản người dùng (FR-ACC-01, FR-ACC-05). */
export function StudentInfoFields({ values, errors, onChange }: StudentInfoFieldsProps) {
  const query = useQuery({ queryKey: ['school', 'faculties'], queryFn: schoolRepository.faculties, staleTime: Infinity })
  const faculties = query.data ?? []
  const classes = faculties.find((faculty) => faculty.id === values.facultyId)?.classes ?? []

  return (
    <>
      <FormField label="Mã số sinh viên" required error={errors.studentId?.message}>
        <Input
          placeholder="Ví dụ: 23520123"
          autoCapitalize="none"
          autoCorrect={false}
          maxLength={20}
          value={values.studentId}
          onChangeText={(text) => onChange('studentId', text)}
          hasError={!!errors.studentId}
        />
      </FormField>
      {query.error && (
        <>
          <FormAlert message={`Chưa tải được danh sách khoa. ${getErrorMessage(query.error)}`} />
          <Button size="sm" variant="outline" loading={query.isFetching} onPress={() => void query.refetch()}>
            Tải lại danh sách khoa
          </Button>
        </>
      )}
      <FormField label="Khoa" required error={errors.facultyId?.message}>
        <SelectField
          title="Chọn khoa"
          placeholder={query.isPending ? 'Đang tải danh sách khoa…' : 'Chọn khoa'}
          value={values.facultyId}
          options={faculties.map((faculty) => ({ value: faculty.id, label: faculty.name }))}
          onChange={(value) => {
            if (value === values.facultyId) return
            onChange('facultyId', value)
            onChange('className', '')
          }}
          disabled={faculties.length === 0}
          hasError={!!errors.facultyId}
        />
      </FormField>
      <FormField label="Lớp" required error={errors.className?.message}>
        <SelectField
          title="Chọn lớp"
          placeholder={values.facultyId ? 'Chọn lớp' : 'Chọn khoa trước'}
          value={values.className}
          options={classes.map((name) => ({ value: name, label: name }))}
          onChange={(value) => onChange('className', value)}
          disabled={classes.length === 0}
          hasError={!!errors.className}
        />
      </FormField>
    </>
  )
}
