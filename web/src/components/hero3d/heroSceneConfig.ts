/**
 * Central locked configuration for the Quick Map 3D WebGL Meadow Hero Scene.
 * All mesh colors, sky palette, camera framing, cloud clusters, hill curvature,
 * instanced grass density, breeze physics, and lighting are defined here so the
 * scene remains visually consistent across desktop, tablet, and mobile viewports.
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
    midSkyColor: "#46AEFF",
    horizonColor: "#B7E4FF",
    sunGlowColor: "#FFF5CE",
    fogColor: "#A8DCFF",
    fogNear: 20,
    fogFar: 52,
  },
  sun: {
    /** Normalized viewport placement (0 = center, +1 = right edge) */
    viewportX: 0.62,
    /** World Y placement in upper right sky */
    desktopY: 5.8,
    mobileY: 5.5,
    /** Depth of the 3D sun sphere */
    z: -13,
    coreRadius: 1.38,
    innerHaloRadius: 2.35,
    outerHaloRadius: 3.9,
    coreColor: "#FFF9DC",
    emissiveColor: "#FFE694",
    haloColor: "#FFEAA7",
  },
  lighting: {
    sunLightColor: "#FFF5D8",
    sunLightIntensity: 2.35,
    sunLightPosition: [11, 13, 8] as [number, number, number],
    hemiSkyColor: "#BBE3FF",
    hemiGroundColor: "#247644",
    hemiIntensity: 1.25,
    rimLightColor: "#D6EEFF",
    rimLightIntensity: 0.55,
    rimLightPosition: [-10, 6, -6] as [number, number, number],
    exposure: 1.06,
  },
  camera: {
    desktopFov: 39,
    mobileFov: 44,
    position: [0, 2.55, 11.4] as [number, number, number],
    lookAt: [0, 1.52, 0] as [number, number, number],
    near: 0.1,
    far: 90,
    /** Subtle interactive parallax limits */
    pointerParallaxX: 0.28,
    pointerParallaxY: 0.14,
  },
  clouds: {
    topSunlitColor: "#FFFFFF",
    warmTintColor: "#FFF7E6",
    undersideShadowColor: "#B4CEE8",
    instances: [
      {
        id: "cloud-hero-left",
        startViewportX: -0.62,
        y: 4.55,
        z: -11.5,
        scale: 1.22,
        driftSpeed: 0.14,
        bobAmplitude: 0.08,
        bobPhase: 0.4,
        puffs: [
          { offset: [-1.25, -0.18, 0.05], radius: 0.84, scale: [1.15, 0.82, 0.9] },
          { offset: [-0.45, 0.22, 0.12], radius: 1.08, scale: [1.1, 0.92, 0.95] },
          { offset: [0.48, 0.12, 0.06], radius: 0.96, scale: [1.12, 0.88, 0.92] },
          { offset: [1.28, -0.22, -0.02], radius: 0.78, scale: [1.15, 0.8, 0.88] },
          { offset: [0.02, -0.26, 0.28], radius: 0.88, scale: [1.45, 0.72, 0.86] },
          { offset: [-0.62, -0.24, -0.22], radius: 0.82, scale: [1.15, 0.78, 0.85] },
          { offset: [0.68, -0.2, -0.2], radius: 0.82, scale: [1.12, 0.78, 0.85] },
        ],
      },
      {
        id: "cloud-mid-right",
        startViewportX: 0.56,
        y: 3.15,
        z: -8.2,
        scale: 0.92,
        driftSpeed: 0.19,
        bobAmplitude: 0.06,
        bobPhase: 2.1,
        puffs: [
          { offset: [-1.05, -0.14, 0.0], radius: 0.74, scale: [1.15, 0.82, 0.9] },
          { offset: [-0.25, 0.22, 0.12], radius: 0.98, scale: [1.08, 0.94, 0.92] },
          { offset: [0.55, 0.08, 0.04], radius: 0.84, scale: [1.12, 0.86, 0.9] },
          { offset: [1.18, -0.18, -0.04], radius: 0.66, scale: [1.1, 0.78, 0.86] },
          { offset: [0.08, -0.22, 0.24], radius: 0.78, scale: [1.4, 0.7, 0.84] },
          { offset: [-0.4, -0.2, -0.2], radius: 0.74, scale: [1.15, 0.76, 0.85] },
        ],
      },
      {
        id: "cloud-far-center",
        startViewportX: 0.06,
        y: 5.55,
        z: -16.5,
        scale: 1.38,
        driftSpeed: 0.09,
        bobAmplitude: 0.05,
        bobPhase: 4.0,
        puffs: [
          { offset: [-1.35, -0.18, 0.0], radius: 0.86, scale: [1.2, 0.8, 0.88] },
          { offset: [-0.45, 0.26, 0.08], radius: 1.12, scale: [1.12, 0.9, 0.92] },
          { offset: [0.52, 0.18, 0.02], radius: 1.02, scale: [1.14, 0.88, 0.9] },
          { offset: [1.38, -0.16, -0.05], radius: 0.82, scale: [1.18, 0.78, 0.85] },
          { offset: [0.05, -0.24, 0.24], radius: 0.92, scale: [1.5, 0.7, 0.82] },
        ],
      },
      {
        id: "cloud-low-left-horizon",
        startViewportX: -0.92,
        y: 2.55,
        z: -13.5,
        scale: 0.88,
        driftSpeed: 0.12,
        bobAmplitude: 0.05,
        bobPhase: 5.3,
        puffs: [
          { offset: [-0.95, -0.12, 0.0], radius: 0.72, scale: [1.18, 0.8, 0.88] },
          { offset: [-0.15, 0.18, 0.1], radius: 0.92, scale: [1.1, 0.9, 0.92] },
          { offset: [0.68, -0.02, 0.0], radius: 0.78, scale: [1.14, 0.82, 0.88] },
          { offset: [0.0, -0.2, 0.2], radius: 0.75, scale: [1.35, 0.7, 0.84] },
        ],
      },
    ] as CloudInstanceConfig[],
  },
  hill: {
    width: 34,
    depth: 18,
    segmentsX: 96,
    segmentsZ: 56,
    crestBaseColor: "#2FB854",
    midSlopeColor: "#1FA14B",
    deepForegroundColor: "#138D43",
    /** Exact hex matching the top of the emerald CTA band directly beneath the canvas */
    seamlessBottomBlendColor: "#129144",
  },
  grass: {
    desktopMainCount: 5400,
    mobileMainCount: 3000,
    /** Instanced 3D ridge blades rendered in the foreground layer overlapping the bottom edge of "Stay Connected" */
    desktopRidgeOverlapCount: 1150,
    mobileRidgeOverlapCount: 680,
    bladeBaseWidth: 0.072,
    bladeMinHeight: 0.44,
    bladeMaxHeight: 0.84,
    ridgeMinHeight: 0.52,
    ridgeMaxHeight: 0.92,
    /** Lush varied greens — deep rooted emerald up to sunlit warm spring-green tips */
    rootPalette: ["#0F6D34", "#127A3A", "#15843E", "#198E42"],
    tipPalette: ["#5CE055", "#72EC5D", "#4CD454", "#8BF266", "#3EC957"],
    /** Subtle summer breeze: 10-15° tilt, ~3.6s wave cycle rolling left to right */
    breeze: {
      swayPeriodSeconds: 3.6,
      /** Base downwind lean (~4 deg) + dynamic wave (+/- 9 deg) => natural 10-15 deg swaying arcs */
      baseLeanRad: 0.075,
      maxWaveTiltRad: 0.165,
      waveFrequencyX: 0.36,
      waveFrequencyZ: 0.22,
    },
  },
} as const;

/**
 * Shared analytical 3D rolling hill height function used by:
 * 1) The 3D terrain mesh
 * 2) Main instanced 3D grass roots (firmly anchored on the hill)
 * 3) Foreground ridge-overlap instanced 3D grass roots (pixel-locked to the exact same hill crest)
 */
export function getHillHeight(x: number, z: number): number {
  const gentleRoll =
    0.48 +
    0.26 * Math.cos(x * 0.21 + 0.38) -
    0.11 * Math.sin(x * 0.13 - 0.4) -
    0.0026 * x * x;

  // Rounded rolling crown peaking near z = 0.25 and sloping gracefully forward & back
  const dz = z - 0.25;
  const zCrown = -0.044 * dz * dz + 0.055 * z;
  const microUndulation = 0.06 * Math.sin(x * 0.55 + z * 0.45);

  return gentleRoll + zCrown + microUndulation;
}

/**
 * Analytical surface normal of the rolling hill so grass blades grow naturally out of the terrain.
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
