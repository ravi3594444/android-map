/**
 * Central locked configuration for the Quick Map 3D WebGL Meadow Hero Scene.
 * Tuned for a warm, soft, tactile Blender Cycles aesthetic:
 * - Smooth ellipsoid-normal-blended sculpted 3D clouds (zero sphere seams)
 * - Soft warm natural meadow greens (no harsh neon saturation)
 * - Short, fine, carpet-dense velvety 3D grass hugging a graceful curved 3D hill
 * - Exact ~25-30% depth overlap behind the grass ridge for "Stay Connected"
 */

export interface CloudPuffSpec {
  offset: [number, number, number];
  radius: number;
  scale?: [number, number, number];
}

export interface CloudInstanceConfig {
  id: string;
  startViewportX: number;
  y: number;
  z: number;
  scale: number;
  driftSpeed: number;
  bobAmplitude: number;
  bobPhase: number;
  puffs: CloudPuffSpec[];
}

export const HERO_SCENE_CONFIG = {
  sky: {
    zenithColor: "#248CF5",
    midSkyColor: "#5DBBFF",
    horizonColor: "#CBEBFF",
    sunGlowColor: "#FFF8DC",
  },
  sun: {
    viewportX: 0.66,
    desktopY: 5.75,
    mobileY: 5.55,
    z: -13.5,
    coreRadius: 1.24,
    innerHaloRadius: 2.2,
    outerHaloRadius: 3.7,
    coreColor: "#FFFDF2",
    emissiveColor: "#FFEDB2",
    haloColor: "#FFF4C8",
  },
  lighting: {
    sunLightColor: "#FFF8E4",
    sunLightIntensity: 2.15,
    sunLightPosition: [10, 12, 7] as [number, number, number],
    hemiSkyColor: "#CFEBFF",
    hemiGroundColor: "#3D9A58",
    hemiIntensity: 1.25,
    exposure: 1.0,
  },
  camera: {
    desktopFov: 39,
    mobileFov: 44,
    position: [0, 2.55, 11.4] as [number, number, number],
    lookAt: [0, 1.52, 0] as [number, number, number],
    near: 0.1,
    far: 90,
    pointerParallaxX: 0.22,
    pointerParallaxY: 0.1,
  },
  clouds: {
    /** Soft warm sunlit cream-white top + clean airy sky-blue underside (zero harsh creases) */
    topSunlitColor: "#FFFFFF",
    warmTintColor: "#FFFBF0",
    undersideShadowColor: "#D6EAFF",
    instances: [
      {
        id: "cloud-hero-left",
        startViewportX: -0.7,
        y: 5.2,
        z: -11.8,
        scale: 1.12,
        driftSpeed: 0.12,
        bobAmplitude: 0.05,
        bobPhase: 0.4,
        puffs: [
          { offset: [-1.18, -0.14, 0.04], radius: 0.82, scale: [1.18, 0.84, 0.92] },
          { offset: [-0.38, 0.22, 0.1], radius: 1.06, scale: [1.12, 0.92, 0.95] },
          { offset: [0.48, 0.12, 0.05], radius: 0.94, scale: [1.12, 0.88, 0.92] },
          { offset: [1.22, -0.16, -0.02], radius: 0.78, scale: [1.16, 0.8, 0.88] },
          { offset: [0.04, -0.2, 0.22], radius: 0.88, scale: [1.46, 0.72, 0.86] },
          { offset: [-0.55, -0.18, -0.18], radius: 0.8, scale: [1.15, 0.78, 0.85] },
          { offset: [0.62, -0.16, -0.16], radius: 0.8, scale: [1.14, 0.78, 0.85] },
        ],
      },
      {
        id: "cloud-mid-right",
        startViewportX: 0.64,
        y: 4.15,
        z: -9.4,
        scale: 0.82,
        driftSpeed: 0.16,
        bobAmplitude: 0.04,
        bobPhase: 2.1,
        puffs: [
          { offset: [-1.0, -0.12, 0.0], radius: 0.74, scale: [1.16, 0.82, 0.9] },
          { offset: [-0.22, 0.2, 0.1], radius: 0.96, scale: [1.1, 0.92, 0.92] },
          { offset: [0.54, 0.08, 0.04], radius: 0.84, scale: [1.14, 0.86, 0.9] },
          { offset: [1.14, -0.14, -0.04], radius: 0.68, scale: [1.12, 0.78, 0.86] },
          { offset: [0.06, -0.18, 0.2], radius: 0.78, scale: [1.4, 0.72, 0.84] },
        ],
      },
      {
        id: "cloud-far-center",
        startViewportX: 0.02,
        y: 6.15,
        z: -16.4,
        scale: 1.24,
        driftSpeed: 0.08,
        bobAmplitude: 0.035,
        bobPhase: 4.0,
        puffs: [
          { offset: [-1.28, -0.14, 0.0], radius: 0.84, scale: [1.2, 0.82, 0.88] },
          { offset: [-0.4, 0.24, 0.08], radius: 1.08, scale: [1.12, 0.9, 0.92] },
          { offset: [0.5, 0.16, 0.02], radius: 0.98, scale: [1.14, 0.88, 0.9] },
          { offset: [1.3, -0.12, -0.05], radius: 0.8, scale: [1.18, 0.8, 0.85] },
          { offset: [0.04, -0.2, 0.2], radius: 0.9, scale: [1.48, 0.72, 0.84] },
        ],
      },
      {
        id: "cloud-low-left-horizon",
        startViewportX: -0.98,
        y: 3.15,
        z: -13.6,
        scale: 0.82,
        driftSpeed: 0.11,
        bobAmplitude: 0.035,
        bobPhase: 5.3,
        puffs: [
          { offset: [-0.92, -0.1, 0.0], radius: 0.72, scale: [1.18, 0.82, 0.88] },
          { offset: [-0.12, 0.18, 0.08], radius: 0.92, scale: [1.1, 0.9, 0.92] },
          { offset: [0.66, -0.02, 0.0], radius: 0.78, scale: [1.14, 0.82, 0.88] },
          { offset: [0.0, -0.16, 0.18], radius: 0.74, scale: [1.36, 0.72, 0.84] },
        ],
      },
    ] as CloudInstanceConfig[],
  },
  hill: {
    width: 32,
    depth: 17,
    segmentsX: 112,
    segmentsZ: 64,
    /** Warm, soft, natural Blender meadow greens (no neon glow) */
    sunlitCrestColor: "#7FD068",
    midSlopeColor: "#53B55C",
    shadedForegroundColor: "#339B54",
    /** Exact hex matching the top of the soft emerald CTA band directly beneath the canvas */
    seamlessBottomBlendColor: "#339B54",
  },
  grass: {
    /** 7 fine short blades per instanced tuft => ~112k blades desktop / ~68k blades mobile */
    bladesPerTuft: 7,
    desktopMainTuftCount: 13200,
    mobileMainTuftCount: 7800,
    /** Extra dense velvet crest band right along the curved hill silhouette */
    desktopCrestTuftCount: 2800,
    mobileCrestTuftCount: 1900,
    /** Short, fine, velvety lawn blades that hug the curved 3D hill smoothly */
    bladeBaseWidth: 0.032,
    tuftSpreadRadius: 0.165,
    bladeMinHeight: 0.13,
    bladeMaxHeight: 0.24,
    /** Soft, warm, pastel-natural Blender meadow greens (root -> sunlit tip) */
    rootPalette: ["#3B9E55", "#43A85A", "#4BB05E", "#52B762"],
    tipPalette: ["#84D46E", "#93DE77", "#79CA69", "#A2E482", "#6EC264"],
    /** Gentle randomized summer breeze: subtle varied sinewave motion per cluster */
    breeze: {
      swayPeriodSeconds: 3.8,
      baseLeanRad: 0.055,
      maxWaveTiltRad: 0.145,
      waveFrequencyX: 0.42,
      waveFrequencyZ: 0.28,
      clusterFreqRange: [0.76, 1.26] as [number, number],
      clusterAmpRange: [0.68, 1.28] as [number, number],
      clusterDirectionSpreadRad: 0.48,
    },
  },
} as const;

/**
 * Shared sculptural 3D rolling hill height function.
 * Features a graceful organic arch visible even on narrow portrait phones,
 * peaking gently near the center-left and curving smoothly toward the viewer.
 */
export function getHillHeight(x: number, z: number): number {
  // Graceful rolling meadow dome (clearly curved on both portrait mobile and wide desktop)
  const gentleArch =
    -0.06 +
    0.26 * Math.cos(x * 0.28 + 0.24) -
    0.09 * Math.sin(x * 0.16 - 0.3) -
    0.014 * x * x;

  // Smooth rounded hill crown peaking around z = 0.25 and sloping softly down front & back
  const dz = z - 0.25;
  const zCrown = -0.052 * dz * dz - 0.04 * Math.max(z - 1.2, 0);
  const softRoll = 0.055 * Math.sin(x * 0.45 + z * 0.42);

  return gentleArch + zCrown + softRoll;
}

/**
 * Analytical surface normal of the rolling 3D hill, used to shade BOTH the hill mesh
 * and every instanced grass blade so directional sunlight sculpts real Blender 3D depth.
 */
export function getHillNormal(x: number, z: number): [number, number, number] {
  const eps = 0.05;
  const hL = getHillHeight(x - eps, z);
  const hR = getHillHeight(x + eps, z);
  const hD = getHillHeight(x, z - eps);
  const hU = getHillHeight(x, z + eps);

  const nx = hL - hR;
  const ny = 2 * eps;
  const nz = hD - hU;
  const len = Math.hypot(nx, ny, nz) || 1;
  return [nx / len, ny / len, nz / len];
}
