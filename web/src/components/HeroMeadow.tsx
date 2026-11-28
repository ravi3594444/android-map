import * as React from "react";
import { ArrowDown, Download, MapPin } from "lucide-react";
import { HERO_SCENE_CONFIG } from "./hero3d/heroSceneConfig";
import { mountMeadow3DScene } from "./hero3d/MeadowSceneEngine";

interface HeroMeadowProps {
  apkUrl: string;
  releaseLabel?: string | null;
}

export function HeroMeadow({ apkUrl, releaseLabel }: HeroMeadowProps) {
  const stageRef = React.useRef<HTMLDivElement | null>(null);
  const canvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const [webglReady, setWebglReady] = React.useState(true);

  React.useEffect(() => {
    const container = stageRef.current;
    const canvas = canvasRef.current;
    if (!container || !canvas) return;

    const handle = mountMeadow3DScene(container, canvas);
    if (!handle) {
      setWebglReady(false);
      return;
    }

    return () => {
      handle.dispose();
    };
  }, []);

  return (
    <section
      id="top"
      className="relative isolate flex min-h-[100svh] w-full flex-col overflow-hidden"
      style={{
        backgroundColor: HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor,
      }}
    >
      {/* =====================================================================
          TOP 3D WEBGL STAGE (SKY + 3D SUN + 4 CRISP WHITE 3D CLOUDS + DENSE
          LUSH 3D GRASS HILL WITH CLEAR-SKY THIN MANROPE HEADLINES ABOVE RIDGE)
      ===================================================================== */}
      <div
        ref={stageRef}
        className="relative h-[64svh] min-h-[480px] w-full overflow-hidden sm:h-[68svh] sm:min-h-[560px] lg:h-[70svh] lg:min-h-[620px]"
        style={{
          background: webglReady
            ? HERO_SCENE_CONFIG.sky.midSkyColor
            : `linear-gradient(180deg, ${HERO_SCENE_CONFIG.sky.zenithColor} 0%, ${HERO_SCENE_CONFIG.sky.midSkyColor} 54%, ${HERO_SCENE_CONFIG.hill.crestBaseColor} 64%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
        }}
      >
        {/* Real 3D WebGL Scene */}
        <canvas
          ref={canvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-0 h-full w-full block"
        />

        {/* Headlines positioned clearly in the open sky ABOVE the 3D grass ridge
            with a soft atmospheric backdrop + layered text shadow for crisp legibility */}
        <div className="pointer-events-none absolute inset-x-0 bottom-[47%] z-10 mx-auto flex w-full max-w-6xl flex-col items-center px-4 text-center select-none sm:bottom-[48%] sm:px-6 lg:bottom-[48.5%]">
          {/* Subtle soft sky-depth halo behind light headlines so thin strokes stay crisp over bright sky */}
          <div
            aria-hidden="true"
            className="pointer-events-none absolute left-1/2 top-1/2 -z-10 h-[135%] w-[min(92vw,780px)] -translate-x-1/2 -translate-y-1/2 rounded-full opacity-55 blur-3xl"
            style={{
              background:
                "radial-gradient(ellipse at center, rgba(10,64,142,0.44) 0%, rgba(14,82,174,0.2) 52%, rgba(14,82,174,0) 78%)",
            }}
          />

          {/* Small white pill badge */}
          <div className="inline-flex items-center gap-2 rounded-full bg-white px-4 py-1.5 shadow-[0_8px_24px_rgba(12,68,148,0.22)]">
            <span className="size-2 rounded-full bg-emerald-500" />
            <span className="font-lato text-[11px] font-bold uppercase tracking-[0.18em] text-slate-900 sm:text-xs">
              Quick Map for Android
            </span>
          </div>

          {/* Expressive cursive white subheadline */}
          <p
            className="mt-2.5 font-cursive text-[1.65rem] font-semibold leading-tight text-white sm:mt-3 sm:text-3xl lg:text-[2.35rem]"
            style={{
              textShadow:
                "0 2px 10px rgba(8,44,104,0.48), 0 6px 24px rgba(8,44,104,0.34)",
            }}
          >
            with friends, across every horizon
          </p>

          {/* Thin Manrope (weight 200) main headline sitting cleanly in the clear sky above the grass */}
          <h1
            className="font-manrope-thin mt-1 w-full text-[clamp(3.15rem,min(12.2vw,9.4vh),6.4rem)] leading-[0.9] tracking-[-0.04em] text-white sm:mt-1.5"
            style={{
              textShadow:
                "0 2px 12px rgba(8,44,104,0.42), 0 10px 32px rgba(8,44,104,0.32)",
            }}
          >
            <span className="block">Stay</span>
            <span className="block">Connected</span>
          </h1>
        </div>

        {/* Smooth emerald blend at the very bottom edge of the 3D canvas into the foreground CTA section */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-0 bottom-0 z-20 h-20 sm:h-24"
          style={{
            background: `linear-gradient(180deg, rgba(18,143,68,0) 0%, rgba(18,143,68,0.72) 64%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
          }}
        />
      </div>

      {/* =====================================================================
          FOREGROUND EMERALD-GREEN SECTION & MOBILE-FIRST CTA STACK
      ===================================================================== */}
      <div
        className="relative z-30 flex flex-1 flex-col items-center justify-between px-5 pb-8 pt-2 text-center sm:px-6 sm:pb-12 sm:pt-4"
        style={{
          background: `linear-gradient(180deg, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 0%, #0E843D 56%, #0A7033 100%)`,
        }}
      >
        <div className="mx-auto flex w-full max-w-2xl flex-col items-center">
          {/* Concise single punchy line (8 words) */}
          <p className="max-w-lg font-lato text-base font-normal tracking-wide text-white/95 sm:text-lg">
            Live friend radar, offline device tracking, effortless meetups.
          </p>

          {/* Primary & Secondary Pill Buttons */}
          <div className="mt-6 flex w-full max-w-[300px] flex-col items-center gap-3 sm:mt-7 sm:max-w-md">
            <a
              href={apkUrl}
              className="group inline-flex w-full items-center justify-center gap-2.5 rounded-full bg-white px-7 py-4 font-manrope text-[15px] font-bold text-slate-950 shadow-[0_16px_36px_rgba(4,48,22,0.3)] transition hover:-translate-y-0.5 hover:bg-emerald-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white sm:w-auto sm:min-w-[270px]"
            >
              <Download className="size-4 text-emerald-600 transition-transform group-hover:translate-y-0.5" />
              Download Android APK
            </a>

            <a
              href="#app-preview"
              className="inline-flex w-full items-center justify-center gap-2 rounded-full border border-white/45 bg-white/12 px-7 py-3.5 font-lato text-sm font-semibold text-white backdrop-blur-md transition hover:bg-white/22 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white sm:w-auto sm:min-w-[240px]"
            >
              <MapPin className="size-4 text-emerald-200" />
              See How It Works
            </a>
          </div>

          {releaseLabel ? (
            <p className="mt-4 inline-flex items-center gap-2 rounded-full border border-white/25 bg-black/15 px-3.5 py-1 font-lato text-xs font-medium text-emerald-50 backdrop-blur-sm">
              <span className="size-1.5 rounded-full bg-emerald-300" />
              {releaseLabel}
            </p>
          ) : null}
        </div>

        {/* Subtle footer scroll cue */}
        <a
          href="#app-preview"
          aria-label="Scroll to explore"
          className="mt-7 inline-flex items-center gap-1.5 font-lato text-xs font-medium tracking-wider text-emerald-100/85 transition hover:text-white"
        >
          <span>Scroll to explore</span>
          <ArrowDown className="size-3.5 animate-bounce" />
        </a>
      </div>
    </section>
  );
}
