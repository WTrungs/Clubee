import { motion } from 'motion/react'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { activities, type LandingActivity } from './landingContent'

const cornerTab = cn(
  'absolute -bottom-px -left-px isolate rounded-tr-xl bg-background pt-2.5 pr-3.5 pl-px text-sm font-bold text-primary',
  'before:absolute before:-top-3 before:left-0 before:-z-10 before:size-3 before:rounded-bl-lg before:shadow-[-4px_4px_0_4px_var(--background)]',
  'after:absolute after:-right-3 after:bottom-0 after:-z-10 after:size-3 after:rounded-bl-lg after:shadow-[-4px_4px_0_4px_var(--background)]',
)

function ActivityFigure({ activity }: { activity: LandingActivity }) {
  const { wide, image } = activity
  return (
    <figure className="group">
      <div className="relative">
        <div className="overflow-hidden rounded-2xl">
          <img
            src={image.large}
            srcSet={wide ? `${image.small} 640w, ${image.large} 1200w` : `${image.small} 440w, ${image.large} 880w`}
            sizes={
              wide
                ? '(min-width: 1152px) 568px, (min-width: 1024px) 50vw, 100vw'
                : '(min-width: 1152px) 276px, (min-width: 1024px) 25vw, 50vw'
            }
            width={wide ? 1200 : 880}
            height={wide ? 750 : 1100}
            alt={image.alt}
            loading="lazy"
            decoding="async"
            className={cn(
              'w-full bg-muted object-cover transition-transform duration-200 ease-out group-hover:scale-[1.03] lg:aspect-auto lg:h-88',
              wide ? 'aspect-[16/10]' : 'aspect-[4/5]',
            )}
          />
        </div>
        <p className={cornerTab}>{activity.club}</p>
      </div>
      <figcaption className="mt-2">
        <h3 className="text-lg leading-snug font-bold tracking-tight text-balance">{activity.title}</h3>
        <p className="mt-1 text-sm text-pretty text-muted-foreground sm:text-base">{activity.text}</p>
      </figcaption>
    </figure>
  )
}

export function ActivityGallery() {
  return (
    <motion.ul
      variants={listVariants}
      initial="initial"
      whileInView="animate"
      viewport={{ once: true, amount: 0.1 }}
      className="mt-10 grid grid-flow-dense grid-cols-2 gap-x-4 gap-y-8 lg:grid-cols-4 lg:gap-y-10"
    >
      {activities.map((activity) => (
        <motion.li key={activity.title} variants={itemVariants} className={cn('min-w-0', activity.wide && 'col-span-2')}>
          <ActivityFigure activity={activity} />
        </motion.li>
      ))}
    </motion.ul>
  )
}
