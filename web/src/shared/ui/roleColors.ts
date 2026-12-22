import type { RoleColor } from '@/shared/lib/roleTemplates'

export const roleColorClass: Record<RoleColor, string> = {
  navy: 'bg-role-navy-soft text-role-navy',
  blue: 'bg-role-blue-soft text-role-blue',
  teal: 'bg-role-teal-soft text-role-teal',
  green: 'bg-role-green-soft text-role-green',
  amber: 'bg-role-amber-soft text-role-amber',
  orange: 'bg-role-orange-soft text-role-orange',
  rose: 'bg-role-rose-soft text-role-rose',
  violet: 'bg-role-violet-soft text-role-violet',
  slate: 'bg-role-slate-soft text-role-slate',
}

export const roleDotClass: Record<RoleColor, string> = {
  navy: 'bg-role-navy',
  blue: 'bg-role-blue',
  teal: 'bg-role-teal',
  green: 'bg-role-green',
  amber: 'bg-role-amber',
  orange: 'bg-role-orange',
  rose: 'bg-role-rose',
  violet: 'bg-role-violet',
  slate: 'bg-role-slate',
}

export const roleColorLabel: Record<RoleColor, string> = {
  navy: 'Xanh đậm',
  blue: 'Xanh dương',
  teal: 'Xanh ngọc',
  green: 'Xanh lá',
  amber: 'Vàng hổ phách',
  orange: 'Cam',
  rose: 'Hồng',
  violet: 'Tím',
  slate: 'Xám',
}
