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
  const bgCanvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const fgCanvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const [webglReady, setWebglReady] = React.useState(true);

  React.useEffect(() => {
    const container = stageRef.current;
    const bgCanvas = bgCanvasRef.current;
    const fgCanvas = fgCanvasRef.current;
    if (!container || !bgCanvas || !fgCanvas) return;

    const handle = mountMeadow3DScene(container, bgCanvas, fgCanvas);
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
          TOP 3D WEBGL STAGE (SKY + 3D SUN + 4 SCULPTED 3D CLOUDS + ROLLING 3D
          HILL + THOUSANDS OF INSTANCED 3D GRASS BLADES WITH LAYERED HEADLINES)
      ===================================================================== */}
      <div
        ref={stageRef}
        className="relative h-[58svh] min-h-[440px] w-full overflow-hidden sm:h-[63svh] sm:min-h-[510px] lg:h-[66svh] lg:min-h-[560px]"
        style={{
          background: webglReady
            ? HERO_SCENE_CONFIG.sky.midSkyColor
            : `linear-gradient(180deg, ${HERO_SCENE_CONFIG.sky.zenithColor} 0%, ${HERO_SCENE_CONFIG.sky.midSkyColor} 54%, ${HERO_SCENE_CONFIG.hill.crestBaseColor} 64%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
        }}
      >
        {/* LAYER 0 (z-0): Real 3D WebGL Background Scene (Sky, Sun, Clouds, Hill, Main Grass) */}
        <canvas
          ref={bgCanvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-0 h-full w-full block"
        />

        {/* LAYER 1 (z-10): Layered Headlines positioned right along the 3D hill ridge */}
        <div className="pointer-events-none absolute inset-x-0 bottom-[42.5%] z-10 mx-auto flex w-full max-w-6xl flex-col items-center px-4 text-center select-none sm:bottom-[43.5%] sm:px-6 lg:bottom-[44%]">
          {/* Small white pill badge */}
          <div className="inline-flex items-center gap-2 rounded-full bg-white px-4 py-1.5 shadow-[0_10px_28px_rgba(14,76,162,0.2)]">
            <span className="size-2 rounded-full bg-emerald-500" />
            <span className="font-lato text-[11px] font-bold uppercase tracking-[0.18em] text-slate-900 sm:text-xs">
              Quick Map for Android
            </span>
          </div>

          {/* Expressive cursive white subheadline */}
          <p className="mt-3 font-cursive text-[1.75rem] font-semibold leading-tight text-white drop-shadow-[0_4px_16px_rgba(12,72,158,0.34)] sm:mt-4 sm:text-4xl lg:text-[2.75rem]">
            with friends, across every horizon
          </p>

          {/* Large bold white headline anchored along the 3D hill crest so swaying 3D grass tips slightly overlap the bottom edge */}
          <h1 className="mt-2 font-manrope text-[clamp(3.15rem,13.2vw,8.75rem)] font-extrabold leading-[0.9] tracking-[-0.035em] text-white drop-shadow-[0_10px_28px_rgba(10,66,142,0.26)] sm:mt-3">
            <span className="block">Stay</span>
            <span className="block">Connected</span>
          </h1>
        </div>

        {/* LAYER 2 (z-20): Synchronized Transparent 3D WebGL Foreground Ridge Grass Overlay
            Renders real swaying 3D grass blade tips slightly in front of the bottom edge of "Stay Connected" */}
        <canvas
          ref={fgCanvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-20 h-full w-full block"
        />

        {/* Smooth emerald blend at the very bottom edge of the 3D canvas into the foreground CTA section */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-0 bottom-0 z-30 h-20 sm:h-24"
          style={{
            background: `linear-gradient(180deg, rgba(18,145,68,0) 0%, rgba(18,145,68,0.72) 64%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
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
          <p className="max-w-xl font-lato text-[15px] leading-relaxed text-white/95 sm:text-lg">
            Stay connected with friends on a live 2D/3D spatial radar, locate misplaced phones and earbuds even offline via Bluetooth relay, and find the shortest fair meetup spot in seconds.
          </p>

          {/* Primary & Secondary Pill Buttons (stacked cleanly on mobile, side-by-side option on wide desktop) */}
          <div className="mt-7 flex w-full max-w-[300px] flex-col items-center gap-3 sm:mt-8 sm:max-w-md">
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
          className="mt-8 inline-flex items-center gap-1.5 font-lato text-xs font-medium tracking-wider text-emerald-100/85 transition hover:text-white"
        >
          <span>Scroll to explore</span>
          <ArrowDown className="size-3.5 animate-bounce" />
        </a>
      </div>
    </section>
  );
}
