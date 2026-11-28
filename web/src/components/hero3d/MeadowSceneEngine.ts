import * as THREE from "three";
import {
  HERO_SCENE_CONFIG,
  getHillHeight,
  getHillNormal,
  type CloudInstanceConfig,
} from "./heroSceneConfig";

/** Deterministic PRNG so meadow composition stays consistent across loads */
function createSeededRandom(seed: number) {
  let state = seed >>> 0;
  return () => {
    state = (state * 1664525 + 1013904223) >>> 0;
    return state / 0xffffffff;
  };
}

/**
 * Builds a fine, compact 7-blade 3D meadow grass tuft anchored firmly at y = 0.
 * Short, silky, softly tapered blades pack tightly over the 3D hill like velvet lawn.
 */
function createVelvetGrassTuftGeometry(
  bladesPerTuft: number,
  baseWidth: number,
  spreadRadius: number,
  segments = 3
): THREE.BufferGeometry {
  const rand = createSeededRandom(918273);
  const positions: number[] = [];
  const normals: number[] = [];
  const uvs: number[] = [];
  const bladeRands: number[] = [];
  const indices: number[] = [];

  let vertexOffset = 0;

  for (let b = 0; b < bladesPerTuft; b++) {
    const angle = (b / bladesPerTuft) * Math.PI * 2 + (rand() - 0.5) * 0.6;
    const dist = b === 0 ? 0.0 : (0.32 + rand() * 0.68) * spreadRadius;
    const ox = Math.cos(angle) * dist;
    const oz = Math.sin(angle) * dist;

    const yaw = rand() * Math.PI * 2;
    const cosY = Math.cos(yaw);
    const sinY = Math.sin(yaw);
    const heightScale = 0.78 + rand() * 0.34;
    const widthScale = 0.85 + rand() * 0.3;
    const archAmount = 0.065 + rand() * 0.075;
    const fanLeanX = Math.cos(angle) * (0.035 + rand() * 0.045);
    const fanLeanZ = Math.sin(angle) * (0.035 + rand() * 0.045);

    // Subtle per-blade phase & flexibility variance within each cluster
    const bladePhase = rand() * Math.PI * 2;
    const bladeFlex = 0.84 + rand() * 0.32;

    const rowStart = vertexOffset;

    for (let i = 0; i <= segments; i++) {
      const t = i / segments;
      const h = t * heightScale;
      const halfW = baseWidth * widthScale * 0.5 * Math.pow(1 - t, 0.74);
      const arch = t * t * archAmount;

      if (i < segments) {
        const lx = -halfW;
        const rx = halfW;

        const wlX = ox + lx * cosY - arch * sinY + fanLeanX * t;
        const wlZ = oz + lx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wlX, h, wlZ);
        normals.push(-sinY * 0.22, 0.86, cosY * 0.46);
        uvs.push(0, t);
        bladeRands.push(bladePhase, bladeFlex);

        const wrX = ox + rx * cosY - arch * sinY + fanLeanX * t;
        const wrZ = oz + rx * sinY + arch * cosY + fanLeanZ * t;
        positions.push(wrX, h, wrZ);
        normals.push(-sinY * 0.22, 0.86, cosY * 0.46);
        uvs.push(1, t);
        bladeRands.push(bladePhase, bladeFlex);

        vertexOffset += 2;
      } else {
        const tipX = ox - arch * sinY + fanLeanX;
        const tipZ = oz + arch * cosY + fanLeanZ;
        positions.push(tipX, h, tipZ);
        normals.push(-sinY * 0.14, 0.92, cosY * 0.36);
        uvs.push(0.5, 1.0);
        bladeRands.push(bladePhase, bladeFlex);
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
  geometry.setAttribute("aBladeRand", new THREE.Float32BufferAttribute(bladeRands, 2));
  geometry.setIndex(indices);
  geometry.computeVertexNormals();
  return geometry;
}

/**
 * Blender-style Soft Velvety Grass Shader:
 * - Inherits the underlying 3D hill normal (aHillNormal) so directional sunlight sculpts
 *   smooth warm sunlit highlights and gentle shadowed slopes across the whole meadow
 * - Smoothly blends near-camera foreground blades toward seamlessBottomBlendColor so
 *   there is zero abrupt edge into the emerald CTA section below
 * - Gentle root-anchored summer breeze rippling left -> right (10-14 deg, 3.6s cycle)
 */
function createVelvetGrassMaterial(sunDir: THREE.Vector3): THREE.ShaderMaterial {
  const { breeze } = HERO_SCENE_CONFIG.grass;
  const { hill } = HERO_SCENE_CONFIG;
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
      uSunTint: { value: new THREE.Color("#FFF4C8") },
      uSkyTint: { value: new THREE.Color("#C6EAFF") },
      uForegroundBlend: { value: new THREE.Color(hill.seamlessBottomBlendColor) },
    },
    vertexShader: /* glsl */ `
      attribute vec3 aRootColor;
      attribute vec3 aTipColor;
      attribute vec3 aHillNormal;
      attribute vec4 aClusterSway; // x: phase, y: freqMult, z: ampMult, w: windAngleOffset
      attribute vec2 aBladeRand;   // x: bladePhase, y: bladeFlex

      uniform float uTime;
      uniform float uWaveSpeed;
      uniform float uBaseLean;
      uniform float uMaxTilt;
      uniform float uWaveFreqX;
      uniform float uWaveFreqZ;

      varying float vHeight;
      varying vec3 vRootColor;
      varying vec3 vTipColor;
      varying vec3 vSmoothNormal;
      varying float vWaveCrest;
      varying float vWorldZ;

      void main() {
        vHeight = uv.y;
        vRootColor = aRootColor;
        vTipColor = aTipColor;

        vec4 worldRoot = instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0);
        vWorldZ = worldRoot.z;

        // 1. Slow rolling macro breeze wave moving gently from left (-X) to right (+X)
        float macroPhase = uTime * uWaveSpeed - worldRoot.x * uWaveFreqX + worldRoot.z * uWaveFreqZ;
        float macroWave = sin(macroPhase) * 0.52 + sin(macroPhase * 0.53 + 1.35) * 0.24;

        // 2. Randomized per-cluster sinewave (distinct frequency, phase & amplitude per patch)
        float clusterPhase = uTime * uWaveSpeed * aClusterSway.y + aClusterSway.x + aBladeRand.x * 0.35;
        float clusterSine = sin(clusterPhase) * 0.44 + sin(clusterPhase * 1.47 + aClusterSway.x * 0.7) * 0.16;

        // 3. Subtle per-blade micro-sway so individual blades inside a tuft never move in lockstep
        float bladeFlutter = sin(uTime * 1.85 * aClusterSway.y + aBladeRand.x * 2.4 + aClusterSway.x) * 0.08;

        float combinedWave = (macroWave + clusterSine * aClusterSway.z + bladeFlutter) * aBladeRand.y;
        vWaveCrest = clamp(combinedWave * 0.45 + 0.5, 0.0, 1.0);

        // Firmly rooted at y = 0; bend smoothly only toward the upper tips
        float bendFactor = pow(vHeight, 1.85);
        float tiltAngle = (uBaseLean * aClusterSway.z + combinedWave * uMaxTilt) * bendFactor;

        // Slight per-cluster wind direction variance avoids rigid parallel swaying lines
        float windCos = cos(aClusterSway.w);
        float windSin = sin(aClusterSway.w);

        float cosA = cos(tiltAngle);
        float sinA = sin(tiltAngle);

        vec4 worldPos = instanceMatrix * vec4(position, 1.0);
        vec3 offsetFromRoot = worldPos.xyz - worldRoot.xyz;

        // Project offset onto this cluster's slightly varied breeze axis, bend arc, then project back
        float alongWind = offsetFromRoot.x * windCos + offsetFromRoot.z * windSin;
        float crossWind = -offsetFromRoot.x * windSin + offsetFromRoot.z * windCos;

        float bentAlong = alongWind * cosA + offsetFromRoot.y * sinA;
        float bentY = -alongWind * sinA + offsetFromRoot.y * cosA;
        float gentleCrossDrift = sin(clusterPhase * 0.72 + aBladeRand.x) * 0.016 * aClusterSway.z * bendFactor;

        float finalX = bentAlong * windCos - (crossWind + gentleCrossDrift) * windSin;
        float finalZ = bentAlong * windSin + (crossWind + gentleCrossDrift) * windCos;

        worldPos.xyz = worldRoot.xyz + vec3(finalX, bentY, finalZ);

        // Blender normal-transfer trick: blend blade normal 72% with smooth 3D hill normal
        mat3 instRot = mat3(instanceMatrix);
        vec3 bladeNorm = normalize(instRot * normal);
        vSmoothNormal = normalize(mix(bladeNorm, normalize(aHillNormal), 0.72));

        gl_Position = projectionMatrix * viewMatrix * worldPos;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uSunDir;
      uniform vec3 uSunTint;
      uniform vec3 uSkyTint;
      uniform vec3 uForegroundBlend;

      varying float vHeight;
      varying vec3 vRootColor;
      varying vec3 vTipColor;
      varying vec3 vSmoothNormal;
      varying float vWaveCrest;
      varying float vWorldZ;

      void main() {
        // Gentle root-to-tip lush pastel-meadow gradient
        float grad = smoothstep(0.05, 0.95, vHeight);
        vec3 baseCol = mix(vRootColor, vTipColor, grad);

        // Soft Blender Cycles wrapped directional sunlight following the curved 3D hill contour
        vec3 n = normalize(vSmoothNormal);
        float ndl = dot(n, normalize(uSunDir)) * 0.5 + 0.5;
        float softSun = smoothstep(0.18, 0.92, ndl);

        // Subtle sunlit warmth on upper crest & wave ripples (soft, never harsh neon)
        float warmLight = pow(vHeight, 1.8) * (0.14 + 0.14 * vWaveCrest) * softSun;
        float softAO = mix(0.86, 1.02, smoothstep(0.0, 0.48, vHeight));

        vec3 lit = baseCol * softAO * (0.82 + 0.24 * softSun);
        lit = mix(lit, lit + uSunTint * 0.16, warmLight);

        // Subtle airy sky bounce along distant hill ridge for soft 3D depth separation
        float backMist = smoothstep(-0.6, -4.2, vWorldZ);
        lit = mix(lit, mix(lit, uSkyTint, 0.14), backMist);

        // Smooth front-slope depth shading into the exact emerald foreground color below
        float frontShade = smoothstep(1.8, 5.4, vWorldZ);
        lit = mix(lit, uForegroundBlend, frontShade * 0.78);

        gl_FragColor = vec4(lit, 1.0);
      }
    `,
  });
}

/**
 * Populates a super-dense 2D jittered-grid + crest velvet carpet of short 7-blade 3D grass tufts
 * tightly concentrated across the visible rolling 3D hill.
 */
function createVelvetGrassCarpet(options: {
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
  const geometry = createVelvetGrassTuftGeometry(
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
  const hillNormals = new Float32Array(totalCount * 3);
  const clusterSway = new Float32Array(totalCount * 4);

  const [freqMin, freqMax] = HERO_SCENE_CONFIG.grass.breeze.clusterFreqRange;
  const [ampMin, ampMax] = HERO_SCENE_CONFIG.grass.breeze.clusterAmpRange;
  const dirSpread = HERO_SCENE_CONFIG.grass.breeze.clusterDirectionSpreadRad;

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
    const y = getHillHeight(x, z) - 0.015;

    const [nx, ny, nz] = getHillNormal(x, z);
    hillNormals[idx * 3] = nx;
    hillNormals[idx * 3 + 1] = ny;
    hillNormals[idx * 3 + 2] = nz;

    hillNorm.set(nx, ny, nz).lerp(up, 0.45).normalize();
    alignQuat.setFromUnitVectors(up, hillNorm);
    yawQuat.setFromAxisAngle(up, rand() * Math.PI * 2);

    dummy.position.set(x, y, z);
    dummy.quaternion.copy(alignQuat).multiply(yawQuat);

    const bladeH = (minHeight + Math.pow(rand(), 0.9) * (maxHeight - minHeight)) * heightBoost;
    const bladeW = 0.94 + rand() * 0.28;
    dummy.scale.set(bladeW, bladeH, bladeW);
    dummy.updateMatrix();
    mesh.setMatrixAt(idx, dummy.matrix);

    // Soft smooth color harmony across rolling patches
    const patch = Math.sin(x * 0.38 + z * 0.46) * 0.5 + 0.5;
    const rCol = rootPalette[Math.floor(rand() * rootPalette.length)];
    const tCol = tipPalette[Math.floor(rand() * tipPalette.length)];

    tmpColor.copy(rCol).offsetHSL((patch - 0.5) * 0.012, -0.02, (rand() - 0.5) * 0.025);
    rootColors[idx * 3] = tmpColor.r;
    rootColors[idx * 3 + 1] = tmpColor.g;
    rootColors[idx * 3 + 2] = tmpColor.b;

    tmpColor.copy(tCol).offsetHSL((patch - 0.5) * 0.018, -0.02, (rand() - 0.45) * 0.03);
    tipColors[idx * 3] = tmpColor.r;
    tipColors[idx * 3 + 1] = tmpColor.g;
    tipColors[idx * 3 + 2] = tmpColor.b;

    // Spatial patch coherence mixed with per-cluster randomization so neighboring tufts sway
    // gently in organic, non-uniform groups rather than rigid unison
    const patchWave = Math.sin(x * 0.95 + z * 1.15) * 0.5 + 0.5;
    const phase = rand() * Math.PI * 2 + patchWave * 1.6;
    const freqMult = freqMin + (rand() * 0.72 + patchWave * 0.28) * (freqMax - freqMin);
    const ampMult = ampMin + (rand() * 0.68 + (1 - patchWave) * 0.32) * (ampMax - ampMin);
    const angleOffset = (rand() - 0.5) * 2 * dirSpread + (patchWave - 0.5) * 0.22;

    clusterSway[idx * 4] = phase;
    clusterSway[idx * 4 + 1] = freqMult;
    clusterSway[idx * 4 + 2] = ampMult;
    clusterSway[idx * 4 + 3] = angleOffset;
  };

  const cellW = spanX / cols;
  const cellD = spanZ / rows;

  let idx = 0;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const x = xRange[0] + (c + 0.06 + rand() * 0.88) * cellW;
      const z = zRange[0] + (r + 0.06 + rand() * 0.88) * cellD;
      placeTuft(idx++, x, z, 1.0);
    }
  }

  // Extra-plush ridge velvet band along the curved hill silhouette
  for (let k = 0; k < crestTuftCount; k++) {
    const uX = (k + rand()) / crestTuftCount;
    const x = xRange[0] * 0.9 + uX * (spanX * 0.9);
    const z = -1.1 + rand() * 2.9;
    placeTuft(idx++, x, z, 1.06);
  }

  geometry.setAttribute("aRootColor", new THREE.InstancedBufferAttribute(rootColors, 3));
  geometry.setAttribute("aTipColor", new THREE.InstancedBufferAttribute(tipColors, 3));
  geometry.setAttribute("aHillNormal", new THREE.InstancedBufferAttribute(hillNormals, 3));
  geometry.setAttribute("aClusterSway", new THREE.InstancedBufferAttribute(clusterSway, 4));
  mesh.instanceMatrix.needsUpdate = true;

  return { mesh, geometry };
}

/**
 * Smooth sky-blue gradient dome with warm atmospheric sunlight bloom.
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
        float tightHalo = pow(sunCos, 30.0) * 0.34;
        col = mix(col, uSunGlow, clamp(broadHalo + tightHalo, 0.0, 0.62));

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });

  const mesh = new THREE.Mesh(geometry, material);
  return { mesh, geometry, material };
}

/**
 * Warm softly glowing 3D sun sphere + volumetric radial glow shells.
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
  group.add(createHalo(sun.outerHaloRadius, 0.26, 3.0));

  return { group, disposables };
}

/**
 * Blender Ellipsoid-Normal-Transfer Sculpted 3D Cloud Shader:
 * Blends each sphere puff's normal smoothly with the overall cloud ellipsoid normal
 * (passed via vCloudLocalPos) so overlapping puffs fuse seamlessly into ONE plump,
 * velvety, clay/cotton 3D cloud with ZERO hard internal sphere creases!
 */
function createSmoothBlenderCloudMaterial(sunDir: THREE.Vector3): THREE.ShaderMaterial {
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
      attribute vec3 aPuffOffset;
      attribute vec3 aPuffScale;

      varying vec3 vSmoothNormal;
      varying vec3 vWorldPos;
      varying float vCloudY;

      void main() {
        // Position within the whole sculpted cloud cluster
        vec3 cloudLocal = position * aPuffScale + aPuffOffset;
        vCloudY = cloudLocal.y;

        // Smooth ellipsoid proxy normal of the whole cloud eliminates dark sphere-intersection seams!
        vec3 ellipsoidNorm = normalize(cloudLocal * vec3(0.62, 1.35, 0.95) + vec3(0.0, 0.18, 0.0));
        vec3 puffNorm = normalize(normal / max(aPuffScale, vec3(0.01)));
        vec3 blendedLocalNorm = normalize(mix(puffNorm, ellipsoidNorm, 0.72));

        vec4 worldPos = modelMatrix * vec4(cloudLocal, 1.0);
        vWorldPos = worldPos.xyz;
        vSmoothNormal = normalize(mat3(modelMatrix) * blendedLocalNorm);

        gl_Position = projectionMatrix * viewMatrix * worldPos;
      }
    `,
    fragmentShader: /* glsl */ `
      uniform vec3 uSunDir;
      uniform vec3 uTopColor;
      uniform vec3 uWarmColor;
      uniform vec3 uShadowColor;

      varying vec3 vSmoothNormal;
      varying vec3 vWorldPos;
      varying float vCloudY;

      void main() {
        vec3 n = normalize(vSmoothNormal);
        vec3 sun = normalize(uSunDir);
        vec3 viewDir = normalize(cameraPosition - vWorldPos);

        float ndl = dot(n, sun) * 0.5 + 0.5;
        float upFactor = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
        float heightBoost = smoothstep(-0.65, 0.65, vCloudY);

        // Silky seamless gradient: pure luminous white on top, soft pastel sky-tint strictly underneath
        float lightMix = clamp(upFactor * 0.5 + ndl * 0.3 + heightBoost * 0.2, 0.0, 1.0);
        vec3 col = mix(uShadowColor, uTopColor, smoothstep(0.12, 0.62, lightMix));

        // Subtle warm sunlit sheen along top ridge
        float warmCap = smoothstep(0.62, 0.98, ndl) * smoothstep(0.45, 0.92, upFactor);
        col = mix(col, uWarmColor, warmCap * 0.4);

        // Soft cotton rim highlight
        float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0);
        col = mix(col, vec3(1.0), fresnel * 0.25);

        gl_FragColor = vec4(col, 1.0);
      }
    `,
  });
}

/**
 * Merges a cloud's sculpted sphere puffs into a single smooth-shaded BufferGeometry
 * carrying per-vertex puff offset/scale for seamless ellipsoid normal transfer.
 */
function createSeamlessCloudMesh(
  spec: CloudInstanceConfig,
  cloudMat: THREE.ShaderMaterial
): { mesh: THREE.Mesh; geometry: THREE.BufferGeometry } {
  const baseSphere = new THREE.SphereGeometry(1, 28, 20);
  const basePos = baseSphere.attributes.position as THREE.BufferAttribute;
  const baseNorm = baseSphere.attributes.normal as THREE.BufferAttribute;
  const baseIndex = baseSphere.index!;

  const vertPerPuff = basePos.count;
  const puffCount = spec.puffs.length;
  const totalVerts = vertPerPuff * puffCount;

  const positions = new Float32Array(totalVerts * 3);
  const normals = new Float32Array(totalVerts * 3);
  const puffOffsets = new Float32Array(totalVerts * 3);
  const puffScales = new Float32Array(totalVerts * 3);
  const indices: number[] = [];

  for (let p = 0; p < puffCount; p++) {
    const puff = spec.puffs[p];
    const sx = puff.radius * (puff.scale?.[0] ?? 1);
    const sy = puff.radius * (puff.scale?.[1] ?? 1);
    const sz = puff.radius * (puff.scale?.[2] ?? 1);
    const vStart = p * vertPerPuff;

    for (let i = 0; i < vertPerPuff; i++) {
      const dst = (vStart + i) * 3;
      positions[dst] = basePos.getX(i);
      positions[dst + 1] = basePos.getY(i);
      positions[dst + 2] = basePos.getZ(i);

      normals[dst] = baseNorm.getX(i);
      normals[dst + 1] = baseNorm.getY(i);
      normals[dst + 2] = baseNorm.getZ(i);

      puffOffsets[dst] = puff.offset[0];
      puffOffsets[dst + 1] = puff.offset[1];
      puffOffsets[dst + 2] = puff.offset[2];

      puffScales[dst] = sx;
      puffScales[dst + 1] = sy;
      puffScales[dst + 2] = sz;
    }

    for (let k = 0; k < baseIndex.count; k++) {
      indices.push(vStart + baseIndex.getX(k));
    }
  }

  baseSphere.dispose();

  const geometry = new THREE.BufferGeometry();
  geometry.setAttribute("position", new THREE.BufferAttribute(positions, 3));
  geometry.setAttribute("normal", new THREE.BufferAttribute(normals, 3));
  geometry.setAttribute("aPuffOffset", new THREE.BufferAttribute(puffOffsets, 3));
  geometry.setAttribute("aPuffScale", new THREE.BufferAttribute(puffScales, 3));
  geometry.setIndex(indices);

  const mesh = new THREE.Mesh(geometry, cloudMat);
  mesh.scale.setScalar(spec.scale);
  return { mesh, geometry };
}

/**
 * Smooth sculpted 3D rolling meadow hill mesh with warm sunlit Blender shading
 * and seamless front-edge color blend into the emerald CTA section.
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
      uCrestColor: { value: new THREE.Color(hill.sunlitCrestColor) },
      uMidColor: { value: new THREE.Color(hill.midSlopeColor) },
      uDeepColor: { value: new THREE.Color(hill.shadedForegroundColor) },
      uSeamlessBottom: { value: new THREE.Color(hill.seamlessBottomBlendColor) },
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
      uniform vec3 uSeamlessBottom;

      varying vec3 vWorldPos;
      varying vec3 vWorldNormal;

      void main() {
        float slopeMix = smoothstep(-2.6, 4.6, vWorldPos.z);
        vec3 base = slopeMix < 0.45
          ? mix(uCrestColor, uMidColor, slopeMix / 0.45)
          : mix(uMidColor, uDeepColor, (slopeMix - 0.45) / 0.55);

        // Soft velvety micro-grain so the hill reads like warm matte Blender turf
        float patchVar = sin(vWorldPos.x * 1.1 + vWorldPos.z * 1.3) * 0.5 + 0.5;
        base *= (0.95 + patchVar * 0.08);

        float ndl = dot(normalize(vWorldNormal), normalize(uSunDir)) * 0.5 + 0.5;
        vec3 lit = base * (0.84 + 0.22 * smoothstep(0.18, 0.92, ndl));

        // Seamless fade near front camera slope into the exact CTA background hex
        float bottomFade = smoothstep(2.4, 5.8, vWorldPos.z);
        lit = mix(lit, uSeamlessBottom, bottomFade);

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
 * Mounts the zero-duplication split-depth 3D WebGL Meadow Scene:
 * - skyCanvas (z-0, opaque): Smooth Sky Dome + Glowing 3D Sun + 4 Seamless Blender Clouds
 * - [DOM Headline Layer sits cleanly in between at z-10: bottom ~25-30% behind the hill!]
 * - grassCanvas (z-20, alpha): Curved Soft-Green 3D Rolling Hill + 68k-112k Short Velvety 3D Grass Blades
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

  const skyScene = new THREE.Scene();
  const grassScene = new THREE.Scene();

  const sunDir = new THREE.Vector3(...HERO_SCENE_CONFIG.lighting.sunLightPosition).normalize();

  // BACK LAYER: Sky Dome + 3D Sun + 4 Seamless Ellipsoid-Shaded Sculpted 3D Clouds
  const skyDome = createSkyDome(sunDir);
  skyScene.add(skyDome.mesh);

  const sunObj = createSunGroup();
  skyScene.add(sunObj.group);

  const cloudMat = createSmoothBlenderCloudMaterial(sunDir);
  const cloudNodes = HERO_SCENE_CONFIG.clouds.instances.map((spec) => {
    const built = createSeamlessCloudMesh(spec, cloudMat);
    built.mesh.position.set(0, spec.y, spec.z);
    skyScene.add(built.mesh);
    return { spec, mesh: built.mesh, geometry: built.geometry, wrapHalfWidth: 18 };
  });

  // FRONT LAYER: Sculpted Soft-Green 3D Rolling Hill + Short Velvety 3D Grass Carpet
  const hillObj = createRollingHillMesh(sunDir);
  grassScene.add(hillObj.mesh);

  const grassMaterial = createVelvetGrassMaterial(sunDir);
  const denseGrass = createVelvetGrassCarpet({
    mainTuftCount: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileMainTuftCount
      : HERO_SCENE_CONFIG.grass.desktopMainTuftCount,
    crestTuftCount: isMobile
      ? HERO_SCENE_CONFIG.grass.mobileCrestTuftCount
      : HERO_SCENE_CONFIG.grass.desktopCrestTuftCount,
    xRange: [-10.8, 10.8],
    zRange: [-3.8, 5.6],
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
        node.mesh.position.x = halfW * node.spec.startViewportX;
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
        node.mesh.position.x += node.spec.driftSpeed * dt;
        if (node.mesh.position.x > node.wrapHalfWidth) {
          node.mesh.position.x = -node.wrapHalfWidth;
        }
        node.mesh.position.y =
          node.spec.y + Math.sin(elapsed * 0.4 + node.spec.bobPhase) * node.spec.bobAmplitude;
      }

      const sunPulse = 1 + Math.sin(elapsed * 0.75) * 0.018;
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
      cloudNodes.forEach((n) => n.geometry.dispose());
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
