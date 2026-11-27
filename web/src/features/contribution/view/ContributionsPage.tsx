import { useSearchParams } from 'react-router'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { ClubContributionsPanel } from './ClubContributionsPanel'
import { ContributionRulesPanel } from './ContributionRulesPanel'
import { MyContributionsPanel } from './MyContributionsPanel'

type ContributionTab = 'mine' | 'club' | 'rules'

/** FR-KPI-01..05: điểm đóng góp của CLB; `?tab=` mở thẳng từ thông báo, báo cáo cá nhân. */
export function ContributionsPage() {
  const { club } = useCurrentClub()
  const [searchParams, setSearchParams] = useSearchParams()
  const manages = club.allowedActions.includes('MANAGE_CONTRIBUTIONS')
  const tabs: Array<{ value: ContributionTab; label: string }> = [
    { value: 'mine', label: 'Điểm của tôi' },
    ...(manages ? [{ value: 'club' as const, label: 'Toàn CLB' }] : []),
    { value: 'rules', label: 'Quy tắc điểm' },
  ]
  const tab = tabs.find((item) => item.value === searchParams.get('tab'))?.value ?? 'mine'
  return (
    <div>
      <PageHeader eyebrow={club.name} title="Điểm đóng góp" description="Điểm tự ghi khi chốt điểm danh, hoàn thành việc và đóng sự kiện theo quy tắc của CLB." />
      <Tabs
        value={tab}
        onValueChange={(value) => {
          const next = new URLSearchParams(searchParams)
          next.set('tab', value)
          setSearchParams(next, { replace: true })
        }}
      >
        <TabsBar aria-label="Điểm đóng góp" active={tab} className="mb-5" items={tabs} />
        <TabsContent value="mine">
          <MyContributionsPanel active={tab === 'mine'} />
        </TabsContent>
        {manages && (
          <TabsContent value="club">
            <ClubContributionsPanel active={tab === 'club'} />
          </TabsContent>
        )}
        <TabsContent value="rules">
          <ContributionRulesPanel />
        </TabsContent>
      </Tabs>
    </div>
  )
}
