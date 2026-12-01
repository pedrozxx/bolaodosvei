const http = require("http");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const PORT = process.env.PORT || 3000;
const DEFAULT_DATA_FILE = path.join(__dirname, "salas_db.json");
const MAX_BODY_BYTES = 256 * 1024;
const MAX_AVATAR_BASE64_LENGTH = 32 * 1024;
const MAX_CHAT_MESSAGES = 100;
const MAX_CHAT_TEXT_LENGTH = 500;
const DEFAULT_RATE_LIMIT_MAX = 60;
const DEFAULT_RATE_LIMIT_WINDOW_MS = 60 * 1000;
const DEFAULT_CHAT_COOLDOWN_MS = 2 * 1000;
const DEFAULT_MAX_ROOMS = 500;
const DEFAULT_MAX_PARTICIPANTS_PER_ROOM = 100;
const RESERVED_KEYS = new Set(["__proto__", "constructor", "prototype"]);

function isReservedKey(key) {
  return RESERVED_KEYS.has(key) || RESERVED_KEYS.has(key.toLowerCase());
}

function hashPin(pin) {
  const salt = crypto.randomBytes(16).toString("hex");
  const digest = crypto.createHash("sha256").update(`${salt}:${pin}`).digest("hex");
  return `sha256:${salt}:${digest}`;
}

function verifyPin(pin, storedHash) {
  if (typeof pin !== "string" || typeof storedHash !== "string") return false;
  const parts = storedHash.split(":");
  if (parts.length !== 3 || parts[0] !== "sha256") return false;
  const [, salt, expectedHex] = parts;
  const actualHex = crypto.createHash("sha256").update(`${salt}:${pin}`).digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "hex");
  const actualBuf = Buffer.from(actualHex, "hex");
  if (expectedBuf.length === 0 || expectedBuf.length !== actualBuf.length) return false;
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

function getRequestPin(req) {
  const raw = req.headers["x-room-pin"];
  if (Array.isArray(raw)) return (raw[0] || "").trim();
  return typeof raw === "string" ? raw.trim() : "";
}

function getClientIp(req) {
  const xff = req.headers["x-forwarded-for"];
  if (typeof xff === "string" && xff.trim()) {
    return xff.split(",")[0].trim();
  }
  return (req.socket && req.socket.remoteAddress) || "unknown";
}

function readJsonBody(req, res) {
  return new Promise((resolve) => {
    const chunks = [];
    let totalBytes = 0;
    let settled = false;

    req.on("data", (chunk) => {
      if (settled) return;
      totalBytes += chunk.length;
      if (totalBytes > MAX_BODY_BYTES) {
        settled = true;
        res.writeHead(413);
        res.end(JSON.stringify({ error: "Payload muito grande" }));
        req.destroy();
        resolve(null);
        return;
      }
      chunks.push(chunk);
    });

    req.on("error", (err) => {
      if (settled) return;
      settled = true;
      console.error("Erro na requisição:", err.message);
      if (!res.headersSent) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Erro ao ler requisição" }));
      } else if (!res.writableEnded) {
        res.end();
      }
      resolve(null);
    });

    req.on("end", () => {
      if (settled) return;
      settled = true;
      let payload;
      try {
        const body = Buffer.concat(chunks).toString("utf8");
        payload = JSON.parse(body);
      } catch (err) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "JSON inválido" }));
        resolve(null);
        return;
      }

      if (payload === null || typeof payload !== "object" || Array.isArray(payload)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Payload deve ser um objeto JSON" }));
        resolve(null);
        return;
      }

      resolve(payload);
    });
  });
}

function createAppServer(options = {}) {
  const dataFile = options.dataFile || DEFAULT_DATA_FILE;
  const maxRequestsPerWindow = options.maxRequestsPerWindow ?? DEFAULT_RATE_LIMIT_MAX;
  const rateWindowMs = options.rateWindowMs ?? DEFAULT_RATE_LIMIT_WINDOW_MS;
  const chatCooldownMs = options.chatCooldownMs ?? DEFAULT_CHAT_COOLDOWN_MS;
  const maxRooms = options.maxRooms ?? DEFAULT_MAX_ROOMS;
  const maxParticipantsPerRoom = options.maxParticipantsPerRoom ?? DEFAULT_MAX_PARTICIPANTS_PER_ROOM;

  function loadDb() {
    try {
      if (fs.existsSync(dataFile)) {
        const parsed = JSON.parse(fs.readFileSync(dataFile, "utf8"));
        if (parsed && typeof parsed === "object" && parsed.salas && typeof parsed.salas === "object") {
          return parsed;
        }
      }
    } catch (e) {
      console.error("Erro ao ler banco:", e.message);
    }
    return { salas: {} };
  }

  let saveQueue = Promise.resolve();

  function saveDb(dbSnapshot) {
    const tmpFile = `${dataFile}.tmp`;
    const serialized = JSON.stringify(dbSnapshot, null, 2);
    const run = saveQueue.then(async () => {
      await fs.promises.writeFile(tmpFile, serialized, "utf8");
      await fs.promises.rename(tmpFile, dataFile);
    });
    saveQueue = run.catch(() => {});
    return run;
  }

  const db = loadDb();
  const ipRequestTimestamps = new Map();
  const chatLastMessageAt = new Map();

  function isIpRateLimited(ip) {
    const now = Date.now();
    const cutoff = now - rateWindowMs;
    let timestamps = ipRequestTimestamps.get(ip);
    if (!timestamps) {
      timestamps = [];
      ipRequestTimestamps.set(ip, timestamps);
    }
    let firstValid = 0;
    while (firstValid < timestamps.length && timestamps[firstValid] <= cutoff) {
      firstValid++;
    }
    if (firstValid > 0) {
      timestamps.splice(0, firstValid);
    }
    if (timestamps.length >= maxRequestsPerWindow) {
      return true;
    }
    timestamps.push(now);
    if (ipRequestTimestamps.size > 5000) {
      for (const [key, list] of ipRequestTimestamps) {
        if (list.length === 0 || list[list.length - 1] <= cutoff) {
          ipRequestTimestamps.delete(key);
        }
      }
    }
    return false;
  }

  function checkRoomPin(roomEntry, req, res) {
    if (roomEntry && roomEntry.pinHash) {
      const providedPin = getRequestPin(req);
      if (!providedPin || !verifyPin(providedPin, roomEntry.pinHash)) {
        res.writeHead(403);
        res.end(JSON.stringify({ error: "PIN da sala inválido" }));
        return false;
      }
    }
    return true;
  }

  function ensureRoomForWrite(room, req, res) {
    if (Object.prototype.hasOwnProperty.call(db.salas, room)) {
      const existing = db.salas[room];
      if (!checkRoomPin(existing, req, res)) return null;
      return existing;
    }
    if (Object.keys(db.salas).length >= maxRooms) {
      res.writeHead(429);
      res.end(JSON.stringify({ error: "Limite máximo de salas atingido" }));
      return null;
    }
    const providedPin = getRequestPin(req);
    const created = {
      participantes: {},
      chat: [],
      pinHash: providedPin ? hashPin(providedPin) : null,
    };
    db.salas[room] = created;
    return created;
  }

  return http.createServer(async (req, res) => {
    res.setHeader("Access-Control-Allow-Origin", "*");
    res.setHeader("Access-Control-Allow-Methods", "GET, PUT, POST, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, X-Room-Pin");
    res.setHeader("Content-Type", "application/json; charset=utf-8");

    if (req.method === "OPTIONS") {
      res.writeHead(204);
      res.end();
      return;
    }

    const clientIp = getClientIp(req);
    if (isIpRateLimited(clientIp)) {
      res.setHeader("Retry-After", String(Math.ceil(rateWindowMs / 1000)));
      res.writeHead(429);
      res.end(JSON.stringify({ error: "Muitas requisições. Tente novamente em instantes." }));
      return;
    }

    const urlPath = (req.url || "/").split("?")[0];

    // Healthcheck
    if (req.method === "GET" && urlPath === "/") {
      res.writeHead(200);
      res.end(JSON.stringify({ status: "ok", app: "Bolao dos Vei Sync Server" }));
      return;
    }

    // GET /salas/:codigo/participantes(.json)
    const getMatch = urlPath.match(/^\/salas\/([A-Za-z0-9_-]+)\/participantes(?:\.json)?$/);
    if (req.method === "GET" && getMatch) {
      const rawRoom = getMatch[1];
      const room = rawRoom.toUpperCase();
      if (isReservedKey(rawRoom) || isReservedKey(room)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Identificador inválido" }));
        return;
      }
      const roomEntry = Object.prototype.hasOwnProperty.call(db.salas, room) ? db.salas[room] : null;
      if (!checkRoomPin(roomEntry, req, res)) return;
      const participants = (roomEntry && roomEntry.participantes) || {};
      res.writeHead(200);
      res.end(JSON.stringify(participants));
      return;
    }

    // PUT /salas/:codigo/participantes/:userId(.json)
    const putMatch = urlPath.match(/^\/salas\/([A-Za-z0-9_-]+)\/participantes\/([A-Za-z0-9_-]+)(?:\.json)?$/);
    if (req.method === "PUT" && putMatch) {
      const rawRoom = putMatch[1];
      const room = rawRoom.toUpperCase();
      const userId = putMatch[2];
      if (isReservedKey(rawRoom) || isReservedKey(room) || isReservedKey(userId)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Identificador inválido" }));
        return;
      }

      const payload = await readJsonBody(req, res);
      if (!payload) return;

      if (payload.avatarPhotoBase64 !== undefined && payload.avatarPhotoBase64 !== null) {
        if (
          typeof payload.avatarPhotoBase64 !== "string" ||
          payload.avatarPhotoBase64.length > MAX_AVATAR_BASE64_LENGTH
        ) {
          res.writeHead(400);
          res.end(JSON.stringify({ error: "Foto de avatar inválida ou muito grande" }));
          return;
        }
      }

      const roomEntry = ensureRoomForWrite(room, req, res);
      if (!roomEntry) return;

      if (!roomEntry.participantes || typeof roomEntry.participantes !== "object") {
        roomEntry.participantes = {};
      }
      const isExistingParticipant = Object.prototype.hasOwnProperty.call(roomEntry.participantes, userId);
      if (!isExistingParticipant && Object.keys(roomEntry.participantes).length >= maxParticipantsPerRoom) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Sala atingiu o limite máximo de participantes" }));
        return;
      }

      roomEntry.participantes[userId] = payload;

      try {
        await saveDb(db);
      } catch (saveErr) {
        console.error("Erro ao salvar banco:", saveErr.message);
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro ao persistir dados" }));
        return;
      }

      res.writeHead(200);
      res.end(JSON.stringify({ ok: true, room, userId }));
      return;
    }

    // GET /salas/:codigo/chat(.json)
    const getChatMatch = urlPath.match(/^\/salas\/([A-Za-z0-9_-]+)\/chat(?:\.json)?$/);
    if (req.method === "GET" && getChatMatch) {
      const rawRoom = getChatMatch[1];
      const room = rawRoom.toUpperCase();
      if (isReservedKey(rawRoom) || isReservedKey(room)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Identificador inválido" }));
        return;
      }
      const roomEntry = Object.prototype.hasOwnProperty.call(db.salas, room) ? db.salas[room] : null;
      if (!checkRoomPin(roomEntry, req, res)) return;
      const chat = (roomEntry && Array.isArray(roomEntry.chat)) ? roomEntry.chat : [];
      res.writeHead(200);
      res.end(JSON.stringify(chat));
      return;
    }

    // POST /salas/:codigo/chat(.json)
    const postChatMatch = urlPath.match(/^\/salas\/([A-Za-z0-9_-]+)\/chat(?:\.json)?$/);
    if (req.method === "POST" && postChatMatch) {
      const rawRoom = postChatMatch[1];
      const room = rawRoom.toUpperCase();
      if (isReservedKey(rawRoom) || isReservedKey(room)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Identificador inválido" }));
        return;
      }

      const payload = await readJsonBody(req, res);
      if (!payload) return;

      const trimmedText = typeof payload.text === "string" ? payload.text.trim() : "";
      const trimmedSenderName = typeof payload.senderName === "string" ? payload.senderName.trim() : "";
      if (!trimmedText || trimmedText.length > MAX_CHAT_TEXT_LENGTH || !trimmedSenderName) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Mensagem ou remetente inválido" }));
        return;
      }

      const senderId = typeof payload.senderId === "string" ? payload.senderId.trim().slice(0, 128) : "";
      const spamKey = senderId || `ip:${clientIp}`;
      const now = Date.now();
      const lastSent = chatLastMessageAt.get(spamKey) || 0;
      if (now - lastSent < chatCooldownMs) {
        res.setHeader("Retry-After", String(Math.ceil(chatCooldownMs / 1000)));
        res.writeHead(429);
        res.end(JSON.stringify({ error: "Aguarde antes de enviar outra mensagem" }));
        return;
      }

      const roomEntry = ensureRoomForWrite(room, req, res);
      if (!roomEntry) return;

      chatLastMessageAt.set(spamKey, now);
      if (chatLastMessageAt.size > 5000) {
        for (const [key, ts] of chatLastMessageAt) {
          if (now - ts >= chatCooldownMs) {
            chatLastMessageAt.delete(key);
          }
        }
      }

      const message = {
        id: typeof payload.id === "string" && payload.id.trim()
          ? payload.id.trim().slice(0, 128)
          : `${now}-${Math.random().toString(36).slice(2, 8)}`,
        senderId,
        senderName: trimmedSenderName.slice(0, 80),
        senderAvatarColorHex: typeof payload.senderAvatarColorHex === "number" && Number.isFinite(payload.senderAvatarColorHex)
          ? payload.senderAvatarColorHex
          : 0xff00c853,
        senderTitle: typeof payload.senderTitle === "string" ? payload.senderTitle.trim().slice(0, 80) : "",
        senderFlair: typeof payload.senderFlair === "string" ? payload.senderFlair.trim().slice(0, 80) : "",
        text: trimmedText,
        timestampMillis: typeof payload.timestampMillis === "number" && Number.isFinite(payload.timestampMillis)
          ? payload.timestampMillis
          : now,
      };

      if (!Array.isArray(roomEntry.chat)) {
        roomEntry.chat = [];
      }
      roomEntry.chat.push(message);
      if (roomEntry.chat.length > MAX_CHAT_MESSAGES) {
        roomEntry.chat = roomEntry.chat.slice(-MAX_CHAT_MESSAGES);
      }

      try {
        await saveDb(db);
      } catch (saveErr) {
        console.error("Erro ao salvar banco:", saveErr.message);
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro ao persistir dados" }));
        return;
      }

      res.writeHead(200);
      res.end(JSON.stringify({ ok: true, count: roomEntry.chat.length }));
      return;
    }

    res.writeHead(404);
    res.end(JSON.stringify({ error: "Rota não encontrada" }));
  });
}

if (require.main === module) {
  const server = createAppServer();
  server.listen(PORT, () => {
    console.log(`Servidor Bolão dos Véi rodando na porta ${PORT}`);
  });
}

module.exports = {
  createAppServer,
  hashPin,
  verifyPin,
};
