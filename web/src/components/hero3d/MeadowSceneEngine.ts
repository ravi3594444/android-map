import * as THREE from "three";
import {
  HERO_SCENE_CONFIG,
  getHillHeight,
  getHillNormal,
  type CloudInstanceConfig,
} from "./heroSceneConfig";

/** Deterministic PRNG so grass & scene layout remain consistent across loads */
function createSeededRandom(seed: number) {
  let state = seed >>> 0;
  return () => {
    state = (state * 1664525 + 1013904223) >>> 0;
    return state / 0xffffffff;
  };
}

/**
 * Builds a single lightweight 3D grass tuft containing `bladesPerTuft` fine,
 * closely packed tapered grass blades fanned organically from anchored roots at y = 0.
 * Rendering thousands of 5-blade tufts via ONE InstancedMesh produces 20,000–35,000
 * individual fine 3D grass blades at locked 60fps with zero flat gaps!
 */
function createFineGrassTuftGeometry(
  bladesPerTuft: number,
  baseWidth: number,
  spreadRadius: number,
  segments = 4
): THREE.BufferGeometry {
  const rand = createSeededRandom(918273);
  const positions: number[] = [];
  const normals: number[] = [];
  const uvs: number[] = [];
  const indices: number[] = [];

  let vertexOffset = 0;

  for (let b = 0; b < bladesPerTuft; b++) {
    const angle = (b / bladesPerTuft) * Math.PI * 2 + (rand() - 0.5) * 0.65;
    const dist = b === 0 ? 0.0 : (0.42 + rand() * 0.58) * spreadRadius;
    const ox = Math.cos(angle) * dist;
    const oz = Math.sin(angle) * dist;

    // Slight blade-to-blade orientation, height & lean variation inside each tuft
    const yaw = rand() * Math.PI * 2;
    const cosY = Math.cos(yaw);
    const sinY = Math.sin(yaw);
    const heightScale = 0.78 + rand() * 0.34;
    const widthScale = 0.85 + rand() * 0.3;
    const archAmount = 0.08 + rand() * 0.09;
    const fanLeanX = Math.cos(angle) * (0.04 + rand() * 0.05);
    const fanLeanZ = Math.sin(angle) * (0.04 + rand() * 0.05);

    const rowStart = vertexOffset;

    for (let i = 0; i <= segments; i++) {
      const t = i / segments;
      const h = t * heightScale;
      const halfW = baseWidth * widthScale * 0.5 * Math.pow(1 - t, 0.82);
      const arch = t * t * archAmount;

      if (i < segments) {
        // Left edge & right edge (ultra-light 2 vertices per row for 35k+ silky blades at 60fps)
        const lx = -halfW;
        const rx = halfW;

        const wlX = ox + lx * cosY - arch * sinY + fanLeanX * t;
        const wlZ = oz + lx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wlX, h, wlZ);
        normals.push(-sinY * 0.45, 0.52, cosY * 0.72);
        uvs.push(0, t);

        const wrX = ox + rx * cosY - arch * sinY + fanLeanX * t;
        const wrZ = oz + rx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wrX, h, wrZ);
        normals.push(-sinY * 0.45, 0.52, cosY * 0.72);
        uvs.push(1, t);

        vertexOffset += 2;
      } else {
        // Fine pointed tip
        const tipX = ox - arch * sinY + fanLeanX;
        const tipZ = oz + arch * cosY + fanLeanZ;
        positions.push(tipX, h, tipZ);
        normals.push(-sinY * 0.25, 0.75, cosY * 0.62);
        uvs.push(0.5, 1.0);
        vertexOffset += 1;
      }
    }

    for (let i = 0; i < segments; i++) {
      const r0 = rowStart + i * 2;
      if (i < segments - 1) {
        const r1 = rowStart + (i + 1) * 2;
        indices.push(r0, r0 + 1, r1);
        indices.push(r0 + 1, r1 + 1, r1);
      } else {
        const tip = rowStart + segments * 2;
        indices.push(r0, r0 + 1, tip);
      }
    }
  }

  const geometry = new THREE.BufferGeometry();
  geometry.setAttribute("position", new THREE.Float32BufferAttribute(positions, 3));
  geometry.setAttribute("normal", new THREE.Float32BufferAttribute(normals, 3));
  geometry.setAttribute("uv", new THREE.Float32BufferAttribute(uvs, 2));
  geometry.setIndex(indices);
  geometry.computeVertexNormals();
  return geometry;
}

/**
 * Custom GPU-instanced 3D Grass Material:
 * - Bottom roots (uv.y = 0) stay firmly anchored inside the 3D rolling hill
 * - Upper tips bend gracefully in a slow left-to-right rolling summer breeze (10-15 deg, ~3.6s)
 * - Soft lush Blender-style sunlit spring-green shading with translucent backlit tips
 */
function createGrassShaderMaterial(sunDir: THREE.Vector3): THREE.ShaderMaterial {
  const { breeze } = HERO_SCENE_CONFIG.grass;
  const waveSpeed = (Math.PI * 2) / breeze.swayPeriodSeconds;

  return new THREE.ShaderMaterial({
    side: THREE.DoubleSide,
    uniforms: {
      uTime: { value: 0 },
      uSunDir: { value: sunDir.clone().normalize() },
      uWaveSpeed: { value: waveSpeed },
      uBaseLean: { value: breeze.baseLeanRad },
      uMaxTilt: { value: breeze.maxWaveTiltRad },
      uWaveFreqX: { value: breeze.waveFrequencyX },
      uWaveFreqZ: { value: breeze.waveFrequencyZ },
      uSunColor: { value: new THREE.Color("#FFF6CC") },
      uSkyBounce: { value: new THREE.Color("#B0E0FF") },
    },
    vertexShader: /* glsl */ `
      attribute vec3 aRootColor;
      attribute vec3 aTipColor;
      attribute float aSeed;

      uniform float uTime;
      uniform float uWaveSpeed;
      uniform float uBaseLean;
      uniform float uMaxTilt;
      uniform float uWaveFreqX;
      uniform float uWaveFreqZ;

      varying float vHeight;
      varying vec3 vRootColor;
      varying vec3 vTipColor;
      varying vec3 vWorldNormal;
      varying float vWaveCrest;

      void main() {
        vHeight = uv.y;
        vRootColor = aRootColor;
        vTipColor = aTipColor;

        // World-space anchor of this tuft's root on the 3D rolling hill
        vec4 worldRoot = instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0);

        // Slow rolling summer breeze traveling gently from left (-X) to right (+X)
        float phase = uTime * uWaveSpeed - worldRoot.x * uWaveFreqX + worldRoot.z * uWaveFreqZ + aSeed * 1.15;
        float primaryWave = sin(phase);
        float secondaryWave = sin(phase * 0.54 + 1.25) * 0.34;
        float microFlutter = sin(uTime * 2.2 + aSeed * 15.0) * 0.06;

        float breezeSignal = primaryWave * 0.68 + secondaryWave + microFlutter;
        vWaveCrest = breezeSignal * 0.5 + 0.5;

        // Strictly root-anchored bend: y = 0 stays locked, only upper tips curve 10-15 degrees
        float bendFactor = pow(vHeight, 1.85);
        float tiltAngle = (uBaseLean + breezeSignal * uMaxTilt) * bendFactor;

        float cosA = cos(tiltAngle);
        float sinA = sin(tiltAngle);

        vec4 worldPos = instanceMatrix * vec4(position, 1.0);
        vec3 offsetFromRoot = worldPos.xyz - worldRoot.xyz;

        float bentX = offsetFromRoot.x * cosA + offsetFromRoot.y * sinA;
        float bentY = -offsetFromRoot.x * sinA + offsetFromRoot.y * cosA;
        float bentZ = offsetFromRoot.z + sin(phase * 0.72 + aSeed * 2.7) * 0.025 * bendFactor;

        worldPos.xyz = worldRoot.xyz + vec3(bentX, bentY, bentZ);

        mat3 instRot = mat3(instanceMatrix);
        vec3 worldNorm = normalize(instRot * normal);
        worldNorm.x += sinA * 0.55;
        vWorldNormal = normalize(worldNorm);

        gl_Position = projectionMatrix * viewMatrix * worldPos;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uSunDir;
      uniform vec3 uSunColor;
      uniform vec3 uSkyBounce;

      varying float vHeight;
      varying vec3 vRootColor;
      varying vec3 vTipColor;
      varying vec3 vWorldNormal;
      varying float vWaveCrest;

      void main() {
        float grad = smoothstep(0.04, 0.94, vHeight);
        vec3 baseCol = mix(vRootColor, vTipColor, grad);

        vec3 n = normalize(vWorldNormal);
        float ndl = dot(n, uSunDir) * 0.5 + 0.5;
        float softSun = smoothstep(0.1, 0.95, ndl);

        // Soft sunlit shimmer rolling across wave crests
        float tipSun = pow(vHeight, 2.0) * (0.28 + 0.24 * vWaveCrest);
        float rootAO = mix(0.76, 1.05, smoothstep(0.0, 0.42, vHeight));

        vec3 lit = baseCol * rootAO * (0.78 + 0.30 * softSun);
        lit += uSunColor * tipSun * 0.30;
        lit += uSkyBounce * (1.0 - softSun) * 0.04 * vHeight;

        gl_FragColor = vec4(lit, 1.0);
      }
    `,
  });
}

/**
 * Populates a tightly packed 2D jittered-grid InstancedMesh of fine 5-blade 3D grass tufts
 * across the visible hill surface so there are ZERO wide empty gaps or flat ground patches.
 */
function createDenseGrassField(options: {
  tuftCount: number;
  xRange: [number, number];
  zRange: [number, number];
  minHeight: number;
  maxHeight: number;
  seedOffset: number;
  material: THREE.ShaderMaterial;
}): { mesh: THREE.InstancedMesh; geometry: THREE.BufferGeometry } {
  const { tuftCount, xRange, zRange, minHeight, maxHeight, seedOffset, material } = options;
  const rand = createSeededRandom(seedOffset);
  const geometry = createFineGrassTuftGeometry(
    HERO_SCENE_CONFIG.grass.bladesPerTuft,
    HERO_SCENE_CONFIG.grass.bladeBaseWidth,
    HERO_SCENE_CONFIG.grass.tuftSpreadRadius,
    4
  );

  // Stratified 2D grid dimensions matching the aspect ratio of the hill patch
  const spanX = xRange[1] - xRange[0];
  const spanZ = zRange[1] - zRange[0];
  const cols = Math.round(Math.sqrt((tuftCount * spanX) / spanZ));
  const rows = Math.max(1, Math.floor(tuftCount / cols));
  const actualCount = cols * rows;

  const rootColors = new Float32Array(actualCount * 3);
  const tipColors = new Float32Array(actualCount * 3);
  const seeds = new Float32Array(actualCount);

  const rootPalette = HERO_SCENE_CONFIG.grass.rootPalette.map((hex) => new THREE.Color(hex));
  const tipPalette = HERO_SCENE_CONFIG.grass.tipPalette.map((hex) => new THREE.Color(hex));

  const mesh = new THREE.InstancedMesh(geometry, material, actualCount);
  mesh.frustumCulled = false;

  const dummy = new THREE.Object3D();
  const up = new THREE.Vector3(0, 1, 0);
  const hillNorm = new THREE.Vector3();
  const alignQuat = new THREE.Quaternion();
  const yawQuat = new THREE.Quaternion();
  const tmpColor = new THREE.Color();

  const cellW = spanX / cols;
  const cellD = spanZ / rows;

  let idx = 0;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      // Jittered grid cell guarantees completely uniform, lush lawn density with zero bare spots
      const x = xRange[0] + (c + 0.1 + rand() * 0.8) * cellW;
      const z = zRange[0] + (r + 0.1 + rand() * 0.8) * cellD;
      const y = getHillHeight(x, z) - 0.025;

      const [nx, ny, nz] = getHillNormal(x, z);
      hillNorm.set(nx, ny, nz).lerp(up, 0.55).normalize();
      alignQuat.setFromUnitVectors(up, hillNorm);
      yawQuat.setFromAxisAngle(up, rand() * Math.PI * 2);

      dummy.position.set(x, y, z);
      dummy.quaternion.copy(alignQuat).multiply(yawQuat);

      const bladeH = minHeight + Math.pow(rand(), 0.9) * (maxHeight - minHeight);
      const bladeW = 0.88 + rand() * 0.34;
      dummy.scale.set(bladeW, bladeH, bladeW);
      dummy.updateMatrix();
      mesh.setMatrixAt(idx, dummy.matrix);

      // Natural sunlit clover/meadow color patches
      const patch = Math.sin(x * 0.42 + z * 0.52) * 0.5 + 0.5;
      const rCol = rootPalette[Math.floor(rand() * rootPalette.length)];
      const tCol = tipPalette[Math.floor(rand() * tipPalette.length)];

      tmpColor.copy(rCol).offsetHSL((patch - 0.5) * 0.016, 0.02, (rand() - 0.5) * 0.03);
      rootColors[idx * 3] = tmpColor.r;
      rootColors[idx * 3 + 1] = tmpColor.g;
      rootColors[idx * 3 + 2] = tmpColor.b;

      tmpColor.copy(tCol).offsetHSL((patch - 0.5) * 0.024, 0.03, (rand() - 0.45) * 0.05);
      tipColors[idx * 3] = tmpColor.r;
      tipColors[idx * 3 + 1] = tmpColor.g;
      tipColors[idx * 3 + 2] = tmpColor.b;

      seeds[idx] = rand() * Math.PI * 2;
      idx++;
    }
  }

  geometry.setAttribute("aRootColor", new THREE.InstancedBufferAttribute(rootColors, 3));
  geometry.setAttribute("aTipColor", new THREE.InstancedBufferAttribute(tipColors, 3));
  geometry.setAttribute("aSeed", new THREE.InstancedBufferAttribute(seeds, 1));
  mesh.instanceMatrix.needsUpdate = true;

  return { mesh, geometry };
}

/**
 * Smooth sky-blue gradient sky dome with soft atmospheric sun glow.
 */
function createSkyDome(sunDir: THREE.Vector3) {
  const { sky } = HERO_SCENE_CONFIG;
  const geometry = new THREE.SphereGeometry(56, 36, 24);
  const material = new THREE.ShaderMaterial({
    side: THREE.BackSide,
    depthWrite: false,
    fog: false,
    uniforms: {
      uZenith: { value: new THREE.Color(sky.zenithColor) },
      uMidSky: { value: new THREE.Color(sky.midSkyColor) },
      uHorizon: { value: new THREE.Color(sky.horizonColor) },
      uSunGlow: { value: new THREE.Color(sky.sunGlowColor) },
      uSunDir: { value: sunDir.clone().normalize() },
    },
    vertexShader: /* glsl */ `
      varying vec3 vWorldDir;
      void main() {
        vec4 worldPos = modelMatrix * vec4(position, 1.0);
        vWorldDir = normalize(worldPos.xyz);
        gl_Position = projectionMatrix * viewMatrix * worldPos;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uZenith;
      uniform vec3 uMidSky;
      uniform vec3 uHorizon;
      uniform vec3 uSunGlow;
      uniform vec3 uSunDir;
      varying vec3 vWorldDir;

      void main() {
        vec3 dir = normalize(vWorldDir);
        float h = clamp(dir.y * 1.42 + 0.04, 0.0, 1.0);

        vec3 col = mix(uHorizon, uMidSky, smoothstep(0.0, 0.44, h));
        col = mix(col, uZenith, smoothstep(0.36, 1.0, h));

        float sunCos = max(dot(dir, normalize(uSunDir)), 0.0);
        float broadHalo = pow(sunCos, 6.0) * 0.24;
        float tightHalo = pow(sunCos, 32.0) * 0.32;
        col = mix(col, uSunGlow, clamp(broadHalo + tightHalo, 0.0, 0.6));

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });

  const mesh = new THREE.Mesh(geometry, material);
  return { mesh, geometry, material };
}

/**
 * Warm softly glowing 3D sun sphere + volumetric radial halo shells.
 */
function createSunGroup() {
  const { sun } = HERO_SCENE_CONFIG;
  const group = new THREE.Group();
  const disposables: Array<{ dispose: () => void }> = [];

  const coreGeo = new THREE.SphereGeometry(sun.coreRadius, 32, 24);
  const coreMat = new THREE.MeshBasicMaterial({
    color: new THREE.Color(sun.coreColor),
    fog: false,
  });
  group.add(new THREE.Mesh(coreGeo, coreMat));
  disposables.push(coreGeo, coreMat);

  const createHalo = (radius: number, opacity: number, power: number) => {
    const geo = new THREE.SphereGeometry(radius, 32, 24);
    const mat = new THREE.ShaderMaterial({
      transparent: true,
      depthWrite: false,
      fog: false,
      blending: THREE.AdditiveBlending,
      uniforms: {
        uColor: { value: new THREE.Color(sun.haloColor) },
        uOpacity: { value: opacity },
        uPower: { value: power },
      },
      vertexShader: /* glsl */ `
        varying vec3 vNormal;
        varying vec3 vViewDir;
        void main() {
          vec4 mvPos = modelViewMatrix * vec4(position, 1.0);
          vNormal = normalize(normalMatrix * normal);
          vViewDir = normalize(-mvPos.xyz);
          gl_Position = projectionMatrix * mvPos;
        }
      `,
      fragmentShader: /* glsl */ `
        uniform vec3 uColor;
        uniform float uOpacity;
        uniform float uPower;
        varying vec3 vNormal;
        varying vec3 vViewDir;
        void main() {
          float centerGlow = max(dot(normalize(vNormal), normalize(vViewDir)), 0.0);
          float alpha = pow(centerGlow, uPower) * uOpacity;
          gl_FragColor = vec4(uColor, alpha);
        }
      `,
    });
    disposables.push(geo, mat);
    return new THREE.Mesh(geo, mat);
  };

  group.add(createHalo(sun.innerHaloRadius, 0.5, 2.3));
  group.add(createHalo(sun.outerHaloRadius, 0.24, 3.0));

  return { group, disposables };
}

/**
 * Clean, bright white sculpted 3D cotton/clay cloud shader:
 * Pure bright sunlit white on top & sides, clean airy pastel sky-blue soft shadow
 * strictly along the bottom underside (zero muddy gray, fog disabled for crispness).
 */
function createSculptedCloudMaterial(sunDir: THREE.Vector3): THREE.ShaderMaterial {
  const { clouds } = HERO_SCENE_CONFIG;
  return new THREE.ShaderMaterial({
    fog: false,
    uniforms: {
      uSunDir: { value: sunDir.clone().normalize() },
      uTopColor: { value: new THREE.Color(clouds.topSunlitColor) },
      uWarmColor: { value: new THREE.Color(clouds.warmTintColor) },
      uShadowColor: { value: new THREE.Color(clouds.undersideShadowColor) },
    },
    vertexShader: /* glsl */ `
      varying vec3 vWorldNormal;
      varying vec3 vWorldPos;
      void main() {
        vec4 worldPos = modelMatrix * vec4(position, 1.0);
        vWorldPos = worldPos.xyz;
        vWorldNormal = normalize(mat3(modelMatrix) * normal);
        gl_Position = projectionMatrix * viewMatrix * worldPos;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uSunDir;
      uniform vec3 uTopColor;
      uniform vec3 uWarmColor;
      uniform vec3 uShadowColor;

      varying vec3 vWorldNormal;
      varying vec3 vWorldPos;

      void main() {
        vec3 n = normalize(vWorldNormal);
        vec3 sun = normalize(uSunDir);
        vec3 viewDir = normalize(cameraPosition - vWorldPos);

        float ndl = dot(n, sun) * 0.5 + 0.5;
        float upFactor = n.y * 0.5 + 0.5;

        // Keep top & upper 75% crisp luminous white; confine soft airy sky-tint shadow cleanly underneath
        float lightMix = clamp(upFactor * 0.62 + ndl * 0.38, 0.0, 1.0);
        vec3 col = mix(uShadowColor, uTopColor, smoothstep(0.14, 0.58, lightMix));

        // Gentle warm sunlit glow on upper cloud domes
        float warmCap = smoothstep(0.65, 0.98, ndl) * smoothstep(0.45, 0.9, upFactor);
        col = mix(col, uWarmColor, warmCap * 0.38);

        // Crisp clean white cotton rim highlight
        float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0);
        col = mix(col, vec3(1.0), fresnel * 0.24);

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });
}

/**
 * Builds a plump 3D sculpted cloud from smooth high-segment overlapping sphere clusters.
 */
function createSculptedCloudGroup(
  spec: CloudInstanceConfig,
  sharedSphereGeo: THREE.SphereGeometry,
  cloudMat: THREE.ShaderMaterial
): THREE.Group {
  const group = new THREE.Group();
  for (const puff of spec.puffs) {
    const puffMesh = new THREE.Mesh(sharedSphereGeo, cloudMat);
    puffMesh.position.set(puff.offset[0], puff.offset[1], puff.offset[2]);
    const sx = puff.radius * (puff.scale?.[0] ?? 1);
    const sy = puff.radius * (puff.scale?.[1] ?? 1);
    const sz = puff.radius * (puff.scale?.[2] ?? 1);
    puffMesh.scale.set(sx, sy, sz);
    group.add(puffMesh);
  }
  group.scale.setScalar(spec.scale);
  return group;
}

/**
 * Smooth rolling 3D lush meadow hill mesh with subtle procedural velvety turf grain
 * so the ground beneath the 35,000 grass blades always looks rich, organic, and lush.
 */
function createRollingHillMesh(sunDir: THREE.Vector3) {
  const { hill } = HERO_SCENE_CONFIG;
  const geo = new THREE.PlaneGeometry(hill.width, hill.depth, hill.segmentsX, hill.segmentsZ);
  geo.rotateX(-Math.PI / 2);

  const pos = geo.attributes.position as THREE.BufferAttribute;
  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i);
    const z = pos.getZ(i);
    pos.setY(i, getHillHeight(x, z));
  }
  geo.computeVertexNormals();

  const mat = new THREE.ShaderMaterial({
    uniforms: {
      uSunDir: { value: sunDir.clone().normalize() },
      uCrestColor: { value: new THREE.Color(hill.crestBaseColor) },
      uMidColor: { value: new THREE.Color(hill.midSlopeColor) },
      uDeepColor: { value: new THREE.Color(hill.deepForegroundColor) },
      uDepth: { value: hill.depth },
    },
    vertexShader: /* glsl */ `
      varying vec3 vWorldPos;
      varying vec3 vWorldNormal;
      void main() {
        vec4 wp = modelMatrix * vec4(position, 1.0);
        vWorldPos = wp.xyz;
        vWorldNormal = normalize(mat3(modelMatrix) * normal);
        gl_Position = projectionMatrix * viewMatrix * wp;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uSunDir;
      uniform vec3 uCrestColor;
      uniform vec3 uMidColor;
      uniform vec3 uDeepColor;
      uniform float uDepth;

      varying vec3 vWorldPos;
      varying vec3 vWorldNormal;

      void main() {
        float zNorm = clamp((vWorldPos.z + uDepth * 0.5) / uDepth, 0.0, 1.0);
        vec3 base = zNorm < 0.52
          ? mix(uCrestColor, uMidColor, zNorm / 0.52)
          : mix(uMidColor, uDeepColor, (zNorm - 0.52) / 0.48);

        // Subtle organic lawn patch undulation so ground never looks flat
        float patchVar = sin(vWorldPos.x * 1.4 + vWorldPos.z * 1.8) * 0.5 + 0.5;
        float fineGrain = sin(vWorldPos.x * 14.0) * sin(vWorldPos.z * 14.0) * 0.035;
        base *= (0.94 + patchVar * 0.1 + fineGrain);

        float ndl = dot(normalize(vWorldNormal), normalize(uSunDir)) * 0.5 + 0.5;
        vec3 lit = base * (0.82 + 0.24 * smoothstep(0.15, 0.92, ndl));

        gl_FragColor = vec4(lit, 1.0);
      }
    `,
  });

  const mesh = new THREE.Mesh(geo, mat);
  return { mesh, geo, mat };
}

export interface MeadowEngineHandle {
  dispose: () => void;
}

/**
 * Mounts the single-canvas 60fps 3D WebGL Meadow Scene:
 * Sky gradient dome + glowing 3D sun + 4 crisp white sculpted 3D clouds +
 * rolling 3D emerald hill + 20,000–35,000 densely packed fine 3D grass blades.
 */
export function mountMeadow3DScene(
  container: HTMLElement,
  canvas: HTMLCanvasElement
): MeadowEngineHandle | null {
  let renderer: THREE.WebGLRenderer;

  try {
    renderer = new THREE.WebGLRenderer({
      canvas,
      antialias: true,
      alpha: false,
      powerPreference: "high-performance",
    });
  } catch {
    return null;
  }

  const isMobile = window.innerWidth < 768;
  const maxDpr = isMobile ? 1.5 : 2;
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr));
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = HERO_SCENE_CONFIG.lighting.exposure;
  renderer.outputColorSpace = THREE.SRGBColorSpace;

  const initWidth = Math.max(container.clientWidth, 1);
  const initHeight = Math.max(container.clientHeight, 1);
  const camera = new THREE.PerspectiveCamera(
    isMobile ? HERO_SCENE_CONFIG.camera.mobileFov : HERO_SCENE_CONFIG.camera.desktopFov,
    initWidth / initHeight,
    HERO_SCENE_CONFIG.camera.near,
    HERO_SCENE_CONFIG.camera.far
  );
  camera.position.set(...HERO_SCENE_CONFIG.camera.position);
  camera.lookAt(...HERO_SCENE_CONFIG.camera.lookAt);

  const scene = new THREE.Scene();

  const sunLight = new THREE.DirectionalLight(
    HERO_SCENE_CONFIG.lighting.sunLightColor,
    HERO_SCENE_CONFIG.lighting.sunLightIntensity
  );
  sunLight.position.set(...HERO_SCENE_CONFIG.lighting.sunLightPosition);
  scene.add(sunLight);

  const hemiLight = new THREE.HemisphereLight(
    HERO_SCENE_CONFIG.lighting.hemiSkyColor,
    HERO_SCENE_CONFIG.lighting.hemiGroundColor,
    HERO_SCENE_CONFIG.lighting.hemiIntensity
  );
  scene.add(hemiLight);

  const sunDir = new THREE.Vector3(...HERO_SCENE_CONFIG.lighting.sunLightPosition).normalize();

  // 1. Sky Dome
  const skyDome = createSkyDome(sunDir);
  scene.add(skyDome.mesh);

  // 2. Warm Glowing 3D Sun Sphere
  const sunObj = createSunGroup();
  scene.add(sunObj.group);

  // 3. 4 Crisp White Sculpted 3D Clay/Cotton Clouds
  const sharedCloudSphereGeo = new THREE.SphereGeometry(1, 30, 22);
  const cloudMat = createSculptedCloudMaterial(sunDir);
  const cloudNodes = HERO_SCENE_CONFIG.clouds.instances.map((spec) => {
    const group = createSculptedCloudGroup(spec, sharedCloudSphereGeo, cloudMat);
    group.position.set(0, spec.y, spec.z);
    scene.add(group);
    return { spec, group, wrapHalfWidth: 18 };
  });

  // 4. Rolling 3D Lush Emerald Hill
  const hillObj = createRollingHillMesh(sunDir);
  scene.add(hillObj.mesh);

  // 5. Dense Fine Instanced 3D Grass Carpet (21,000 mobile / 35,000 desktop blades in 1 draw call!)
  const grassMaterial = createGrassShaderMaterial(sunDir);
  const denseGrass = createDenseGrassField({
    tuftCount: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileTuftCount
      : HERO_SCENE_CONFIG.grass.desktopTuftCount,
    xRange: [-11.5, 11.5],
    zRange: [-4.4, 5.6],
    minHeight: HERO_SCENE_CONFIG.grass.bladeMinHeight,
    maxHeight: HERO_SCENE_CONFIG.grass.bladeMaxHeight,
    seedOffset: 104729,
    material: grassMaterial,
  });
  scene.add(denseGrass.mesh);

  const getVisibleHalfWidthAtZ = (worldZ: number) => {
    const dist = Math.abs(camera.position.z - worldZ);
    const vFovRad = THREE.MathUtils.degToRad(camera.fov);
    const halfH = Math.tan(vFovRad * 0.5) * dist;
    return halfH * camera.aspect;
  };

  let cloudsInitialized = false;
  const updateResponsiveFraming = () => {
    const w = Math.max(container.clientWidth, 1);
    const h = Math.max(container.clientHeight, 1);
    const portrait = w < 768;

    camera.fov = portrait
      ? HERO_SCENE_CONFIG.camera.mobileFov
      : HERO_SCENE_CONFIG.camera.desktopFov;
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
    renderer.setSize(w, h, false);

    const sunHalfW = getVisibleHalfWidthAtZ(HERO_SCENE_CONFIG.sun.z);
    const sunX = sunHalfW * HERO_SCENE_CONFIG.sun.viewportX;
    const sunY = portrait ? HERO_SCENE_CONFIG.sun.mobileY : HERO_SCENE_CONFIG.sun.desktopY;
    sunObj.group.position.set(sunX, sunY, HERO_SCENE_CONFIG.sun.z);

    sunDir.copy(sunObj.group.position).normalize();
    skyDome.material.uniforms.uSunDir.value.copy(sunDir);
    cloudMat.uniforms.uSunDir.value.copy(sunDir);
    hillObj.mat.uniforms.uSunDir.value.copy(sunDir);
    grassMaterial.uniforms.uSunDir.value.copy(sunDir);
    sunLight.position.set(sunX * 1.15, sunY * 1.9, 8);

    for (const node of cloudNodes) {
      const halfW = getVisibleHalfWidthAtZ(node.spec.z);
      node.wrapHalfWidth = halfW + 3.8 * node.spec.scale;
      if (!cloudsInitialized) {
        node.group.position.x = halfW * node.spec.startViewportX;
      }
    }
    cloudsInitialized = true;
  };

  updateResponsiveFraming();

  let targetPointerX = 0;
  let targetPointerY = 0;
  let currentPointerX = 0;
  let currentPointerY = 0;

  const onPointerMove = (e: PointerEvent) => {
    if (e.pointerType !== "mouse") return;
    const rect = container.getBoundingClientRect();
    targetPointerX = ((e.clientX - rect.left) / Math.max(rect.width, 1) - 0.5) * 2;
    targetPointerY = ((e.clientY - rect.top) / Math.max(rect.height, 1) - 0.5) * 2;
  };
  const onPointerLeave = () => {
    targetPointerX = 0;
    targetPointerY = 0;
  };
  container.addEventListener("pointermove", onPointerMove, { passive: true });
  container.addEventListener("pointerleave", onPointerLeave, { passive: true });

  const resizeObserver = new ResizeObserver(() => {
    updateResponsiveFraming();
    if (!isAnimating) {
      renderer.render(scene, camera);
    }
  });
  resizeObserver.observe(container);

  const prefersReduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  let isVisible = true;
  let isTabVisible = !document.hidden;
  let isAnimating = false;
  let rafId = 0;
  let elapsed = 0;
  let lastTimestamp = performance.now();

  const renderFrame = (now: number) => {
    const dt = Math.min((now - lastTimestamp) / 1000, 0.05);
    lastTimestamp = now;

    if (!prefersReduced) {
      elapsed += dt;
      grassMaterial.uniforms.uTime.value = elapsed;

      for (const node of cloudNodes) {
        node.group.position.x += node.spec.driftSpeed * dt;
        if (node.group.position.x > node.wrapHalfWidth) {
          node.group.position.x = -node.wrapHalfWidth;
        }
        node.group.position.y =
          node.spec.y + Math.sin(elapsed * 0.42 + node.spec.bobPhase) * node.spec.bobAmplitude;
      }

      const sunPulse = 1 + Math.sin(elapsed * 0.75) * 0.02;
      sunObj.group.scale.setScalar(sunPulse);
    }

    currentPointerX += (targetPointerX - currentPointerX) * 0.05;
    currentPointerY += (targetPointerY - currentPointerY) * 0.05;
    camera.position.set(
      HERO_SCENE_CONFIG.camera.position[0] +
        currentPointerX * HERO_SCENE_CONFIG.camera.pointerParallaxX,
      HERO_SCENE_CONFIG.camera.position[1] -
        currentPointerY * HERO_SCENE_CONFIG.camera.pointerParallaxY,
      HERO_SCENE_CONFIG.camera.position[2]
    );
    camera.lookAt(...HERO_SCENE_CONFIG.camera.lookAt);

    renderer.render(scene, camera);

    if (isAnimating && !prefersReduced) {
      rafId = window.requestAnimationFrame(renderFrame);
    }
  };

  const syncAnimationState = () => {
    const shouldRun = isVisible && isTabVisible && !prefersReduced;
    if (shouldRun && !isAnimating) {
      isAnimating = true;
      lastTimestamp = performance.now();
      rafId = window.requestAnimationFrame(renderFrame);
    } else if (!shouldRun && isAnimating) {
      isAnimating = false;
      window.cancelAnimationFrame(rafId);
    }
  };

  const intersectionObserver = new IntersectionObserver(
    (entries) => {
      isVisible = entries[0]?.isIntersecting ?? true;
      syncAnimationState();
    },
    { threshold: 0.01 }
  );
  intersectionObserver.observe(container);

  const onVisibilityChange = () => {
    isTabVisible = !document.hidden;
    syncAnimationState();
  };
  document.addEventListener("visibilitychange", onVisibilityChange);

  renderFrame(performance.now());
  syncAnimationState();

  return {
    dispose: () => {
      isAnimating = false;
      window.cancelAnimationFrame(rafId);
      intersectionObserver.disconnect();
      resizeObserver.disconnect();
      document.removeEventListener("visibilitychange", onVisibilityChange);
      container.removeEventListener("pointermove", onPointerMove);
      container.removeEventListener("pointerleave", onPointerLeave);

      skyDome.geometry.dispose();
      skyDome.material.dispose();
      sunObj.disposables.forEach((d) => d.dispose());
      sharedCloudSphereGeo.dispose();
      cloudMat.dispose();
      hillObj.geo.dispose();
      hillObj.mat.dispose();
      denseGrass.geometry.dispose();
      grassMaterial.dispose();

      renderer.dispose();
    },
  };
}
