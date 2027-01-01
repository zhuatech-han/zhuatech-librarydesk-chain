package cn.zhuatech.librarydesk;

import static cn.zhuatech.librarydesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-LibraryDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.member() != "member".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-LibraryDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u);
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-LibraryDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          op.matches("录入|借阅|归还|续借|交付|编辑|开卡|盘点|订阅|充值|停用|启用|改密") ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "账号、馆码、标签或操作已存在"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  static final String CARD =
      "select a.id,a.login,a.label,a.balance,a.credits,a.expires,a.created,p.tier,p.mode,p.duration,p.minimum,p.daily,p.freight,p.deposit,p.penalty,p.quota,p.ceiling,if(a.enabled,'正常','停用') as state from account a join policy p on p.id=a.plan";

  @GetMapping("/options")
  Object options(HttpServletRequest r) {
    User u = current(r);
    return Map.of(
        "policies",
        db.queryForList("select * from policy"),
        "branches",
        db.queryForList("select * from branch"),
        "card",
        u.member() ? db.queryForMap(CARD + " where a.id=?", u.id()) : Map.of());
  }

  @GetMapping("/lookup")
  Object lookup(HttpServletRequest r, @RequestParam String code, @RequestParam String type) {
    User u = current(r);
    u.require(!u.member());
    return switch (type) {
      case "isbn" -> db.queryForList("select * from title_entry where isbn=?", Book.isbn(code));
      case "return" -> book.pending(code);
      case "card" -> book.row(CARD + " where a.login=?", code);
      default -> book.copy(code);
    };
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String branch) {
    User u = current(r);
    if (page < 1 || q.length() > 100) throw new Problem("请检查查询条件");
    u.require(
        !u.member() || List.of("shelf", "loans", "watch", "ledger", "branches").contains(kind));
    if (List.of("staff", "audit").contains(kind)) u.require(u.admin());
    String sql, fields;
    var args = new ArrayList<Object>();
    switch (kind) {
      case "copies" -> {
        sql = "select * from catalogue";
        fields = "title,isbn,author,code,category,tag,shelf";
      }
      case "shelf" -> {
        sql =
            "select isbn,title,author,publisher,category,price,branch,min(if(state='在架',code,null)) code,sum(state='在架') available,sum(sum(state='在架')) over(partition by isbn) network,if(sum(state='在架')>0,'可借','暂无') state from catalogue group by isbn,title,author,publisher,category,price,branch";
        fields = "title,isbn,author,category";
      }
      case "cards" -> {
        sql = CARD;
        fields = "label,login,tier";
      }
      case "loans" -> {
        sql =
            "select id,code,title,isbn,branch,method,state,destination,tracking,tier,mode,duration,daily,rent,deposit,penalty,freight,created,delivered,due,renewed,returnnote,received,finished,inspection,login,label,coalesce(latefee,greatest(datediff(?,due),0)*penalty,0) latefee,if(finished is null and due is not null,case when due<? then '已逾期' when due<=? then '即将到期' else '' end,'') reminder from tickets"
                + (u.member() ? " where reader=?" : "");
        var day = now().toLocalDate();
        args.add(day);
        args.add(day);
        args.add(day.plusDays(2));
        if (u.member()) args.add(u.id());
        fields = "id,title,isbn,code,login,label,tracking,reminder";
      }
      case "watch" -> {
        sql =
            "select w.*,a.login,t.title from watch w join account a on a.id=w.reader join title_entry t using(isbn)"
                + (u.member() ? " where w.reader=?" : "");
        if (u.member()) args.add(u.id());
        fields = "login,title,isbn";
      }
      case "policy" -> {
        sql = "select * from policy";
        fields = "tier,mode";
      }
      case "branches" -> {
        sql = "select * from branch";
        fields = "branch,address";
      }
      case "staff" -> {
        sql =
            "select id,login,label,created,if(enabled,'正常','停用') state from account where kind='staff'";
        fields = "login,label";
      }
      case "ledger" -> {
        sql =
            "select l.*,a.login from ledger l join account a on l.reader=a.id"
                + (u.member() ? " where reader=?" : "");
        if (u.member()) args.add(u.id());
        fields = "login,event,ticket";
      }
      case "stock" -> {
        sql = "select *,if(missing='' and surplus='','相符','有差异') state from stocktake";
        fields = "actor,branch,missing,surplus";
      }
      case "audit" -> {
        sql = "select id,actor,event,target,result state,created from audit";
        fields = "actor,event,target";
      }
      case "report" -> {
        sql =
            "select branch,count(*) orders,sum(finished is null) outstanding,sum(state='已还') returned,sum(if(delivered is not null,rent+freight+ifnull(latefee,0),0)) income,sum(if(finished is null and (delivered is not null or mode='储值'),deposit,0)) held from loan where state<>'已取消' group by branch";
        fields = "branch";
      }
      default -> throw new Problem("列表不存在");
    }
    String from = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      from += " and locate(?,concat_ws(' '," + fields + "))>0";
      args.add(q);
    }
    if (!state.isBlank()
        && List.of("shelf", "copies", "loans", "audit", "watch", "cards", "staff", "stock")
            .contains(kind)) {
      from += " and state=?";
      args.add(state);
    }
    if (!branch.isBlank() && List.of("shelf", "copies", "loans", "stock").contains(kind)) {
      from += " and branch=?";
      args.add(branch);
    }
    long total = book.scalar("select count(*)" + from, args.toArray());
    page = (int) Math.min(page, Math.max(1, (total + 9) / 10));
    String sort =
        kind.equals("shelf") ? "isbn desc,branch" : kind.equals("report") ? "branch" : "id desc";
    args.add((page - 1) * 10L);
    return Map.of(
        "rows",
        db.queryForList(
            "select *" + from + " order by " + sort + " limit 10 offset ?", args.toArray()),
        "total",
        total,
        "page",
        page);
  }
}
