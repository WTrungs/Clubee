import { ClubMembershipSettings } from '@/features/member/view/ClubMembershipSettings'
import { NotificationPreferences } from '@/features/notification/view/NotificationPreferences'
import { FormField } from '@/shared/ui/FormField'
import { NativeSelect } from '@/shared/ui/Input'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Tabs, TabsBar, TabsContent } from '@/shared/ui/Tabs'
import { settingsTabLabels, useSettingsViewModel } from '../viewModel/useSettingsViewModel'
import { AppearanceSettings } from './AppearanceSettings'

export function SettingsPage() {
  const vm = useSettingsViewModel()
  return (
    <div>
      <PageHeader title="Cài đặt" />
      <Tabs value={vm.tab} onValueChange={vm.setTab}>
        <TabsBar aria-label="Nhóm cài đặt" active={vm.tab} items={vm.tabs.map((tab) => ({ value: tab, label: settingsTabLabels[tab] }))} />
        <div className="mt-6 max-w-3xl">
          {vm.club && (
            <TabsContent value="club" className="space-y-4">
              {vm.clubOptions.length > 1 && (
                <FormField label="CLB" className="max-w-sm">
                  <NativeSelect value={vm.club.id} onChange={(event) => vm.setClub(event.target.value)}>
                    {vm.clubOptions.map((option) => (
                      <option key={option.id} value={option.id}>
                        {option.name}
                      </option>
                    ))}
                  </NativeSelect>
                </FormField>
              )}
              <ClubMembershipSettings key={vm.club.id} club={vm.club} />
            </TabsContent>
          )}
          <TabsContent value="appearance">
            <AppearanceSettings />
          </TabsContent>
          <TabsContent value="notifications">
            <NotificationPreferences />
          </TabsContent>
        </div>
      </Tabs>
    </div>
  )
}
