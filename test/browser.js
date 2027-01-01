import { chromium } from "playwright";
import { client, env, secret, base } from "./client.js";
import { mkdirSync } from "node:fs";
import assert from "node:assert/strict";
const a = client();
await a.login();
const user = "web" + secret().slice(0, 5),
  password = secret();
await a.cmd("开卡", { login: user, label: "夏宁", plan: "4", password });
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" });
const errors = [],
  dir = "review/screens";
mkdirSync(dir, { recursive: true });
console.log("browser", b.version());
const sizes = [
  [1440, 900],
  [1366, 768],
  [721, 820],
  [720, 820],
  [421, 880],
  [420, 880],
  [390, 844],
  [360, 800],
  [320, 800],
];
async function login(staff) {
  const p = await b.newPage({
    locale: "zh-CN",
    viewport: { width: 1440, height: 900 },
  });
  p.setDefaultTimeout(7000);
  p.on("pageerror", (e) => errors.push(e.message));
  await p.goto(base + (staff ? "/admin.html" : ""));
  await p.locator(".login-content button:enabled").waitFor();
  if (staff) await p.screenshot({ path: dir + "/login.png" });
  await p
    .locator("input")
    .first()
    .fill(staff ? "admin" : user);
  await p
    .locator("input")
    .last()
    .fill(staff ? env.ADMIN_PASSWORD : password);
  await p.locator(".login-content button").click();
  await p.locator(".pager").waitFor();
  return p;
}
try {
  let p = await login(true);
  const button = (t) => p.getByRole("button", { name: t, exact: true }).first();
  const click = (t) => button(t).click();
  const ready = () => p.locator(".pager").waitFor();
  const snap = async (name) => {
    await p.evaluate(() => document.fonts.ready);
    const [width, actual] = await p.evaluate(() => [
      innerWidth,
      document.documentElement.scrollWidth,
    ]);
    assert.equal(width, actual, name);
    await p.screenshot({ path: dir + "/" + name + ".png" });
  };
  async function visit(name) {
    if (p.viewportSize().width <= 720) await click("菜单");
    await p.locator(".sidebar").getByText(name, { exact: true }).click();
    await ready();
  }
  const edit = p.locator(".editor");
  const field = (k) => p.locator(".editor [name=" + k + "]");
  async function matrix(label) {
    for (const [width, height] of sizes) {
      await p.setViewportSize({ width, height });
      await p.evaluate(() => scrollTo(0, 0));
      assert.equal(
        await p.locator(".desktop-record-table").isVisible(),
        width > 720,
      );
      assert.equal(
        await p.locator(".mobile-record-list").isVisible(),
        width <= 720,
      );
      await snap(label + width);
      if ([1440, 390, 360].includes(width)) {
        await click("详情");
        await p.locator(".record-drawer").waitFor();
        await snap(label + "-detail" + width);
        if (label === "copies") {
          await p.locator(".record-drawer").getByText("编辑").click();
          await edit.waitFor();
          await snap("edit" + width);
          await p.keyboard.press("Escape");
          await edit.waitFor({ state: "hidden" });
        }
        await click("关闭详情");
        await p.locator(".record-drawer").waitFor({ state: "hidden" });
      }
      console.log(label, width, "ok");
    }
  }
  await matrix("copies");
  await click("下一页");
  await ready();
  await click("上一页");
  await ready();
  await p.getByLabel("关键词").fill("海岸");
  await p.getByLabel("关键词").press("Enter");
  await ready();
  await click("编辑");
  await field("price").fill("-1");
  await click("确认编辑");
  await edit.getByRole("alert").waitFor();
  assert.equal(await field("price").inputValue(), "-1");
  await field("price").fill("39.50");
  await button("确认编辑").dblclick();
  await edit.waitFor({ state: "hidden" });
  await ready();
  await p.route(
    "**/api/page?*",
    (r) => r.fulfill({ status: 503, json: { message: "读取失败" } }),
    { times: 1 },
  );
  await click("重置");
  await click("重试");
  await ready();
  await p.setViewportSize({ width: 1440, height: 900 });
  const dl = p.waitForEvent("download");
  await click("导出码单");
  assert.equal((await dl).suggestedFilename(), "copies.tsv");
  await click("录入");
  const one = (await a.list("copies", { state: "在架" })).rows[0];
  await field("isbn").fill(one.isbn);
  await field("isbn").press("Enter");
  await p.waitForFunction(
    (title) => document.querySelector("[name=title]").value === title,
    one.title,
  );
  await snap("intake");
  await click("取消");
  for (const [n, file] of [
    ["读者与会员", "cards"],
    ["借阅政策", "policy"],
    ["收退台账", "ledger"],
    ["分馆统计", "report"],
    ["到馆订阅", "watch"],
    ["操作审计", "audit"],
    ["馆藏盘点", "stock"],
    ["借阅与归还", "loans"],
  ]) {
    await visit(n);
    await snap(file);
    if (file === "stock") {
      await click("详情");
      await snap("difference");
      await click("关闭详情");
    }
  }
  const scanner = p.getByLabel("馆码或标签码");
  await click("借阅");
  await field("login").fill(user);
  await field("login").press("Enter");
  const codes = (await a.list("copies", { state: "在架" })).rows
    .slice(0, 2)
    .map((r) => r.code);
  for (const code of codes) {
    await scanner.fill(code);
    await scanner.press("Enter");
  }
  await p.locator(".scanrow").nth(1).waitFor();
  await snap("scan");
  await click("确认借阅");
  await edit.waitFor({ state: "hidden" });
  await ready();
  for (const code of codes) {
    await p.getByLabel("关键词").fill(code);
    await click("查询");
    await ready();
    await click("交付");
    await click("确认交付");
    await edit.waitFor({ state: "hidden" });
    await ready();
  }
  await click("归还");
  for (const code of codes) {
    await scanner.fill(code);
    await scanner.press("Enter");
  }
  await p.locator(".scanrow").nth(1).waitFor();
  await field("branch").selectOption("社区馆");
  await field("shelf").fill("C-12");
  await field("inspection").fill("装订完好");
  await snap("returns");
  await click("确认归还");
  await edit.waitFor({ state: "hidden" });
  await ready();
  await click("退出");
  await p.locator(".login-content").waitFor();
  p = await login(false);
  await matrix("reader");
  await p.setViewportSize({ width: 390, height: 844 });
  await click("借阅");
  await p.locator("[name=method]").selectOption("上门配送");
  await p.locator("[name=destination]").fill("示例路 18 号，图书室");
  await snap("delivery");
  await click("确认借阅");
  await p.locator(".editor").waitFor({ state: "hidden" });
  await ready();
  await visit("借阅与归还");
  await snap("mine");
  await click("详情");
  await snap("ticket");
  await click("关闭详情");
  await click("取消");
  await click("确认取消");
  await p.locator(".editor").waitFor({ state: "hidden" });
  await ready();
  assert.deepEqual(errors, []);
  console.log("browser flows passed");
} finally {
  await b.close();
}
