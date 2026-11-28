/**
 * Central locked configuration for the Quick Map 3D WebGL Meadow Hero Scene.
 * All mesh colors, sky palette, camera framing, cloud clusters, hill curvature,
 * dense fine instanced grass tufts, breeze physics, and lighting are defined here.
 */

export interface CloudPuffSpec {
  offset: [number, number, number];
  radius: number;
  scale?: [number, number, number];
}

export interface CloudInstanceConfig {
  id: string;
  /** Normalized horizontal starting offset (-1 to +1 of visible width at cloud depth) */
  startViewportX: number;
  /** World Y altitude */
  y: number;
  /** World Z depth (more negative = farther into the sky) */
  z: number;
  /** Uniform scale multiplier */
  scale: number;
  /** Slow left-to-right horizontal drift speed in world units per second */
  driftSpeed: number;
  /** Subtle vertical bob amplitude */
  bobAmplitude: number;
  /** Subtle vertical bob phase offset */
  bobPhase: number;
  /** Sculpted cotton/clay overlapping cluster puffs */
  puffs: CloudPuffSpec[];
}

export const HERO_SCENE_CONFIG = {
  sky: {
    zenithColor: "#147AF0",
    midSkyColor: "#3FA6FF",
    horizonColor: "#AEE0FF",
    sunGlowColor: "#FFF6D6",
    fogColor: "#9FD8FF",
    fogNear: 26,
    fogFar: 64,
  },
  sun: {
    viewportX: 0.66,
    desktopY: 5.95,
    mobileY: 5.65,
    z: -13.5,
    coreRadius: 1.32,
    innerHaloRadius: 2.2,
    outerHaloRadius: 3.6,
    coreColor: "#FFFBEA",
    emissiveColor: "#FFE99E",
    haloColor: "#FFF0B8",
  },
  lighting: {
    sunLightColor: "#FFF7E2",
    sunLightIntensity: 2.35,
    sunLightPosition: [11, 13, 8] as [number, number, number],
    hemiSkyColor: "#C5E7FF",
    hemiGroundColor: "#1F7A40",
    hemiIntensity: 1.3,
    rimLightColor: "#E0F2FF",
    rimLightIntensity: 0.55,
    rimLightPosition: [-10, 6, -6] as [number, number, number],
    exposure: 1.05,
  },
  camera: {
    desktopFov: 39,
    mobileFov: 44,
    position: [0, 2.55, 11.4] as [number, number, number],
    lookAt: [0, 1.52, 0] as [number, number, number],
    near: 0.1,
    far: 90,
    pointerParallaxX: 0.24,
    pointerParallaxY: 0.12,
  },
  clouds: {
    /** Bright clean white on top with crisp airy sky-blue-white soft undersides (never muddy gray) */
    topSunlitColor: "#FFFFFF",
    warmTintColor: "#FFFDF6",
    undersideShadowColor: "#D9ECFF",
    instances: [
      {
        id: "cloud-hero-left",
        startViewportX: -0.68,
        y: 4.95,
        z: -11.5,
        scale: 1.18,
        driftSpeed: 0.14,
        bobAmplitude: 0.06,
        bobPhase: 0.4,
        puffs: [
          { offset: [-1.22, -0.16, 0.05], radius: 0.84, scale: [1.14, 0.84, 0.9] },
          { offset: [-0.42, 0.24, 0.12], radius: 1.08, scale: [1.08, 0.94, 0.94] },
          { offset: [0.46, 0.14, 0.06], radius: 0.95, scale: [1.1, 0.9, 0.92] },
          { offset: [1.24, -0.18, -0.02], radius: 0.78, scale: [1.14, 0.82, 0.88] },
          { offset: [0.02, -0.22, 0.26], radius: 0.88, scale: [1.42, 0.74, 0.86] },
          { offset: [-0.6, -0.2, -0.2], radius: 0.82, scale: [1.14, 0.8, 0.86] },
          { offset: [0.64, -0.18, -0.18], radius: 0.82, scale: [1.12, 0.8, 0.86] },
        ],
      },
      {
        id: "cloud-mid-right",
        startViewportX: 0.62,
        y: 3.55,
        z: -8.6,
        scale: 0.86,
        driftSpeed: 0.18,
        bobAmplitude: 0.05,
        bobPhase: 2.1,
        puffs: [
          { offset: [-1.02, -0.14, 0.0], radius: 0.74, scale: [1.14, 0.84, 0.9] },
          { offset: [-0.24, 0.22, 0.12], radius: 0.96, scale: [1.08, 0.94, 0.92] },
          { offset: [0.54, 0.08, 0.04], radius: 0.84, scale: [1.12, 0.88, 0.9] },
          { offset: [1.16, -0.16, -0.04], radius: 0.66, scale: [1.1, 0.8, 0.86] },
          { offset: [0.06, -0.2, 0.22], radius: 0.78, scale: [1.38, 0.72, 0.84] },
          { offset: [-0.38, -0.18, -0.18], radius: 0.74, scale: [1.14, 0.78, 0.85] },
        ],
      },
      {
        id: "cloud-far-center",
        startViewportX: 0.04,
        y: 5.95,
        z: -16.2,
        scale: 1.28,
        driftSpeed: 0.09,
        bobAmplitude: 0.04,
        bobPhase: 4.0,
        puffs: [
          { offset: [-1.32, -0.16, 0.0], radius: 0.86, scale: [1.18, 0.82, 0.88] },
          { offset: [-0.42, 0.26, 0.08], radius: 1.1, scale: [1.1, 0.92, 0.92] },
          { offset: [0.5, 0.18, 0.02], radius: 1.0, scale: [1.12, 0.9, 0.9] },
          { offset: [1.34, -0.14, -0.05], radius: 0.82, scale: [1.16, 0.8, 0.85] },
          { offset: [0.04, -0.22, 0.22], radius: 0.9, scale: [1.46, 0.72, 0.84] },
        ],
      },
      {
        id: "cloud-low-left-horizon",
        startViewportX: -0.96,
        y: 2.75,
        z: -13.2,
        scale: 0.84,
        driftSpeed: 0.12,
        bobAmplitude: 0.04,
        bobPhase: 5.3,
        puffs: [
          { offset: [-0.94, -0.12, 0.0], radius: 0.72, scale: [1.16, 0.82, 0.88] },
          { offset: [-0.14, 0.18, 0.1], radius: 0.92, scale: [1.1, 0.9, 0.92] },
          { offset: [0.66, -0.02, 0.0], radius: 0.78, scale: [1.14, 0.84, 0.88] },
          { offset: [0.0, -0.18, 0.18], radius: 0.74, scale: [1.34, 0.72, 0.84] },
        ],
      },
    ] as CloudInstanceConfig[],
  },
  hill: {
    width: 32,
    depth: 17,
    segmentsX: 96,
    segmentsZ: 56,
    crestBaseColor: "#2CB852",
    midSlopeColor: "#1D9D49",
    deepForegroundColor: "#128D43",
    /** Exact hex matching the top of the emerald CTA band directly beneath the canvas */
    seamlessBottomBlendColor: "#128F44",
  },
  grass: {
    /** Each GPU instance is a fine 5-blade 3D tuft => 35,000 fine blades on desktop, 21,000 on mobile */
    bladesPerTuft: 5,
    desktopTuftCount: 7000,
    mobileTuftCount: 4200,
    /** Fine, slender blades (3x finer than spikes) for a soft lush lawn aesthetic */
    bladeBaseWidth: 0.026,
    tuftSpreadRadius: 0.11,
    bladeMinHeight: 0.34,
    bladeMaxHeight: 0.58,
    /** Varied lush emerald & sunlit spring greens */
    rootPalette: ["#107437", "#14803D", "#188B42", "#1C9646"],
    tipPalette: ["#5EE056", "#76ED5F", "#4CD553", "#8BF36A", "#42CA56"],
    /** Subtle summer breeze: 10-15 deg tilt, ~3.6s wave cycle rolling left to right */
    breeze: {
      swayPeriodSeconds: 3.6,
      baseLeanRad: 0.075,
      maxWaveTiltRad: 0.16,
      waveFrequencyX: 0.38,
      waveFrequencyZ: 0.24,
    },
  },
} as const;

/**
 * Shared analytical 3D rolling hill height function used by both the 3D terrain mesh
 * and all instanced 3D grass tuft roots.
 */
export function getHillHeight(x: number, z: number): number {
  const gentleRoll =
    0.34 +
    0.24 * Math.cos(x * 0.21 + 0.36) -
    0.1 * Math.sin(x * 0.13 - 0.38) -
    0.0028 * x * x;

  const dz = z - 0.35;
  const zCrown = -0.046 * dz * dz + 0.052 * z;
  const microUndulation = 0.05 * Math.sin(x * 0.52 + z * 0.44);

  return gentleRoll + zCrown + microUndulation;
}

/**
 * Analytical surface normal of the rolling hill so grass tufts root naturally on the slope.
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
