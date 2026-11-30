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
  await new Promise((resolve, reject) => {
    proc.stdout.on("data", (chunk) => String(chunk).includes("rodando") && resolve());
    proc.on("exit", (code) => reject(new Error(`servidor saiu com código ${code}`)));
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

test("banco corrompido é guardado em vez de ser sobrescrito", async (t) => {
  const corrompido = '{"salas": {"VEI-AB12": {"participantes": {"u1": ';
  const { dir, base } = await startServer(t, corrompido);

  const put = await fetch(`${base}/salas/VEI-ZZ99/participantes/u2`, {
    method: "PUT",
    body: JSON.stringify(participante),
  });
  assert.equal(put.status, 200);

  const copias = fs.readdirSync(dir).filter((f) => f.startsWith("salas_db.json.corrompido-"));
  assert.equal(copias.length, 1, "uma cópia do arquivo ruim foi guardada");
  assert.equal(fs.readFileSync(path.join(dir, copias[0]), "utf8"), corrompido);
});
