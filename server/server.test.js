// Testes do servidor de salas. Rodar com: node --test server/server.test.js
// Cada teste sobe uma cópia do server.js numa pasta temporária, então o salas_db.json local nunca é tocado.
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { spawn } = require("node:child_process");
const fs = require("node:fs");
const net = require("node:net");
const os = require("node:os");
const path = require("node:path");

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
