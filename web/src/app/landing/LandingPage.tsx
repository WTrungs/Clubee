import { motion } from 'motion/react'
import { ArrowRight } from 'lucide-react'
import { Link } from 'react-router'
import { cn } from '@/shared/lib/cn'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { LogoMark } from '@/shared/ui/Logo'
import { HiveStage } from './HiveStage'
import { LandingHeader } from './LandingHeader'
import { audiences, features, moreModules, steps, type LandingItem } from './landingContent'
import { Wordmark } from './Wordmark'

const sectionAnchor = 'scroll-mt-28 outline-none lg:scroll-mt-16'

function SectionHeading({ id, eyebrow, title, text }: { id: string; eyebrow: string; title: string; text?: string }) {
  return (
    <div className="max-w-2xl">
      <p className="text-sm font-bold tracking-wide text-primary uppercase">{eyebrow}</p>
      <h2 id={id} className="mt-2 text-3xl leading-tight font-extrabold tracking-tight text-balance sm:text-4xl">
        {title}
      </h2>
      {text && <p className="mt-3 text-base text-muted-foreground sm:text-lg">{text}</p>}
    </div>
  )
}

function IconCard({ item }: { item: LandingItem }) {
  const Icon = item.icon
  return (
    <Card className="h-full p-5">
      <div className="flex items-center gap-3">
        <span className="inline-flex size-11 items-center justify-center rounded-xl bg-primary-soft text-on-primary-soft">
          <Icon aria-hidden className="size-5" />
        </span>
        {item.label && <span className="text-sm font-semibold text-muted-foreground">{item.label}</span>}
      </div>
      <h3 className="mt-4 text-lg font-bold tracking-tight text-balance">{item.title}</h3>
      <p className="mt-1.5 text-base text-muted-foreground">{item.text}</p>
    </Card>
  )
}

export function LandingPage() {
  return (
    <div className="flex min-h-dvh flex-col">
      <LandingHeader />

      <main className="flex-1">
        <section id="intro" tabIndex={-1} aria-labelledby="landing-title" className={cn('overflow-hidden', sectionAnchor)}>
          <div className="mx-auto grid w-full max-w-6xl grid-cols-1 items-center gap-6 px-4 pt-10 pb-12 sm:px-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] lg:gap-10 lg:py-20">
            <motion.div variants={listVariants} initial="initial" animate="animate">
              <motion.p variants={itemVariants} className="text-sm font-bold tracking-wide text-primary uppercase">
                Quản lý CLB, đội, nhóm
              </motion.p>
              <motion.h1
                variants={itemVariants}
                id="landing-title"
                className="mt-3 text-4xl leading-[1.1] font-extrabold tracking-tight text-balance sm:text-5xl"
              >
                Mọi hoạt động của CLB trên cùng một nền tảng
              </motion.h1>
              <motion.p variants={itemVariants} className="mt-5 max-w-xl text-lg text-muted-foreground">
                Clubee gom thành viên, sự kiện, điểm danh, công việc và quỹ về một chỗ, để CLB không phải ghép thông tin từ nhóm chat và bảng tính. Nhờ đó, ai mở
                lên cũng thấy ngay phần việc của mình.
              </motion.p>
              <motion.div variants={itemVariants} className="mt-8 flex flex-col gap-3 sm:flex-row">
                <Button asChild size="lg">
                  <Link to="/register">
                    Tạo tài khoản
                    <ArrowRight aria-hidden />
                  </Link>
                </Button>
                <Button asChild size="lg" variant="outline">
                  <Link to="/explore">Xem danh sách CLB</Link>
                </Button>
              </motion.div>
            </motion.div>
            <HiveStage />
          </div>
        </section>

        <section id="features" tabIndex={-1} aria-labelledby="landing-features" className={cn('border-y bg-card', sectionAnchor)}>
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading
              id="landing-features"
              eyebrow="Tính năng"
              title="Từ thành viên tới quỹ, việc nào cũng được theo dõi rõ ràng"
              text="Dữ liệu không phải nhập lại: buổi điểm danh đã chốt hay khoản chi đã ghi sổ sẽ có sẵn trong báo cáo của CLB. Tuy nhiên, mỗi người chỉ thấy phần mà chức vụ của mình cho phép."
            />
            <ul className="mt-10 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {features.map((item) => (
                <li key={item.title}>
                  <IconCard item={item} />
                </li>
              ))}
            </ul>
            <div className="mt-8 flex flex-wrap items-center gap-2">
              <span className="text-sm font-semibold text-muted-foreground">Ngoài ra, Clubee còn có:</span>
              <ul aria-label="Các mảng việc khác" className="flex flex-wrap gap-2">
                {moreModules.map((name) => (
                  <li key={name} className="rounded-full border bg-background px-3 py-1 text-sm font-medium">
                    {name}
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </section>

        <section id="steps" tabIndex={-1} aria-labelledby="landing-steps" className={sectionAnchor}>
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading
              id="landing-steps"
              eyebrow="Cách bắt đầu"
              title="Bắt đầu dùng Clubee cùng CLB của bạn"
              text="Bạn có thể lập CLB mới hoặc vào CLB đang có. Dù chọn cách nào, bạn cũng bắt đầu bằng việc tạo tài khoản."
            />
            <ol className="mt-10 grid grid-cols-1 gap-4 md:grid-cols-3">
              {steps.map((step, index) => (
                <li key={step.title} className="flex gap-4 md:flex-col">
                  <span className="inline-flex size-11 shrink-0 items-center justify-center rounded-xl bg-brand text-lg font-extrabold text-brand-foreground">
                    {index + 1}
                  </span>
                  <span>
                    <span className="block text-lg font-bold tracking-tight">{step.title}</span>
                    <span className="mt-1 block text-base text-muted-foreground">{step.text}</span>
                  </span>
                </li>
              ))}
            </ol>
          </div>
        </section>

        <section id="audiences" tabIndex={-1} aria-labelledby="landing-audiences" className={cn('border-t bg-card', sectionAnchor)}>
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading
              id="landing-audiences"
              eyebrow="Dành cho ai"
              title="Mỗi người mở ra đúng phần của mình"
              text="Quyền xem và làm đi theo chức vụ trong CLB, vì vậy chủ nhiệm, thành viên và khách không thấy cùng một nội dung."
            />
            <ul className="mt-10 grid grid-cols-1 gap-4 md:grid-cols-3">
              {audiences.map((item) => (
                <li key={item.title}>
                  <IconCard item={item} />
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section aria-labelledby="landing-cta">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <div className="rounded-2xl bg-brand [--ring:var(--brand-foreground)] px-6 py-10 text-brand-foreground sm:px-10 sm:py-14">
              <h2 id="landing-cta" className="max-w-2xl text-3xl leading-tight font-extrabold tracking-tight text-balance sm:text-4xl">
                Đưa CLB của bạn lên Clubee
              </h2>
              <p className="mt-3 max-w-xl text-base opacity-90 sm:text-lg">
                Bạn tạo tài khoản, lập CLB rồi gửi liên kết mời cho thành viên. Từ đó, cả CLB làm việc trên cùng một nền tảng.
              </p>
              <div className="mt-8 flex flex-col gap-3 sm:flex-row">
                <Button asChild size="lg">
                  <Link to="/register">
                    Tạo tài khoản
                    <ArrowRight aria-hidden />
                  </Link>
                </Button>
                <Button asChild size="lg" variant="outline" className="border-brand-foreground/40 bg-transparent text-brand-foreground hover:bg-brand-foreground/10">
                  <Link to="/login">Đăng nhập</Link>
                </Button>
              </div>
            </div>
          </div>
        </section>
      </main>

      <footer className="border-t">
        <div className="mx-auto flex w-full max-w-6xl flex-col gap-4 px-4 py-8 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <span className="inline-flex items-center gap-2.5">
            <LogoMark />
            <span>
              <Wordmark />
              <span className="block text-sm text-muted-foreground">Nền tảng quản lý CLB, đội, nhóm</span>
            </span>
          </span>
          <nav aria-label="Liên kết cuối trang" className="flex flex-wrap gap-1">
            <Link to="/explore" className="inline-flex h-11 items-center rounded-lg px-3 text-sm font-semibold text-muted-foreground transition-colors hover:bg-muted hover:text-foreground">
              Danh sách CLB
            </Link>
            <Link to="/login" className="inline-flex h-11 items-center rounded-lg px-3 text-sm font-semibold text-muted-foreground transition-colors hover:bg-muted hover:text-foreground">
              Đăng nhập
            </Link>
            <Link to="/register" className="inline-flex h-11 items-center rounded-lg px-3 text-sm font-semibold text-muted-foreground transition-colors hover:bg-muted hover:text-foreground">
              Đăng ký
            </Link>
          </nav>
        </div>
      </footer>
    </div>
  )
}
