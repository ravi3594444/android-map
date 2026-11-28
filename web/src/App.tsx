import { useEffect, useState } from "react";
import {
  Bluetooth,
  Download,
  GitBranch,
  Globe2,
  Lock,
  Radio,
  ShieldCheck,
  Sparkles,
} from "lucide-react";
import { HeroMeadow } from "./components/HeroMeadow";
import { AppPhoneShowcase } from "./components/AppPhoneShowcase";
import { TestimonialGlobe } from "./components/TestimonialGlobe";
import { QUICK_MAP_TESTIMONIALS } from "./data/testimonials";

// Always resolves directly to the newest GitHub Actions Release APK via Vercel serverless redirect
const LATEST_APK_URL = "/api/download-apk";

interface ReleaseInfo {
  ready: boolean;
  name?: string;
  fileName?: string;
  sizeMb?: string | null;
  publishedAt?: string | null;
  downloadUrl?: string;
  statusMessage?: string;
}

function formatReleaseDate(iso?: string | null): string | null {
  if (!iso) return null;
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
}

function QuickMapRadarEmblem() {
  return (
    <span className="relative grid size-8 place-items-center rounded-full bg-emerald-500/15 ring-1 ring-emerald-500/30">
      <span className="grid size-6 place-items-center rounded-full bg-gradient-to-br from-emerald-400 to-emerald-600 shadow-xs">
        <span className="grid size-3.5 place-items-center rounded-full bg-white">
          <span className="size-2 rounded-full bg-blue-600" />
        </span>
      </span>
    </span>
  );
}

export default function App() {
  const [releaseInfo, setReleaseInfo] = useState<ReleaseInfo | null>(null);

  useEffect(() => {
    let active = true;
    fetch("/api/latest-release")
      .then((res) => (res.ok ? res.json() : null))
      .then((data: ReleaseInfo | null) => {
        if (active && data) setReleaseInfo(data);
      })
      .catch(() => {
        // Fallback quietly when running pure local Vite dev without Vercel functions
      });
    return () => {
      active = false;
    };
  }, []);

  const apkDownloadHref = releaseInfo?.downloadUrl || LATEST_APK_URL;
  const formattedDate = formatReleaseDate(releaseInfo?.publishedAt);
  const liveReleaseLabel = releaseInfo?.ready
    ? [releaseInfo.name || "Latest Build", releaseInfo.sizeMb, formattedDate ? `Updated ${formattedDate}` : null]
        .filter(Boolean)
        .join(" · ")
    : null;

  return (
    <div className="min-h-screen bg-background text-foreground">
      {/* Clean White Floating Pill Navbar */}
      <header className="fixed inset-x-0 top-0 z-50 px-4 pt-3.5 sm:px-6">
        <nav className="mx-auto flex max-w-6xl items-center justify-between rounded-full bg-white/95 px-3.5 py-2 shadow-[0_10px_30px_rgba(15,23,42,0.12)] ring-1 ring-slate-900/5 backdrop-blur-xl sm:px-5">
          <a href="#top" className="flex items-center gap-2.5">
            <QuickMapRadarEmblem />
            <span className="font-manrope text-base font-bold tracking-tight text-slate-950">
              Quick Map
            </span>
          </a>

          <div className="hidden items-center gap-7 font-lato text-sm font-medium text-slate-700 md:flex">
            <a href="#app-preview" className="transition hover:text-emerald-600">
              How It Works
            </a>
            <a href="#capabilities" className="transition hover:text-emerald-600">
              Features
            </a>
            <a href="#community-globe" className="transition hover:text-emerald-600">
              Global Stories
            </a>
            <a href="#download-apk" className="transition hover:text-emerald-600">
              Privacy & APK
            </a>
          </div>

          <a
            href={apkDownloadHref}
            className="inline-flex items-center gap-1.5 rounded-full bg-slate-950 px-4 py-2 font-manrope text-xs font-bold text-white shadow-xs transition hover:bg-emerald-600"
          >
            <Download className="size-3.5" />
            Get APK
          </a>
        </nav>
      </header>

      <main>
        {/* 1. Sunlit Bright-Green Field & Blue Sky Hero with 35% Overlapped Giant Manrope Thin "Stay Connected" */}
        <HeroMeadow apkUrl={apkDownloadHref} releaseLabel={liveReleaseLabel} />

        {/* 2. Interactive iPhone Mockup Walking Through Quick Map Features */}
        <AppPhoneShowcase />

        {/* 3. Architectural Capability Strip */}
        <section id="capabilities" className="border-y border-slate-100 bg-white py-20 sm:py-24">
          <div className="mx-auto max-w-6xl px-6">
            <div className="flex flex-col justify-between gap-6 md:flex-row md:items-end">
              <div className="max-w-xl">
                <p className="font-lato text-xs font-bold uppercase tracking-[0.22em] text-blue-600">
                  Engineered for Reliability
                </p>
                <h2 className="mt-3 font-manrope-thin text-4xl tracking-tight text-slate-950 sm:text-5xl">
                  Built for real life,{" "}
                  <span className="font-cursive font-semibold text-emerald-600">
                    online or off the grid
                  </span>
                </h2>
              </div>
              <p className="max-w-sm font-lato text-sm leading-relaxed text-slate-600">
                Hybrid Wi-Fi + GPS tracking, low-battery cloud checkpoints, and zero-trust privacy work quietly in the background.
              </p>
            </div>

            <div className="mt-12 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
              {[
                {
                  icon: <Radio className="size-5 text-emerald-600" />,
                  title: "Motion-Gated Hybrid GPS",
                  body: "Relaxes to low-power Wi-Fi & cell triangulation when still and unlocks precision GPS only when you move.",
                },
                {
                  icon: <Bluetooth className="size-5 text-blue-600" />,
                  title: "Offline BLE Crowd-Relay",
                  body: "Rotating Bluetooth service beacons and case-disconnect pins locate earbuds and phones without internet.",
                },
                {
                  icon: <Sparkles className="size-5 text-amber-500" />,
                  title: "Gemini AI Trip Co-Pilot",
                  body: "Smart midpoint discovery, live arrival coaching, and shareable trip cards right inside your friend circle.",
                },
                {
                  icon: <Lock className="size-5 text-slate-800" />,
                  title: "Zero-Trust Cloud Sync",
                  body: "Protected by Google Sign-In, strict per-circle rules, and permanent two-tap cloud account deletion.",
                },
              ].map((card) => (
                <div
                  key={card.title}
                  className="rounded-2xl border border-slate-200/80 bg-[#FAFBFD] p-6 transition hover:-translate-y-0.5 hover:border-emerald-300/70 hover:bg-white hover:shadow-lg"
                >
                  <div className="grid size-11 place-items-center rounded-xl bg-white shadow-xs ring-1 ring-slate-200/80">
                    {card.icon}
                  </div>
                  <h3 className="mt-4 font-manrope text-lg font-semibold text-slate-950">
                    {card.title}
                  </h3>
                  <p className="mt-2 font-lato text-sm leading-relaxed text-slate-600">
                    {card.body}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* 4. Interactive 3D Testimonial Globe (Exact cobe v2 Component from User Template) */}
        <div id="community-globe" className="bg-white py-6">
          <TestimonialGlobe
            items={QUICK_MAP_TESTIMONIALS}
            eyebrow="Connected Everywhere"
            heading="Circles staying close across the globe"
            caption="Drag the 3D globe or tap any pin to hear how friends, hikers, and families stay connected with Quick Map."
            autoRotate
            autoplay
            interval={4500}
            size={450}
            action={
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 font-lato text-xs font-bold text-emerald-700">
                <Globe2 className="size-3.5" />
                Live Interactive 3D Globe
              </span>
            }
          />
        </div>

        {/* 5. Automated GitHub Actions APK Download & Privacy Band */}
        <section id="download-apk" className="bg-[#F4F8FD] py-20 sm:py-24">
          <div className="mx-auto max-w-5xl px-6">
            <div className="relative overflow-hidden rounded-[32px] bg-gradient-to-br from-[#0F172A] via-[#132544] to-[#0E3B2C] p-8 text-white shadow-2xl sm:p-12">
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -right-24 -top-24 size-72 rounded-full bg-emerald-400/20 blur-3xl"
              />
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -bottom-24 -left-24 size-72 rounded-full bg-blue-500/20 blur-3xl"
              />

              <div className="relative grid items-center gap-8 md:grid-cols-[1fr_auto]">
                <div>
                  <div className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/10 px-3.5 py-1 font-lato text-xs font-semibold text-emerald-300">
                    <GitBranch className="size-3.5" />
                    Automated GitHub Actions APK Pipeline
                  </div>
                  <h2 className="mt-4 font-manrope-thin text-3xl tracking-tight text-white sm:text-5xl">
                    Ready to stay connected{" "}
                    <span className="font-cursive font-semibold text-emerald-300">today?</span>
                  </h2>
                  <p className="mt-3 max-w-xl font-lato text-sm leading-relaxed text-slate-300 sm:text-base">
                    Every push to <code className="rounded bg-white/10 px-1.5 py-0.5 text-emerald-200">main</code> automatically compiles and publishes a fresh Android APK via GitHub Actions—complete with non-debuggable release signing, encrypted Firebase sync, and full in-app privacy controls.
                  </p>
                </div>

                <div className="flex flex-col gap-3 sm:min-w-[240px]">
                  <a
                    href={apkDownloadHref}
                    className="inline-flex items-center justify-center gap-2 rounded-full bg-emerald-500 px-6 py-3.5 font-manrope text-sm font-bold text-white shadow-lg shadow-emerald-950/40 transition hover:bg-emerald-400"
                  >
                    <Download className="size-4" />
                    {releaseInfo?.ready && releaseInfo.sizeMb
                      ? `Download Latest APK (${releaseInfo.sizeMb})`
                      : "Download Latest APK"}
                  </a>
                  <span className="inline-flex items-center justify-center gap-1.5 text-center font-lato text-xs text-slate-300">
                    <ShieldCheck className="size-3.5 shrink-0 text-emerald-400" />
                    {liveReleaseLabel || "Android 7.0+ · Auto-updated on every push"}
                  </span>
                </div>
              </div>
            </div>
          </div>
        </section>
      </main>

      {/* Clean Minimal Footer */}
      <footer className="border-t border-slate-200/80 bg-white py-10">
        <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-4 px-6 sm:flex-row">
          <div className="flex items-center gap-2.5">
            <QuickMapRadarEmblem />
            <div>
              <p className="font-manrope text-sm font-bold text-slate-950">Quick Map</p>
              <p className="font-lato text-xs text-slate-500">
                Your privacy is our priority. Location is never shared without consent.
              </p>
            </div>
          </div>
          <p className="font-lato text-xs text-slate-400">
            © {new Date().getFullYear()} Quick Map · Built for Android &amp; Vercel
          </p>
        </div>
      </footer>
    </div>
  );
}
