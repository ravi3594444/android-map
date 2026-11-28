/**
 * Central locked configuration for the Quick Map 3D WebGL Meadow Hero Scene.
 * All mesh colors, bright soft meadow greens, camera framing, cloud clusters,
 * ultra-dense 7-blade grass tufts, breeze physics, and lighting are defined here.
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
    zenithColor: "#1B86F8",
    midSkyColor: "#4FB4FF",
    horizonColor: "#BDE8FF",
    sunGlowColor: "#FFF8DB",
  },
  sun: {
    viewportX: 0.66,
    desktopY: 5.95,
    mobileY: 5.65,
    z: -13.5,
    coreRadius: 1.34,
    innerHaloRadius: 2.25,
    outerHaloRadius: 3.7,
    coreColor: "#FFFDF0",
    emissiveColor: "#FFECAA",
    haloColor: "#FFF3C4",
  },
  lighting: {
    sunLightColor: "#FFF9E6",
    sunLightIntensity: 2.4,
    sunLightPosition: [11, 13, 8] as [number, number, number],
    hemiSkyColor: "#CBEAFF",
    hemiGroundColor: "#58DC6A",
    hemiIntensity: 1.35,
    exposure: 1.07,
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
    topSunlitColor: "#FFFFFF",
    warmTintColor: "#FFFDF7",
    undersideShadowColor: "#DCF0FF",
    instances: [
      {
        id: "cloud-hero-left",
        startViewportX: -0.68,
        y: 5.05,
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
        y: 3.65,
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
        y: 6.0,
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
        y: 2.95,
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
    /** Bright, soft, sunlit pastel-meadow greens */
    crestBaseColor: "#63E471",
    midSlopeColor: "#46CF63",
    deepForegroundColor: "#30BC58",
    /** Exact hex matching the top of the bright soft-green CTA band below the canvas */
    seamlessBottomBlendColor: "#2EB957",
  },
  grass: {
    /** 7 overlapping fine blades per instanced tuft => ~92,000 blades desktop / ~55,000 mobile */
    bladesPerTuft: 7,
    desktopMainTuftCount: 11000,
    mobileMainTuftCount: 6500,
    /** Extra-dense crest tufts right along the hill ridge for a zero-gap skyline */
    desktopCrestTuftCount: 2200,
    mobileCrestTuftCount: 1400,
    /** Interlocking soft meadow blade width & clump spread eliminate visible ground gaps */
    bladeBaseWidth: 0.044,
    tuftSpreadRadius: 0.19,
    bladeMinHeight: 0.36,
    bladeMaxHeight: 0.62,
    /** Bright, soft sunlit spring meadow green palette (root -> tip) */
    rootPalette: ["#34BE56", "#3EC85C", "#48D263", "#52DC6A"],
    tipPalette: ["#8CF476", "#A4FA84", "#7CEC6E", "#B6FD90", "#76E872"],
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
 * Shared analytical 3D rolling hill height function used by the 3D terrain mesh
 * and all instanced 3D grass tuft roots.
 */
export function getHillHeight(x: number, z: number): number {
  const gentleRoll =
    0.38 +
    0.25 * Math.cos(x * 0.21 + 0.36) -
    0.1 * Math.sin(x * 0.13 - 0.38) -
    0.0026 * x * x;

  const dz = z - 0.35;
  const zCrown = -0.044 * dz * dz + 0.052 * z;
  const microUndulation = 0.045 * Math.sin(x * 0.52 + z * 0.44);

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
