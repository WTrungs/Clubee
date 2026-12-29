import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { ApiError, getErrorMessage, isConflict } from '@/api/apiError'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { parsePoints } from '@/shared/lib/contributionRules'
import { contributionRepository } from '../model/contributionRepository'
import type { ContributionRules, ContributionRulesView } from '../model/contributionTypes'
import { ALL_RULE_PATHS, ruleValue, rulesFromValues, type RuleFieldPath } from './contributionDisplay'
import { contributionQueryKeys } from './contributionQueryKeys'

export type RuleDraft = Record<RuleFieldPath, string>

export const draftOf = (rules: ContributionRules): RuleDraft => Object.fromEntries(ALL_RULE_PATHS.map((path) => [path, String(ruleValue(rules, path))])) as RuleDraft

/** Lỗi theo ô; null khi mọi ô hợp lệ. */
export function draftErrors(draft: RuleDraft): Partial<Record<RuleFieldPath, string>> | null {
  const errors = Object.fromEntries(ALL_RULE_PATHS.filter((path) => parsePoints(draft[path]) === null).map((path) => [path, 'Số nguyên từ −100 đến 100.']))
  return Object.keys(errors).length > 0 ? errors : null
}

export const draftChanged = (draft: RuleDraft, rules: ContributionRules) => ALL_RULE_PATHS.some((path) => parsePoints(draft[path]) !== ruleValue(rules, path))

/** FR-KPI-01: mọi thành viên xem quy tắc; ban chủ nhiệm sửa, lưu thành bộ quy tắc mới có hiệu lực từ lúc lưu. */
export function useContributionRulesViewModel() {
  const queryClient = useQueryClient()
  const { clubId } = useCurrentClub()
  const view = useQuery({ queryKey: contributionQueryKeys.rules(clubId), queryFn: () => contributionRepository.rules(clubId) })
  const [draft, setDraft] = useState<{ base: ContributionRulesView; values: RuleDraft } | null>(null)
  const [errors, setErrors] = useState<Partial<Record<RuleFieldPath, string>>>({})
  const save = useMutation({
    mutationFn: ({ base, values }: { base: ContributionRulesView; values: RuleDraft }) =>
      contributionRepository.updateRules(clubId, { rules: rulesFromValues(Object.fromEntries(ALL_RULE_PATHS.map((path) => [path, parsePoints(values[path]) ?? 0])) as Record<RuleFieldPath, number>), version: base.version }),
    meta: { silentError: true },
    onSuccess: (saved) => {
      queryClient.setQueryData(contributionQueryKeys.rules(clubId), saved)
      void queryClient.invalidateQueries({ queryKey: contributionQueryKeys.all(clubId) })
      setDraft(null)
      toast.success('Đã lưu quy tắc điểm. Quy tắc mới áp dụng từ bây giờ, điểm đã ghi giữ nguyên.')
    },
    onError: (error) => {
      if (error instanceof ApiError && error.fieldErrors.length > 0) setErrors(Object.fromEntries(error.fieldErrors.map((field) => [field.field, field.message])))
    },
  })
  const data = view.data ?? null
  const values = draft?.values ?? (data ? draftOf(data.rules) : null)
  const conflict = isConflict(save.error)
  return {
    view: data,
    loading: view.isPending,
    error: view.error,
    retry: () => void view.refetch(),
    canEdit: data?.allowedActions.includes('EDIT') ?? false,
    editing: draft !== null,
    values,
    errors,
    startEdit: () => {
      if (!data) return
      setDraft({ base: data, values: draftOf(data.rules) })
      setErrors({})
      save.reset()
    },
    cancel: () => {
      setDraft(null)
      setErrors({})
      save.reset()
    },
    setValue: (path: RuleFieldPath, value: string) => {
      setDraft((current) => (current ? { ...current, values: { ...current.values, [path]: value } } : current))
      setErrors((current) => ({ ...current, [path]: undefined }))
    },
    changed: draft !== null && draftChanged(draft.values, draft.base.rules),
    submit: () => {
      if (!draft) return
      const invalid = draftErrors(draft.values)
      setErrors(invalid ?? {})
      if (!invalid) save.mutate(draft)
    },
    pending: save.isPending,
    conflict,
    reload: () => {
      setDraft(null)
      save.reset()
      void queryClient.invalidateQueries({ queryKey: contributionQueryKeys.rules(clubId) })
    },
    errorMessage: save.error && !conflict ? getErrorMessage(save.error) : null,
  }
}
