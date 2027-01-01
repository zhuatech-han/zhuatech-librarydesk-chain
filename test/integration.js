import { client, checks, secret } from "./client.js";
import { batch, sample } from "./sample.js";
import assert from "node:assert/strict";
import { setTimeout as pause } from "node:timers/promises";
// Leave the gateway rate limit intact. Only pace groups, never members of a race.
const a = client(),
  b = client(),
  c = client(),
  staff = client(),
  pw = secret();
const { cmd, list, call } = a;
const row = async (k, q = "") => (await list(k, { q })).rows[0];
await a.call("session", null, 401);
await a.login();
await call("command", { op: "录入" }, 403, false);
assert.equal(
  (await list("copies")).total,
  0,
  "Use a fresh isolated QA database",
);
await cmd("批量导入", { rows: batch() + "\nwrong" }, 400);
assert.equal((await list("copies")).total, 0);
await cmd("批量导入", { rows: batch() });
await cmd("录入", { ...sample(0), qty: "2" });
assert.equal((await list("copies", { q: sample(0).isbn })).total, 3);
await cmd("录入", { ...sample(0), isbn: "9780000000000" }, 400);
assert.equal(
  (await call("lookup?type=isbn&code=" + sample().isbn))[0].title,
  sample().title,
);
await cmd("新增馆员", { label: "方林", login: "clerk", password: pw });
for (const [login, label, plan] of [
  ["readerA", "林舟", 1],
  ["readerB", "杜禾", 2],
  ["readerC", "叶青", 3],
  ["readerD", "程远", 6],
])
  await cmd("开卡", { login, label, plan, password: pw });
await staff.login("clerk", pw);
await staff.list("audit", {}, 403);
await staff.cmd("新增分馆", { branch: "新馆", address: "地址" }, 403);
await b.login("readerA", pw, "member");
await c.login("readerB", pw, "member");
await b.list("cards", {}, 403);
await b.call("lookup?type=card&code=readerB", null, 403);
await b.cmd("归还", {}, 403);
await b.cmd("录入", sample(13), 403);
const card = async (login) => row("cards", login);
const balance = async () => (await card("readerB")).balance;
const id = (await card("readerB")).id;
const token = crypto.randomUUID();
await cmd("充值", { id, amount: "300.00", token });
await cmd("充值", { id, amount: "300.00", token }, 409);
assert.equal(await balance(), 30000);
const code = async (n) => (await row("copies", sample(n).isbn)).code;
const single = await code(2),
  x = await code(3),
  y = await code(4);
const order = { method: "到馆自提", days: 1, codes: single };
await pause(1300);
await cmd("绑定标签", { code: single, tag: "TAG01" });
await cmd("绑定标签", { code: x, tag: "TAG01" }, 409);
await cmd("绑定标签", { code: y, tag: x }, 409);
await b.cmd("借阅", { ...order, days: 15 }, 409);
await b.cmd("借阅", { ...order, codes: "TAG01" }, 409);
await pause(2300);
async function race(n, f) {
  const statuses = (
    await Promise.all(Array.from({ length: n }, (_, i) => f(i)))
  )
    .map((x) => x.http)
    .sort();
  assert.deepEqual(statuses, [200, ...Array(n - 1).fill(409)]);
  console.log("race", statuses);
}
await race(6, (i) =>
  (i % 2 ? b : a).cmd("借阅", { ...order, login: "readerA" }, [200, 409]),
);
const item = await row("loans", single);
assert.equal(item.rent, 150);
assert.equal(item.deposit, 5000);
const ticket = { id: item.id };
await c.cmd("取消", ticket, 403);
assert.equal((await c.list("loans")).total, 0);
await c.cmd("订阅", { isbn: sample(2).isbn });
await cmd("借阅", { ...order, login: "readerB", codes: x + ",TAG01" }, 409);
assert.equal(await balance(), 30000);
assert.equal((await row("copies", x)).state, "在架");
await staff.cmd("交付", ticket);
await staff.cmd("交付", ticket, 409);
await b.cmd("申请续借", ticket);
await b.cmd("批准续借", ticket, 403);
await cmd("批准续借", ticket);
await b.cmd("申请续借", ticket, 409);
const updated = await row("loans", single);
assert.equal(updated.rent, 200);
assert.equal(updated.renewed, 1);
await b.cmd("预约归还", { ...ticket, way: "快递", note: "演示单 301" });
assert.equal((await call("lookup?type=return&code=TAG01")).latefee, 0);
const ret = {
  tickets: String(ticket.id),
  codes: "TAG01",
  inspection: "完好",
  shelf: "B-3",
  branch: "社区馆",
};
await pause(1300);
await race(4, () => cmd("归还", ret, [200, 409]));
await cmd("归还", ret, 409);
assert.equal((await row("copies", single)).branch, "社区馆");
assert.equal((await c.list("watch")).rows[0].state, "已到馆");
assert.equal(
  (await b.list("ledger")).rows.reduce((s, r) => s + r.amount, 0),
  200,
);
await pause(2300);
const delivery = {
  ...order,
  codes: x,
  method: "上门配送",
  destination: "演示接收点",
  days: 7,
};
await c.cmd("借阅", delivery);
assert.equal(await balance(), 26190);
const ship = { id: (await row("loans", x)).id };
await cmd("交付", ship, 409);
await cmd("发出", { ...ship, tracking: "DEMO-100" });
await c.cmd("取消", ship, 409);
await cmd("交付", ship);
await c.cmd("借阅", { ...delivery, codes: y });
await c.cmd("取消", { id: (await row("loans", y)).id });
assert.equal(await balance(), 26190);
await cmd("归还", { ...ret, tickets: String(ship.id), codes: x });
assert.equal(await balance(), 29190);
await pause(1300);
await cmd("借阅", { ...order, codes: [single, y].join(","), login: "readerC" });
assert.equal((await card("readerC")).credits, 8);
for (const s of [single, y])
  await cmd("交付", { id: (await row("loans", s)).id });
await cmd("归还", ret, 409);
const ids = [(await row("loans", single)).id, (await row("loans", y)).id];
await cmd(
  "归还",
  { ...ret, codes: "TAG01,TAG01", tickets: ids.join(",") },
  409,
);
assert.equal((await row("copies", single)).state, "借出");
await cmd("归还", { ...ret, codes: "TAG01," + y, tickets: ids.join(",") });
await cmd("盘点", { branch: ret.branch, codes: "TAG01," + single }, 409);
await cmd("盘点", { branch: ret.branch, codes: "TAG01,EXTRA" });
const report = await row("stock");
assert(report.missing.includes(y));
assert(!report.missing.includes(single));
assert.equal(report.surplus, "EXTRA");
await pause(1300);
await cmd("调拨", { code: single, branch: "中心馆", shelf: "C-2" });
await cmd("报损", { code: single, note: "封面破损" });
await b.cmd("借阅", order, 409);
await cmd("修复", { code: single, note: "已修补" });
await cmd("借阅", { ...order, login: "readerD" });
await cmd("交付", { id: (await row("loans", single)).id });
const free = await row("loans", single);
assert.equal(free.rent + free.deposit, 0);
await cmd("停用", { id: (await row("staff")).id });
await staff.call("session", null, 401);
await cmd("停用", { id });
await c.call("session", null, 401);
await cmd("启用", { id });
await pause(2300);
for (const k of [
  "branches",
  "report",
  "ledger",
  "policy",
  "audit",
  "cards",
  "watch",
  "staff",
  "loans",
  "copies",
  "stock",
])
  assert((await list(k)).total > 0, k);
await b.cmd("借阅", { ...delivery, codes: await code(7) });
await b.cmd("借阅", { ...order, codes: await code(6) });
await cmd("交付", { id: (await row("loans", await code(6))).id });
await b.cmd("借阅", { ...order, codes: await code(5) });
await b.cmd("借阅", { ...order, codes: await code(8) }, 409);
console.log("HTTP checks", checks, "passed");
