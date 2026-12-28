export interface Faculty {
  id: string
  name: string
  classes: string[]
}

export interface StudentInfo {
  studentId: string
  facultyId: string
  facultyName: string
  className: string
}
