export const CLUB_FIELDS = ['Âm nhạc', 'Ngoại ngữ', 'Tình nguyện', 'Thể thao', 'Học thuật', 'Công nghệ', 'Nghệ thuật', 'Kỹ năng', 'Truyền thông', 'Văn hóa', 'Khác'] as const

export const isClubField = (value: string) => (CLUB_FIELDS as readonly string[]).includes(value)
