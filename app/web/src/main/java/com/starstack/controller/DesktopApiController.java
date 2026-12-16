package com.starstack.controller;

import com.starstack.model.Message;
import com.starstack.model.User;
import com.starstack.repository.MessageRepository;
import com.starstack.repository.UserRepository;
import com.starstack.security.DelegatingPasswordService;
import com.starstack.service.CatalogData;
import com.starstack.service.TaskService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 桌面客户端用的 JSON 接口。
 *
 * <p>桌面端是原生 Swing 程序（不内嵌任何浏览器），所以这里把网页版用到的
 * 登录 / 留言 / 个人信息等能力再以 JSON 暴露一份，桌面端直接调。
 */
@RestController
@RequestMapping("/api/desktop")
public class DesktopApiController {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final MessageRepository messages;
    private final UserRepository users;
    private final DelegatingPasswordService passwords;
    private final TaskService tasks;
    private final CatalogData catalog;

    @Autowired
    public DesktopApiController(MessageRepository messages,
                               UserRepository users,
                               DelegatingPasswordService passwords,
                               TaskService tasks,
                               CatalogData catalog) {
        this.messages = messages;
        this.users = users;
        this.passwords = passwords;
        this.tasks = tasks;
        this.catalog = catalog;
    }

    // ---------------- 登录 / 注册 ----------------

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body, HttpSession session) {
        final String username = str(body, "username");
        final String password = str(body, "password");
        if (username == null || username.isEmpty() || password == null) {
            return fail("用户名和密码不能为空");
        }
        final User user = users.findById(username).orElse(null);
        if (user == null || !passwords.verify(username, password, user)) {
            return fail("用户名或密码错误");
        }
        session.setAttribute("username", username);
        final Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("ok", true);
        ok.put("username", username);
        ok.put("message", "登录成功");
        return ok;
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> body, HttpSession session) {
        final String username = str(body, "username");
        final String password = str(body, "password");
        final String phone = body == null ? null : str(body, "phone");
        if (username == null || username.isEmpty()
                || password == null || password.length() < 8 || password.length() > 16) {
            return fail("用户名不能为空；密码 8~16 位");
        }
        if (users.existsById(username)) {
            return fail("用户名已存在");
        }
        final User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwords.hashForNewUser(password));
        user.setPasswordFormat("bcrypt");
        user.setPhone(phone == null ? "" : phone);
        user.setPoints(100);
        user.setAvatar("default:none");
        user.setInventory(new java.util.LinkedHashMap<>());
        user.setUnlockedContent(new java.util.ArrayList<>());
        user.setEffects(new java.util.LinkedHashMap<>());
        user.setMouseConfig(new com.starstack.model.MouseEffectConfig());
        user.setVipTier("");
        user.setVipExpiresAt("");
        user.setLastVipBonusDate("");
        user.setVipPendingOrderId("");
        user.setVipPurchaseHistory(new java.util.ArrayList<>());
        user.setRechargeHistory(new java.util.ArrayList<>());
        user.setFixedTasks(new java.util.LinkedHashMap<>());
        user.setDailyTasks(new java.util.LinkedHashMap<>());
        user.setCreatedAt(LocalDateTime.now().toString());
        user.setUpdatedAt(LocalDateTime.now().toString());
        users.save(user);
        session.setAttribute("username", username);
        final Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("ok", true);
        ok.put("username", username);
        ok.put("message", "注册成功");
        return ok;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.removeAttribute("username");
        final Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("ok", true);
        ok.put("message", "已退出登录");
        return ok;
    }

    // ---------------- 个人信息 ----------------

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        final Map<String, Object> out = new LinkedHashMap<>();
        final String username = (String) session.getAttribute("username");
        out.put("loggedIn", username != null);
        out.put("username", username == null ? "" : username);
        if (username != null) {
            final User u = users.findById(username).orElse(null);
            if (u != null) {
                out.put("points", u.getPoints());
                out.put("admin", u.isAdmin());
                out.put("vipTier", u.getVipTier());
                out.put("vipExpiresAt", u.getVipExpiresAt());
                out.put("avatar", u.getAvatar());
                out.put("totalSpent", u.getTotalSpent());
            }
        }
        return out;
    }

    // ---------------- 留言板 ----------------

    @GetMapping("/posts")
    public Map<String, Object> posts(@RequestBody(required = false) Map<String, Object> ignored) {
        final List<Map<String, Object>> list = new ArrayList<>();
        for (Message m : messages.findAllDesc()) {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("name", m.getName());
            item.put("msg", m.getMsg());
            item.put("createdAt", m.getCreatedAt());
            list.add(item);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("posts", list);
        return out;
    }

    @PostMapping("/posts")
    public Map<String, Object> post(@RequestBody Map<String, String> body, HttpSession session) {
        final String username = (String) session.getAttribute("username");
        if (username == null) return fail("请先登录");
        final String msg = str(body, "msg");
        if (msg == null || msg.trim().isEmpty()) return fail("留言不能为空");
        messages.save(new Message(username, msg.trim()));

        final User u = users.findById(username).orElse(null);
        if (u != null) {
            tasks.fireDaily(u, "daily_post", 10);
            tasks.fireFixed(u, "post_message", 50);
            u.setLastPostDate(LocalDateTime.now().format(DAY));
            users.save(u);
        }
        final Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("ok", true);
        ok.put("message", "留言成功 +50 积分");
        return ok;
    }

    @DeleteMapping("/posts/{id}")
    public Map<String, Object> delete(@PathVariable Long id, HttpSession session) {
        final String username = (String) session.getAttribute("username");
        if (username == null) return fail("请先登录");
        final Optional<Message> opt = messages.findById(id);
        if (opt.isEmpty()) return fail("留言不存在");
        final Message m = opt.get();
        final User u = users.findById(username).orElse(null);
        final boolean isAdmin = u != null && u.isAdmin();
        if (!isAdmin && !username.equals(m.getName())) return fail("只能删自己的留言");
        messages.delete(m);
        final Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("ok", true);
        ok.put("message", "已删除");
        return ok;
    }

    // ---------------- 工具 ----------------

    /** MC 服务器信息（公开，桌面端不用登录也能看）。 */
    @GetMapping("/mc")
    public Map<String, Object> mc() {
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("server", catalog.getMcServer());
        return out;
    }

    /** 游戏中心列表（含价格和是否已解锁）。 */
    @GetMapping("/games")
    public Map<String, Object> games(HttpSession session) {
        final String username = (String) session.getAttribute("username");
        final User u = username == null ? null : users.findById(username).orElse(null);
        final List<Map<String, Object>> list = new ArrayList<>();
        for (String g : CatalogData.GAME_LIST) {
            final Map<String, Object> p = CatalogData.GAME_PRICES.get(g);
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", g);
            item.put("price", p == null ? 0 : ((Number) p.getOrDefault("price", 0)).intValue());
            item.put("unlocked", u != null && u.hasUnlocked(g));
            list.add(item);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("games", list);
        return out;
    }

    /** 商店商品。 */
    @GetMapping("/store")
    public Map<String, Object> store(HttpSession session) {
        final String username = (String) session.getAttribute("username");
        final User u = username == null ? null : users.findById(username).orElse(null);
        final List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> e : CatalogData.ITEM_DATA.entrySet()) {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", e.getKey());
            item.putAll(e.getValue());
            item.put("owned", u != null && u.hasUnlocked(e.getKey()));
            list.add(item);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("items", list);
        return out;
    }

    /** 背包（已拥有的东西）。 */
    @GetMapping("/inventory")
    public Map<String, Object> inventory(HttpSession session) {
        final String username = (String) session.getAttribute("username");
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("items", new ArrayList<>());
        if (username == null) return out;
        final User u = users.findById(username).orElse(null);
        if (u == null) return out;
        final List<Map<String, Object>> owned = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> e : CatalogData.ITEM_DATA.entrySet()) {
            if (!u.hasUnlocked(e.getKey())) continue;
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", e.getKey());
            item.putAll(e.getValue());
            owned.add(item);
        }
        out.put("items", owned);
        return out;
    }

    /** 任务列表 + 用户进度。 */
    @GetMapping("/tasks")
    public Map<String, Object> tasks(HttpSession session) {
        final String username = (String) session.getAttribute("username");
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("fixed", CatalogData.FIXED_TASKS);
        out.put("daily", CatalogData.DAILY_TASK_POOL);
        out.put("done", new ArrayList<>());
        if (username == null) return out;
        final User u = users.findById(username).orElse(null);
        if (u == null) return out;
        final List<String> done = new ArrayList<>();
        try {
            if (u.getFixedTasks() != null) done.addAll(u.getFixedTasks().keySet());
            if (u.getDailyTasks() != null) done.addAll(u.getDailyTasks().keySet());
        } catch (Exception ignored) {
            // 任务表结构变了就不返回进度
        }
        out.put("done", done);
        return out;
    }

    /** 充值套餐。 */
    @GetMapping("/recharge")
    public Map<String, Object> recharge(HttpSession session) {
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("packages", CatalogData.RECHARGE_PACKAGES);
        return out;
    }

    /** 设置：当前账号资料。 */
    @GetMapping("/settings")
    public Map<String, Object> settings(HttpSession session) {
        final Map<String, Object> out = new LinkedHashMap<>();
        final String username = (String) session.getAttribute("username");
        out.put("ok", true);
        out.put("loggedIn", username != null);
        if (username != null) {
            final User u = users.findById(username).orElse(null);
            if (u != null) {
                out.put("username", u.getUsername());
                out.put("phone", u.getPhone());
                out.put("avatar", u.getAvatar());
                out.put("points", u.getPoints());
            }
        }
        return out;
    }

    /** 影视 / 音乐：已解锁的媒体内容。 */
    @GetMapping("/media")
    public Map<String, Object> media(HttpSession session) {
        final String username = (String) session.getAttribute("username");
        final User u = username == null ? null : users.findById(username).orElse(null);
        final List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> e : CatalogData.ITEM_DATA.entrySet()) {
            final Object type = e.getValue().get("type");
            if (!"media".equals(String.valueOf(type))) continue;
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", e.getKey());
            item.putAll(e.getValue());
            item.put("owned", u != null && u.hasUnlocked(e.getKey()));
            list.add(item);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("items", list);
        return out;
    }

    /** VIP 套餐。 */
    @GetMapping("/vip")
    public Map<String, Object> vip(HttpSession session) {
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("packages", CatalogData.VIP_PACKAGES);
        out.put("tiers", CatalogData.VIP_TIERS);
        return out;
    }

    private static String str(Map<String, String> body, String key) {
        if (body == null) return null;
        final String v = body.get(key);
        return v == null ? null : v.trim();
    }

    private static Map<String, Object> fail(String message) {
        final Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("message", message);
        return out;
    }
}
