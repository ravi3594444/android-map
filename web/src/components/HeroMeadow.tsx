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
  const skyCanvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const grassCanvasRef = React.useRef<HTMLCanvasElement | null>(null);
  const [webglReady, setWebglReady] = React.useState(true);

  React.useEffect(() => {
    const container = stageRef.current;
    const skyCanvas = skyCanvasRef.current;
    const grassCanvas = grassCanvasRef.current;
    if (!container || !skyCanvas || !grassCanvas) return;

    const handle = mountMeadow3DScene(container, skyCanvas, grassCanvas);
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
          TOP 3D WEBGL STAGE:
          - z-0: Smooth Sky Dome + Glowing 3D Sun + 4 Seamless Blender Clouds
          - z-10: Thin Manrope "Stay Connected" tucked ~25-30% behind the curved grass ridge
          - z-20: Sculpted 3D Soft-Green Hill + 68k-112k Short Velvety 3D Grass Blades
      ===================================================================== */}
      <div
        ref={stageRef}
        className="relative h-[60svh] min-h-[470px] w-full overflow-hidden sm:h-[65svh] sm:min-h-[540px] lg:h-[68svh] lg:min-h-[600px]"
        style={{
          background: webglReady
            ? HERO_SCENE_CONFIG.sky.midSkyColor
            : `linear-gradient(180deg, ${HERO_SCENE_CONFIG.sky.zenithColor} 0%, ${HERO_SCENE_CONFIG.sky.midSkyColor} 58%, ${HERO_SCENE_CONFIG.hill.sunlitCrestColor} 68%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
        }}
      >
        {/* LAYER 0 (z-0): 3D Sky, Sun & Seamless Sculpted White Clouds */}
        <canvas
          ref={skyCanvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-0 h-full w-full block"
        />

        {/* LAYER 1 (z-10): Headlines positioned right along the curved 3D meadow crest
            so ONLY the bottom ~22-28% of "Connected" sits behind the short velvety grass ridge
            while ~75% stays completely clear and crisp in the sky */}
        <div className="pointer-events-none absolute inset-x-0 bottom-[36.5%] z-10 mx-auto flex w-full max-w-6xl flex-col items-center px-4 text-center select-none sm:bottom-[35.5%] sm:px-6 lg:bottom-[34.5%]">
          {/* Subtle atmospheric readability halo behind light text over bright sky */}
          <div
            aria-hidden="true"
            className="pointer-events-none absolute left-1/2 top-[44%] -z-10 h-[120%] w-[min(92vw,780px)] -translate-x-1/2 -translate-y-1/2 rounded-full opacity-45 blur-3xl"
            style={{
              background:
                "radial-gradient(ellipse at center, rgba(16,86,176,0.36) 0%, rgba(22,102,196,0.14) 54%, rgba(22,102,196,0) 78%)",
            }}
          />

          {/* Small white pill badge */}
          <div className="inline-flex items-center gap-2 rounded-full bg-white px-4 py-1.5 shadow-[0_8px_22px_rgba(14,76,162,0.18)]">
            <span className="size-2 rounded-full bg-emerald-500" />
            <span className="font-lato text-[11px] font-bold uppercase tracking-[0.18em] text-slate-900 sm:text-xs">
              Quick Map for Android
            </span>
          </div>

          {/* Expressive cursive white subheadline */}
          <p
            className="mt-2.5 font-cursive text-[1.7rem] font-semibold leading-tight text-white sm:mt-3.5 sm:text-4xl lg:text-[2.6rem]"
            style={{
              textShadow:
                "0 2px 10px rgba(10,56,124,0.42), 0 6px 22px rgba(10,56,124,0.28)",
            }}
          >
            with friends, across every horizon
          </p>

          {/* Thin Manrope (weight 200) main headline — bottom ~25-30% naturally tucked behind the 3D grass crest */}
          <h1
            className="font-manrope-thin mt-1 w-full text-[clamp(3.6rem,min(14.5vw,11.6vh),8.2rem)] leading-[0.88] tracking-[-0.04em] text-white sm:mt-1.5"
            style={{
              textShadow:
                "0 2px 12px rgba(10,56,124,0.36), 0 10px 28px rgba(10,56,124,0.24)",
            }}
          >
            <span className="block">Stay</span>
            <span className="block">Connected</span>
          </h1>
        </div>

        {/* LAYER 2 (z-20): Curved Soft-Green 3D Rolling Hill + Short Velvety 3D Grass Carpet */}
        <canvas
          ref={grassCanvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-20 h-full w-full block"
        />

        {/* Silky multi-stop bottom blend into the soft emerald CTA section (zero hard seam) */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-0 bottom-0 z-30 h-28 sm:h-32"
          style={{
            background: `linear-gradient(180deg, rgba(51,155,84,0) 0%, rgba(51,155,84,0.32) 42%, rgba(51,155,84,0.82) 78%, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 100%)`,
          }}
        />
      </div>

      {/* =====================================================================
          SOFT EMERALD-MEADOW FOREGROUND SECTION & MOBILE-FIRST CTA STACK
      ===================================================================== */}
      <div
        className="relative z-30 flex flex-1 flex-col items-center justify-between px-5 pb-8 pt-1 text-center sm:px-6 sm:pb-12 sm:pt-3"
        style={{
          background: `linear-gradient(180deg, ${HERO_SCENE_CONFIG.hill.seamlessBottomBlendColor} 0%, #2A8A4B 56%, #20753F 100%)`,
        }}
      >
        <div className="mx-auto flex w-full max-w-2xl flex-col items-center">
          {/* Concise single punchy line (8 words) */}
          <p
            className="max-w-lg font-lato text-base font-normal tracking-wide text-white sm:text-lg"
            style={{ textShadow: "0 1px 8px rgba(8,58,26,0.22)" }}
          >
            Live friend radar, offline device tracking, effortless meetups.
          </p>

          {/* Primary & Secondary Pill Buttons */}
          <div className="mt-6 flex w-full max-w-[300px] flex-col items-center gap-3 sm:mt-7 sm:max-w-md">
            <a
              href={apkUrl}
              className="group inline-flex w-full items-center justify-center gap-2.5 rounded-full bg-white px-7 py-4 font-manrope text-[15px] font-bold text-slate-950 shadow-[0_16px_36px_rgba(12,72,34,0.24)] transition hover:-translate-y-0.5 hover:bg-emerald-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white sm:w-auto sm:min-w-[270px]"
            >
              <Download className="size-4 text-emerald-600 transition-transform group-hover:translate-y-0.5" />
              Download Android APK
            </a>

            <a
              href="#app-preview"
              className="inline-flex w-full items-center justify-center gap-2 rounded-full border border-white/55 bg-white/15 px-7 py-3.5 font-lato text-sm font-semibold text-white backdrop-blur-md transition hover:bg-white/25 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white sm:w-auto sm:min-w-[240px]"
            >
              <MapPin className="size-4 text-white" />
              See How It Works
            </a>
          </div>

          {releaseLabel ? (
            <p className="mt-4 inline-flex items-center gap-2 rounded-full border border-white/30 bg-black/15 px-3.5 py-1 font-lato text-xs font-medium text-white backdrop-blur-sm">
              <span className="size-1.5 rounded-full bg-lime-200" />
              {releaseLabel}
            </p>
          ) : null}
        </div>

        {/* Subtle footer scroll cue */}
        <a
          href="#app-preview"
          aria-label="Scroll to explore"
          className="mt-7 inline-flex items-center gap-1.5 font-lato text-xs font-medium tracking-wider text-white/90 transition hover:text-white"
        >
          <span>Scroll to explore</span>
          <ArrowDown className="size-3.5 animate-bounce" />
        </a>
      </div>
    </section>
  );
}
