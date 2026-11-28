/**
 * Wayline Node.js WebSocket Live Location Relay
 * Run with: npm install && npm start
 * Streams validated real-time GPS + accelerometer telemetry frames between mutually connected friends.
 */
const { WebSocketServer, WebSocket } = require("ws");

const PORT = Number(process.env.PORT) || 8090;
const MAX_PAYLOAD_BYTES = 16 * 1024;
const HEARTBEAT_INTERVAL_MS = 30_000;
const MIN_LOCATION_INTERVAL_MS = 250;

const wss = new WebSocketServer({
  port: PORT,
  maxPayload: MAX_PAYLOAD_BYTES,
});

// Map<userId, { ws, friends: Set<string>, lastPayload: object | null, lastFrameAt: number }>
const clients = new Map();

function safeSend(ws, payload) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(payload));
  }
}

function isValidCoordinate(lat, lng) {
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return false;
  if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return false;
  // Reject uninitialized Null Island (0, 0) frames
  if (Math.abs(lat) < 0.0001 && Math.abs(lng) < 0.0001) return false;
  return true;
}

function clampFinite(val, min, max, fallback = 0) {
  const num = Number(val);
  if (!Number.isFinite(num)) return fallback;
  return Math.min(max, Math.max(min, num));
}

function sanitizeId(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (trimmed.length === 0 || trimmed.length > 128) return "";
  return trimmed;
}

function sanitizeFriendSet(rawList) {
  const set = new Set();
  if (!Array.isArray(rawList)) return set;
  for (const item of rawList.slice(0, 200)) {
    const id = sanitizeId(item);
    if (id) set.add(id);
  }
  return set;
}

function isMutualFriend(uidA, entryA, uidB, entryB) {
  if (!entryA || !entryB) return false;
  return entryA.friends.has(uidB) && entryB.friends.has(uidA);
}

wss.on("connection", (ws) => {
  let registeredUid = null;
  ws.isAlive = true;

  ws.on("pong", () => {
    ws.isAlive = true;
  });

  ws.on("message", (raw) => {
    try {
      const msg = JSON.parse(raw.toString());
      if (!msg || typeof msg !== "object") {
        safeSend(ws, { type: "ERROR", message: "Invalid message object" });
        return;
      }

      if (msg.type === "REGISTER") {
        const uid = sanitizeId(msg.userId);
        if (!uid) {
          safeSend(ws, { type: "ERROR", message: "Valid userId required" });
          return;
        }
        registeredUid = uid;
        const friendSet = sanitizeFriendSet(msg.friendUids);
        const prevEntry = clients.get(registeredUid);
        const preservedPayload = prevEntry ? prevEntry.lastPayload : null;

        // Close superseded stale socket for the same user cleanly
        if (prevEntry && prevEntry.ws !== ws && prevEntry.ws.readyState === WebSocket.OPEN) {
          try {
            prevEntry.ws.close(1000, "Replaced by newer session");
          } catch (_) {
            // Ignore close race
          }
        }

        const currentEntry = {
          ws,
          friends: friendSet,
          lastPayload: preservedPayload,
          lastFrameAt: 0,
        };
        clients.set(registeredUid, currentEntry);

        safeSend(ws, {
          type: "REGISTERED",
          userId: registeredUid,
          serverTime: Date.now(),
        });

        // Push cached last-known locations of mutually connected friends immediately
        for (const friendUid of friendSet) {
          const friendClient = clients.get(friendUid);
          if (
            friendClient &&
            friendClient.lastPayload &&
            isMutualFriend(registeredUid, currentEntry, friendUid, friendClient)
          ) {
            safeSend(ws, friendClient.lastPayload);
          }
        }
        return;
      }

      if (msg.type === "UPDATE_FRIENDS" && registeredUid) {
        const entry = clients.get(registeredUid);
        if (!entry || entry.ws !== ws) return;
        entry.friends = sanitizeFriendSet(msg.friendUids);
        return;
      }

      if (msg.type === "LOCATION_UPDATE" && registeredUid) {
        const entry = clients.get(registeredUid);
        if (!entry || entry.ws !== ws) return;

        const now = Date.now();
        if (now - entry.lastFrameAt < MIN_LOCATION_INTERVAL_MS) {
          return; // Drop excessive burst frames
        }

        const lat = Number(msg.latitude);
        const lng = Number(msg.longitude);
        if (!isValidCoordinate(lat, lng)) {
          safeSend(ws, { type: "ERROR", message: "Invalid GPS coordinates" });
          return;
        }

        const frame = {
          type: "FRIEND_LOCATION",
          userId: registeredUid,
          displayName: typeof msg.displayName === "string" ? msg.displayName.trim().slice(0, 60) : "",
          latitude: lat,
          longitude: lng,
          accuracyMeters: clampFinite(msg.accuracyMeters, 0, 100_000, 20),
          speedKmh: clampFinite(msg.speedKmh, 0, 1_500, 0),
          heading: ((clampFinite(msg.heading, -360, 720, 0) % 360) + 360) % 360,
          accelMagnitude: clampFinite(msg.accelMagnitude, 0, 100, 0),
          gpsActive: Boolean(msg.gpsActive),
          internetActive: Boolean(msg.internetActive),
          timestampMs: now,
        };

        entry.lastPayload = frame;
        entry.lastFrameAt = now;

        // Broadcast only to mutually connected peers who subscribe to this user
        for (const [peerUid, peer] of clients.entries()) {
          if (peer.ws !== ws && isMutualFriend(registeredUid, entry, peerUid, peer)) {
            safeSend(peer.ws, frame);
          }
        }
      }
    } catch (_) {
      safeSend(ws, { type: "ERROR", message: "Invalid JSON frame" });
    }
  });

  ws.on("close", () => {
    if (!registeredUid) return;
    const entry = clients.get(registeredUid);
    // Guard against race condition where a newer socket already replaced this connection
    if (!entry || entry.ws !== ws) return;

    if (entry.lastPayload) {
      const offlineFrame = {
        ...entry.lastPayload,
        internetActive: false,
        timestampMs: Date.now(),
      };
      for (const [peerUid, peer] of clients.entries()) {
        if (peer.ws !== ws && isMutualFriend(registeredUid, entry, peerUid, peer)) {
          safeSend(peer.ws, offlineFrame);
        }
      }
    }
    clients.delete(registeredUid);
  });
});

// Server-side ping/pong heartbeat to prune stale mobile connections
const heartbeatTimer = setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.isAlive === false) {
      ws.terminate();
      continue;
    }
    ws.isAlive = false;
    ws.ping();
  }
}, HEARTBEAT_INTERVAL_MS);

wss.on("close", () => {
  clearInterval(heartbeatTimer);
});

console.log(`Wayline Node.js WebSocket Relay listening on ws://0.0.0.0:${PORT}`);
