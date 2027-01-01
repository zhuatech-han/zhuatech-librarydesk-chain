<script setup>
import { ref, computed, onMounted, nextTick } from "vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import { fields, views, money, forms, display, actions } from "./model.js";
const staff = location.pathname.endsWith("/admin.html"),
  start = staff ? "copies" : "shelf";
const user = ref(),
  login = ref(""),
  password = ref(""),
  kind = ref(start),
  nav = ref(false),
  options = ref({}),
  draft = ref({}),
  filter = ref({}),
  page = ref(1),
  rows = ref([]),
  total = ref(0),
  detail = ref(),
  busy = ref(false),
  loading = ref(true),
  error = ref(""),
  message = ref(""),
  failure = ref(""),
  editor = ref(),
  op = ref(""),
  data = ref({}),
  origin = ref({}),
  token = ref("");
const admin = computed(() => user.value?.kind === "admin"),
  screen = computed(() => views[kind.value]),
  cols = computed(() => screen.value[1].split(" ")),
  menu = computed(() =>
    Object.keys(views).filter((k) =>
      staff
        ? !["shelf"].includes(k) &&
          (admin.value || !["staff", "audit"].includes(k))
        : ["shelf", "loans", "watch", "ledger", "branches"].includes(k),
    ),
  );
const split = (s) => (s ? s.split(" ") : []);
const ops = (r) => actions(kind.value, r, admin.value, !staff);
const tools = computed(() =>
  !staff
    ? []
    : split(screen.value[2]).filter(
        (x) => admin.value || !["新增分馆", "新增馆员"].includes(x),
      ),
);
const branches = computed(
  () => options.value.branches?.map((x) => x.branch) || [],
);
const choices = computed(() => ({
  branch: op.value === "新增分馆" ? null : branches.value,
  method: ["到馆自提", "自提点", "上门配送"],
  condition: ["在架", "报损"],
  way: ["到馆", "快递", "上门取件"],
}));
const inputs = computed(() =>
  split(forms[op.value]).filter(
    (k) =>
      !(k === "destination" && data.value.method === "到馆自提") &&
      !(k === "login" && !staff),
  ),
);
const scans = ref([]),
  scan = ref(""),
  checking = ref(false),
  card = ref(null);
const scanMode = computed(
  () => staff && ["借阅", "盘点", "归还"].includes(op.value),
);
const price = computed(() => {
  const m = card.value;
  if (!m || op.value !== "借阅") return "";
  const n = staff ? scans.value.length : 1;
  const fee =
    n *
    (m.daily * Math.max(Number(data.value.days) || 0, m.minimum) +
      m.deposit +
      (data.value.method === "到馆自提" ? 0 : m.freight));
  return (
    m.tier +
    " · " +
    n +
    " 册 · 含押金 " +
    display("deposit", n * m.deposit) +
    " · 合计 " +
    display("rent", fee)
  );
});
async function cardInfo() {
  const d = data.value;
  if (!staff || op.value !== "借阅" || !d.login) return;
  const login = d.login;
  card.value = null;
  failure.value = "";
  try {
    const m = await api("lookup?type=card&code=" + encodeURIComponent(login));
    if (d === data.value && d.login === login) card.value = m;
  } catch (e) {
    failure.value = reason(e);
  }
}
let queue = Promise.resolve();
function add() {
  const s = scan.value.trim(),
    d = data.value,
    x = op.value;
  if (!s) return;
  scan.value = "";
  checking.value = true;
  failure.value = "";
  queue = queue.then(async () => {
    try {
      let r;
      try {
        r = await api(
          "lookup?type=" +
            (x === "归还" ? "return" : "copy") +
            "&code=" +
            encodeURIComponent(s),
        );
      } catch (e) {
        if (x === "盘点" && e.message === "记录不存在")
          r = { code: s.toUpperCase(), title: "未登记" };
        else throw e;
      }
      if (data.value !== d) return;
      if (scans.value.some((a) => a.code === r.code)) throw Error("该册已扫描");
      if (x === "借阅" && r.state !== "在架") throw Error("该册不可借");
      scans.value.push(r);
    } catch (e) {
      if (d === data.value) failure.value = reason(e);
    }
  });
  const last = queue;
  last.finally(() => {
    if (queue === last) checking.value = false;
  });
}
async function download() {
  const columns =
    kind.value === "copies"
      ? ["isbn", "code", "tag", "branch", "shelf", "title"]
      : [
          "branch",
          "created",
          "expected",
          "scanned",
          "missing",
          "surplus",
          "actor",
        ];
  const list = [columns.map((k) => fields[k]).join("\t")],
    params = { kind: kind.value, ...filter.value };
  const who = user.value;
  try {
    for (let p = 1; p <= Math.ceil(total.value / 10); p++) {
      const r = await api(
        "page?" + new URLSearchParams({ ...params, page: p }),
      );
      if (who !== user.value) return;
      for (const row of r.rows)
        list.push(
          columns
            .map((k) => String(row[k] ?? "").replace(/^[\s=+@-]/, "'$&"))
            .join("\t"),
        );
    }
    const a = document.createElement("a");
    a.href = URL.createObjectURL(
      new Blob(["\ufeff" + list.join("\n")], {
        type: "text/tab-separated-values",
      }),
    );
    a.download = kind.value + ".tsv";
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 2000);
  } catch (e) {
    error.value = reason(e);
  }
}
async function readFile(e) {
  const file = e.target.files[0];
  if (!file) return;
  if (file.size > 200000) {
    failure.value = "文件过大";
    return;
  }
  data.value.rows = await file.text();
}

let sequence = 0;
function clear() {
  sequence++;
  user.value = null;
  options.value = {};
  card.value = null;
  origin.value = {};
  scans.value = [];
  draft.value = {};
  filter.value = {};
  detail.value = null;
  editor.value?.close();
  rows.value = [];
  data.value = {};
  message.value = "";
  nav.value = false;
  loading.value = false;
  busy.value = false;
  password.value = "";
  login.value = "";
}
async function api(path, payload) {
  const who = user.value;
  const res = await fetch("/api/" + path, {
    method: payload ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-LibraryDesk": "1",
      ...(who ? { "X-Account": who.login } : {}),
    },
    body: payload ? JSON.stringify(payload) : undefined,
    signal: AbortSignal.timeout(15000),
  });
  const result = await res.json().catch(() => ({}));
  if (who !== user.value) throw Error("账号已切换");
  if (!res.ok) {
    if (res.status === 401 && who) clear();
    throw Error(
      result.message ||
        (res.status === 429 ? "操作频繁，请稍后重试" : "请求失败，请刷新核对"),
    );
  }
  return result;
}
function reason(e) {
  return ["TimeoutError", "TypeError"].includes(e.name)
    ? "网络异常，请先刷新核对结果"
    : e.message;
}
async function sign(restore = false) {
  error.value = "";
  busy.value = true;
  try {
    const u = restore
      ? (await api("session")).user
      : await api("login", {
          login: login.value,
          password: password.value,
          mode: staff ? "staff" : "member",
        });
    if ((u.kind === "member") === staff) {
      error.value = "请切换登录入口";
      return;
    }
    user.value = u;
    password.value = "";
    await go(start);
  } catch (e) {
    if (!restore || e.message !== "登录已失效") error.value = reason(e);
  } finally {
    loading.value = false;
    busy.value = false;
  }
}
async function logout() {
  try {
    await api("logout", {});
    clear();
    error.value = "";
  } catch (e) {
    error.value = reason(e);
  }
}
onMounted(() => sign(true));
async function load(n = 1) {
  const id = ++sequence;
  loading.value = true;
  error.value = "";
  try {
    const [r, o] = await Promise.all([
      api(
        "page?" +
          new URLSearchParams({ kind: kind.value, page: n, ...filter.value }),
      ),
      api("options"),
    ]);
    if (sequence !== id) return;
    rows.value = r.rows;
    total.value = r.total;
    page.value = r.page;
    options.value = o;
  } catch (e) {
    if (sequence === id || !user.value) error.value = reason(e);
  } finally {
    if (sequence === id) loading.value = false;
  }
}
function search(reset = false) {
  if (reset) draft.value = {};
  filter.value = Object.fromEntries(
    Object.entries(draft.value).filter(([, v]) => v),
  );
  message.value = "";
  return load();
}
function go(k) {
  kind.value = k;
  nav.value = false;
  rows.value = [];
  detail.value = null;
  window.scrollTo(0, 0);
  return search(true);
}
async function open(x, r = {}) {
  op.value = x;
  origin.value = r;
  failure.value = "";
  token.value = crypto.randomUUID();
  data.value = { branch: r.branch || branches.value[0], qty: "1" };
  scans.value = [];
  scan.value = "";
  card.value = staff ? null : options.value.card;
  if (x === "借阅")
    Object.assign(data.value, {
      days: String(Math.min(7, card.value?.duration || 7)),
      method: "到馆自提",
    });
  if (x === "归还") {
    data.value.condition = "在架";
    if (r.code) scans.value = [r];
  }
  if (x === "绑定标签") data.value.tag = "";
  if (x === "开卡") data.value.plan = "1";
  if (x === "预约归还") data.value.way = "到馆";
  if (x === "新增分馆") data.value.branch = "";
  for (const k of split(forms[x]))
    if (r[k] != null)
      data.value[k] = money.includes(k)
        ? (r[k] / 100).toFixed(2)
        : String(r[k]);
  await nextTick();
  editor.value.showModal();
}
async function lookup() {
  if (op.value !== "录入" || !data.value.isbn) return;
  const d = data.value,
    i = d.isbn;
  failure.value = "";
  try {
    const [r] = await api("lookup?type=isbn&code=" + encodeURIComponent(i));
    if (r && i === d.isbn)
      Object.assign(d, r, { price: (r.price / 100).toFixed(2) });
  } catch (e) {
    failure.value = reason(e);
  }
}
async function save() {
  if (busy.value) return;
  busy.value = true;
  failure.value = "";
  try {
    const r = origin.value;
    if (scanMode.value && scan.value) throw Error("请先将输入的馆码加入清单");
    if (scanMode.value && op.value !== "盘点" && !scans.value.length)
      throw Error("请先扫描馆码");
    if (
      op.value === "借阅" &&
      staff &&
      (!card.value || card.value.login !== data.value.login)
    ) {
      await cardInfo();
      if (!card.value) throw Error("请核对读者证号");
    }

    const result = await api("command", {
      id: r.id,
      code: r.code,
      isbn: r.isbn,
      revision: r.revision,
      ...data.value,
      codes: staff ? scans.value.map((s) => s.code).join(",") : r.code,
      tickets:
        op.value === "归还"
          ? scans.value.map((s) => s.id).join(",")
          : undefined,
      op: op.value,
      token: token.value,
    });
    editor.value.close();
    detail.value = null;
    if (op.value === "改密") {
      clear();
      return;
    }
    message.value = op.value + "成功 · " + result.target;
    await load(page.value);
  } catch (e) {
    failure.value = reason(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="nav = !nav"
    >
      <i class="next-icon next-icon-menu next-medium"></i>
    </button>
    <a class="brand" href="https://www.zhuatech.cn/"
      >知华科技<span>{{ staff ? "图书借阅" : "读者书架" }}</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="open('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
    <a v-else :href="staff ? '/' : '/admin.html'">{{
      staff ? "读者入口" : "馆员入口"
    }}</a>
  </header>
  <main v-if="!user" class="login-page">
    <form class="login-content" @submit.prevent="sign()">
      <h1>{{ staff ? "馆员登录" : "读者登录" }}</h1>
      <label
        >{{ staff ? "馆员账号" : "借阅证号"
        }}<input v-model.trim="login" required autocomplete="username"
      /></label>
      <label
        >密码<input
          v-model="password"
          required
          type="password"
          autocomplete="current-password"
      /></label>
      <div v-if="error" role="alert">{{ error }}</div>
      <button class="primary" :disabled="busy">登录</button>
    </form>
  </main>
  <template v-else>
    <div v-if="nav" class="shade" @click="nav = false"></div>
    <aside class="sidebar" :class="{ open: nav }">
      <h2>{{ staff ? "借阅工作台" : "读者服务" }}</h2>
      <button
        v-for="k in menu"
        :key="k"
        :class="{ active: k === kind }"
        @click="go(k)"
      >
        {{ views[k][0] }}
      </button>
    </aside>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(start)">
          {{ staff ? "工作台" : "读者服务" }}
        </button>
        / <span>{{ screen[0] }}</span>
      </div>
      <div class="heading">
        <h1>{{ screen[0] }}</h1>
        <div class="action-bar">
          <button
            v-if="['copies', 'stock'].includes(kind)"
            :disabled="!total || loading"
            @click="download"
          >
            {{ kind === "copies" ? "导出码单" : "导出差异" }}</button
          ><button
            v-for="(x, i) in tools"
            :key="x"
            :class="{ primary: !i }"
            @click="open(x)"
          >
            {{ x }}
          </button>
        </div>
      </div>
      <div v-if="!staff && options.card" class="bar muted">
        <span>{{ options.card.tier }} · {{ user.login }}</span
        ><span>限借 {{ options.card.quota }} 册</span
        ><span>最长 {{ options.card.duration }} 天</span>
        <span v-if="options.card.mode === '储值'"
          >余额 {{ display("balance", options.card.balance) }}</span
        >
        <span v-if="options.card.mode === '次卡'"
          >余 {{ options.card.credits }} 次</span
        >
        <span v-if="options.card.expires"
          >有效至 {{ display("expires", options.card.expires) }}</span
        >
      </div>
      <form class="filters" @submit.prevent="search()">
        <input
          v-model.trim="draft.q"
          aria-label="关键词"
          :placeholder="screen[4] || '关键词'"
          maxlength="100"
        />
        <select v-if="screen[3]" v-model="draft.state" aria-label="状态">
          <option :value="undefined">全部状态</option>
          <option v-for="s in split(screen[3])" :key="s">{{ s }}</option>
        </select>
        <select
          v-if="['copies', 'shelf', 'loans', 'stock'].includes(kind)"
          v-model="draft.branch"
          aria-label="分馆"
        >
          <option :value="undefined">全部分馆</option>
          <option v-for="s in branches" :key="s">{{ s }}</option>
        </select>
        <button class="primary">查询</button
        ><button type="button" @click="search(true)">重置</button>
      </form>
      <div v-if="message" role="status">{{ message }}</div>
      <div v-if="loading" class="empty">正在加载…</div>
      <div v-else-if="error" role="alert">
        {{ error }} <button @click="load(page)">重试</button>
      </div>
      <div v-else-if="!rows.length" class="empty">
        {{ Object.values(filter).some(Boolean) ? "没有匹配记录" : "暂无记录" }}
        <button class="link" @click="search(true)">重置</button>
      </div>
      <template v-else>
        <div class="desktop-record-table">
          <table>
            <thead>
              <tr>
                <th
                  v-for="k in cols.filter((x) => x !== cols[1])"
                  :key="k"
                  :class="{ number: money.includes(k) }"
                >
                  {{ fields[k]
                  }}{{ k === cols[0] ? " / " + fields[cols[1]] : "" }}
                </th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in rows" :key="r.id || r.isbn + r.branch">
                <td>
                  <button class="link name" @click="detail = r">
                    {{ display(cols[0], r[cols[0]]) }}</button
                  ><span class="code-line">{{
                    display(cols[1], r[cols[1]])
                  }}</span>
                </td>
                <td
                  v-for="k in cols.slice(2)"
                  :key="k"
                  :class="{ number: money.includes(k) }"
                >
                  <StatusText v-if="k === 'state'" :text="r.state" /><template
                    v-else
                    >{{ display(k, r[k]) }}</template
                  >
                </td>
                <td>
                  <div class="row-actions">
                    <button class="link" @click="detail = r">详情</button
                    ><button
                      v-for="x in ops(r).slice(0, 1)"
                      :key="x"
                      class="link"
                      @click="open(x, r)"
                    >
                      {{ x }}
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mobile-record-list">
          <article v-for="r in rows" :key="r.id || r.isbn + r.branch">
            <div class="mobile-record-heading">
              <button class="link name" @click="detail = r">
                {{ r[cols[0]] }}</button
              ><StatusText v-if="r.state" :text="r.state" />
            </div>
            <p class="summary">
              <span
                v-for="k in cols.slice(1).filter((x) => x !== 'state')"
                :key="k"
                >{{ fields[k] }} {{ display(k, r[k]) }}</span
              >
            </p>
            <div class="row-actions">
              <button class="link" @click="detail = r">详情</button
              ><button
                v-for="x in ops(r).slice(0, 2)"
                :key="x"
                class="link"
                @click="open(x, r)"
              >
                {{ x }}
              </button>
            </div>
          </article>
        </div>
        <div class="pager">
          共 {{ total }} 条<button
            :disabled="page <= 1"
            @click="load(page - 1)"
          >
            上一页</button
          >{{ page }} / {{ Math.ceil(total / 10)
          }}<button :disabled="page * 10 >= total" @click="load(page + 1)">
            下一页
          </button>
        </div>
      </template>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="detail"
      :title="String(detail[cols[0]])"
      @close="detail = null"
    >
      <div class="detail-context">
        {{ screen[0] }} · {{ display(cols[1], detail[cols[1]])
        }}<StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div class="action-bar">
        <button
          v-for="(x, i) in ops(detail)"
          :key="x"
          :class="{ primary: !i }"
          @click="open(x, detail)"
        >
          {{ x }}
        </button>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter((k) => fields[k])"
          :key="k"
          ><div class="muted">{{ fields[k] }}</div>
          <div>{{ display(k, detail[k]) }}</div></template
        >
      </div></RecordDrawer
    >
    <dialog
      ref="editor"
      class="editor"
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="save">
        <h2>{{ op }} {{ origin.code || origin.login || "" }}</h2>
        <div class="editor-body">
          <div v-if="origin.title || origin.tier" class="context">
            {{ origin.title || origin.tier }} ·
            {{ origin.branch || origin.label || origin.mode }}
            <template v-if="kind === 'loans'">
              · 租金 {{ display("rent", origin.rent) }} · 押金
              {{ display("deposit", origin.deposit) }} · 运费
              {{ display("freight", origin.freight) }}</template
            >
          </div>
          <div v-if="op === '批量导入'" class="context">
            ISBN、书名、作者、出版社、分类、定价、分馆、架位、册数<input
              type="file"
              accept=".tsv,.txt"
              @change="readFile"
            />
          </div>
          <label v-for="k in inputs" :key="k"
            ><span>{{ fields[k] }}</span>
            <select
              v-if="k === 'plan'"
              v-model="data.plan"
              aria-label="会员政策"
            >
              <option
                v-for="v in options.policies"
                :key="v.id"
                :value="String(v.id)"
              >
                {{ v.tier }} · {{ v.duration }} 天
              </option>
            </select>
            <select v-else-if="choices[k]" :name="k" v-model="data[k]" required>
              <option v-for="v in choices[k]" :key="v">{{ v }}</option>
            </select>
            <textarea
              v-else-if="k === 'rows'"
              v-model="data[k]"
              rows="7"
              required
            ></textarea>
            <input
              v-else
              v-model="data[k]"
              :name="k"
              :type="['old', 'password'].includes(k) ? 'password' : 'text'"
              required
              @keydown.enter="
                ['isbn', 'login'].includes(k) &&
                ($event.preventDefault(), k === 'isbn' ? lookup() : cardInfo())
              "
              @blur="k === 'isbn' ? lookup() : k === 'login' && cardInfo()"
            />
          </label>
          <div v-if="scanMode" class="scanbox">
            <div class="bar">
              <input
                v-model="scan"
                placeholder="馆码或标签码"
                aria-label="馆码或标签码"
                @keydown.enter.prevent="add"
              /><button type="button" @click="add">加入</button>共
              {{ scans.length }} 册
            </div>
            <div v-for="(v, i) in scans" :key="v.code" class="scanrow">
              {{ v.title }} · {{ v.code }}
              <span v-if="op === '归还'"
                >借阅单 #{{ v.id }} · {{ v.login }} · 退押
                {{ display("deposit", v.deposit) }} · 逾期
                {{ display("latefee", v.latefee) }}</span
              ><button class="link" type="button" @click="scans.splice(i, 1)">
                移除
              </button>
            </div>
          </div>
          <p v-if="price" class="context">{{ price }}</p>
          <p v-if="op === '取消'">取消后释放该册，已扣储值或次数将原路退还。</p>
          <p v-if="op === '申请续借' || op === '批准续借'">
            延长 {{ origin.duration }} 天，追加租金
            {{ display("rent", origin.daily * origin.duration) }}
          </p>
          <p v-if="op === '停用'">停用后该账号将退出，无法继续登录。</p>
          <p v-if="op === '编辑'">保存后同步更新同一 ISBN 的全部馆藏。</p>
          <p v-if="op === '盘点' && !scans.length">
            空清单将全部在架册记为盘亏，不修改库存。
          </p>
          <p v-if="op === '交付' || op === '充值'">
            请先核对线下收款或储值记录。
          </p>
        </div>
        <div class="bar">
          <div v-if="failure" role="alert">{{ failure }}</div>
          <button type="button" :disabled="busy" @click="editor.close()">
            取消</button
          ><button class="primary" :disabled="busy || checking">
            确认{{ op }}
          </button>
        </div>
      </form>
    </dialog>
  </template>
</template>
