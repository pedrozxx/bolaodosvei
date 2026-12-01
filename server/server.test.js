// Testes do servidor de salas. Rodar com: node --test server/server.test.js
// Cada teste usa pasta temporária isolada, então o salas_db.json local nunca é tocado.
const { describe, it, before, after, test } = require("node:test");
const assert = require("node:assert/strict");
const { spawn } = require("node:child_process");
const fs = require("node:fs");
const net = require("node:net");
const os = require("node:os");
const path = require("node:path");
const { createAppServer, resolveRoomOwnerId } = require("./server");

function startTestServer(options = {}) {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "bolao-sync-test-"));
  const dataFile = path.join(tmpDir, "salas_db.json");
  const server = createAppServer({ dataFile, ...options });
  return new Promise((resolve, reject) => {
    server.on("error", reject);
    server.listen(0, "127.0.0.1", () => {
      const { port } = server.address();
      resolve({
        server,
        baseUrl: `http://127.0.0.1:${port}`,
        cleanup: () =>
          new Promise((done) => {
            server.close(() => {
              fs.rmSync(tmpDir, { recursive: true, force: true });
              done();
            });
          }),
      });
    });
  });
}

function freePort() {
  return new Promise((resolve) => {
    const probe = net.createServer().listen(0, () => {
      const { port } = probe.address();
      probe.close(() => resolve(port));
    });
  });
}

async function startServer(t, dbContent) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "bolao-server-"));
  fs.copyFileSync(path.join(__dirname, "server.js"), path.join(dir, "server.js"));
  if (dbContent !== undefined) fs.writeFileSync(path.join(dir, "salas_db.json"), dbContent);
  const port = await freePort();
  const proc = spawn(process.execPath, [path.join(dir, "server.js")], {
    env: { ...process.env, PORT: String(port) },
    stdio: ["ignore", "pipe", "pipe"],
  });
  t.after(() => {
    proc.kill();
    fs.rmSync(dir, { recursive: true, force: true });
  });
  let stderr = "";
  proc.stderr.on("data", (chunk) => (stderr += chunk));
  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`servidor não subiu em 10 s: ${stderr}`)), 10_000);
    proc.stdout.on("data", (chunk) => String(chunk).includes("rodando") && (clearTimeout(timer), resolve()));
    proc.on("exit", (code) => (clearTimeout(timer), reject(new Error(`servidor saiu com código ${code}: ${stderr}`))));
  });
  return { dir, base: `http://127.0.0.1:${port}` };
}

describe("Bolão dos Véi Sync Server", () => {
  let ctx;

  before(async () => {
    ctx = await startTestServer();
  });

  after(async () => {
    await ctx.cleanup();
  });

  it("returns 200 on healthcheck GET /", async () => {
    const res = await fetch(`${ctx.baseUrl}/`);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.status, "ok");
    assert.equal(body.app, "Bolao dos Vei Sync Server");
  });

  it("supports PUT and GET participants with and without .json suffix and preserves avatar/weekly fields", async () => {
    const participant = {
      id: "u_italo",
      name: "Italo",
      avatarColorHex: 0xff00c853,
      avatarPhotoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
      weeklyPoints: 42,
      weekId: "2026-W48",
      equippedFrameId: "frame_gold",
      equippedTitle: "Mito do Bolão",
      predictions: { m1: { home: 2, away: 1 } },
    };

    const putPlain = await fetch(`${ctx.baseUrl}/salas/BOLAO1/participantes/u_italo`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(participant),
    });
    assert.equal(putPlain.status, 200);
    const putPlainBody = await putPlain.json();
    assert.equal(putPlainBody.ok, true);
    assert.equal(putPlainBody.room, "BOLAO1");

    const getJson = await fetch(`${ctx.baseUrl}/salas/bolao1/participantes.json`);
    assert.equal(getJson.status, 200);
    const participants = await getJson.json();
    assert.equal(participants.u_italo.name, "Italo");
    assert.equal(participants.u_italo.avatarPhotoBase64, participant.avatarPhotoBase64);
    assert.equal(participants.u_italo.weeklyPoints, 42);
    assert.equal(participants.u_italo.weekId, "2026-W48");
    assert.equal(participants.u_italo.equippedFrameId, "frame_gold");
    assert.equal(participants.u_italo.equippedTitle, "Mito do Bolão");

    const putJson = await fetch(`${ctx.baseUrl}/salas/BOLAO1/participantes/u_maria.json`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ id: "u_maria", name: "Maria", weeklyPoints: 25 }),
    });
    assert.equal(putJson.status, 200);

    const getPlain = await fetch(`${ctx.baseUrl}/salas/BOLAO1/participantes`);
    assert.equal(getPlain.status, 200);
    const allParticipants = await getPlain.json();
    assert.equal(allParticipants.u_maria.weeklyPoints, 25);
  });

  it("rejects oversized avatarPhotoBase64 (> 32 KB) with 400", async () => {
    const res = await fetch(`${ctx.baseUrl}/salas/BOLAO1/participantes/u_big`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        id: "u_big",
        name: "Grande",
        avatarPhotoBase64: "A".repeat(32 * 1024 + 1),
      }),
    });
    assert.equal(res.status, 400);
  });

  it("supports POST and GET chat messages with and without .json suffix", async () => {
    const postRes = await fetch(`${ctx.baseUrl}/salas/CHAT01/chat.json`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        id: "msg-1",
        senderId: "u_chat_1",
        senderName: "Carlos",
        senderTitle: "Artilheiro",
        senderFlair: "🔥",
        text: "  Bora cravar hoje!  ",
      }),
    });
    assert.equal(postRes.status, 200);
    const postBody = await postRes.json();
    assert.equal(postBody.ok, true);
    assert.equal(postBody.count, 1);

    const getRes = await fetch(`${ctx.baseUrl}/salas/CHAT01/chat`);
    assert.equal(getRes.status, 200);
    const messages = await getRes.json();
    assert.equal(messages.length, 1);
    assert.equal(messages[0].text, "Bora cravar hoje!");
    assert.equal(messages[0].senderName, "Carlos");
    assert.equal(messages[0].senderTitle, "Artilheiro");
  });

  it("enforces optional X-Room-Pin (403 on wrong/missing PIN, 200 on right PIN)", async () => {
    const createRes = await fetch(`${ctx.baseUrl}/salas/VIP99/participantes/u_owner`, {
      method: "PUT",
      headers: {
        "Content-Type": "application/json",
        "X-Room-Pin": "segredo2026",
      },
      body: JSON.stringify({ id: "u_owner", name: "Dono", weeklyPoints: 10 }),
    });
    assert.equal(createRes.status, 200);

    const noPinGet = await fetch(`${ctx.baseUrl}/salas/VIP99/participantes`);
    assert.equal(noPinGet.status, 403);

    const wrongPinGet = await fetch(`${ctx.baseUrl}/salas/VIP99/participantes`, {
      headers: { "X-Room-Pin": "errado" },
    });
    assert.equal(wrongPinGet.status, 403);

    const wrongPinChat = await fetch(`${ctx.baseUrl}/salas/VIP99/chat`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Room-Pin": "errado",
      },
      body: JSON.stringify({ senderId: "u_intruder", senderName: "Intruso", text: "Oi" }),
    });
    assert.equal(wrongPinChat.status, 403);

    const rightPinGet = await fetch(`${ctx.baseUrl}/salas/VIP99/participantes`, {
      headers: { "X-Room-Pin": "segredo2026" },
    });
    assert.equal(rightPinGet.status, 200);
    const data = await rightPinGet.json();
    assert.equal(data.u_owner.name, "Dono");

    const rightPinChat = await fetch(`${ctx.baseUrl}/salas/VIP99/chat`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Room-Pin": "segredo2026",
      },
      body: JSON.stringify({ senderId: "u_owner_chat", senderName: "Dono", text: "Bem-vindos" }),
    });
    assert.equal(rightPinChat.status, 200);
  });

  it("rejects reserved prototype keys with 400", async () => {
    const res1 = await fetch(`${ctx.baseUrl}/salas/__proto__/participantes`);
    assert.equal(res1.status, 400);

    const res2 = await fetch(`${ctx.baseUrl}/salas/SAFE1/participantes/constructor`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: "Bad" }),
    });
    assert.equal(res2.status, 400);

    const res3 = await fetch(`${ctx.baseUrl}/salas/prototype/chat`);
    assert.equal(res3.status, 400);
  });

  it("rejects malformed or non-object JSON payloads with 400", async () => {
    const resMalformed = await fetch(`${ctx.baseUrl}/salas/BAD1/participantes/u1`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: "{not-valid-json",
    });
    assert.equal(resMalformed.status, 400);

    const resArray = await fetch(`${ctx.baseUrl}/salas/BAD1/participantes/u1`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: "[1, 2, 3]",
    });
    assert.equal(resArray.status, 400);

    const resNull = await fetch(`${ctx.baseUrl}/salas/BAD1/participantes/u1`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: "null",
    });
    assert.equal(resNull.status, 400);

    const resEmptyChat = await fetch(`${ctx.baseUrl}/salas/BAD1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ senderId: "u1", senderName: "Ana", text: "   " }),
    });
    assert.equal(resEmptyChat.status, 400);
  });

  it("enforces chat anti-spam cooldown per senderId (429)", async () => {
    const first = await fetch(`${ctx.baseUrl}/salas/SPAM1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ senderId: "u_spammer", senderName: "Spammer", text: "Msg 1" }),
    });
    assert.equal(first.status, 200);

    const second = await fetch(`${ctx.baseUrl}/salas/SPAM1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ senderId: "u_spammer", senderName: "Spammer", text: "Msg 2" }),
    });
    assert.equal(second.status, 429);
  });

  it("enforces maxRooms (429), maxParticipantsPerRoom (400), and IP rate limit (429)", async () => {
    const limited = await startTestServer({
      maxRooms: 1,
      maxParticipantsPerRoom: 1,
      maxRequestsPerWindow: 4,
      rateWindowMs: 60_000,
    });
    try {
      const r1 = await fetch(`${limited.baseUrl}/salas/ROOMA/participantes/u1`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "U1" }),
      });
      assert.equal(r1.status, 200);

      const r2 = await fetch(`${limited.baseUrl}/salas/ROOMA/participantes/u2`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "U2" }),
      });
      assert.equal(r2.status, 400);

      const r3 = await fetch(`${limited.baseUrl}/salas/ROOMB/participantes/u1`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name: "U1" }),
      });
      assert.equal(r3.status, 429);

      const r4 = await fetch(`${limited.baseUrl}/`);
      assert.equal(r4.status, 200);

      const r5 = await fetch(`${limited.baseUrl}/`);
      assert.equal(r5.status, 429);
    } finally {
      await limited.cleanup();
    }
  });
});

const participante = { name: "Véi", predictions: {} };

test("sala com valor inválido no banco não derruba o servidor", async (t) => {
  const { base } = await startServer(t, JSON.stringify({ salas: { "VEI-AB12": null } }));

  const put = await fetch(`${base}/salas/VEI-AB12/participantes/u1`, {
    method: "PUT",
    body: JSON.stringify(participante),
  });
  assert.equal(put.status, 200);

  const health = await fetch(`${base}/`);
  assert.equal(health.status, 200, "o processo continua de pé");
});

test("banco ilegível: o servidor não sobe e não mexe no arquivo", async (t) => {
  for (const ruim of ['{"salas": {"VEI-AB12": {"participantes": {"u1": ', '{"salas": []}']) {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "bolao-db-"));
    t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
    fs.writeFileSync(path.join(dir, "salas_db.json"), ruim);
    fs.copyFileSync(path.join(__dirname, "server.js"), path.join(dir, "server.js"));
    const proc = spawn(process.execPath, [path.join(dir, "server.js")], {
      env: { ...process.env, PORT: String(await freePort()) },
      stdio: "ignore",
    });
    const code = await new Promise((resolve) => {
      const timer = setTimeout(() => (proc.kill(), resolve("ainda rodando após 10 s")), 10_000);
      proc.on("exit", (c) => (clearTimeout(timer), resolve(c)));
    });
    assert.equal(code, 1, `recusa subir com ${ruim}`);
    assert.equal(fs.readFileSync(path.join(dir, "salas_db.json"), "utf8"), ruim, "arquivo intacto");
  }
});

test("participantes em formato de lista no banco: o palpite é gravado", async (t) => {
  const { dir, base } = await startServer(t, JSON.stringify({ salas: { "VEI-AB12": { participantes: [], chat: [] } } }));

  const put = await fetch(`${base}/salas/VEI-AB12/participantes/u1`, {
    method: "PUT",
    body: JSON.stringify(participante),
  });
  assert.equal(put.status, 200);

  const salvo = JSON.parse(fs.readFileSync(path.join(dir, "salas_db.json"), "utf8"));
  assert.deepEqual(salvo.salas["VEI-AB12"].participantes.u1, participante);
});

const mensagem = { id: "msg_u1_1", senderId: "u1", senderName: "Véi", text: "bora" };

async function postChat(base, body) {
  return fetch(`${base}/salas/VEI-AB12/chat`, { method: "POST", body: JSON.stringify(body) });
}

async function getChat(base) {
  return (await fetch(`${base}/salas/VEI-AB12/chat`)).json();
}

test("reenviar a mesma mensagem não duplica no chat", async (t) => {
  const { base } = await startServer(t);
  assert.equal((await postChat(base, mensagem)).status, 200);
  assert.equal((await postChat(base, mensagem)).status, 200, "reenvio é aceito");
  assert.equal((await getChat(base)).length, 1);
});

test("id já usado com outro conteúdo é recusado", async (t) => {
  const { base } = await startServer(t);
  await postChat(base, mensagem);
  const outra = await postChat(base, { ...mensagem, text: "outra coisa" });
  assert.equal(outra.status, 422);
  const chat = await getChat(base);
  assert.equal(chat.length, 1);
  assert.equal(chat[0].text, "bora");
});

test("horário da mensagem vem do servidor, não do cliente", async (t) => {
  const { base } = await startServer(t);
  const antes = Date.now();
  await postChat(base, { ...mensagem, timestampMillis: 9999999999999 });
  const [salva] = await getChat(base);
  assert.ok(salva.timestampMillis >= antes && salva.timestampMillis <= Date.now(), `${salva.timestampMillis}`);
});

test("falha ao gravar: a mensagem não fica no chat e o reenvio não finge sucesso", async (t) => {
  const { dir, base } = await startServer(t);
  const tmp = path.join(dir, "salas_db.json.tmp");
  fs.mkdirSync(tmp); // a escrita do arquivo temporário falha com EISDIR
  assert.equal((await postChat(base, mensagem)).status, 500);
  assert.equal((await postChat(base, mensagem)).status, 500, "reenvio também falha");
  assert.equal((await getChat(base)).length, 0);

  fs.rmdirSync(tmp);
  assert.equal((await postChat(base, mensagem)).status, 200);
  assert.equal((await getChat(base)).length, 1);
});

test("dono da sala: transfere após 3 dias inativo e permite remover membros", async (t) => {
  const dayMs = 24 * 60 * 60 * 1000;
  const now = 1_700_000_000_000;
  const activeOwner = resolveRoomOwnerId({
    u1: { name: "Primeiro", joinedAt: now - 5 * dayMs, lastActiveAt: now - 1 * dayMs },
    u2: { name: "Segundo", joinedAt: now - 4 * dayMs, lastActiveAt: now },
  }, now);
  assert.equal(activeOwner, "u1");

  const transferredOwner = resolveRoomOwnerId({
    u1: { name: "Primeiro", joinedAt: now - 5 * dayMs, lastActiveAt: now - 4 * dayMs },
    u2: { name: "Segundo", joinedAt: now - 4 * dayMs, lastActiveAt: now - 1 * dayMs },
    u3: { name: "Terceiro", joinedAt: now - 2 * dayMs, lastActiveAt: now },
  }, now);
  assert.equal(transferredOwner, "u2");

  const { base } = await startServer(t);
  const t0 = Date.now();
  await fetch(`${base}/salas/DONO-01/participantes/u1`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ name: "Dono", joinedAt: t0 - 10_000, lastActiveAt: t0 }),
  });
  await fetch(`${base}/salas/DONO-01/participantes/u2`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ name: "Membro", joinedAt: t0 - 5_000, lastActiveAt: t0 }),
  });

  // Não-dono tentando remover recebe 403
  const forbidden = await fetch(`${base}/salas/DONO-01/participantes/u1`, {
    method: "DELETE",
    headers: { "X-Requester-Id": "u2" },
  });
  assert.equal(forbidden.status, 403);

  // Dono tentando remover a si mesmo recebe 400
  const selfKick = await fetch(`${base}/salas/DONO-01/participantes/u1`, {
    method: "DELETE",
    headers: { "X-Requester-Id": "u1" },
  });
  assert.equal(selfKick.status, 400);

  // Dono removendo u2 recebe 200
  const ok = await fetch(`${base}/salas/DONO-01/participantes/u2`, {
    method: "DELETE",
    headers: { "X-Requester-Id": "u1" },
  });
  assert.equal(ok.status, 200);
  const remaining = await (await fetch(`${base}/salas/DONO-01/participantes`)).json();
  assert.equal(Object.keys(remaining).length, 1);
  assert.ok(remaining.u1);
});
