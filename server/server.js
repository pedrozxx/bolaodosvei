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
const OWNER_INACTIVITY_LIMIT_MS = 3 * 24 * 60 * 60 * 1000;
const RESERVED_KEYS = new Set(["__proto__", "constructor", "prototype"]);

function resolveRoomOwnerId(participantsMap, now = Date.now(), inactivityLimitMs = OWNER_INACTIVITY_LIMIT_MS) {
  if (!isPlainObject(participantsMap)) return null;
  const entries = Object.entries(participantsMap)
    .filter(([uid, data]) => !isReservedKey(uid) && isPlainObject(data))
    .map(([uid, data]) => {
      const updatedAt = typeof data.updatedAt === "number" ? data.updatedAt : 0;
      const joinedAt = typeof data.joinedAt === "number" && data.joinedAt > 0
        ? data.joinedAt
        : (updatedAt > 0 ? updatedAt : Number.MAX_SAFE_INTEGER);
      const lastActiveAt = typeof data.lastActiveAt === "number" && data.lastActiveAt > 0
        ? data.lastActiveAt
        : updatedAt;
      return { id: uid, joinedAt, lastActiveAt };
    });
  if (entries.length === 0) return null;
  entries.sort((a, b) => (a.joinedAt !== b.joinedAt ? a.joinedAt - b.joinedAt : a.id.localeCompare(b.id)));
  const active = entries.find((m) => m.lastActiveAt <= 0 || (now - m.lastActiveAt) <= inactivityLimitMs);
  return (active || entries[0]).id;
}

function isReservedKey(key) {
  return RESERVED_KEYS.has(key) || RESERVED_KEYS.has(key.toLowerCase());
}

function isPlainObject(value) {
  return value !== null && typeof value === "object" && !Array.isArray(value);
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

      if (!isPlainObject(payload)) {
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
    if (!fs.existsSync(dataFile)) return { salas: {} };
    try {
      const parsed = JSON.parse(fs.readFileSync(dataFile, "utf8"));
      if (isPlainObject(parsed) && isPlainObject(parsed.salas)) return parsed;
      throw new Error('formato inesperado (falta o objeto "salas")');
    } catch (e) {
      // Não sobe com banco vazio: a primeira escrita gravaria o vazio por cima do arquivo, e os apps
      // tratariam "sala vazia" como verdade e apagariam o chat guardado no aparelho.
      console.error(`Não foi possível ler ${dataFile}: ${e.message}`);
      console.error("Nada foi alterado. Corrija ou mova o arquivo e inicie o servidor de novo.");
      process.exit(1);
    }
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

  function getExistingRoom(room) {
    const entry = Object.prototype.hasOwnProperty.call(db.salas, room) ? db.salas[room] : null;
    return isPlainObject(entry) ? entry : null;
  }

  function checkRoomPin(roomEntry, req, res) {
    if (isPlainObject(roomEntry) && roomEntry.pinHash) {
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
    const existing = getExistingRoom(room);
    if (existing) {
      if (!checkRoomPin(existing, req, res)) return null;
      return existing;
    }
    const alreadyHasKey = Object.prototype.hasOwnProperty.call(db.salas, room);
    if (!alreadyHasKey && Object.keys(db.salas).length >= maxRooms) {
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

  async function handleRequest(req, res) {
    res.setHeader("Access-Control-Allow-Origin", "*");
    res.setHeader("Access-Control-Allow-Methods", "GET, PUT, POST, DELETE, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, X-Room-Pin, X-Requester-Id");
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
      const roomEntry = getExistingRoom(room);
      if (!checkRoomPin(roomEntry, req, res)) return;
      const participants = (roomEntry && isPlainObject(roomEntry.participantes))
        ? roomEntry.participantes
        : {};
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

      if (!isPlainObject(roomEntry.participantes)) {
        roomEntry.participantes = {};
      }
      const isExistingParticipant = Object.prototype.hasOwnProperty.call(roomEntry.participantes, userId);
      if (!isExistingParticipant && Object.keys(roomEntry.participantes).length >= maxParticipantsPerRoom) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Sala atingiu o limite máximo de participantes" }));
        return;
      }

      const previousParticipant = isExistingParticipant ? roomEntry.participantes[userId] : undefined;
      const nextParticipant = { ...payload };
      if (isPlainObject(previousParticipant) && typeof previousParticipant.joinedAt === "number" && previousParticipant.joinedAt > 0) {
        nextParticipant.joinedAt = previousParticipant.joinedAt;
      } else if (typeof payload.joinedAt === "number" && payload.joinedAt > 0) {
        nextParticipant.joinedAt = payload.joinedAt;
      }
      if (typeof payload.lastActiveAt === "number" && payload.lastActiveAt > 0) {
        nextParticipant.lastActiveAt = payload.lastActiveAt;
      }
      roomEntry.participantes[userId] = nextParticipant;

      try {
        await saveDb(db);
      } catch (saveErr) {
        console.error("Erro ao salvar banco:", saveErr.message);
        if (isExistingParticipant) {
          roomEntry.participantes[userId] = previousParticipant;
        } else {
          delete roomEntry.participantes[userId];
        }
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro ao persistir dados" }));
        return;
      }

      res.writeHead(200);
      res.end(JSON.stringify({ ok: true, room, userId }));
      return;
    }

    // DELETE /salas/:codigo/participantes/:userId(.json)
    const deleteMatch = urlPath.match(/^\/salas\/([A-Za-z0-9_-]+)\/participantes\/([A-Za-z0-9_-]+)(?:\.json)?$/);
    if (req.method === "DELETE" && deleteMatch) {
      const rawRoom = deleteMatch[1];
      const room = rawRoom.toUpperCase();
      const userId = deleteMatch[2];
      if (isReservedKey(rawRoom) || isReservedKey(room) || isReservedKey(userId)) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "Identificador inválido" }));
        return;
      }

      const roomEntry = getExistingRoom(room);
      if (!roomEntry || !isPlainObject(roomEntry.participantes)) {
        res.writeHead(404);
        res.end(JSON.stringify({ error: "Sala não encontrada" }));
        return;
      }
      if (!checkRoomPin(roomEntry, req, res)) return;

      if (!Object.prototype.hasOwnProperty.call(roomEntry.participantes, userId)) {
        res.writeHead(404);
        res.end(JSON.stringify({ error: "Participante não encontrado" }));
        return;
      }

      const rawRequester = req.headers["x-requester-id"];
      const requesterId = Array.isArray(rawRequester)
        ? (rawRequester[0] || "").trim()
        : (typeof rawRequester === "string" ? rawRequester.trim() : "");
      const ownerId = resolveRoomOwnerId(roomEntry.participantes, Date.now());
      if (!requesterId || requesterId !== ownerId) {
        res.writeHead(403);
        res.end(JSON.stringify({ error: "Apenas o dono da sala pode remover participantes" }));
        return;
      }
      if (requesterId === userId) {
        res.writeHead(400);
        res.end(JSON.stringify({ error: "O dono não pode remover a si mesmo" }));
        return;
      }

      const removedParticipant = roomEntry.participantes[userId];
      delete roomEntry.participantes[userId];

      try {
        await saveDb(db);
      } catch (saveErr) {
        console.error("Erro ao salvar banco:", saveErr.message);
        roomEntry.participantes[userId] = removedParticipant;
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro ao persistir dados" }));
        return;
      }

      res.writeHead(200);
      res.end(JSON.stringify({
        ok: true,
        room,
        removedUserId: userId,
        ownerId: resolveRoomOwnerId(roomEntry.participantes, Date.now()),
      }));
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
      const roomEntry = getExistingRoom(room);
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
      const now = Date.now();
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
        // O relógio do servidor manda: horário vindo do cliente fixava mensagem no fim do chat para sempre.
        timestampMillis: now,
      };

      const existingRoom = getExistingRoom(room);
      if (existingRoom) {
        if (!checkRoomPin(existingRoom, req, res)) return;
        if (!Array.isArray(existingRoom.chat)) {
          existingRoom.chat = [];
        }
        // Mesmo id = reenvio da mesma mensagem: não duplica (id repetido derruba a lista do chat nos apps).
        // O mesmo id com outro conteúdo é recusado.
        const existingMsg = existingRoom.chat.find((m) => m && m.id === message.id);
        if (existingMsg) {
          const isRetry = existingMsg.senderId === message.senderId && existingMsg.text === message.text;
          res.writeHead(isRetry ? 200 : 422);
          res.end(JSON.stringify(isRetry
            ? { ok: true, count: existingRoom.chat.length }
            : { error: "Id de mensagem já usado" }));
          return;
        }
      }

      const spamKey = senderId || `ip:${clientIp}`;
      const lastSent = chatLastMessageAt.get(spamKey) || 0;
      if (now - lastSent < chatCooldownMs) {
        res.setHeader("Retry-After", String(Math.ceil(chatCooldownMs / 1000)));
        res.writeHead(429);
        res.end(JSON.stringify({ error: "Aguarde antes de enviar outra mensagem" }));
        return;
      }

      const roomEntry = existingRoom || ensureRoomForWrite(room, req, res);
      if (!roomEntry) return;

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
        // Sem isto, o reenvio acharia a mensagem na memória e responderia 200 sem nada no disco.
        roomEntry.chat = roomEntry.chat.filter((m) => m !== message);
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro ao persistir dados" }));
        return;
      }

      chatLastMessageAt.set(spamKey, now);
      if (chatLastMessageAt.size > 5000) {
        for (const [key, ts] of chatLastMessageAt) {
          if (now - ts >= chatCooldownMs) {
            chatLastMessageAt.delete(key);
          }
        }
      }

      res.writeHead(200);
      res.end(JSON.stringify({ ok: true, count: roomEntry.chat.length }));
      return;
    }

    res.writeHead(404);
    res.end(JSON.stringify({ error: "Rota não encontrada" }));
  }

  return http.createServer(async (req, res) => {
    // Rede de segurança: um erro inesperado vira 500 nesta requisição em vez de derrubar o processo.
    try {
      await handleRequest(req, res);
    } catch (err) {
      console.error("Erro inesperado:", err);
      if (!res.headersSent) {
        res.writeHead(500);
        res.end(JSON.stringify({ error: "Erro interno" }));
      } else if (!res.writableEnded) {
        res.end();
      }
    }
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
  resolveRoomOwnerId,
};
