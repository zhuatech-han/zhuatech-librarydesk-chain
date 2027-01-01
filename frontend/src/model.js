export const views = {
  copies: [
    "馆藏管理",
    "title code state branch shelf category price",
    "录入 批量导入",
    "在架 已锁定 借出 报损",
    "书名、馆码、ISBN、作者、分类",
  ],
};
export const fields = {
  title: "书名",
  isbn: "ISBN",
  author: "作者",
  publisher: "出版社",
  category: "分类",
  price: "定价",
  branch: "分馆",
  shelf: "架位",
  code: "馆码",
  tag: "标签码",
  state: "状态",
  qty: "册数",
  rows: "表格内容",
  created: "登记时间",
  password: "新密码",
  old: "原密码",
};
export const money = ["price"];
export const forms = {
  录入: "isbn title author publisher category price branch shelf qty",
  编辑: "title author publisher category price",
  批量导入: "rows",
  改密: "old password",
};
export function actions(k, r, admin, reader) {
  if (k === "copies")
    return [
      "编辑",
      "绑定标签",
      ...(r.tag ? ["解绑"] : []),
      ...(r.state === "在架"
        ? ["调拨", "报损"]
        : r.state === "报损"
          ? ["修复"]
          : []),
    ];
  if (k === "shelf")
    return r.code ? ["借阅"] : Number(r.network) === 0 ? ["订阅"] : [];
  if (k === "cards" || k === "staff")
    return [
      ...(r.mode === "储值" && r.state === "正常" ? ["充值"] : []),
      ...(admin ? [r.state === "正常" ? "停用" : "启用", "重置密码"] : []),
    ];
  if (k === "policy" && admin) return ["调整政策"];
  if (k === "loans") {
    const ops = [];
    if (["待自提", "待发出", "运送中"].includes(r.state) && !reader)
      ops.push(r.state === "待发出" ? "发出" : "交付");
    if (["待自提", "待发出"].includes(r.state)) ops.push("取消");
    if (r.state === "在借") {
      if (!r.renewed && r.reminder !== "已逾期") ops.push("申请续借");
      ops.push("预约归还");
    }
    if (r.state === "待续审" && !reader) ops.push("批准续借", "拒绝续借");
    if (["在借", "待续审", "待验收"].includes(r.state) && !reader)
      ops.push("归还");
    return ops;
  }
  return [];
}
export function display(k, v) {
  if (v === null || v === undefined || v === "") return "—";
  if (["due", "expires"].includes(k)) return String(v).slice(0, 10);
  if (["created", "delivered", "finished", "notified"].includes(k))
    return String(v).slice(0, 19).replace("T", " ");
  if (money.includes(k)) return "¥" + (v / 100).toFixed(2);
  return String(v).replace(/^(\d{4}-\d\d-\d\d)T/, "$1 ");
}
Object.assign(views, {
  shelf: [
    "在线选书",
    "title author state branch available category price",
    "",
    "可借 暂无",
    "书名、作者、分类、ISBN",
  ],
  cards: [
    "读者与会员",
    "label login state tier balance credits expires",
    "开卡",
    "正常 停用",
    "姓名、借阅证号、卡种",
  ],
  loans: [
    "借阅与归还",
    "title code state login method due reminder",
    "借阅 归还",
    "待自提 待发出 运送中 在借 待续审 待验收 已还 已取消",
    "证号、书名、馆码、已逾期",
  ],
  watch: [
    "到馆订阅",
    "title isbn state login created notified",
    "",
    "等待到馆 已到馆",
  ],
  ledger: ["收退台账", "event ticket login mode amount balance created"],
  stock: [
    "馆藏盘点",
    "branch created state expected scanned actor",
    "盘点",
    "相符 有差异",
  ],
  report: ["分馆统计", "branch orders outstanding returned income held"],
  policy: ["借阅政策", "tier mode quota duration daily deposit penalty"],
  branches: ["分馆目录", "branch address", "新增分馆"],
  staff: ["馆员账号", "label login state created", "新增馆员", "正常 停用"],
  audit: ["操作审计", "event actor state target created", "", "成功 拒绝 失败"],
});
Object.assign(fields, {
  id: "记录号",
  login: "账号 / 证号",
  label: "姓名",
  credits: "剩余次数",
  network: "全网在架",
  available: "本馆在架",
  balance: "储值余额",
  expires: "有效期至",
  plan: "会员政策",
  tier: "卡种",
  mode: "结算类型",
  method: "交付方式",
  days: "借期（天）",
  duration: "借期（天）",
  minimum: "最短计租天数",
  ceiling: "单册价格上限",
  daily: "日租金",
  rent: "累计租金",
  deposit: "押金",
  freight: "配送费 / 册",
  penalty: "逾期费 / 天",
  latefee: "逾期费用",
  due: "应还日",
  reminder: "提醒",
  quota: "可借上限",
  destination: "自提点或配送信息",
  tracking: "运单号",
  delivered: "交付时间",
  received: "归还馆",
  finished: "结束时间",
  returnnote: "归还预约",
  renewed: "续借次数",
  way: "归还方式",
  note: "说明 / 时间与地址",
  condition: "处理结果",
  inspection: "验收记录",
  notified: "到馆时间",
  ticket: "借阅单号",
  actor: "经办人",
  amount: "金额",
  event: "事项",
  target: "操作对象",
  orders: "累计单量",
  outstanding: "未结",
  returned: "已归还",
  income: "已交付租金及杂费",
  held: "在押金额",
  address: "地址",
  expected: "应在架",
  scanned: "实扫",
  missing: "盘亏馆码",
  surplus: "盘盈码",
  validity: "有效天数",
});
money.push(
  "daily",
  "rent",
  "deposit",
  "freight",
  "penalty",
  "latefee",
  "amount",
  "balance",
  "income",
  "held",
  "ceiling",
);
Object.assign(forms, {
  开卡: "label login plan password",
  新增馆员: "label login password",
  新增分馆: "branch address",
  调整政策: "quota duration minimum ceiling daily deposit penalty freight",
  重置密码: "password",
  充值: "amount",
  绑定标签: "tag",
  调拨: "branch shelf",
  报损: "note",
  修复: "note",
  借阅: "login days method destination",
  发出: "tracking",
  预约归还: "way note",
  归还: "branch shelf condition inspection",
  盘点: "branch",
});
