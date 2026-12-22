import { useQuery } from '@tanstack/react-query'
import { schoolRepository } from '../model/schoolRepository'

export const schoolQueryKeys = {
  faculties: ['school', 'faculties'] as const,
  locations: ['school', 'locations'] as const,
}

export function useFaculties() {
  const query = useQuery({ queryKey: schoolQueryKeys.faculties, queryFn: schoolRepository.faculties, staleTime: Infinity })
  return { faculties: query.data ?? [], loading: query.isPending, error: query.error, refetch: () => void query.refetch() }
}

export function useSchoolLocations() {
  const query = useQuery({ queryKey: schoolQueryKeys.locations, queryFn: schoolRepository.locations, staleTime: Infinity })
  return { locations: query.data ?? [], loading: query.isPending }
}

export function classesOf(faculties: { id: string; classes: string[] }[], facultyId: string): string[] {
  return faculties.find((faculty) => faculty.id === facultyId)?.classes ?? []
}
