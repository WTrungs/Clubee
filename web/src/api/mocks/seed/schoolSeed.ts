import type { Faculty, SchoolLocation } from '@/features/account/model/schoolTypes'

const cohorts = ['2022', '2023', '2024', '2025']
const classesOf = (code: string) => cohorts.flatMap((year) => [`${code}${year}.1`, `${code}${year}.2`])

export const FACULTIES: Faculty[] = [
  { id: 'f-se', name: 'Công nghệ phần mềm', classes: classesOf('KTPM') },
  { id: 'f-cs', name: 'Khoa học máy tính', classes: classesOf('KHMT') },
  { id: 'f-is', name: 'Hệ thống thông tin', classes: classesOf('HTTT') },
  { id: 'f-ce', name: 'Kỹ thuật máy tính', classes: classesOf('KTMT') },
  { id: 'f-nc', name: 'Mạng máy tính và truyền thông', classes: classesOf('MMTT') },
  { id: 'f-ie', name: 'Khoa học và kỹ thuật thông tin', classes: classesOf('KHDL') },
]

export const SCHOOL_LOCATIONS: SchoolLocation[] = [
  { id: 'l-hall-a', name: 'Hội trường A', area: 'Hội trường' },
  { id: 'l-hall-b', name: 'Hội trường B', area: 'Hội trường' },
  { id: 'l-b1-22', name: 'Phòng B1.22', area: 'Tòa B' },
  { id: 'l-b2-14', name: 'Phòng B2.14', area: 'Tòa B' },
  { id: 'l-b3-08', name: 'Phòng B3.08', area: 'Tòa B' },
  { id: 'l-c1-05', name: 'Phòng C1.05', area: 'Tòa C' },
  { id: 'l-c2-11', name: 'Phòng C2.11', area: 'Tòa C' },
  { id: 'l-e-lib', name: 'Thư viện, phòng học nhóm', area: 'Tòa E' },
  { id: 'l-music', name: 'Phòng tập nhạc tầng 1', area: 'Nhà văn hóa sinh viên' },
  { id: 'l-club', name: 'Phòng sinh hoạt CLB', area: 'Nhà văn hóa sinh viên' },
  { id: 'l-yard', name: 'Sân trường', area: 'Ngoài trời' },
  { id: 'l-sport', name: 'Sân thể thao', area: 'Ngoài trời' },
  { id: 'l-store', name: 'Kho CLB, tầng trệt', area: 'Nhà văn hóa sinh viên' },
]

export const facultyOf = (facultyId: string | null) => FACULTIES.find((faculty) => faculty.id === facultyId)
