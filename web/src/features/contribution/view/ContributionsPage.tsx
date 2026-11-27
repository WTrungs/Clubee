import { useSearchParams } from 'react-router'
import { useCurrentClub } from '@/features/club/viewModel/clubContext'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { ContributionRulesPanel } from './ContributionRulesPanel'

type ContributionTab = 'rules'

/** FR-KPI-01..05: điểm đóng góp của CLB. */
export function ContributionsPage() {
  const { club } = useCurrentClub()
  const [searchParams, setSearchParams] = useSearchParams()
  const tabs: Array<{ value: ContributionTab; label: string }> = [{ value: 'rules', label: 'Quy tắc điểm' }]
  const tab = tabs.find((item) => item.value === searchParams.get('tab'))?.value ?? tabs[0]?.value ?? 'rules'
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
        <TabsContent value="rules">
          <ContributionRulesPanel />
        </TabsContent>
      </Tabs>
    </div>
  )
}
