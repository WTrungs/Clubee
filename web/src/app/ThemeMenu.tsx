import { Moon, Palette, SlidersHorizontal, Sun, type LucideIcon } from 'lucide-react'
import { Link } from 'react-router'
import { isThemeMode, THEME_MODES, useTheme, type ThemeMode } from '@/shared/theme/themeContext'
import { themeModeLabels } from '@/shared/theme/themeOptions'
import { Button } from '@/shared/ui/Button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/shared/ui/DropdownMenu'
import { Tooltip } from '@/shared/ui/Tooltip'

const modeIcons: Record<ThemeMode, LucideIcon> = { light: Sun, dark: Moon, colorful: Palette }

export function ThemeMenu({ settingsPath }: { settingsPath?: string }) {
  const { mode, setMode } = useTheme()
  const Icon = modeIcons[mode]
  return (
    <DropdownMenu>
      <Tooltip content="Giao diện" side="bottom">
        <DropdownMenuTrigger asChild>
          <Button variant="ghost" size="icon" aria-label={`Giao diện: ${themeModeLabels[mode]}`}>
            <Icon aria-hidden className="size-5" />
          </Button>
        </DropdownMenuTrigger>
      </Tooltip>
      <DropdownMenuContent>
        <DropdownMenuLabel>Giao diện</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={mode} onValueChange={(value) => isThemeMode(value) && setMode(value)}>
          {THEME_MODES.map((option) => {
            const OptionIcon = modeIcons[option]
            return (
              <DropdownMenuRadioItem key={option} value={option}>
                <OptionIcon aria-hidden className="text-muted-foreground" />
                {themeModeLabels[option]}
              </DropdownMenuRadioItem>
            )
          })}
        </DropdownMenuRadioGroup>
        {settingsPath && (
          <>
            <DropdownMenuSeparator />
            <DropdownMenuItem asChild>
              <Link to={settingsPath}>
                <SlidersHorizontal aria-hidden />
                Tùy chỉnh giao diện
              </Link>
            </DropdownMenuItem>
          </>
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
