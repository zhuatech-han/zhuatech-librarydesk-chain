package cn.zhuatech.librarydesk;

import static cn.zhuatech.librarydesk.Rules.*;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  void audit(String who, String event, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created) values(?,?,?,?,?)",
        who,
        event,
        target,
        result,
        now());
  }

  static long num(Map<String, Object> row, String key) {
    return ((Number) row.get(key)).longValue();
  }

  static Map<String, Object> one(List<Map<String, Object>> rows) {
    if (rows.isEmpty()) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  User active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where id=? and revision=? and enabled=1"
                    + (lock ? " for share" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "登录已失效");
    return u;
  }

  static void ensure(boolean valid, String why) {
    if (!valid) throw new Problem(409, why);
  }

  static int count(Map<String, String> d, String k, int max) {
    int n = id(d, k);
    if (n > max) throw new Problem("数量或期限超过 " + max);
    return n;
  }

  static String isbn(String s) {
    s = s.replace("-", "").strip();
    if (!s.matches("97[89][0-9]{10}")) throw new Problem("请输入 ISBN-13");
    int sum = 0;
    for (int i = 0; i < 13; i++) sum += (s.charAt(i) - 48) * (i % 2 == 0 ? 1 : 3);
    if (sum % 10 != 0) throw new Problem("ISBN 校验位错误");
    return s;
  }

  static String scan(String s) {
    if (s == null || !s.matches("[A-Za-z0-9_-]{1,48}")) throw new Problem("馆码或标签格式错误");
    return s.toUpperCase(Locale.ROOT);
  }

  static long late(java.time.LocalDate due, java.time.LocalDate day, long rate) {
    return Math.max(0, day.toEpochDay() - due.toEpochDay()) * rate;
  }

  static long rent(long days, long min, long daily) {
    return Math.max(days, min) * daily;
  }

  Map<String, Object> row(String sql, Object... a) {
    return one(db.queryForList(sql, a));
  }

  long scalar(String sql, Object... a) {
    return db.queryForObject(sql, Long.class, a);
  }

  String branch(Map<String, String> d) {
    return row("select branch from branch where branch=?", field(d, "branch", 36))
        .get("branch")
        .toString();
  }

  Map<String, Object> copy(String s) {
    return row("select * from catalogue where code=? or tag=?", scan(s), scan(s));
  }

  void alert(String isbn) {
    db.update("update watch set state='已到馆',notified=? where isbn=? and state='等待到馆'", now(), isbn);
  }

  void entry(Map<String, String> d, boolean edit) {
    String i = isbn(field(d, "isbn", 20));
    String t = field(d, "title", 100),
        a = field(d, "author", 60),
        p = field(d, "publisher", 60),
        g = field(d, "category", 32);
    long price = money(d.get("price"));
    if (edit) {
      ensure(
          db.update(
                  "update title_entry set title=?,author=?,publisher=?,category=?,price=?,revision=revision+1 where isbn=? and revision=?",
                  t,
                  a,
                  p,
                  g,
                  price,
                  i,
                  id(d, "revision"))
              == 1,
          "书目已更新，请刷新");
      return;
    }
    if (scalar("select count(*) from title_entry where isbn=?", i) == 0)
      db.update(
          "insert into title_entry(isbn,title,author,publisher,category,price) values(?,?,?,?,?,?)",
          i,
          t,
          a,
          p,
          g,
          price);
    else
      ensure(
          scalar(
                  "select count(*) from title_entry where isbn=? and title=? and author=? and publisher=? and category=? and price=?",
                  i,
                  t,
                  a,
                  p,
                  g,
                  price)
              == 1,
          "ISBN 已有不同书目，请先核对");
    String b = branch(d), shelf = field(d, "shelf", 24);
    for (int n = count(d, "qty", 100); n > 0; n--) {
      String code =
          "L"
              + UUID.randomUUID()
                  .toString()
                  .replace("-", "")
                  .substring(0, 12)
                  .toUpperCase(Locale.ROOT);
      ensure(scalar("select count(*) from copy where tag=?", code) == 0, "馆码冲突，请重新提交");
      db.update(
          "insert into copy(code,isbn,branch,shelf,created) values(?,?,?,?,?)",
          code,
          i,
          b,
          shelf,
          now());
    }
    alert(i);
  }

  void post(User u, long reader, Object ticket, String event, String mode, long amount) {
    if (mode.equals("储值")) {
      ensure(
          db.update(
                  "update account set balance=balance-? where id=? and balance-? between 0 and 9999999999",
                  amount,
                  reader,
                  amount)
              == 1,
          "储值余额不足或超限");
    }
    db.update(
        "insert into ledger(reader,ticket,event,mode,amount,balance,actor,created) select id,?,?,?,?,balance,?,? from account where id=?",
        ticket,
        event,
        mode,
        amount,
        u.login(),
        now(),
        reader);
  }

  static String[] codes(Map<String, String> d, int max) {
    String raw = Objects.toString(d.get("codes"), "").strip();
    if (raw.isEmpty()) throw new Problem("请扫描馆码");
    String[] list = raw.split("[\\s,，]+");
    if (list.length > max) throw new Problem("单次上限 " + max + " 册");
    return list;
  }

  String borrow(User u, Map<String, String> d) {
    String login = u.member() ? u.login() : field(d, "login", 32);
    var m =
        row(
            "select a.id as reader,a.expires,a.credits,p.* from account a join policy p on p.id=a.plan where login=? and a.kind='member' and enabled=1",
            login);
    long reader = num(m, "reader");
    String mode = m.get("mode").toString();
    String[] list = codes(d, 20);
    int days = count(d, "days", 365);
    ensure(days <= num(m, "duration"), "超过最长借期");
    ensure(
        m.get("expires") == null
            || !java.time.LocalDate.parse(m.get("expires").toString())
                .isBefore(now().toLocalDate()),
        "会员已过期");
    ensure(
        scalar("select count(*) from loan where reader=? and finished is null", reader)
                + list.length
            <= num(m, "quota"),
        "超过同时在借上限");
    if (mode.equals("次卡"))
      ensure(
          db.update(
                  "update account set credits=credits-? where id=? and credits>=?",
                  list.length,
                  reader,
                  list.length)
              == 1,
          "剩余次数不足");
    String method = field(d, "method", 12);
    if (!List.of("到馆自提", "自提点", "上门配送").contains(method)) throw new Problem("交付方式不支持");
    String dest = method.equals("到馆自提") ? "" : field(d, "destination", 160);
    long freight = method.equals("到馆自提") ? 0 : num(m, "freight"),
        daily = num(m, "daily"),
        deposit = num(m, "deposit"),
        rent = rent(days, num(m, "minimum"), daily);
    StringJoiner out = new StringJoiner(",");
    for (String s : list) {
      var c = copy(s);
      String code = (String) c.get("code");
      ensure(!u.member() || code.equals(scan(s)), "请使用馆码");
      ensure(num(c, "price") <= num(m, "ceiling"), "超过单册定价上限");
      ensure(
          db.update("update copy set state='已锁定' where code=? and state='在架'", code) == 1,
          "该册已不可借");
      db.update(
          "insert into loan(reader,code,branch,method,destination,state,tier,mode,duration,daily,rent,deposit,penalty,freight,created) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
          reader,
          code,
          c.get("branch"),
          method,
          dest,
          method.equals("到馆自提") ? "待自提" : "待发出",
          m.get("tier"),
          mode,
          days,
          daily,
          rent,
          deposit,
          m.get("penalty"),
          freight,
          now());
      long ticket = scalar("select last_insert_id()");
      if (mode.equals("储值")) collect(u, row("select * from loan where id=?", ticket), 1);
      out.add("#" + ticket + " " + code);
    }
    return login + " " + out;
  }

  void collect(User u, Map<String, Object> l, int sign) {
    for (String k : List.of("rent", "deposit", "freight")) {
      long value = num(l, k);
      if (value > 0)
        post(
            u,
            num(l, "reader"),
            l.get("id"),
            (sign < 0 ? "撤销" : "")
                + Map.of("rent", "预收租金", "deposit", "收押金", "freight", "运费").get(k),
            l.get("mode").toString(),
            value * sign);
    }
  }

  String process(User u, Map<String, String> d, String op) {
    int key = id(d, "id");
    var l = row("select * from tickets where id=?", key);
    u.require(!u.member() || num(l, "reader") == u.id());
    String state = l.get("state").toString(),
        mode = l.get("mode").toString(),
        code = l.get("code").toString();
    long reader = num(l, "reader");
    var today = now().toLocalDate();
    switch (op) {
      case "取消" -> {
        ensure(List.of("待自提", "待发出").contains(state), "当前状态无法取消");
        if (mode.equals("储值")) collect(u, l, -1);
        if (mode.equals("次卡")) db.update("update account set credits=credits+1 where id=?", reader);
        db.update("update loan set state='已取消',finished=? where id=?", now(), key);
        db.update("update copy set state='在架' where code=?", code);
        alert(l.get("isbn").toString());
      }
      case "发出" -> {
        ensure(state.equals("待发出"), "不能重复发出");
        db.update(
            "update loan set state='运送中',tracking=? where id=?", field(d, "tracking", 64), key);
      }
      case "交付" -> {
        ensure(List.of("待自提", "运送中").contains(state), "尚未发出或已交付");
        if (!mode.equals("储值")) collect(u, l, 1);
        db.update(
            "update loan set state='在借',delivered=?,due=? where id=?",
            now(),
            today.plusDays(num(l, "duration")),
            key);
        db.update("update copy set state='借出' where code=?", code);
      }
      case "申请续借", "批准续借", "拒绝续借" -> {
        boolean apply = op.equals("申请续借");
        ensure(state.equals(apply ? "在借" : "待续审") && num(l, "renewed") == 0, "当前不能续借");
        if (op.equals("拒绝续借")) db.update("update loan set state='在借' where id=?", key);
        else {
          var due = java.time.LocalDate.parse(l.get("due").toString());
          ensure(!today.isAfter(due), "逾期不能续借");
          if (apply) db.update("update loan set state='待续审' where id=?", key);
          else {
            long extra = num(l, "daily") * num(l, "duration");
            if (extra > 0) post(u, reader, key, "续借租金", mode, extra);
            db.update(
                "update loan set state='在借',renewed=1,rent=rent+?,due=? where id=?",
                extra,
                due.plusDays(num(l, "duration")),
                key);
          }
        }
      }
      case "预约归还" -> {
        ensure(state.equals("在借"), "当前无法预约");
        String way = field(d, "way", 12);
        if (!List.of("到馆", "快递", "上门取件").contains(way)) throw new Problem("请选择归还方式");
        db.update(
            "update loan set state='待验收',returnnote=? where id=?",
            way + " · " + field(d, "note", 160),
            key);
      }
      default -> throw new Problem("未知操作");
    }
    return "#" + key + " " + code;
  }

  Map<String, Object> pending(String s) {
    String code = copy(s).get("code").toString();
    var l =
        oneOrConflict(
            db.queryForList(
                "select * from tickets where code=? and finished is null and delivered is not null",
                code));
    l.put(
        "latefee",
        late(
            java.time.LocalDate.parse(l.get("due").toString()),
            now().toLocalDate(),
            num(l, "penalty")));
    return l;
  }

  Map<String, Object> oneOrConflict(List<Map<String, Object>> rows) {
    ensure(!rows.isEmpty(), "该册没有在借单");
    return rows.getFirst();
  }

  String receive(User u, Map<String, String> d) {
    String b = branch(d), shelf = field(d, "shelf", 24), inspection = field(d, "inspection", 80);
    StringJoiner out = new StringJoiner(",");
    var tickets = Objects.toString(d.get("tickets"), "").split(",");
    var list = codes(d, 20);
    ensure(tickets.length == list.length, "请重新扫描核对单号");
    int index = 0;
    for (String s : list) {
      var l = pending(s);
      ensure(tickets[index++].equals(l.get("id").toString()), "在借单已变更，请重新扫描");
      long key = num(l, "id"),
          reader = num(l, "reader"),
          fee = num(l, "latefee"),
          deposit = num(l, "deposit");
      String mode = l.get("mode").toString();
      if (deposit > 0) post(u, reader, key, "退押金", mode, -deposit);
      if (fee > 0) post(u, reader, key, "逾期费", mode, fee);
      db.update(
          "update loan set state='已还',received=?,finished=?,latefee=?,inspection=? where id=?",
          b,
          now(),
          fee,
          inspection,
          key);
      db.update(
          "update copy set state=?,branch=?,shelf=? where code=?",
          "报损".equals(d.get("condition")) ? "报损" : "在架",
          b,
          shelf,
          l.get("code"));
      if (!"报损".equals(d.get("condition"))) alert(l.get("isbn").toString());
      out.add("#" + key + " " + l.get("code"));
    }
    return b + " " + out;
  }

  String inventory(User u, Map<String, String> d) {
    String b = branch(d);
    var expected =
        new TreeSet<>(
            db.queryForList(
                "select code from copy where branch=? and state='在架'", String.class, b));
    var seen = new TreeSet<String>();
    var tags = new HashMap<String, String>();
    db.query(
        "select code,tag from copy where tag is not null",
        (org.springframework.jdbc.core.RowCallbackHandler)
            rs -> {
              tags.put(rs.getString(2), rs.getString(1));
            });
    if (!Objects.toString(d.get("codes"), "").isBlank())
      for (String v : codes(d, 1000)) {
        String s = scan(v);
        ensure(seen.add(tags.getOrDefault(s, s)), "重复扫描 " + s);
      }
    var missing = new TreeSet<>(expected);
    missing.removeAll(seen);
    var extra = new TreeSet<>(seen);
    extra.removeAll(expected);
    if (missing.size() > 4000) throw new Problem("差异过多，请拆分馆藏");
    db.update(
        "insert into stocktake(branch,expected,scanned,missing,surplus,actor,created) values(?,?,?,?,?,?,?)",
        b,
        expected.size(),
        seen.size(),
        String.join(", ", missing),
        String.join(", ", extra),
        u.login(),
        now());
    return b + " 盘亏 " + missing.size() + " / 盘盈 " + extra.size();
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    // A single library-wide write gate also protects the inventory snapshot and wait list.
    db.queryForObject("select id from policy where id=1 for update", Integer.class);
    active(u, false);
    String op = field(d, "op", 16);
    u.require(!u.member() || List.of("借阅", "订阅", "取消", "申请续借", "预约归还", "改密").contains(op));
    String token = field(d, "token", 36);
    if (!token.matches("[a-fA-F0-9-]{36}")) throw new Problem("请求号无效");
    db.update("insert into request_key values(?,?)", token, now());
    String target;
    switch (op) {
      case "录入", "编辑" -> {
        entry(d, op.equals("编辑"));
        target = d.get("isbn");
      }
      case "批量导入" -> {
        String[] rows = Objects.toString(d.get("rows"), "").strip().split("\\R");
        if (rows.length > 100) throw new Problem("最多 100 行");
        int units = 0;
        for (String line : rows) {
          String[] values = line.split("\t", -1);
          String[] keys = {
            "isbn", "title", "author", "publisher", "category", "price", "branch", "shelf", "qty"
          };
          if (values.length != keys.length) throw new Problem("表格须为 9 列制表符分隔");
          var data = new HashMap<String, String>();
          for (int j = 0; j < keys.length; j++) data.put(keys[j], values[j].strip());
          units += count(data, "qty", 100);
          ensure(units <= 500, "每批最多 500 册");
          entry(data, false);
        }
        target = rows.length + " 行 · " + units + " 册";
      }
      case "绑定标签", "解绑", "调拨", "报损", "修复" -> {
        String code = copy(field(d, "code", 32)).get("code").toString();
        target = code;
        if (op.equals("绑定标签") || op.equals("解绑")) {
          String tag = op.equals("解绑") ? null : scan(field(d, "tag", 48));
          if (tag != null)
            ensure(scalar("select count(*) from copy where code=?", tag) == 0, "标签与馆码冲突");
          db.update("update copy set tag=? where code=?", tag, code);
          target += " " + Objects.toString(tag, "");
        } else if (op.equals("调拨")) {
          String b = branch(d);
          ensure(
              db.update(
                      "update copy set branch=?,shelf=? where state='在架' and code=?",
                      b,
                      field(d, "shelf", 24),
                      code)
                  == 1,
              "仅能调拨在架册");
          target += " " + b;
        } else {
          boolean fix = op.equals("修复");
          ensure(
              db.update(
                      "update copy set state=? where code=? and state=?",
                      fix ? "在架" : "报损",
                      code,
                      fix ? "报损" : "在架")
                  == 1,
              "单册状态已变更");
          target += " " + field(d, "note", 120);
          if (fix) alert(copy(code).get("isbn").toString());
        }
      }
      case "开卡", "新增馆员" -> {
        boolean staff = op.equals("新增馆员");
        u.require(!staff || u.admin());
        target = field(d, "login", 32);
        if (!target.matches("[a-zA-Z0-9_-]{3,32}")) throw new Problem("账号限 3–32 位字母数字、下划线或短横线");
        Integer plan = staff ? null : id(d, "plan");
        var p = staff ? null : row("select * from policy where id=?", plan);
        long valid = staff ? 0 : num(p, "validity");
        db.update(
            "insert into account(login,label,passhash,kind,plan,credits,expires,created) values(?,?,?,?,?,?,?,?)",
            target,
            field(d, "label", 40),
            encoder.encode(password(d.get("password"))),
            staff ? "staff" : "member",
            plan,
            !staff && p.get("mode").equals("次卡") ? 10 : 0,
            valid == 0 ? null : now().toLocalDate().plusDays(valid - 1),
            now());
      }
      case "停用", "启用", "重置密码" -> {
        u.require(u.admin());
        int key = id(d, "id");
        target =
            row("select login from account where id=? and kind<>'admin'", key)
                .get("login")
                .toString();
        if (op.equals("重置密码"))
          db.update(
              "update account set passhash=?,revision=revision+1 where id=?",
              encoder.encode(password(d.get("password"))),
              key);
        else
          db.update(
              "update account set enabled=?,revision=revision+1 where id=?", op.equals("启用"), key);
      }
      case "改密" -> {
        ensure(
            encoder.matches(
                field(d, "old", 72),
                row("select passhash from account where id=?", u.id()).get("passhash").toString()),
            "原密码错误");
        db.update(
            "update account set passhash=?,revision=revision+1 where id=?",
            encoder.encode(password(d.get("password"))),
            u.id());
        target = u.login();
      }
      case "充值" -> {
        long amount = money(d.get("amount"));
        ensure(amount > 0, "充值必须大于零");
        int key = id(d, "id");
        target =
            row(
                        "select login from account a join policy p on p.id=a.plan where a.id=? and enabled=1 and p.mode='储值'",
                        key)
                    .get("login")
                + " "
                + amount
                + " 分";
        post(u, key, null, "充值", "储值", -amount);
      }
      case "新增分馆" -> {
        u.require(u.admin());
        target = field(d, "branch", 36);
        db.update(
            "insert into branch(branch,address) values(?,?)", target, field(d, "address", 100));
      }
      case "调整政策" -> {
        u.require(u.admin());
        int key = id(d, "id");
        int days = count(d, "duration", 365), min = count(d, "minimum", 365);
        ensure(min <= days, "最短租期超过最长借期");
        db.update(
            "update policy set quota=?,duration=?,minimum=?,ceiling=?,daily=?,deposit=?,penalty=?,freight=? where id=?",
            count(d, "quota", 30),
            days,
            min,
            money(d.get("ceiling")),
            money(d.get("daily")),
            money(d.get("deposit")),
            money(d.get("penalty")),
            money(d.get("freight")),
            key);
        target = "政策 " + key;
      }
      case "借阅" -> target = borrow(u, d);
      case "归还" -> target = receive(u, d);
      case "盘点" -> target = inventory(u, d);
      case "订阅" -> {
        u.require(u.member());
        target = isbn(field(d, "isbn", 20));
        row("select isbn from title_entry where isbn=?", target);
        ensure(
            scalar("select count(*) from copy where isbn=? and state='在架'", target) == 0,
            "当前仍有可借册");
        db.update(
            "insert into watch(reader,isbn,state,created) values(?,?,'等待到馆',?) on duplicate key update state='等待到馆',created=?,notified=null",
            u.id(),
            target,
            now(),
            now());
      }
      default -> target = process(u, d, op);
    }
    audit(u.login(), op, target, "成功");
    return Map.of("target", target);
  }
}
