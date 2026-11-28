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
 * Builds a lush 3D grass tuft containing 7 fine, softly tapered grass blades fanned
 * organically from anchored roots at y = 0. Interlocking tufts across a jittered 2D
 * grid produce 55,000–92,000 individual 3D grass blades with zero visible ground gaps.
 */
function createLushGrassTuftGeometry(
  bladesPerTuft: number,
  baseWidth: number,
  spreadRadius: number,
  segments = 3
): THREE.BufferGeometry {
  const rand = createSeededRandom(918273);
  const positions: number[] = [];
  const normals: number[] = [];
  const uvs: number[] = [];
  const indices: number[] = [];

  let vertexOffset = 0;

  for (let b = 0; b < bladesPerTuft; b++) {
    const angle = (b / bladesPerTuft) * Math.PI * 2 + (rand() - 0.5) * 0.55;
    const dist = b === 0 ? 0.0 : (0.35 + rand() * 0.65) * spreadRadius;
    const ox = Math.cos(angle) * dist;
    const oz = Math.sin(angle) * dist;

    const yaw = rand() * Math.PI * 2;
    const cosY = Math.cos(yaw);
    const sinY = Math.sin(yaw);
    const heightScale = 0.76 + rand() * 0.36;
    const widthScale = 0.85 + rand() * 0.32;
    const archAmount = 0.09 + rand() * 0.09;
    const fanLeanX = Math.cos(angle) * (0.045 + rand() * 0.055);
    const fanLeanZ = Math.sin(angle) * (0.045 + rand() * 0.055);

    const rowStart = vertexOffset;

    for (let i = 0; i <= segments; i++) {
      const t = i / segments;
      const h = t * heightScale;
      const halfW = baseWidth * widthScale * 0.5 * Math.pow(1 - t, 0.76);
      const arch = t * t * archAmount;

      if (i < segments) {
        const lx = -halfW;
        const rx = halfW;

        const wlX = ox + lx * cosY - arch * sinY + fanLeanX * t;
        const wlZ = oz + lx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wlX, h, wlZ);
        normals.push(-sinY * 0.35, 0.62, cosY * 0.7);
        uvs.push(0, t);

        const wrX = ox + rx * cosY - arch * sinY + fanLeanX * t;
        const wrZ = oz + rx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wrX, h, wrZ);
        normals.push(-sinY * 0.35, 0.62, cosY * 0.7);
        uvs.push(1, t);

        vertexOffset += 2;
      } else {
        const tipX = ox - arch * sinY + fanLeanX;
        const tipZ = oz + arch * cosY + fanLeanZ;
        positions.push(tipX, h, tipZ);
        normals.push(-sinY * 0.2, 0.8, cosY * 0.56);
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
 * Custom GPU-instanced soft bright-green 3D Grass Material:
 * - Bottom roots (uv.y = 0) stay firmly anchored inside the 3D hill
 * - Upper tips sway 10-15 deg in a slow left-to-right rolling summer breeze (~3.6s cycle)
 * - Soft, airy pastel-sunlit meadow green shading with gentle warm backlit tips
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
      uSunColor: { value: new THREE.Color("#FFF9D8") },
      uSkyBounce: { value: new THREE.Color("#C2EAFF") },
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

        vec4 worldRoot = instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0);

        // Slow summer breeze rolling smoothly left (-X) to right (+X)
        float phase = uTime * uWaveSpeed - worldRoot.x * uWaveFreqX + worldRoot.z * uWaveFreqZ + aSeed * 1.1;
        float primaryWave = sin(phase);
        float secondaryWave = sin(phase * 0.54 + 1.25) * 0.34;
        float microFlutter = sin(uTime * 2.1 + aSeed * 15.0) * 0.06;

        float breezeSignal = primaryWave * 0.68 + secondaryWave + microFlutter;
        vWaveCrest = breezeSignal * 0.5 + 0.5;

        // Firm root anchor at y = 0; bend strictly on upper tips (10-15 deg tilt)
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
        worldNorm.x += sinA * 0.5;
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
        float grad = smoothstep(0.04, 0.92, vHeight);
        vec3 baseCol = mix(vRootColor, vTipColor, grad);

        vec3 n = normalize(vWorldNormal);
        float ndl = dot(n, uSunDir) * 0.5 + 0.5;
        float softSun = smoothstep(0.08, 0.95, ndl);

        // Soft, bright sunlit meadow shading (light, airy AO — never dark or muddy)
        float softAO = mix(0.84, 1.04, smoothstep(0.0, 0.42, vHeight));
        float tipSun = pow(vHeight, 1.9) * (0.24 + 0.22 * vWaveCrest);

        vec3 lit = baseCol * softAO * (0.86 + 0.22 * softSun);
        lit += uSunColor * tipSun * 0.24;
        lit += uSkyBounce * (1.0 - softSun) * 0.04 * vHeight;

        gl_FragColor = vec4(lit, 1.0);
      }
    `,
  });
}

/**
 * Populates a dense 2D jittered-grid + extra crest band InstancedMesh of 7-blade tufts
 * so the rolling 3D meadow looks like a thick, seamless, velvety bright-green lawn.
 */
function createCarpetDenseGrassField(options: {
  mainTuftCount: number;
  crestTuftCount: number;
  xRange: [number, number];
  zRange: [number, number];
  minHeight: number;
  maxHeight: number;
  seedOffset: number;
  material: THREE.ShaderMaterial;
}): { mesh: THREE.InstancedMesh; geometry: THREE.BufferGeometry } {
  const {
    mainTuftCount,
    crestTuftCount,
    xRange,
    zRange,
    minHeight,
    maxHeight,
    seedOffset,
    material,
  } = options;
  const rand = createSeededRandom(seedOffset);
  const geometry = createLushGrassTuftGeometry(
    HERO_SCENE_CONFIG.grass.bladesPerTuft,
    HERO_SCENE_CONFIG.grass.bladeBaseWidth,
    HERO_SCENE_CONFIG.grass.tuftSpreadRadius,
    3
  );

  const spanX = xRange[1] - xRange[0];
  const spanZ = zRange[1] - zRange[0];
  const cols = Math.round(Math.sqrt((mainTuftCount * spanX) / spanZ));
  const rows = Math.max(1, Math.floor(mainTuftCount / cols));
  const gridCount = cols * rows;
  const totalCount = gridCount + crestTuftCount;

  const rootColors = new Float32Array(totalCount * 3);
  const tipColors = new Float32Array(totalCount * 3);
  const seeds = new Float32Array(totalCount);

  const rootPalette = HERO_SCENE_CONFIG.grass.rootPalette.map((hex) => new THREE.Color(hex));
  const tipPalette = HERO_SCENE_CONFIG.grass.tipPalette.map((hex) => new THREE.Color(hex));

  const mesh = new THREE.InstancedMesh(geometry, material, totalCount);
  mesh.frustumCulled = false;

  const dummy = new THREE.Object3D();
  const up = new THREE.Vector3(0, 1, 0);
  const hillNorm = new THREE.Vector3();
  const alignQuat = new THREE.Quaternion();
  const yawQuat = new THREE.Quaternion();
  const tmpColor = new THREE.Color();

  const placeTuft = (idx: number, x: number, z: number, heightBoost: number) => {
    const y = getHillHeight(x, z) - 0.028;

    const [nx, ny, nz] = getHillNormal(x, z);
    hillNorm.set(nx, ny, nz).lerp(up, 0.55).normalize();
    alignQuat.setFromUnitVectors(up, hillNorm);
    yawQuat.setFromAxisAngle(up, rand() * Math.PI * 2);

    dummy.position.set(x, y, z);
    dummy.quaternion.copy(alignQuat).multiply(yawQuat);

    const bladeH = (minHeight + Math.pow(rand(), 0.85) * (maxHeight - minHeight)) * heightBoost;
    const bladeW = 0.92 + rand() * 0.34;
    dummy.scale.set(bladeW, bladeH, bladeW);
    dummy.updateMatrix();
    mesh.setMatrixAt(idx, dummy.matrix);

    const patch = Math.sin(x * 0.42 + z * 0.52) * 0.5 + 0.5;
    const rCol = rootPalette[Math.floor(rand() * rootPalette.length)];
    const tCol = tipPalette[Math.floor(rand() * tipPalette.length)];

    tmpColor.copy(rCol).offsetHSL((patch - 0.5) * 0.015, 0.01, (rand() - 0.5) * 0.03);
    rootColors[idx * 3] = tmpColor.r;
    rootColors[idx * 3 + 1] = tmpColor.g;
    rootColors[idx * 3 + 2] = tmpColor.b;

    tmpColor.copy(tCol).offsetHSL((patch - 0.5) * 0.022, 0.02, (rand() - 0.45) * 0.04);
    tipColors[idx * 3] = tmpColor.r;
    tipColors[idx * 3 + 1] = tmpColor.g;
    tipColors[idx * 3 + 2] = tmpColor.b;

    seeds[idx] = rand() * Math.PI * 2;
  };

  const cellW = spanX / cols;
  const cellD = spanZ / rows;

  let idx = 0;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const x = xRange[0] + (c + 0.08 + rand() * 0.84) * cellW;
      const z = zRange[0] + (r + 0.08 + rand() * 0.84) * cellD;
      placeTuft(idx++, x, z, 1.0);
    }
  }

  // Extra-dense lush grass ribbon right along the hill ridge & front crown overlapping the text
  for (let k = 0; k < crestTuftCount; k++) {
    const uX = (k + rand()) / crestTuftCount;
    const x = xRange[0] * 0.92 + uX * (spanX * 0.92);
    const z = -0.85 + rand() * 2.75;
    placeTuft(idx++, x, z, 1.08);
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
 * Clean, bright white sculpted 3D cotton/clay cloud shader.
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

        float lightMix = clamp(upFactor * 0.62 + ndl * 0.38, 0.0, 1.0);
        vec3 col = mix(uShadowColor, uTopColor, smoothstep(0.14, 0.56, lightMix));

        float warmCap = smoothstep(0.65, 0.98, ndl) * smoothstep(0.45, 0.9, upFactor);
        col = mix(col, uWarmColor, warmCap * 0.35);

        float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0);
        col = mix(col, vec3(1.0), fresnel * 0.25);

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });
}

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
 * Smooth rolling 3D soft-bright meadow hill mesh with velvety turf texture.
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

        // Soft organic lawn grain so even deep between roots it looks velvety bright green
        float patchVar = sin(vWorldPos.x * 1.4 + vWorldPos.z * 1.8) * 0.5 + 0.5;
        float fineGrain = sin(vWorldPos.x * 18.0) * sin(vWorldPos.z * 18.0) * 0.025;
        base *= (0.95 + patchVar * 0.08 + fineGrain);

        float ndl = dot(normalize(vWorldNormal), normalize(uSunDir)) * 0.5 + 0.5;
        vec3 lit = base * (0.88 + 0.18 * smoothstep(0.15, 0.92, ndl));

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
 * Mounts a zero-duplication split-depth 3D WebGL Meadow Scene:
 * - skyCanvas (z-0, opaque): Sky Dome + Glowing 3D Sun + 4 Crisp White Sculpted 3D Clouds
 * - [DOM Headline Layer sits cleanly in between at z-10 so bottom ~30% drops behind hill!]
 * - grassCanvas (z-20, alpha): Solid 3D Rolling Bright-Green Hill + 55k–92k Dense 3D Grass Blades
 *   occluding the bottom ~30% of "Stay Connected" with true, seamless 3D depth!
 */
export function mountMeadow3DScene(
  container: HTMLElement,
  skyCanvas: HTMLCanvasElement,
  grassCanvas: HTMLCanvasElement
): MeadowEngineHandle | null {
  let skyRenderer: THREE.WebGLRenderer;
  let grassRenderer: THREE.WebGLRenderer;

  try {
    skyRenderer = new THREE.WebGLRenderer({
      canvas: skyCanvas,
      antialias: true,
      alpha: false,
      powerPreference: "high-performance",
    });
    grassRenderer = new THREE.WebGLRenderer({
      canvas: grassCanvas,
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

  skyRenderer.setPixelRatio(dpr);
  skyRenderer.toneMapping = THREE.ACESFilmicToneMapping;
  skyRenderer.toneMappingExposure = HERO_SCENE_CONFIG.lighting.exposure;
  skyRenderer.outputColorSpace = THREE.SRGBColorSpace;

  grassRenderer.setPixelRatio(dpr);
  grassRenderer.setClearColor(0x000000, 0);
  grassRenderer.toneMapping = THREE.ACESFilmicToneMapping;
  grassRenderer.toneMappingExposure = HERO_SCENE_CONFIG.lighting.exposure;
  grassRenderer.outputColorSpace = THREE.SRGBColorSpace;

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

  // Split scenes with ZERO duplicated geometry
  const skyScene = new THREE.Scene();
  const grassScene = new THREE.Scene();

  const sunDir = new THREE.Vector3(...HERO_SCENE_CONFIG.lighting.sunLightPosition).normalize();

  // BACK LAYER (behind headline): Sky Dome + Glowing 3D Sun + 4 Crisp White Sculpted 3D Clouds
  const skyDome = createSkyDome(sunDir);
  skyScene.add(skyDome.mesh);

  const sunObj = createSunGroup();
  skyScene.add(sunObj.group);

  const sharedCloudSphereGeo = new THREE.SphereGeometry(1, 30, 22);
  const cloudMat = createSculptedCloudMaterial(sunDir);
  const cloudNodes = HERO_SCENE_CONFIG.clouds.instances.map((spec) => {
    const group = createSculptedCloudGroup(spec, sharedCloudSphereGeo, cloudMat);
    group.position.set(0, spec.y, spec.z);
    skyScene.add(group);
    return { spec, group, wrapHalfWidth: 18 };
  });

  // FRONT LAYER (in front of bottom ~30% of "Stay Connected"):
  // Solid Bright-Green 3D Rolling Hill + 55k–92k Carpet-Dense 3D Grass Blades
  const hillObj = createRollingHillMesh(sunDir);
  grassScene.add(hillObj.mesh);

  const grassMaterial = createGrassShaderMaterial(sunDir);
  const denseGrass = createCarpetDenseGrassField({
    mainTuftCount: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileMainTuftCount
      : HERO_SCENE_CONFIG.grass.desktopMainTuftCount,
    crestTuftCount: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileCrestTuftCount
      : HERO_SCENE_CONFIG.grass.desktopCrestTuftCount,
    xRange: [-11.0, 11.0],
    zRange: [-4.0, 5.4],
    minHeight: HERO_SCENE_CONFIG.grass.bladeMinHeight,
    maxHeight: HERO_SCENE_CONFIG.grass.bladeMaxHeight,
    seedOffset: 104729,
    material: grassMaterial,
  });
  grassScene.add(denseGrass.mesh);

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

    skyRenderer.setSize(w, h, false);
    grassRenderer.setSize(w, h, false);

    const sunHalfW = getVisibleHalfWidthAtZ(HERO_SCENE_CONFIG.sun.z);
    const sunX = sunHalfW * HERO_SCENE_CONFIG.sun.viewportX;
    const sunY = portrait ? HERO_SCENE_CONFIG.sun.mobileY : HERO_SCENE_CONFIG.sun.desktopY;
    sunObj.group.position.set(sunX, sunY, HERO_SCENE_CONFIG.sun.z);

    sunDir.copy(sunObj.group.position).normalize();
    skyDome.material.uniforms.uSunDir.value.copy(sunDir);
    cloudMat.uniforms.uSunDir.value.copy(sunDir);
    hillObj.mat.uniforms.uSunDir.value.copy(sunDir);
    grassMaterial.uniforms.uSunDir.value.copy(sunDir);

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
      skyRenderer.render(skyScene, camera);
      grassRenderer.render(grassScene, camera);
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

    skyRenderer.render(skyScene, camera);
    grassRenderer.render(grassScene, camera);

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

      skyRenderer.dispose();
      grassRenderer.dispose();
    },
  };
}
