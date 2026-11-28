import * as React from "react";
import anime from "animejs";
import { ArrowDown, Download, MapPin, Radio } from "lucide-react";

interface HeroMeadowProps {
  apkUrl: string;
  releaseLabel?: string | null;
}

const GRASS_BLADES = Array.from({ length: 34 }, (_, idx) => {
  const pct = (idx / 33) * 100;
  const height = 56 + ((idx * 37) % 68);
  const curve = idx % 2 === 0 ? 14 : -14;
  const hue = idx % 3 === 0 ? "#43DF5E" : idx % 3 === 1 ? "#28C754" : "#68EB69";
  return { id: idx, left: pct, height, curve, hue };
});

const MOTES = Array.from({ length: 14 }, (_, i) => ({
  id: i,
  left: 6 + ((i * 7.1) % 88),
  top: 22 + ((i * 17.3) % 58),
  size: i % 3 === 0 ? 8 : 5,
}));

export function HeroMeadow({ apkUrl, releaseLabel }: HeroMeadowProps) {
  const heroRef = React.useRef<HTMLElement | null>(null);
  const titleLayerRef = React.useRef<HTMLDivElement | null>(null);

  React.useEffect(() => {
    const root = heroRef.current;
    if (!root) return;

    const prefersReduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (prefersReduced) return;

    const animations: anime.AnimeInstance[] = [];

    // 1. Staggered giant "Stay Connected" letter rise from behind the green hills
    animations.push(
      anime({
        targets: root.querySelectorAll(".hero-letter"),
        translateY: ["42%", "0%"],
        opacity: [0, 1],
        easing: "easeOutExpo",
        duration: 1300,
        delay: anime.stagger(38, { start: 120 }),
      })
    );

    // 2. Expressive cursive subtitle & glass CTA gentle glide-in
    animations.push(
      anime({
        targets: root.querySelectorAll(".hero-fade-up"),
        translateY: [24, 0],
        opacity: [0, 1],
        easing: "easeOutCubic",
        duration: 900,
        delay: anime.stagger(120, { start: 520 }),
      })
    );

    // 3. Drifting sunlit clouds across the bright blue sky
    animations.push(
      anime({
        targets: root.querySelectorAll(".cloud-slow"),
        translateX: ["-4%", "5%"],
        duration: 14000,
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );
    animations.push(
      anime({
        targets: root.querySelectorAll(".cloud-fast"),
        translateX: ["4%", "-5%"],
        duration: 10500,
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );

    // 4. Warm pulsing sun halo
    animations.push(
      anime({
        targets: root.querySelectorAll(".sun-glow"),
        scale: [1, 1.12],
        opacity: [0.65, 0.92],
        duration: 4200,
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );

    // 5. Swaying bright green meadow grass blades in organic breeze waves
    animations.push(
      anime({
        targets: root.querySelectorAll(".grass-blade"),
        rotate: (_el: Element, i: number) => (i % 2 === 0 ? [-7, 9] : [8, -7]),
        duration: (_el: Element, i: number) => 2400 + (i % 5) * 340,
        delay: anime.stagger(55),
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );

    // 6. Floating sunlit pollen motes & live friend radar pins
    animations.push(
      anime({
        targets: root.querySelectorAll(".sun-mote"),
        translateY: [0, -28],
        translateX: (_el: Element, i: number) => (i % 2 === 0 ? 12 : -12),
        opacity: [0.2, 0.85, 0.15],
        duration: (_el: Element, i: number) => 3800 + (i % 4) * 700,
        delay: anime.stagger(190),
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );

    animations.push(
      anime({
        targets: root.querySelectorAll(".floating-pin"),
        translateY: [-8, 8],
        duration: 3200,
        delay: anime.stagger(480),
        direction: "alternate",
        loop: true,
        easing: "easeInOutSine",
      })
    );

    // Subtle scroll parallax: title rises slower behind the foreground green hill for extra depth
    const onScroll = () => {
      if (!titleLayerRef.current) return;
      const y = Math.min(window.scrollY, 640);
      titleLayerRef.current.style.transform = `translate3d(0, ${(y * 0.24).toFixed(1)}px, 0)`;
    };
    window.addEventListener("scroll", onScroll, { passive: true });

    return () => {
      animations.forEach((a) => a.pause());
      window.removeEventListener("scroll", onScroll);
    };
  }, []);

  const lineOne = "Stay";
  const lineTwo = "Connected";

  return (
    <section
      ref={heroRef}
      id="top"
      className="relative isolate flex min-h-[100svh] w-full flex-col justify-between overflow-hidden pt-24"
      style={{
        background:
          "linear-gradient(180deg, #1A7BF5 0%, #48A8FF 34%, #8ED2FF 62%, #D7F2FF 82%, #F1FDE8 100%)",
      }}
    >
      {/* LAYER 0 (z-0): Radiant Sun + Soft Sky Clouds */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-0 z-0 overflow-hidden">
        {/* Sun & glowing halo */}
        <div className="sun-glow absolute right-[10%] top-[10%] size-44 rounded-full bg-amber-100/70 blur-3xl sm:size-64" />
        <div className="absolute right-[13%] top-[13%] size-16 rounded-full bg-gradient-to-br from-white via-amber-50 to-amber-200/80 shadow-[0_0_60px_20px_rgba(255,250,210,0.65)] sm:size-22" />

        {/* Fluffy drifting clouds */}
        <svg
          viewBox="0 0 360 120"
          className="cloud-slow absolute left-[-4%] top-[12%] w-64 opacity-85 sm:w-96"
          fill="white"
        >
          <path d="M56 96h236c24 0 42-16 42-36 0-19-16-34-36-36-7-14-23-24-41-24-18 0-34 9-42 23-8-6-19-10-31-10-25 0-46 18-49 42-22 2-39 17-39 36 0 3 2 5 6 5z" fillOpacity="0.88" />
        </svg>
        <svg
          viewBox="0 0 320 100"
          className="cloud-fast absolute right-[18%] top-[20%] w-52 opacity-75 sm:w-80"
          fill="white"
        >
          <path d="M44 84h218c20 0 36-13 36-30 0-16-14-29-31-30-7-13-22-22-39-22-17 0-31 8-39 20-8-5-18-8-28-8-22 0-40 15-43 36-18 2-32 14-32 29 0 3 2 5 6 5z" fillOpacity="0.82" />
        </svg>
        <svg
          viewBox="0 0 280 90"
          className="cloud-slow absolute left-[36%] top-[7%] w-44 opacity-60 sm:w-64"
          fill="white"
        >
          <path d="M36 74h196c18 0 32-12 32-27 0-14-12-25-27-26-7-12-20-19-35-19-15 0-28 7-35 18-7-4-15-7-24-7-19 0-35 13-38 31-15 2-27 12-27 25 0 3 2 5 5 5z" fillOpacity="0.72" />
        </svg>

        {/* Sunlit pollen motes */}
        {MOTES.map((m) => (
          <span
            key={m.id}
            className="sun-mote absolute rounded-full bg-white/80 shadow-[0_0_12px_rgba(255,255,255,0.9)]"
            style={{ left: `${m.left}%`, top: `${m.top}%`, width: m.size, height: m.size }}
          />
        ))}
      </div>

      {/* LAYER 1 (z-[5]): Distant Sunlit Rolling Back Meadow Hill (Behind Giant Letters!) */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-x-0 bottom-[16%] z-[5] h-[34vh] sm:bottom-[15%] sm:h-[38vh]">
        <svg viewBox="0 0 1440 360" preserveAspectRatio="none" className="size-full">
          <defs>
            <linearGradient id="backHillGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#94F26E" />
              <stop offset="55%" stopColor="#58DA59" />
              <stop offset="100%" stopColor="#2FC453" />
            </linearGradient>
          </defs>
          <path
            d="M0 190 C220 75, 480 65, 760 150 C1020 228, 1240 110, 1440 145 L1440 360 L0 360 Z"
            fill="url(#backHillGrad)"
          />
        </svg>
      </div>

      {/* TOP EYEBROW & EXPRESSIVE CURSIVE ACCENT (z-25) */}
      <div className="relative z-[25] mx-auto flex w-full max-w-6xl flex-col items-center px-6 pt-6 text-center sm:pt-10">
        <div className="hero-fade-up inline-flex items-center gap-2 rounded-full border border-white/50 bg-white/25 px-4 py-1.5 text-xs font-semibold tracking-wider text-sky-950 backdrop-blur-md shadow-sm">
          <span className="size-2 rounded-full bg-emerald-500 animate-pulse" />
          <span className="font-lato uppercase tracking-[0.18em]">Quick Map for Android</span>
        </div>

        <p className="hero-fade-up mt-4 font-cursive text-3xl font-semibold text-white drop-shadow-[0_4px_18px_rgba(14,82,165,0.28)] sm:text-5xl">
          with friends, across every horizon
        </p>
      </div>

      {/* LAYER 2 (z-10): GIANT MANROPE THIN "STAY CONNECTED" TITLE — BOTTOM ~35% OVERLAPPED BY FOREGROUND GREEN FIELD */}
      <div
        ref={titleLayerRef}
        className="pointer-events-none relative z-10 mx-auto -mb-[7.2vw] flex w-full max-w-[1520px] flex-col items-center justify-end px-3 pt-2 text-center select-none sm:-mb-[5.2vw] lg:-mb-[4.2vw]"
      >
        <h1 className="font-manrope-thin w-full text-[clamp(3.8rem,14.8vw,13.2rem)] leading-[0.86] tracking-[-0.045em] text-white drop-shadow-[0_14px_38px_rgba(12,74,160,0.20)]">
          <span className="block overflow-visible">
            {lineOne.split("").map((ch, idx) => (
              <span key={`l1-${idx}`} className="hero-letter inline-block">
                {ch}
              </span>
            ))}
          </span>
          <span className="block overflow-visible pb-[0.06em]">
            {lineTwo.split("").map((ch, idx) => (
              <span key={`l2-${idx}`} className="hero-letter inline-block">
                {ch}
              </span>
            ))}
          </span>
        </h1>
      </div>

      {/* LAYER 3 (z-20): FOREGROUND BRIGHT GREEN ROLLING FIELD OVERLAPPING THE LOWER ~35% OF "STAY CONNECTED" */}
      <div className="relative z-20 w-full">
        {/* Sculpted rolling bright-green hill crest overlapping the giant letters */}
        <div aria-hidden="true" className="pointer-events-none relative -mt-6 h-24 w-full sm:-mt-12 sm:h-36 lg:-mt-14 lg:h-44">
          <svg viewBox="0 0 1440 240" preserveAspectRatio="none" className="size-full">
            <defs>
              <linearGradient id="frontHillGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="#65E85B" />
                <stop offset="32%" stopColor="#32CF54" />
                <stop offset="100%" stopColor="#17AE4C" />
              </linearGradient>
            </defs>
            {/* Sun-kissed bright meadow highlight rim */}
            <path
              d="M0 112 C260 22, 540 165, 860 76 C1100 10, 1290 88, 1440 54 L1440 240 L0 240 Z"
              fill="#B6FF85"
              fillOpacity="0.48"
              transform="translate(0,-6)"
            />
            <path
              d="M0 112 C260 22, 540 165, 860 76 C1100 10, 1290 88, 1440 54 L1440 240 L0 240 Z"
              fill="url(#frontHillGrad)"
            />
          </svg>

          {/* Animated anime.js swaying bright-green grass blades along the ridge */}
          <div className="absolute inset-x-0 bottom-0 h-20 overflow-hidden">
            {GRASS_BLADES.map((blade) => (
              <svg
                key={blade.id}
                viewBox="0 0 24 90"
                className="grass-blade absolute bottom-0 origin-bottom"
                style={{
                  left: `${blade.left}%`,
                  width: 18,
                  height: blade.height,
                }}
              >
                <path
                  d={`M12 90 Q ${12 + blade.curve} 44 12 4 Q ${12 + blade.curve * 0.4} 46 16 90 Z`}
                  fill={blade.hue}
                  fillOpacity="0.88"
                />
              </svg>
            ))}
          </div>

          {/* Floating live Quick Map friend pins hovering over the bright green hills */}
          <div className="floating-pin pointer-events-auto hidden md:flex absolute left-[10%] top-[-18%] items-center gap-2 rounded-full border border-white/75 bg-white/92 px-3 py-1.5 shadow-[0_12px_30px_rgba(12,90,46,0.22)] backdrop-blur-md">
            <span className="grid size-7 place-items-center rounded-full bg-emerald-500 text-xs font-bold text-white">
              M
            </span>
            <div className="text-left leading-tight">
              <p className="font-manrope text-xs font-bold text-slate-900">Maya · 2 min away</p>
              <p className="font-lato text-[10px] text-emerald-600">Live GPS + Wi-Fi</p>
            </div>
          </div>

          <div className="floating-pin pointer-events-auto hidden md:flex absolute right-[11%] top-[-26%] items-center gap-2 rounded-full border border-white/75 bg-white/92 px-3 py-1.5 shadow-[0_12px_30px_rgba(12,90,46,0.22)] backdrop-blur-md">
            <span className="grid size-7 place-items-center rounded-full bg-blue-600 text-white">
              <Radio className="size-3.5" />
            </span>
            <div className="text-left leading-tight">
              <p className="font-manrope text-xs font-bold text-slate-900">Buds Pro · Nearby</p>
              <p className="font-lato text-[10px] text-blue-600">Offline BLE Radar</p>
            </div>
          </div>
        </div>

        {/* Rich sunlit bright-green meadow floor containing the crisp Lato subtitle & primary CTAs */}
        <div
          className="relative w-full pb-12 pt-4 sm:pb-16 sm:pt-6"
          style={{
            background: "linear-gradient(180deg, #17AE4C 0%, #129944 62%, #0E843B 100%)",
          }}
        >
          <div className="mx-auto flex max-w-4xl flex-col items-center px-6 text-center">
            <p className="hero-fade-up max-w-2xl font-lato text-base leading-relaxed text-emerald-50/95 sm:text-lg">
              Stay connected with friends on a live 2D/3D spatial radar, locate misplaced phones and earbuds even offline via Bluetooth relay, and find the shortest fair meetup spot in seconds.
            </p>

            <div className="hero-fade-up mt-7 flex flex-wrap items-center justify-center gap-3.5">
              <a
                href={apkUrl}
                className="group inline-flex items-center gap-2.5 rounded-full bg-white px-7 py-3.5 font-manrope text-sm font-bold text-slate-950 shadow-[0_16px_36px_rgba(6,58,28,0.28)] transition hover:-translate-y-0.5 hover:bg-emerald-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white"
              >
                <Download className="size-4 text-emerald-600 transition-transform group-hover:translate-y-0.5" />
                Download Android APK
              </a>
              <a
                href="#app-preview"
                className="inline-flex items-center gap-2 rounded-full border border-white/40 bg-white/14 px-6 py-3.5 font-lato text-sm font-semibold text-white backdrop-blur-md transition hover:bg-white/24 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white"
              >
                <MapPin className="size-4" />
                See How It Works
              </a>
            </div>

            {releaseLabel ? (
              <p className="hero-fade-up mt-3 inline-flex items-center gap-2 rounded-full border border-white/25 bg-black/15 px-3.5 py-1 font-lato text-xs font-medium text-emerald-50 backdrop-blur-sm">
                <span className="size-1.5 rounded-full bg-emerald-300" />
                {releaseLabel}
              </p>
            ) : null}

            <a
              href="#app-preview"
              aria-label="Scroll to interactive app showcase"
              className="mt-9 inline-flex items-center gap-1.5 font-lato text-xs font-medium tracking-wider text-emerald-100/80 transition hover:text-white"
            >
              <span>Scroll to explore</span>
              <ArrowDown className="size-3.5 animate-bounce" />
            </a>
          </div>
        </div>
      </div>
    </section>
  );
}
