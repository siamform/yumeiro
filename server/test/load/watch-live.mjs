// r48 item 41: a real two-phone room over WebSockets. Usage: node test/load/watch-live.mjs [base]
// (base defaults to http://127.0.0.1:8799 = `npx wrangler dev --port 8799`; pass https://api.yumeiro.click after a deploy).
import assert from "node:assert/strict";
const base = process.argv[2] ?? "http://127.0.0.1:8799";
const wsBase = base.replace(/^http/, "ws");
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
function person(code, name, create) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(`${wsBase}/v1/watch/${code}?name=${encodeURIComponent(name)}&id=${name}${create ? "&create=1" : ""}`);
    const got = [];
    ws.onmessage = (e) => got.push(JSON.parse(e.data));
    ws.onopen = () => resolve({ ws, got, last: (t) => got.filter((m) => m.t === t).at(-1) });
    ws.onerror = () => reject(new Error(`${name}: could not connect`));
  });
}
const { code } = await (await fetch(`${base}/v1/watch/new`, { method: "POST" })).json();
console.log("code", code);
// Joining a room nobody started is refused.
await assert.rejects(person(code, "early", false));
const a = await person(code, "A", true);
await wait(300);
assert.equal(a.last("welcome").you, "A");
const b = await person(code, "B", false);
await wait(400);
assert.deepEqual(a.last("people").people.map((p) => p.name).sort(), ["A", "B"]);
// The guest (B) pauses at 42 s: A gets it. Then A changes the episode: B gets it with a higher seq.
b.ws.send(JSON.stringify({ t: "state", s: { api: "Hub", url: "https://x/show", version: "sub", index: 0, title: "Ep 1", positionMs: 42000, playing: false } }));
await wait(500);
const s1 = a.last("state").s;
assert.equal(s1.by, "B"); assert.equal(s1.positionMs, 42000); assert.equal(s1.playing, false); assert.equal(s1.seq, 1);
a.ws.send(JSON.stringify({ t: "state", s: { api: "Hub", url: "https://x/show", version: "sub", index: 1, title: "Ep 2", positionMs: 0, playing: true } }));
await wait(500);
const s2 = b.last("state").s;
assert.equal(s2.index, 1); assert.equal(s2.seq, 2); assert.equal(s2.by, "A"); assert.equal(s2.playing, true);
a.ws.send(JSON.stringify({ t: "ping", c: 1 }));
await wait(300);
assert.ok(a.last("pong").now > 0);
// A late joiner gets the current state in its welcome.
const c = await person(code, "C", false);
await wait(400);
assert.equal(c.last("welcome").s.index, 1);
c.ws.close(); a.ws.close(); await wait(400);
assert.deepEqual(b.last("people").people.map((p) => p.name), ["B"]);
b.ws.close(); await wait(600);
// Empty room is gone.
await assert.rejects(person(code, "after", false));
console.log("WATCH_LIVE PASS");
process.exit(0);
