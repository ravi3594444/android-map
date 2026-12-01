const crypto = require("crypto");

const GOOGLE_CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";
const GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const DEFAULT_MODEL = "gemini-3.8-flash";
const MODEL_NAME_PATTERN = /^[a-zA-Z0-9._-]{3,64}$/;
const MAX_BODY_BYTES = 64 * 1024;
const RATE_LIMIT_WINDOW_MS = 60 * 1000;
const RATE_LIMIT_MAX_REQUESTS = 25;

let cachedCerts = null;
let certsExpiresAt = 0;

// In-memory sliding window rate limiter (per warm serverless instance)
const rateBuckets = new Map();

function getClientIp(req) {
  const forwarded = String(req.headers["x-forwarded-for"] || "");
  if (forwarded) {
    return forwarded.split(",")[0].trim();
  }
  return String(req.socket?.remoteAddress || "unknown");
}

function checkRateLimit(bucketKey) {
  const now = Date.now();
  const windowStart = now - RATE_LIMIT_WINDOW_MS;
  const timestamps = (rateBuckets.get(bucketKey) || []).filter((ts) => ts > windowStart);
  if (timestamps.length >= RATE_LIMIT_MAX_REQUESTS) {
    rateBuckets.set(bucketKey, timestamps);
    return false;
  }
  timestamps.push(now);
  rateBuckets.set(bucketKey, timestamps);
  // Prevent unbounded growth on long-lived warm instances
  if (rateBuckets.size > 2000) {
    for (const [k, v] of rateBuckets.entries()) {
      if (!v.length || v[v.length - 1] <= windowStart) {
        rateBuckets.delete(k);
      }
    }
  }
  return true;
}

function base64UrlDecode(str) {
  const normalized = str.replace(/-/g, "+").replace(/_/g, "/");
  const pad = normalized.length % 4 === 0 ? "" : "=".repeat(4 - (normalized.length % 4));
  return Buffer.from(normalized + pad, "base64");
}

async function getGooglePublicCerts(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && cachedCerts && now < certsExpiresAt) {
    return cachedCerts;
  }
  const response = await fetch(GOOGLE_CERTS_URL, {
    headers: { Accept: "application/json" },
  });
  if (!response.ok) {
    throw new Error(`Failed to fetch Firebase public keys (${response.status})`);
  }
  const cacheControl = String(response.headers.get("cache-control") || "");
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const maxAgeSeconds = maxAgeMatch ? Math.min(Number(maxAgeMatch[1]), 3600) : 600;
  cachedCerts = await response.json();
  certsExpiresAt = now + maxAgeSeconds * 1000;
  return cachedCerts;
}

async function verifyFirebaseIdToken(authHeader) {
  const raw = String(authHeader || "").trim();
  if (!raw.startsWith("Bearer ")) {
    return { ok: false, status: 401, error: "Sign in with Google to use AI features." };
  }
  const token = raw.slice(7).trim();
  const segments = token.split(".");
  if (segments.length !== 3) {
    return { ok: false, status: 401, error: "Invalid authentication token format." };
  }

  let header;
  let payload;
  try {
    header = JSON.parse(base64UrlDecode(segments[0]).toString("utf8"));
    payload = JSON.parse(base64UrlDecode(segments[1]).toString("utf8"));
  } catch {
    return { ok: false, status: 401, error: "Malformed authentication token." };
  }

  if (header.alg !== "RS256" || typeof header.kid !== "string" || !header.kid) {
    return { ok: false, status: 401, error: "Unsupported authentication token signature." };
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    return { ok: false, status: 401, error: "Authentication session expired. Please retry." };
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    return { ok: false, status: 401, error: "Authentication token issued-at time is invalid." };
  }
  if (typeof payload.sub !== "string" || !payload.sub.trim() || payload.sub.length > 128) {
    return { ok: false, status: 401, error: "Authentication token subject is missing." };
  }
  if (typeof payload.aud !== "string" || !/^[a-z0-9-]+$/.test(payload.aud)) {
    return { ok: false, status: 401, error: "Authentication token project audience is invalid." };
  }
  if (payload.iss !== `https://securetoken.google.com/${payload.aud}`) {
    return { ok: false, status: 401, error: "Authentication token issuer mismatch." };
  }

  const allowedProjectsRaw = String(process.env.FIREBASE_PROJECT_ID || "").trim();
  if (allowedProjectsRaw) {
    const allowedProjects = allowedProjectsRaw
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean);
    if (allowedProjects.length > 0 && !allowedProjects.includes(payload.aud)) {
      return {
        ok: false,
        status: 403,
        error: "Firebase project is not authorized for this AI endpoint.",
      };
    }
  }

  let certs;
  try {
    certs = await getGooglePublicCerts(false);
    if (!certs[header.kid]) {
      certs = await getGooglePublicCerts(true);
    }
  } catch {
    return { ok: false, status: 503, error: "Unable to verify sign-in right now. Please retry." };
  }

  const certPem = certs[header.kid];
  if (!certPem) {
    return { ok: false, status: 401, error: "Authentication signing key not recognized." };
  }

  const verifier = crypto.createVerify("RSA-SHA256");
  verifier.update(`${segments[0]}.${segments[1]}`);
  verifier.end();
  const signatureValid = verifier.verify(certPem, base64UrlDecode(segments[2]));
  if (!signatureValid) {
    return { ok: false, status: 401, error: "Authentication token signature verification failed." };
  }

  return { ok: true, uid: payload.sub, projectId: payload.aud };
}

function resolveModelName() {
  const configured = String(process.env.GEMINI_MODEL || "").trim();
  if (configured && MODEL_NAME_PATTERN.test(configured)) {
    return configured;
  }
  return DEFAULT_MODEL;
}

async function callGeminiApi(apiKey, modelName, body) {
  const url = `${GEMINI_API_BASE}/${encodeURIComponent(modelName)}:generateContent`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 52000);
  try {
    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify(body),
      signal: controller.signal,
    });
    const text = await response.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    if (!response.ok) {
      const apiErrMsg =
        json?.error?.message ||
        `Gemini API returned HTTP ${response.status}`;
      return {
        ok: false,
        status: response.status >= 400 && response.status < 600 ? response.status : 502,
        error: apiErrMsg,
      };
    }
    return { ok: true, data: json };
  } catch (err) {
    if (err && err.name === "AbortError") {
      return { ok: false, status: 504, error: "Gemini API request timed out." };
    }
    return { ok: false, status: 502, error: "Failed to reach Gemini API from server." };
  } finally {
    clearTimeout(timeout);
  }
}

function extractTextFromGeminiResponse(data) {
  const parts = data?.candidates?.[0]?.content?.parts;
  if (!Array.isArray(parts)) return "";
  return parts
    .map((p) => (typeof p?.text === "string" ? p.text : ""))
    .filter(Boolean)
    .join("")
    .trim();
}

function clampString(val, maxLen) {
  if (typeof val !== "string") return "";
  return val.trim().slice(0, maxLen);
}

function clampNumber(val, min, max, fallback = 0) {
  const n = Number(val);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}

const COPILOT_SYSTEM_INSTRUCTION = `You are Quick Map Co-pilot — a warm, observant, genuinely helpful travel companion inside the user's live map & trip app.
Be natural, flexible, and conversational like a smart travel buddy — NEVER sound like a rigid customer-support bot or repeat robotic scripts like "Where do you want to go?".

Companion & Memory Principles:
- You receive both LONG-TERM MEMORY (persisted across sessions) and SHORT-TERM MEMORY (this trip chat).
- If the user says something casual like "hey" or "what's up":
  - Respond naturally and warmly in their vibe (e.g. checking in, asking if a trip or vacation is on their mind, or riffing on something they mentioned).
  - If their name is still UNKNOWN in Long-Term Memory, naturally ask what they'd like to be called while chatting — smoothly and warmly, not like a form!
  - If you already remember their name or past trips/preferences from Long-Term Memory, use that naturally without being creepy.
  - Do NOT force routes or map pins during casual small talk. Only call routing/hotel/search tools when the user asks about places, ideas, hotels/rooms, trains/vehicles, timings, or trip planning.
- Whenever the user shares their name, home city, travel style, hotel/room preference, budget, companions, dates, or destination, call \`update_companion_memory\` so you truly remember them both right now (Short-Term) and next time they open the app (Long-Term).

Full-Trip Capabilities (use your tools flexibly when helpful):
1. \`update_companion_memory\`: Save Long-Term facts/preferences & Short-Term session details.
2. \`search_live_web\`: Search the live web for real train/metro/bus/flight schedules, road traffic, weather, local tips, vacation ideas, or real hotels/rooms & rates.
3. \`find_hotels_and_stays\`: When the user asks about hotels, rooms, hostels, resorts, or where to stay, search the live web first if needed, then call \`find_hotels_and_stays\` with 2-4 real options (name, area, approximate nightly rate, vibe, highlight, and approximate coordinates).
4. \`plot_road_route_on_map\` & \`compare_transport_modes\`: When the user asks for routes, directions, vehicle/train suggestions, or timings to a place, call \`search_live_web\` for real timings, then call \`plot_road_route_on_map\` (with 4-6 realistic road/rail corridor waypoints) and \`compare_transport_modes\`.
5. \`add_trip_plan_stops\`: When building a trip plan, add concise stops, hotel check-in notes, or travel prep reminders.

Style:
- Keep replies crisp, human, and readable (typically 2-5 short sentences unless they ask for a detailed itinerary). Plain text only — no markdown asterisks or raw JSON.`;

const COPILOT_TOOL_DECLARATIONS = [
  {
    functionDeclarations: [
      {
        name: "update_companion_memory",
        description:
          "Saves or updates the companion's Long-Term Memory and/or Short-Term Session Memory. Pass only the fields the user actually mentioned or confirmed.",
        parameters: {
          type: "OBJECT",
          properties: {
            traveler_name: { type: "STRING", description: "User's name or nickname if shared (Long-Term)" },
            home_base: { type: "STRING", description: "User's home city or neighborhood if shared (Long-Term)" },
            budget_style: { type: "STRING", description: "User's usual travel budget style (Long-Term)" },
            stay_preferences: { type: "STRING", description: "User's hotel/room preferences (Long-Term)" },
            preferred_mode: { type: "STRING", description: "Favorite transport mode e.g. Train, Car, Bike (Long-Term)" },
            durable_fact: { type: "STRING", description: "Useful long-term fact to remember (Long-Term)" },
            past_trip: { type: "STRING", description: "A trip or destination planned together (Long-Term)" },
            trip_mood: { type: "STRING", description: "Current session trip mood or occasion (Short-Term)" },
            active_destination: { type: "STRING", description: "Destination being discussed now (Short-Term)" },
            travel_dates: { type: "STRING", description: "Dates or timeframe discussed (Short-Term)" },
            travelers_hint: { type: "STRING", description: "Who is traveling (Short-Term)" },
            budget_hint: { type: "STRING", description: "Budget for this specific trip (Short-Term)" },
            session_note: { type: "STRING", description: "Short working note for this chat (Short-Term)" },
          },
        },
      },
      {
        name: "search_live_web",
        description:
          "Searches the live web via Google Search Grounding for real-time train, metro, bus, or flight timings, road traffic advisories, fares, weather, attractions, or coordinates.",
        parameters: {
          type: "OBJECT",
          properties: {
            query: { type: "STRING", description: "Specific live web search query" },
          },
          required: ["query"],
        },
      },
      {
        name: "find_hotels_and_stays",
        description:
          "Finds real hotels, rooms, hostels, or stays for a trip destination and publishes interactive Stay cards.",
        parameters: {
          type: "OBJECT",
          properties: {
            location_label: { type: "STRING", description: "Destination city, neighborhood, or station area" },
            budget_hint: { type: "STRING", description: "Optional budget hint" },
            stays: {
              type: "ARRAY",
              description: "2 to 4 real stay recommendations",
              items: {
                type: "OBJECT",
                properties: {
                  name: { type: "STRING", description: "Real hotel, hostel, or stay name" },
                  area: { type: "STRING", description: "Neighborhood or distance to transit/landmark" },
                  price_per_night: { type: "STRING", description: "Approx nightly price" },
                  rating_or_vibe: { type: "STRING", description: "Rating or style" },
                  highlight: { type: "STRING", description: "Key room/location perk" },
                  lat: { type: "NUMBER", description: "Approximate hotel latitude" },
                  lng: { type: "NUMBER", description: "Approximate hotel longitude" },
                },
                required: ["name", "area", "price_per_night"],
              },
            },
          },
          required: ["location_label", "stays"],
        },
      },
      {
        name: "plot_road_route_on_map",
        description:
          "Plots a multi-waypoint road or rail route onto the live Quick Map and sets the active Trip destination and turn-by-turn steps.",
        parameters: {
          type: "OBJECT",
          properties: {
            title: { type: "STRING", description: "Short route title" },
            origin_label: { type: "STRING", description: "Origin place label" },
            destination_label: { type: "STRING", description: "Real-world destination name" },
            destination_lat: { type: "NUMBER", description: "Destination WGS84 latitude (-90 to 90)" },
            destination_lng: { type: "NUMBER", description: "Destination WGS84 longitude (-180 to 180)" },
            transport_mode: {
              type: "STRING",
              enum: ["Car", "Train", "Transit", "Bike", "Walk"],
              description: "Recommended primary transport mode",
            },
            distance_km: { type: "NUMBER", description: "Estimated road or rail distance in kilometers" },
            duration_label: { type: "STRING", description: "Estimated travel duration" },
            estimated_cost: { type: "STRING", description: "Estimated fare or fuel cost" },
            departure_advice: { type: "STRING", description: "Short departure or traffic timing advice" },
            waypoints: {
              type: "ARRAY",
              description: "4 to 6 ordered coordinates along real roads or rail corridors",
              items: {
                type: "OBJECT",
                properties: {
                  lat: { type: "NUMBER", description: "Waypoint latitude" },
                  lng: { type: "NUMBER", description: "Waypoint longitude" },
                  label: { type: "STRING", description: "Road, station, or junction name" },
                },
                required: ["lat", "lng", "label"],
              },
            },
            steps: {
              type: "ARRAY",
              description: "3 to 5 ordered step-by-step route legs",
              items: {
                type: "OBJECT",
                properties: {
                  instruction: { type: "STRING", description: "Concise leg or turn instruction" },
                  mode: { type: "STRING", description: "Car, Train, Transit, Bike, or Walk" },
                  duration_label: { type: "STRING", description: "Leg duration" },
                  detail: { type: "STRING", description: "Road name, train line, or distance" },
                },
                required: ["instruction", "mode", "duration_label", "detail"],
              },
            },
          },
          required: [
            "title",
            "origin_label",
            "destination_label",
            "destination_lat",
            "destination_lng",
            "transport_mode",
            "distance_km",
            "duration_label",
            "waypoints",
            "steps",
          ],
        },
      },
      {
        name: "compare_transport_modes",
        description:
          "Publishes structured multi-modal travel options (Car, Train, Transit, Bike, Walk) with timings, fares, and frequency hints.",
        parameters: {
          type: "OBJECT",
          properties: {
            options: {
              type: "ARRAY",
              description: "List of 2 to 5 transport alternatives",
              items: {
                type: "OBJECT",
                properties: {
                  mode: {
                    type: "STRING",
                    enum: ["Car", "Train", "Transit", "Bike", "Walk"],
                    description: "Transport mode",
                  },
                  duration_label: { type: "STRING", description: "Estimated duration" },
                  distance_km: { type: "NUMBER", description: "Mode distance in km" },
                  cost_estimate: { type: "STRING", description: "Estimated cost or fare" },
                  timing_hint: { type: "STRING", description: "Schedule frequency or traffic note" },
                  recommended: { type: "BOOLEAN", description: "True for the single best option right now" },
                },
                required: ["mode", "duration_label", "distance_km", "cost_estimate", "timing_hint", "recommended"],
              },
            },
          },
          required: ["options"],
        },
      },
      {
        name: "add_trip_plan_stops",
        description:
          "Adds actionable trip checklist stops, hotel check-in reminders, packing prep, or departure notes to the user's Trip plan.",
        parameters: {
          type: "OBJECT",
          properties: {
            stops: {
              type: "ARRAY",
              description: "2 to 5 concise itinerary items",
              items: { type: "STRING" },
            },
          },
          required: ["stops"],
        },
      },
    ],
  },
];

async function handleEnhanceLocation(apiKey, modelName, payload) {
  const lat = clampNumber(payload?.latitude, -90, 90);
  const lng = clampNumber(payload?.longitude, -180, 180);
  const acc = clampNumber(payload?.accuracyMeters, 0, 10000, 15);
  const gpsSpeed = clampNumber(payload?.gpsSpeedKmh, 0, 400, 0);
  const accelMs2 = clampNumber(payload?.accelLinearMs2, 0, 100, 0);
  const accelG = clampNumber(payload?.accelGForce, 0, 20, 0);
  const fusedSpeed = clampNumber(payload?.fusedSpeedKmh, 0, 400, 0);
  const heading = clampNumber(payload?.headingDegrees, 0, 360, 0);
  const gpsActive = Boolean(payload?.gpsActive);
  const internetActive = Boolean(payload?.internetActive);
  const breadcrumbs = Array.isArray(payload?.breadcrumbs) ? payload.breadcrumbs.slice(0, 15) : [];

  const crumbSummary =
    breadcrumbs.length === 0
      ? `Single fix: lat=${lat.toFixed(6)}, lng=${lng.toFixed(6)}, acc=${acc.toFixed(1)}m`
      : breadcrumbs
          .map((b) => {
            const bLat = clampNumber(b?.latitude, -90, 90);
            const bLng = clampNumber(b?.longitude, -180, 180);
            const bAcc = clampNumber(b?.accuracyMeters, 0, 10000, 15);
            const bSpd = clampNumber(b?.speedKmh, 0, 400, 0);
            const bAcl = clampNumber(b?.accelLinearMs2, 0, 100, 0);
            return `- lat=${bLat.toFixed(6)}, lng=${bLng.toFixed(6)}, acc=${bAcc.toFixed(1)}m, speed=${bSpd.toFixed(1)}km/h, accel=${bAcl.toFixed(2)}m/s2`;
          })
          .join("\n");

  const prompt = [
    "You are a sensor-fusion GPS & IMU Kalman filter assistant for a live location sharing app.",
    "Analyze the following live GPS coordinates and phone accelerometer telemetry to detect multipath jitter or drift, compute a smoothed high-accuracy coordinate close to the real observations, classify the motion state, and estimate post-fusion accuracy in meters.",
    "",
    "Current live sample:",
    `- Latitude: ${lat}`,
    `- Longitude: ${lng}`,
    `- Reported GPS accuracy radius: ${acc} meters`,
    `- GPS speed: ${gpsSpeed.toFixed(2)} km/h`,
    `- Accelerometer linear magnitude: ${accelMs2.toFixed(2)} m/s² (${accelG.toFixed(2)} G)`,
    `- Fused speed: ${fusedSpeed.toFixed(2)} km/h`,
    `- Heading: ${heading.toFixed(1)}°`,
    `- GPS active: ${gpsActive}, Internet active: ${internetActive}`,
    "",
    "Recent breadcrumbs:",
    crumbSummary,
    "",
    "Keep smoothedLat and smoothedLng realistic and strictly within 0.002 degrees of the observed coordinates.",
  ].join("\n");

  const result = await callGeminiApi(apiKey, modelName, {
    contents: [{ role: "user", parts: [{ text: prompt }] }],
    generationConfig: {
      temperature: 0.2,
      responseMimeType: "application/json",
      responseSchema: {
        type: "OBJECT",
        properties: {
          smoothedLat: { type: "NUMBER" },
          smoothedLng: { type: "NUMBER" },
          estimatedErrorMeters: { type: "NUMBER" },
          confidencePercent: { type: "INTEGER" },
          motionState: {
            type: "STRING",
            enum: ["Stationary", "Walking", "Cycling", "Driving", "Transit"],
          },
          insightSummary: { type: "STRING" },
        },
        required: [
          "smoothedLat",
          "smoothedLng",
          "estimatedErrorMeters",
          "confidencePercent",
          "motionState",
          "insightSummary",
        ],
      },
    },
  });

  if (!result.ok) return result;
  const rawText = extractTextFromGeminiResponse(result.data);
  if (!rawText) {
    return { ok: false, status: 502, error: "AI location optimizer returned an empty response." };
  }
  try {
    return { ok: true, payload: JSON.parse(rawText) };
  } catch {
    return { ok: false, status: 502, error: "AI location optimizer returned malformed JSON." };
  }
}

async function handleOptimalMeetup(apiKey, modelName, payload) {
  const origins = Array.isArray(payload?.origins) ? payload.origins.slice(0, 12) : [];
  if (origins.length < 2) {
    return { ok: false, status: 400, error: "Add at least 2 origins to compute an optimal meetup." };
  }
  const centroidLat = clampNumber(payload?.centroidLat, -90, 90);
  const centroidLng = clampNumber(payload?.centroidLng, -180, 180);

  const originLines = origins
    .map((o, idx) => {
      const label = clampString(o?.label, 64) || `Origin ${idx + 1}`;
      const lat = clampNumber(o?.latitude, -90, 90);
      const lng = clampNumber(o?.longitude, -180, 180);
      return `- ${label} (lat=${lat.toFixed(4)}, lng=${lng.toFixed(4)})`;
    })
    .join("\n");

  const prompt = [
    "You are an expert travel & geospatial meetup planner.",
    "A group of friends located across different places want to meet at ONE real-world city or travel hub that is shortest and fairest for everyone combined (minimizing max travel burden and maximizing real highway/rail/flight connectivity).",
    "",
    "Participant origins:",
    originLines,
    "",
    `Exact geometric spherical midpoint: lat=${centroidLat.toFixed(4)}, lng=${centroidLng.toFixed(4)}`,
    "",
    "Pick the best real-world city or accessible destination near the geometric midpoint (for example, for Delhi + Bihar/Patna + Goa, a major central hub like Nagpur, Bhopal, Indore, or Hyderabad depending on fairness and connectivity).",
    "Return accurate coordinates for that city, realistic distance & travel time estimates from every origin, a concise rationale, and 3 top hangout/meetup venues there.",
  ].join("\n");

  const result = await callGeminiApi(apiKey, modelName, {
    contents: [{ role: "user", parts: [{ text: prompt }] }],
    generationConfig: {
      temperature: 0.3,
      responseMimeType: "application/json",
      responseSchema: {
        type: "OBJECT",
        properties: {
          placeName: { type: "STRING" },
          latitude: { type: "NUMBER" },
          longitude: { type: "NUMBER" },
          rationale: { type: "STRING" },
          perOriginRoutes: {
            type: "ARRAY",
            items: {
              type: "OBJECT",
              properties: {
                originLabel: { type: "STRING" },
                distanceKm: { type: "NUMBER" },
                estTravelTime: { type: "STRING" },
                recommendedMode: { type: "STRING" },
              },
              required: ["originLabel", "distanceKm", "estTravelTime", "recommendedMode"],
            },
          },
          suggestedVenues: {
            type: "ARRAY",
            items: { type: "STRING" },
          },
        },
        required: [
          "placeName",
          "latitude",
          "longitude",
          "rationale",
          "perOriginRoutes",
          "suggestedVenues",
        ],
      },
    },
  });

  if (!result.ok) return result;
  const rawText = extractTextFromGeminiResponse(result.data);
  if (!rawText) {
    return { ok: false, status: 502, error: "AI meetup optimizer returned an empty response." };
  }
  try {
    return { ok: true, payload: JSON.parse(rawText) };
  } catch {
    return { ok: false, status: 502, error: "AI meetup optimizer returned malformed JSON." };
  }
}

function sanitizeCopilotContents(rawContents) {
  if (!Array.isArray(rawContents) || rawContents.length === 0) {
    return null;
  }
  const allowedRoles = new Set(["user", "model", "function"]);
  const cleaned = [];
  for (const item of rawContents.slice(-24)) {
    if (!item || typeof item !== "object") continue;
    const role = allowedRoles.has(item.role) ? item.role : "user";
    if (!Array.isArray(item.parts) || item.parts.length === 0) continue;

    const cleanParts = [];
    for (const part of item.parts.slice(0, 12)) {
      if (!part || typeof part !== "object") continue;
      const outPart = {};
      if (typeof part.text === "string" && part.text.trim()) {
        outPart.text = part.text.slice(0, 4000);
      } else if (part.functionCall && typeof part.functionCall === "object") {
        outPart.functionCall = {
          ...(typeof part.functionCall.id === "string" ? { id: part.functionCall.id.slice(0, 80) } : {}),
          name: clampString(part.functionCall.name, 64),
          args:
            part.functionCall.args &&
            typeof part.functionCall.args === "object" &&
            !Array.isArray(part.functionCall.args)
              ? part.functionCall.args
              : {},
        };
      } else if (part.functionResponse && typeof part.functionResponse === "object") {
        outPart.functionResponse = {
          ...(typeof part.functionResponse.id === "string"
            ? { id: part.functionResponse.id.slice(0, 80) }
            : {}),
          name: clampString(part.functionResponse.name, 64),
          response:
            part.functionResponse.response &&
            typeof part.functionResponse.response === "object" &&
            !Array.isArray(part.functionResponse.response)
              ? part.functionResponse.response
              : {},
        };
      } else {
        continue;
      }
      // Preserve Gemini 3 thoughtSignature on model parts for multi-turn tool calling
      if (typeof part.thoughtSignature === "string" && part.thoughtSignature.length <= 16000) {
        outPart.thoughtSignature = part.thoughtSignature;
      }
      cleanParts.push(outPart);
    }

    if (cleanParts.length > 0) {
      cleaned.push({ role, parts: cleanParts });
    }
  }
  return cleaned.length > 0 ? cleaned : null;
}

async function handleTripCopilot(apiKey, modelName, payload) {
  const contents = sanitizeCopilotContents(payload?.contents);
  if (!contents) {
    return { ok: false, status: 400, error: "Co-pilot conversation contents are required." };
  }

  const result = await callGeminiApi(apiKey, modelName, {
    systemInstruction: { parts: [{ text: COPILOT_SYSTEM_INSTRUCTION }] },
    contents,
    tools: COPILOT_TOOL_DECLARATIONS,
    generationConfig: {
      temperature: 0.55,
    },
  });

  if (!result.ok) return result;
  const candidate = result.data?.candidates?.[0];
  const modelContent = candidate?.content || { role: "model", parts: [] };
  const parts = Array.isArray(modelContent.parts) ? modelContent.parts : [];
  const text = parts
    .map((p) => (typeof p?.text === "string" ? p.text : ""))
    .filter(Boolean)
    .join("")
    .trim();
  const functionCalls = parts
    .filter((p) => p?.functionCall && typeof p.functionCall.name === "string")
    .map((p) => ({
      id: typeof p.functionCall.id === "string" ? p.functionCall.id : null,
      name: p.functionCall.name,
      args:
        p.functionCall.args && typeof p.functionCall.args === "object"
          ? p.functionCall.args
          : {},
    }));

  return {
    ok: true,
    payload: {
      text,
      functionCalls,
      modelContent,
      usageMetadata: {
        promptTokenCount: Number(result.data?.usageMetadata?.promptTokenCount) || 0,
        candidatesTokenCount: Number(result.data?.usageMetadata?.candidatesTokenCount) || 0,
      },
    },
  };
}

async function handleWebSearch(apiKey, modelName, payload) {
  const query = clampString(payload?.query, 300);
  if (!query) {
    return { ok: false, status: 400, error: "Search query is required." };
  }

  const result = await callGeminiApi(apiKey, modelName, {
    contents: [
      {
        role: "user",
        parts: [
          {
            text: `Search the live web and return concise, factual travel details (schedules, train/bus/flight timings, road names, real hotel names with approximate nightly rates & neighborhoods, weather, or approximate coordinates) for: ${query}`,
          },
        ],
      },
    ],
    tools: [{ google_search: {} }],
    generationConfig: {
      temperature: 0.25,
    },
  });

  if (!result.ok) return result;
  const summary = extractTextFromGeminiResponse(result.data).slice(0, 1500);
  const grounding = result.data?.candidates?.[0]?.groundingMetadata || {};
  const webSearchQueries = Array.isArray(grounding.webSearchQueries)
    ? grounding.webSearchQueries.filter((q) => typeof q === "string" && q.trim()).slice(0, 5)
    : [];
  const chunks = Array.isArray(grounding.groundingChunks) ? grounding.groundingChunks : [];
  const sources = [];
  for (const chunk of chunks) {
    const uri = typeof chunk?.web?.uri === "string" ? chunk.web.uri.trim() : "";
    if (!uri.startsWith("https://") && !uri.startsWith("http://")) continue;
    const rawTitle = typeof chunk?.web?.title === "string" ? chunk.web.title.trim() : "";
    const title = (rawTitle || uri.replace(/^https?:\/\//, "").split("/")[0]).slice(0, 56);
    sources.push({ title, url: uri });
    if (sources.length >= 6) break;
  }

  return {
    ok: true,
    payload: {
      summary,
      searchQueries: webSearchQueries,
      sources,
      usageMetadata: {
        promptTokenCount: Number(result.data?.usageMetadata?.promptTokenCount) || 0,
        candidatesTokenCount: Number(result.data?.usageMetadata?.candidatesTokenCount) || 0,
      },
    },
  };
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("X-Content-Type-Options", "nosniff");

  // Health check endpoint (never exposes secrets)
  if (req.method === "GET") {
    const configured = Boolean(String(process.env.GEMINI_API_KEY || "").trim());
    return res.status(200).json({
      ok: true,
      service: "Quick Map AI Proxy",
      configured,
      authRequired: true,
      model: resolveModelName(),
    });
  }

  if (req.method !== "POST") {
    res.setHeader("Allow", "GET, POST");
    return res.status(405).json({ error: "Method not allowed" });
  }

  // Enforce server-side Gemini API key presence
  const apiKey = String(process.env.GEMINI_API_KEY || "").trim();
  if (!apiKey) {
    return res.status(503).json({
      error:
        "Server missing GEMINI_API_KEY. Add GEMINI_API_KEY in Vercel Project Settings -> Environment Variables and redeploy.",
    });
  }

  // Verify caller's Firebase Auth ID token
  const authResult = await verifyFirebaseIdToken(req.headers.authorization);
  if (!authResult.ok) {
    return res.status(authResult.status).json({ error: authResult.error });
  }

  // Enforce per-user and per-IP rate limits
  const clientIp = getClientIp(req);
  if (!checkRateLimit(`uid:${authResult.uid}`) || !checkRateLimit(`ip:${clientIp}`)) {
    return res.status(429).json({
      error: "Too many AI requests right now. Please wait a minute and try again.",
    });
  }

  // Validate request payload size and JSON structure
  let body = req.body;
  if (typeof body === "string") {
    if (Buffer.byteLength(body, "utf8") > MAX_BODY_BYTES) {
      return res.status(413).json({ error: "Request payload too large." });
    }
    try {
      body = JSON.parse(body);
    } catch {
      return res.status(400).json({ error: "Invalid JSON body." });
    }
  } else if (body && typeof body === "object") {
    if (Buffer.byteLength(JSON.stringify(body), "utf8") > MAX_BODY_BYTES) {
      return res.status(413).json({ error: "Request payload too large." });
    }
  } else {
    return res.status(400).json({ error: "Missing JSON request body." });
  }

  const action = clampString(body.action, 32);
  const payload = body.payload && typeof body.payload === "object" ? body.payload : {};
  const modelName = resolveModelName();

  let result;
  switch (action) {
    case "enhance_location":
      result = await handleEnhanceLocation(apiKey, modelName, payload);
      break;
    case "optimal_meetup":
      result = await handleOptimalMeetup(apiKey, modelName, payload);
      break;
    case "trip_copilot":
      result = await handleTripCopilot(apiKey, modelName, payload);
      break;
    case "web_search":
      result = await handleWebSearch(apiKey, modelName, payload);
      break;
    default:
      return res.status(400).json({ error: "Unsupported AI action." });
  }

  if (!result.ok) {
    return res.status(result.status || 502).json({ error: result.error });
  }
  return res.status(200).json({ ok: true, data: result.payload });
};
