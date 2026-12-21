import { motion } from 'motion/react'
import { ArrowRight } from 'lucide-react'
import { lazy, Suspense, useCallback, useState } from 'react'
import { Link } from 'react-router'
import { itemVariants, listVariants } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { LogoMark } from '@/shared/ui/Logo'
import { ThemeMenu } from '../ThemeMenu'
import { HiveFallback } from './HiveFallback'
import { SceneBoundary } from './SceneBoundary'
import { audiences, features, moreModules, steps, type LandingItem } from './landingContent'
import { supportsWebGL } from './supportsWebGL'

const HiveScene = lazy(() => import('./HiveScene'))

function HiveStage() {
  const [failed, setFailed] = useState(() => !supportsWebGL())
  const fail = useCallback(() => setFailed(true), [])
  const fallback = <HiveFallback />
  return (
    <div className="mx-auto aspect-square w-full max-w-lg">
      {failed ? (
        fallback
      ) : (
        <SceneBoundary fallback={fallback}>
          <Suspense fallback={fallback}>
            <HiveScene onFail={fail} />
          </Suspense>
        </SceneBoundary>
      )}
    </div>
  )
}

function Wordmark() {
  return (
    <span className="text-lg font-extrabold tracking-tight">
      Club<span className="text-primary">ee</span>
    </span>
  )
}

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
      <span className="inline-flex size-11 items-center justify-center rounded-xl bg-primary-soft text-on-primary-soft">
        <Icon aria-hidden className="size-5" />
      </span>
      <h3 className="mt-4 text-lg font-bold tracking-tight">{item.title}</h3>
      <p className="mt-1.5 text-base text-muted-foreground">{item.text}</p>
    </Card>
  )
}

export function LandingPage() {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="shell-surface sticky top-0 z-30 border-b bg-background">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between gap-2 px-4 sm:px-6">
          <Link to="/" className="inline-flex min-w-0 items-center gap-2.5" aria-label="Clubee: trang chủ">
            <LogoMark />
            <span className="hidden sm:inline">
              <Wordmark />
            </span>
          </Link>
          <nav aria-label="Tài khoản" className="flex shrink-0 items-center gap-1.5">
            <ThemeMenu />
            <Button asChild variant="outline" size="sm">
              <Link to="/login">Đăng nhập</Link>
            </Button>
            <Button asChild size="sm">
              <Link to="/register">Đăng ký</Link>
            </Button>
          </nav>
        </div>
      </header>

      <main className="flex-1">
        <section aria-labelledby="landing-title" className="overflow-hidden">
          <div className="mx-auto grid w-full max-w-6xl grid-cols-1 items-center gap-6 px-4 pt-10 pb-12 sm:px-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] lg:gap-10 lg:py-20">
            <motion.div variants={listVariants} initial="initial" animate="animate">
              <motion.p variants={itemVariants} className="text-sm font-bold tracking-wide text-primary uppercase">
                Quản lý CLB, đội, nhóm
              </motion.p>
              <motion.h1
                variants={itemVariants}
                id="landing-title"
                className="mt-3 text-4xl leading-[1.1] font-extrabold tracking-tight text-balance sm:text-5xl lg:text-6xl"
              >
                Mọi hoạt động của CLB, gọn trong một tổ ong
              </motion.h1>
              <motion.p variants={itemVariants} className="mt-5 max-w-xl text-lg text-muted-foreground">
                Clubee gom thành viên, sự kiện, điểm danh, công việc và quỹ vào một chỗ. Ai trong CLB cũng thấy đúng phần việc của mình.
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

        <section aria-labelledby="landing-features" className="border-y bg-card">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading
              id="landing-features"
              eyebrow="Tính năng"
              title="Mỗi ô trong tổ ong là một việc của CLB"
              text="Sáu mảng việc chính, mở ra đúng phần mỗi người được phép xem và làm."
            />
            <ul className="mt-10 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {features.map((item) => (
                <li key={item.title}>
                  <IconCard item={item} />
                </li>
              ))}
            </ul>
            <div className="mt-8 flex flex-wrap items-center gap-2">
              <span className="text-sm font-semibold text-muted-foreground">Và cả:</span>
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

        <section aria-labelledby="landing-steps">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading id="landing-steps" eyebrow="Bắt đầu" title="Ba bước để CLB chạy trên Clubee" />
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

        <section aria-labelledby="landing-audiences" className="border-t bg-card">
          <div className="mx-auto w-full max-w-6xl px-4 py-16 sm:px-6 lg:py-24">
            <SectionHeading id="landing-audiences" eyebrow="Dành cho ai" title="Mỗi người một góc nhìn" />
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
                Đưa CLB của bạn vào tổ ong
              </h2>
              <p className="mt-3 max-w-xl text-base opacity-90 sm:text-lg">Tạo tài khoản, lập CLB và mời thành viên chỉ trong vài phút.</p>
              <div className="mt-8 flex flex-col gap-3 sm:flex-row">
                <Button asChild size="lg">
                  <Link to="/register">
                    Tạo tài khoản
                    <ArrowRight aria-hidden />
                  </Link>
                </Button>
                <Button asChild size="lg" variant="outline" className="border-brand-foreground/40 bg-transparent text-brand-foreground hover:bg-brand-foreground/10">
                  <Link to="/login">Tôi đã có tài khoản</Link>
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
              <span className="block text-sm text-muted-foreground">Hệ thống quản lý CLB, đội, nhóm</span>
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
