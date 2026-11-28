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
 * Builds a single tapered, gently arched 3D grass blade with a subtle V-fold
 * cross-section so directional sunlight catches each blade realistically.
 * Root sits strictly at y = 0; tip reaches y = 1.
 */
function createTaperedGrassBladeGeometry(baseWidth: number, segments = 5): THREE.BufferGeometry {
  const positions: number[] = [];
  const normals: number[] = [];
  const uvs: number[] = [];
  const indices: number[] = [];

  for (let i = 0; i <= segments; i++) {
    const t = i / segments;
    // Smooth organic taper to a sharp blade tip at t = 1
    const halfWidth = baseWidth * 0.5 * Math.pow(1 - t, 0.78);
    // Subtle natural forward arch toward the upper tip
    const naturalArchZ = t * t * 0.11;
    // Slight V-fold spine gives true 3D volume to each blade
    const foldZ = halfWidth * 0.24;

    if (i < segments) {
      // Left edge, center spine, right edge (3 vertices per row)
      positions.push(-halfWidth, t, naturalArchZ - foldZ);
      normals.push(-0.32, 0.22, 0.92);
      uvs.push(0, t);

      positions.push(0, t, naturalArchZ + foldZ * 0.45);
      normals.push(0, 0.25, 0.97);
      uvs.push(0.5, t);

      positions.push(halfWidth, t, naturalArchZ - foldZ);
      normals.push(0.32, 0.22, 0.92);
      uvs.push(1, t);
    } else {
      // Single pointed tip vertex
      positions.push(0, 1.0, naturalArchZ);
      normals.push(0, 0.35, 0.94);
      uvs.push(0.5, 1.0);
    }
  }

  for (let i = 0; i < segments; i++) {
    const row = i * 3;
    if (i < segments - 1) {
      const next = (i + 1) * 3;
      // Left strip
      indices.push(row, row + 1, next);
      indices.push(row + 1, next + 1, next);
      // Right strip
      indices.push(row + 1, row + 2, next + 1);
      indices.push(row + 2, next + 2, next + 1);
    } else {
      const tip = segments * 3;
      indices.push(row, row + 1, tip);
      indices.push(row + 1, row + 2, tip);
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
 * - Bottom roots (uv.y = 0) are locked firmly into the 3D rolling hill
 * - Only upper tips bend gracefully (pow(h, 1.85)) in a slow left-to-right rolling
 *   summer breeze (10–15° tilt, ~3.6s wave cycle) with per-blade phase variation
 * - Warm Blender-like sunlit translucency on blade tips + rich emerald root AO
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
      uSunColor: { value: new THREE.Color("#FFF4C7") },
      uSkyBounce: { value: new THREE.Color("#A9DCFF") },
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

        // World-space anchor of this blade's root on the 3D rolling hill
        vec4 worldRoot = instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0);

        // Slow summer breeze wave propagating smoothly from left (-X) to right (+X)
        float phase = uTime * uWaveSpeed - worldRoot.x * uWaveFreqX + worldRoot.z * uWaveFreqZ + aSeed * 1.45;
        float primaryWave = sin(phase);
        float secondaryWave = sin(phase * 0.56 + 1.15) * 0.32;
        float gentleFlutter = sin(uTime * 2.35 + aSeed * 17.0) * 0.07;

        float breezeSignal = primaryWave * 0.68 + secondaryWave + gentleFlutter;
        vWaveCrest = breezeSignal * 0.5 + 0.5;

        // Bend strictly from the anchored root (y = 0 stays fixed; only upper tip bends 10-15 deg)
        float bendFactor = pow(vHeight, 1.85);
        float tiltAngle = (uBaseLean + breezeSignal * uMaxTilt) * bendFactor;

        vec3 localPos = position;
        float cosA = cos(tiltAngle);
        float sinA = sin(tiltAngle);

        // Apply world-X aligned left-to-right wind displacement while preserving blade arc length
        vec4 worldPos = instanceMatrix * vec4(localPos, 1.0);
        vec3 offsetFromRoot = worldPos.xyz - worldRoot.xyz;

        float bentX = offsetFromRoot.x * cosA + offsetFromRoot.y * sinA;
        float bentY = -offsetFromRoot.x * sinA + offsetFromRoot.y * cosA;
        float bentZ = offsetFromRoot.z + sin(phase * 0.72 + aSeed * 3.1) * 0.032 * bendFactor;

        worldPos.xyz = worldRoot.xyz + vec3(bentX, bentY, bentZ);

        // Rotate surface normal gently along with the bend for accurate sunlit shading
        mat3 instRot = mat3(instanceMatrix);
        vec3 worldNorm = normalize(instRot * normal);
        worldNorm.x += sinA * 0.6;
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
        // Rich root-to-tip lush green gradient
        float grad = smoothstep(0.05, 0.96, vHeight);
        vec3 baseCol = mix(vRootColor, vTipColor, grad);

        // Soft Blender-style wrapped directional lighting
        vec3 n = normalize(vWorldNormal);
        float ndl = dot(n, uSunDir) * 0.5 + 0.5;
        float softSun = smoothstep(0.12, 0.95, ndl);

        // Warm translucent sunlight passing through sunlit upper grass tips
        float tipTranslucency = pow(vHeight, 2.2) * (0.32 + 0.24 * vWaveCrest);

        // Subtle ambient occlusion near the soil root so grass feels grounded and lush
        float rootAO = mix(0.66, 1.04, smoothstep(0.0, 0.45, vHeight));

        vec3 lit = baseCol * rootAO * (0.74 + 0.34 * softSun);
        lit += uSunColor * tipTranslucency * 0.34;
        lit += uSkyBounce * (1.0 - softSun) * 0.05 * vHeight;

        gl_FragColor = vec4(lit, 1.0);
      }
    `,
  });
}

/**
 * Populates a GPU InstancedMesh of tapered 3D grass blades anchored onto getHillHeight(x, z).
 */
function createInstancedGrassField(options: {
  count: number;
  xRange: [number, number];
  zRange: [number, number];
  minHeight: number;
  maxHeight: number;
  seedOffset: number;
  material: THREE.ShaderMaterial;
  ridgeBias?: boolean;
}): { mesh: THREE.InstancedMesh; geometry: THREE.BufferGeometry } {
  const { count, xRange, zRange, minHeight, maxHeight, seedOffset, material, ridgeBias } = options;
  const rand = createSeededRandom(seedOffset);
  const geometry = createTaperedGrassBladeGeometry(HERO_SCENE_CONFIG.grass.bladeBaseWidth, 5);

  const rootColors = new Float32Array(count * 3);
  const tipColors = new Float32Array(count * 3);
  const seeds = new Float32Array(count);

  const rootPalette = HERO_SCENE_CONFIG.grass.rootPalette.map((hex) => new THREE.Color(hex));
  const tipPalette = HERO_SCENE_CONFIG.grass.tipPalette.map((hex) => new THREE.Color(hex));

  const mesh = new THREE.InstancedMesh(geometry, material, count);
  mesh.frustumCulled = false;

  const dummy = new THREE.Object3D();
  const up = new THREE.Vector3(0, 1, 0);
  const hillNorm = new THREE.Vector3();
  const alignQuat = new THREE.Quaternion();
  const yawQuat = new THREE.Quaternion();
  const tiltQuat = new THREE.Quaternion();
  const tmpColor = new THREE.Color();

  for (let i = 0; i < count; i++) {
    // Stratified X distribution ensures dense, even coverage with zero bald patches
    const uX = (i + rand()) / count;
    const x = xRange[0] + uX * (xRange[1] - xRange[0]);

    // Optional concentration toward the hill crest for lush overlapping silhouette tips
    let uZ = rand();
    if (ridgeBias) {
      uZ = 0.5 + (uZ - 0.5) * (0.45 + 0.55 * rand());
    }
    const z = zRange[0] + uZ * (zRange[1] - zRange[0]);
    const y = getHillHeight(x, z) - 0.03; // Plant root slightly below hill surface so roots never float

    // Align slightly with hill normal + organic yaw & natural slight tilt
    const [nx, ny, nz] = getHillNormal(x, z);
    hillNorm.set(nx, ny, nz).lerp(up, 0.62).normalize();
    alignQuat.setFromUnitVectors(up, hillNorm);

    yawQuat.setFromAxisAngle(up, rand() * Math.PI * 2);
    tiltQuat.setFromAxisAngle(
      new THREE.Vector3(1, 0, 0),
      (rand() - 0.5) * 0.24
    );

    dummy.position.set(x, y, z);
    dummy.quaternion.copy(alignQuat).multiply(yawQuat).multiply(tiltQuat);

    const bladeH = minHeight + Math.pow(rand(), 0.85) * (maxHeight - minHeight);
    const bladeW = 0.8 + rand() * 0.52;
    dummy.scale.set(bladeW, bladeH, 1.0);
    dummy.updateMatrix();
    mesh.setMatrixAt(i, dummy.matrix);

    // Rich organic patch variation across lush greens
    const patchNoise = Math.sin(x * 0.45 + z * 0.55) * 0.5 + 0.5;
    const rCol = rootPalette[Math.floor(rand() * rootPalette.length)];
    const tCol = tipPalette[Math.floor(rand() * tipPalette.length)];

    tmpColor.copy(rCol).offsetHSL((patchNoise - 0.5) * 0.018, 0.02, (rand() - 0.5) * 0.04);
    rootColors[i * 3] = tmpColor.r;
    rootColors[i * 3 + 1] = tmpColor.g;
    rootColors[i * 3 + 2] = tmpColor.b;

    tmpColor.copy(tCol).offsetHSL((patchNoise - 0.5) * 0.028, 0.03, (rand() - 0.45) * 0.06);
    tipColors[i * 3] = tmpColor.r;
    tipColors[i * 3 + 1] = tmpColor.g;
    tipColors[i * 3 + 2] = tmpColor.b;

    seeds[i] = rand() * Math.PI * 2;
  }

  geometry.setAttribute("aRootColor", new THREE.InstancedBufferAttribute(rootColors, 3));
  geometry.setAttribute("aTipColor", new THREE.InstancedBufferAttribute(tipColors, 3));
  geometry.setAttribute("aSeed", new THREE.InstancedBufferAttribute(seeds, 1));
  mesh.instanceMatrix.needsUpdate = true;

  return { mesh, geometry };
}

/**
 * Creates a smooth sky-blue gradient sky dome with warm atmospheric scatter around the 3D sun.
 */
function createSkyDome(sunDir: THREE.Vector3) {
  const { sky } = HERO_SCENE_CONFIG;
  const geometry = new THREE.SphereGeometry(56, 36, 24);
  const material = new THREE.ShaderMaterial({
    side: THREE.BackSide,
    depthWrite: false,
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
        float h = clamp(dir.y * 1.45 + 0.05, 0.0, 1.0);

        vec3 col = mix(uHorizon, uMidSky, smoothstep(0.0, 0.45, h));
        col = mix(col, uZenith, smoothstep(0.38, 1.0, h));

        // Soft warm atmospheric bloom radiating from the 3D sun sphere
        float sunCos = max(dot(dir, normalize(uSunDir)), 0.0);
        float broadHalo = pow(sunCos, 5.0) * 0.28;
        float tightHalo = pow(sunCos, 28.0) * 0.34;
        col = mix(col, uSunGlow, clamp(broadHalo + tightHalo, 0.0, 0.65));

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });

  const mesh = new THREE.Mesh(geometry, material);
  return { mesh, geometry, material };
}

/**
 * Builds the softly glowing 3D Sun sphere + concentric volumetric halo shells.
 */
function createSunGroup() {
  const { sun } = HERO_SCENE_CONFIG;
  const group = new THREE.Group();
  const disposables: Array<{ dispose: () => void }> = [];

  // Tactile glowing 3D sun core sphere
  const coreGeo = new THREE.SphereGeometry(sun.coreRadius, 32, 24);
  const coreMat = new THREE.MeshBasicMaterial({
    color: new THREE.Color(sun.coreColor),
  });
  const coreMesh = new THREE.Mesh(coreGeo, coreMat);
  group.add(coreMesh);
  disposables.push(coreGeo, coreMat);

  // Soft 3D volumetric glow shells (smooth Fresnel radial attenuation)
  const createHalo = (radius: number, opacity: number, power: number) => {
    const geo = new THREE.SphereGeometry(radius, 32, 24);
    const mat = new THREE.ShaderMaterial({
      transparent: true,
      depthWrite: false,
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
    const mesh = new THREE.Mesh(geo, mat);
    disposables.push(geo, mat);
    return mesh;
  };

  group.add(createHalo(sun.innerHaloRadius, 0.52, 2.2));
  group.add(createHalo(sun.outerHaloRadius, 0.28, 2.8));

  return { group, disposables };
}

/**
 * Stylized warm Blender-like clay/cotton shader for 3D sculpted clouds:
 * Warm sunlit cream tops + soft pastel blue-gray undersides + gentle sunlit rim.
 */
function createSculptedCloudMaterial(sunDir: THREE.Vector3): THREE.ShaderMaterial {
  const { clouds } = HERO_SCENE_CONFIG;
  return new THREE.ShaderMaterial({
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

        // Wrapped soft diffuse light (like soft Blender Cycles subsurface clay)
        float ndl = dot(n, sun) * 0.5 + 0.5;
        float upFactor = n.y * 0.5 + 0.5;

        // Combine directional sun + top-down sky illumination for soft blue-gray undersides
        float lightMix = clamp(ndl * 0.58 + upFactor * 0.42, 0.0, 1.0);
        vec3 col = mix(uShadowColor, uTopColor, smoothstep(0.18, 0.88, lightMix));

        // Subtle warm golden tint where sunlight hits top puffs directly
        float warmHighlight = smoothstep(0.62, 0.98, ndl) * smoothstep(0.35, 0.9, upFactor);
        col = mix(col, uWarmColor, warmHighlight * 0.52);

        // Soft cotton rim glow on edges facing the sun
        float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 2.6);
        float sunRim = smoothstep(0.25, 0.9, dot(viewDir, -sun) * 0.5 + 0.5);
        col += vec3(1.0, 0.98, 0.92) * fresnel * (0.14 + 0.14 * sunRim);

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });
}

/**
 * Builds a single plump 3D cloud from overlapping smooth sphere clusters.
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
 * Builds the smooth rolling 3D green hill mesh covering the lower half of the viewport.
 */
function createRollingHillMesh() {
  const { hill } = HERO_SCENE_CONFIG;
  const geo = new THREE.PlaneGeometry(hill.width, hill.depth, hill.segmentsX, hill.segmentsZ);
  geo.rotateX(-Math.PI / 2);

  const pos = geo.attributes.position as THREE.BufferAttribute;
  const colors = new Float32Array(pos.count * 3);

  const crestCol = new THREE.Color(hill.crestBaseColor);
  const midCol = new THREE.Color(hill.midSlopeColor);
  const deepCol = new THREE.Color(hill.deepForegroundColor);
  const tmpCol = new THREE.Color();

  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i);
    const z = pos.getZ(i);
    const y = getHillHeight(x, z);
    pos.setY(i, y);

    // Sunlit warm emerald crest transitioning smoothly to deep rich emerald foreground
    const zNorm = THREE.MathUtils.clamp((z + hill.depth * 0.5) / hill.depth, 0, 1);
    if (zNorm < 0.55) {
      tmpCol.copy(crestCol).lerp(midCol, zNorm / 0.55);
    } else {
      tmpCol.copy(midCol).lerp(deepCol, (zNorm - 0.55) / 0.45);
    }
    colors[i * 3] = tmpCol.r;
    colors[i * 3 + 1] = tmpCol.g;
    colors[i * 3 + 2] = tmpCol.b;
  }

  geo.setAttribute("color", new THREE.BufferAttribute(colors, 3));
  geo.computeVertexNormals();

  const mat = new THREE.MeshStandardMaterial({
    vertexColors: true,
    roughness: 0.92,
    metalness: 0.0,
  });

  const mesh = new THREE.Mesh(geo, mat);
  return { mesh, geo, mat };
}

export interface MeadowEngineHandle {
  dispose: () => void;
}

/**
 * Mounts and synchronizes the dual-layer 3D WebGL Meadow Scene:
 * - bgCanvas (z-0): Sky dome, 3D glowing sun, 4 sculpted 3D clouds, rolling 3D hill, main instanced grass
 * - fgCanvas (z-20): Transparent overlay rendering instanced 3D ridge grass tips overlapping the bottom
 *   edge of the "Stay Connected" headline, pixel-locked to the exact same camera & breeze timer
 */
export function mountMeadow3DScene(
  container: HTMLElement,
  bgCanvas: HTMLCanvasElement,
  fgCanvas: HTMLCanvasElement
): MeadowEngineHandle | null {
  let bgRenderer: THREE.WebGLRenderer;
  let fgRenderer: THREE.WebGLRenderer;

  try {
    bgRenderer = new THREE.WebGLRenderer({
      canvas: bgCanvas,
      antialias: true,
      alpha: false,
      powerPreference: "high-performance",
    });
    fgRenderer = new THREE.WebGLRenderer({
      canvas: fgCanvas,
      antialias: true,
      alpha: true,
      powerPreference: "high-performance",
    });
  } catch {
    return null;
  }

  const isMobile = window.innerWidth < 768;
  const maxDpr = isMobile ? 1.5 : 2;
  const dpr = Math.min(window.devicePixelRatio || 1, maxDpr);

  bgRenderer.setPixelRatio(dpr);
  bgRenderer.toneMapping = THREE.ACESFilmicToneMapping;
  bgRenderer.toneMappingExposure = HERO_SCENE_CONFIG.lighting.exposure;
  bgRenderer.outputColorSpace = THREE.SRGBColorSpace;

  fgRenderer.setPixelRatio(dpr);
  fgRenderer.setClearColor(0x000000, 0);
  fgRenderer.toneMapping = THREE.ACESFilmicToneMapping;
  fgRenderer.toneMappingExposure = HERO_SCENE_CONFIG.lighting.exposure;
  fgRenderer.outputColorSpace = THREE.SRGBColorSpace;

  // Shared 3D camera so background hill & foreground overlapping ridge grass stay pixel-locked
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

  // Two synchronized scenes sharing the exact same camera & uniform clock
  const bgScene = new THREE.Scene();
  bgScene.fog = new THREE.Fog(
    HERO_SCENE_CONFIG.sky.fogColor,
    HERO_SCENE_CONFIG.sky.fogNear,
    HERO_SCENE_CONFIG.sky.fogFar
  );
  const fgScene = new THREE.Scene();

  // Directional Sunlight + Soft Sky/Emerald Bounce Lighting
  const sunLight = new THREE.DirectionalLight(
    HERO_SCENE_CONFIG.lighting.sunLightColor,
    HERO_SCENE_CONFIG.lighting.sunLightIntensity
  );
  sunLight.position.set(...HERO_SCENE_CONFIG.lighting.sunLightPosition);
  bgScene.add(sunLight);

  const hemiLight = new THREE.HemisphereLight(
    HERO_SCENE_CONFIG.lighting.hemiSkyColor,
    HERO_SCENE_CONFIG.lighting.hemiGroundColor,
    HERO_SCENE_CONFIG.lighting.hemiIntensity
  );
  bgScene.add(hemiLight);

  const rimLight = new THREE.DirectionalLight(
    HERO_SCENE_CONFIG.lighting.rimLightColor,
    HERO_SCENE_CONFIG.lighting.rimLightIntensity
  );
  rimLight.position.set(...HERO_SCENE_CONFIG.lighting.rimLightPosition);
  bgScene.add(rimLight);

  // Compute initial sun direction
  const sunDir = new THREE.Vector3(...HERO_SCENE_CONFIG.lighting.sunLightPosition).normalize();

  // 1. Sky Dome
  const skyDome = createSkyDome(sunDir);
  bgScene.add(skyDome.mesh);

  // 2. Warm Softly Glowing 3D Sun Sphere
  const sunObj = createSunGroup();
  bgScene.add(sunObj.group);

  // 3. 4 Sculpted 3D Clay/Cotton Clouds at distinct depths
  const sharedCloudSphereGeo = new THREE.SphereGeometry(1, 22, 16);
  const cloudMat = createSculptedCloudMaterial(sunDir);
  const cloudNodes = HERO_SCENE_CONFIG.clouds.instances.map((spec) => {
    const group = createSculptedCloudGroup(spec, sharedCloudSphereGeo, cloudMat);
    group.position.set(0, spec.y, spec.z);
    bgScene.add(group);
    return { spec, group, wrapHalfWidth: 18 };
  });

  // 4. Smooth Rolling 3D Green Hill
  const hillObj = createRollingHillMesh();
  bgScene.add(hillObj.mesh);

  // 5. GPU-Instanced 3D Tapered Grass Blades (Main Field + Foreground Ridge-Overlap Fringe)
  const grassMaterial = createGrassShaderMaterial(sunDir);
  const mainGrass = createInstancedGrassField({
    count: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileMainCount
      : HERO_SCENE_CONFIG.grass.desktopMainCount,
    xRange: [-13.5, 13.5],
    zRange: [-5.6, 5.8],
    minHeight: HERO_SCENE_CONFIG.grass.bladeMinHeight,
    maxHeight: HERO_SCENE_CONFIG.grass.bladeMaxHeight,
    seedOffset: 104729,
    material: grassMaterial,
  });
  bgScene.add(mainGrass.mesh);

  // Foreground crest grass blades rendered on top of the bottom edge of "Stay Connected"
  const ridgeGrass = createInstancedGrassField({
    count: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileRidgeOverlapCount
      : HERO_SCENE_CONFIG.grass.desktopRidgeOverlapCount,
    xRange: [-11.5, 11.5],
    zRange: [-0.85, 1.85],
    minHeight: HERO_SCENE_CONFIG.grass.ridgeMinHeight,
    maxHeight: HERO_SCENE_CONFIG.grass.ridgeMaxHeight,
    seedOffset: 314159,
    material: grassMaterial,
    ridgeBias: true,
  });
  fgScene.add(ridgeGrass.mesh);

  // Helper: compute visible half-width at a given world Z plane so sun & clouds frame
  // cleanly across portrait phones, tablets, and ultrawide desktops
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

    bgRenderer.setSize(w, h, false);
    fgRenderer.setSize(w, h, false);

    // Position the 3D sun gracefully in the upper right on both mobile and desktop
    const sunHalfW = getVisibleHalfWidthAtZ(HERO_SCENE_CONFIG.sun.z);
    const sunX = sunHalfW * HERO_SCENE_CONFIG.sun.viewportX;
    const sunY = portrait ? HERO_SCENE_CONFIG.sun.mobileY : HERO_SCENE_CONFIG.sun.desktopY;
    sunObj.group.position.set(sunX, sunY, HERO_SCENE_CONFIG.sun.z);

    // Sync sky halo & cloud/grass directional sunlight toward the 3D sun sphere
    sunDir.copy(sunObj.group.position).normalize();
    skyDome.material.uniforms.uSunDir.value.copy(sunDir);
    cloudMat.uniforms.uSunDir.value.copy(sunDir);
    grassMaterial.uniforms.uSunDir.value.copy(sunDir);
    sunLight.position.set(sunX * 1.15, sunY * 1.9, 8);

    // Place / update wrap bounds for the 4 sculpted 3D clouds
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

  // Subtle interactive pointer parallax on desktop (zero jank, smoothly damped)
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
      bgRenderer.render(bgScene, camera);
      fgRenderer.render(fgScene, camera);
    }
  });
  resizeObserver.observe(container);

  // Automatic pause when scrolled off-screen or tab hidden to save battery & stay cool on mobile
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

      // Slow, gentle horizontal cloud drift with seamless depth wrap-around
      for (const node of cloudNodes) {
        node.group.position.x += node.spec.driftSpeed * dt;
        if (node.group.position.x > node.wrapHalfWidth) {
          node.group.position.x = -node.wrapHalfWidth;
        }
        node.group.position.y =
          node.spec.y + Math.sin(elapsed * 0.45 + node.spec.bobPhase) * node.spec.bobAmplitude;
      }

      // Gentle breathing pulse on sun halos
      const sunPulse = 1 + Math.sin(elapsed * 0.8) * 0.025;
      sunObj.group.scale.setScalar(sunPulse);
    }

    // Smooth camera parallax micro-motion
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

    bgRenderer.render(bgScene, camera);
    fgRenderer.render(fgScene, camera);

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

  // Render initial frame immediately (ensures instant first paint even under reduced motion)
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
      mainGrass.geometry.dispose();
      ridgeGrass.geometry.dispose();
      grassMaterial.dispose();

      bgRenderer.dispose();
      fgRenderer.dispose();
    },
  };
}
