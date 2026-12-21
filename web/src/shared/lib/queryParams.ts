export function readEnum<T extends string>(params: URLSearchParams, name: string, allowed: readonly T[], fallback: T): T {
  const value = params.get(name)
  return allowed.find((item) => item === value) ?? fallback
}

export function readOptionalEnum<T extends string>(params: URLSearchParams, name: string, allowed: readonly T[]): T | '' {
  const value = params.get(name)
  return allowed.find((item) => item === value) ?? ''
}

export function readList<T extends string>(params: URLSearchParams, name: string, allowed: readonly T[], fallback: readonly T[]): T[] {
  if (!params.has(name)) return [...fallback]
  const raw = params.get(name) ?? ''
  if (raw === '') return []
  const picked = allowed.filter((item) => raw.split(',').includes(item))
  return picked.length > 0 ? picked : [...fallback]
}

export function readPage(params: URLSearchParams, name: string): number {
  const raw = params.get(name)
  if (raw === null || !/^\d{1,6}$/.test(raw)) return 0
  return Math.max(Number(raw) - 1, 0)
}

export function readFlag(params: URLSearchParams, name: string): boolean {
  return params.get(name) === '1'
}

export function readText(params: URLSearchParams, name: string, maxLength = 200): string {
  return (params.get(name) ?? '').slice(0, maxLength)
}

export function writeText(next: URLSearchParams, name: string, value: string, fallback = '') {
  if (value === fallback || value === '') next.delete(name)
  else next.set(name, value)
}

export function writeList<T extends string>(next: URLSearchParams, name: string, value: readonly T[], fallback: readonly T[]) {
  const same = value.length === fallback.length && value.every((item) => fallback.includes(item))
  if (same) next.delete(name)
  else next.set(name, value.join(','))
}

export function writePage(next: URLSearchParams, name: string, page: number) {
  if (page > 0) next.set(name, String(page + 1))
  else next.delete(name)
}

export function writeFlag(next: URLSearchParams, name: string, value: boolean) {
  if (value) next.set(name, '1')
  else next.delete(name)
}
