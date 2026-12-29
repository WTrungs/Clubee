import { motion } from 'motion/react'
import { Link } from 'react-router'
import { formatNumber } from '@/shared/format/formatMoney'
import { useMediaQuery } from '@/shared/hooks/useMediaQuery'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Avatar } from '@/shared/ui/Avatar'
import type { EventSummary } from '../model/eventTypes'
import { formatEventTime, seatInfo } from '../viewModel/eventDisplay'
import { DateBlock, EventPlace, EventStatusBadge } from './EventMeta'

function eventPath(event: EventSummary) {
  return `/clubs/${event.clubId}/events/${event.id}`
}

function Registration({ event }: { event: EventSummary }) {
  const seats = seatInfo(event)
  if (!seats.limited) return <span className="text-muted-foreground">{formatNumber(event.confirmedCount)} người</span>
  return (
    <span className="flex flex-col">
      <span className="tabular-nums">
        {formatNumber(event.confirmedCount)}/{formatNumber(event.capacity ?? 0)} chỗ
      </span>
      <span className={seats.full ? 'text-xs text-status-warning' : 'text-xs text-muted-foreground'}>
        {seats.full ? 'Hết chỗ' : `Còn ${seats.remaining}`}
        {event.waitlistCount > 0 && `, ${event.waitlistCount} chờ`}
      </span>
    </span>
  )
}

export function EventListView({ events, animationKey }: { events: EventSummary[]; animationKey: string }) {
  const wide = useMediaQuery('(min-width: 1024px)')

  if (wide) {
    return (
      <div className="mb-5 overflow-hidden rounded-2xl border bg-card shadow-sm">
        <table className="w-full text-sm">
          <thead className="bg-muted/60 text-left text-xs font-semibold text-muted-foreground">
            <tr>
              <th scope="col" className="px-4 py-3">
                Sự kiện
              </th>
              <th scope="col" className="px-4 py-3">
                Thời gian
              </th>
              <th scope="col" className="px-4 py-3">
                Trạng thái
              </th>
              <th scope="col" className="px-4 py-3">
                Đăng ký
              </th>
              <th scope="col" className="px-4 py-3">
                Trưởng BTC
              </th>
            </tr>
          </thead>
          <motion.tbody key={animationKey} variants={listVariants} initial="initial" animate="animate">
            {events.map((event) => (
              <motion.tr key={event.id} variants={itemVariants} className="border-t transition-colors hover:bg-muted/40">
                <td className="max-w-sm px-4 py-3">
                  <Link to={eventPath(event)} className="font-semibold hover:text-primary">
                    {event.name}
                  </Link>
                  <EventPlace event={event} className="flex text-xs text-muted-foreground" />
                </td>
                <td className="px-4 py-3 text-muted-foreground">{formatEventTime(event)}</td>
                <td className="px-4 py-3">
                  <EventStatusBadge status={event.status} />
                </td>
                <td className="px-4 py-3">
                  <Registration event={event} />
                </td>
                <td className="px-4 py-3">
                  {event.lead ? (
                    <span className="inline-flex items-center gap-2">
                      <Avatar name={event.lead.fullName} size="xs" />
                      {event.lead.fullName}
                    </span>
                  ) : (
                    <span className="text-muted-foreground">Chưa có</span>
                  )}
                </td>
              </motion.tr>
            ))}
          </motion.tbody>
        </table>
      </div>
    )
  }

  return (
    <motion.ul key={animationKey} variants={listVariants} initial="initial" animate="animate" className="mb-5 divide-y overflow-hidden rounded-2xl border bg-card shadow-sm">
      {events.map((event) => (
        <motion.li key={event.id} variants={itemVariants}>
          <Link to={eventPath(event)} className="group flex items-center gap-3 p-3 transition-colors hover:bg-muted/40">
            <DateBlock startAt={event.startAt} className="shrink-0 border shadow-none" />
            <span className="flex min-w-0 flex-1 flex-col gap-1">
              <span className="truncate font-semibold group-hover:text-primary">{event.name}</span>
              <span className="truncate text-xs text-muted-foreground">{formatEventTime(event)}</span>
              <span className="flex">
                <EventStatusBadge status={event.status} />
              </span>
            </span>
          </Link>
        </motion.li>
      ))}
    </motion.ul>
  )
}
