/*
 * Worlds — 4 independent zones (2 survival, 2 creative), each capped at
 * 20 players. Auto-creates the world folders on first enable using the
 * vanilla overworld generator (NOT the VoidChunkGenerator used by the
 * 6 minigames). No per-zone inventory snapshots — vanilla NBT writing is
 * disabled in spigot.yml, so player inventories travel with the player
 * across worlds (LittleSkin still restores on first-join of a session).
 *
 * Layout (folder names, not full save paths):
 *   world_survival1  SURVIVAL  keepInventory=false
 *   world_survival2  SURVIVAL  keepInventory=true
 *   world_creative1  CREATIVE  keepInventory=true
 *   world_creative2  CREATIVE  keepInventory=true
 *
 * Hub `world` is untouched. Players return via /hub (existing).
 *
 * Entry is by right-clicking a marker sign in the hub. The sign's line 0
 * text (color-stripped) must contain one of the 4 sign-text keys below
 * ("生存1" / "生存2" / "创造1" / "创造2"). On first enable, the plugin
 * places 4 OAK_SIGN anchors at (1010, 135, 1000..1003) in the hub; if
 * those coords are not air it logs a skip and leaves them for the admin
 * to place by hand.
 *
 * Per-zone permission: starstack.zone.<id>, default op. Grant via
 * LuckPerms: `lp user <name> permission set starstack.zone.survival1 true`.
 * The umbrella `starstack.zone.*` opens all four.
 */

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Worlds implements Listener {

    private final StarStack plugin;

    /** zoneId, GameMode.name(), keepInv, 牌子第 0 行匹配关键字（去色后 contains 匹配） */
    private static final String[][] ZONES = {
        {"survival1", "SURVIVAL", "false", "生存1"},
        {"survival2", "SURVIVAL", "true",  "生存2"},
        {"creative1", "CREATIVE", "true",  "创造1"},
        {"creative2", "CREATIVE", "true",  "创造2"},
    };

    private static final int ZONE_MAX_PLAYERS = 20;
    private static final String HUB_NAME = "world";
    private static final double SPAWN_X = 0.5;
    private static final double SPAWN_Y = 100.0;
    private static final double SPAWN_Z = 0.5;

    /** 世界选择器 stand 坐标 = /hub 指令传送到的出生点本身 (1000.5,135,1000.5) */
    private static final int SELECTOR_X = 1000;
    private static final int SELECTOR_Y = 135;
    private static final int SELECTOR_Z = 1000;

    /**
     * 选择器 skin 路径：plugins/StarStackmc/skins/skin.png（base64 直接贴）。
     * 用 ASCII 文件名，避免中文文件名在部分系统上读不出来；
     * skin.png 的内容 = 某某某.png（64x64 全身皮肤）。
     */
    private static final String SELECTOR_SKIN_FILE = "skins/skin.png";

    /** 内置皮肤 HTTP 服务（客户端据此下载 NPC 皮肤）。 */
    private SkinHttpServer skinServer;
    private static final String GUI_TITLE = "§6✦ 世界选择器";

    /**
     * 选择器 NPC 的固定 UUID。客户端缓存玩家皮肤时按 UUID 索引，
     * UUID 固定才能在重启后复用缓存（并让皮肤更新可预测）。
     */
    private static final UUID SELECTOR_UUID =
            UUID.nameUUIDFromBytes("StarStack:world-selector".getBytes(StandardCharsets.UTF_8));

    /** 6 个小游戏（hub 命令区） */
    private static final String[] GAMES = {"bedwars", "skywars", "pvp", "survival", "tnt", "glass"};
    private static final String[] GAME_LABELS = {"床战", "空岛", "PVP", "小游戏生存", "TNT", "玻璃"};

    private final Map<String, ZoneInfo> zones = new LinkedHashMap<>();

    /** Per-world metadata. */
    static class ZoneInfo {
        String id;          // "survival1"
        String folder;      // "world_survival1"
        String signText;    // "生存1"
        World world;
        GameMode mode;
        boolean keepInv;
        Location spawn;
    }

    public Worlds(StarStack plugin) {
        this.plugin = plugin;
    }

    public void register() {
        ensureAllZones();
        placeHubSelectorStand();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("[Worlds] registered (" + zones.size()
                + " zones, selector NPC at ("
                + SELECTOR_X + "," + SELECTOR_Y + "," + SELECTOR_Z + "))");
    }

    /** No persistent state — vanilla NBT writing is disabled, so nothing to flush. */
    public void save() {
        // no-op
    }

    // ─── world bootstrap (mirrors StarStack.ensureGameWorld lines 242-273) ───

    private void ensureAllZones() {
        for (String[] row : ZONES) {
            String id = row[0];
            String mode = row[1];
            boolean keepInv = Boolean.parseBoolean(row[2]);
            String signText = row[3];
            String folder = "world_" + id;
            zones.put(id, ensureZone(id, folder, signText,
                    GameMode.valueOf(mode), keepInv));
        }
    }

    private ZoneInfo ensureZone(String id, String folder, String signText,
                                GameMode mode, boolean keepInv) {
        World w = Bukkit.getWorld(folder);
        if (w == null) {
            // Ordinary overworld — NO VoidChunkGenerator, NO WorldType.FLAT.
            // Just a default WorldCreator with WorldType.NORMAL (the implicit
            // default). Paper will pick the standard overworld generator.
            WorldCreator wc = new WorldCreator(folder);
            wc.generateStructures(true);   // villages, etc. as in default survival
            w = Bukkit.createWorld(wc);
            if (w != null) {
                w.setDifficulty(Difficulty.NORMAL);
                w.setGameRule(GameRule.KEEP_INVENTORY, keepInv);
                w.setGameRule(GameRule.MOB_GRIEFING, false);
                w.setTime(6000L);
                w.setStorm(false);
                w.setThundering(false);
                w.setSpawnLocation((int) SPAWN_X, (int) SPAWN_Y, (int) SPAWN_Z);
            }
        }
        ZoneInfo zi = new ZoneInfo();
        zi.id = id;
        zi.folder = folder;
        zi.signText = signText;
        zi.world = w;
        zi.mode = mode;
        zi.keepInv = keepInv;
        zi.spawn = (w != null) ? new Location(w, SPAWN_X, SPAWN_Y, SPAWN_Z) : null;
        // Note: Bukkit/Paper World API does not expose per-world max-players.
        // The 20-cap is enforced at the listener level (isZoneFull below).
        // server.properties `max-players` is the global hard cap.
        plugin.getLogger().info("[Worlds] zone ready: " + folder
                + " mode=" + mode + " keepInv=" + keepInv
                + " (" + (w == null ? "FAILED" : "ok") + ")");
        return zi;
    }

    // ─── 监听器：右键选择器 stand 打开 GUI ────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        if (b == null) return;

        // 兼容：原 PLAYER_HEAD 方块（admin 自己重放的情况）也能开 GUI
        if (b.getX() == SELECTOR_X && b.getY() == SELECTOR_Y && b.getZ() == SELECTOR_Z
                && b.getType() == Material.PLAYER_HEAD) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            if (!p.hasPermission("starstack.selector.use")) {
                p.sendMessage("§c你没有使用 §6世界选择器 §c的权限");
                return;
            }
            openWorldSelectorGUI(p);
            return;
        }

        // 4 个区牌子已移除（用户要求"不要告示牌"），进区统一走 armor stand GUI
    }

    /** OP can bypass the full-zone cap. */
    private boolean isZoneFull(ZoneInfo zi, Player viewer) {
        if (viewer.isOp()) return false;
        if (zi.world == null) return true;
        return zi.world.getPlayers().size() >= ZONE_MAX_PLAYERS;
    }

    /** Forced teleport + GameMode flip. */
    private void applyZone(Player p, World w, GameMode mode, Location spawn) {
        if (p.getGameMode() != mode) {
            p.setGameMode(mode);
        }
        p.teleport(spawn);
    }

    // ─── 选择器假玩家 NPC 放置（全身显示，NMS ServerPlayer） ──────────────

    private FakePlayerNPC selectorNPC;

    private void placeHubSelectorStand() {
        World hub = Bukkit.getWorld(HUB_NAME);
        if (hub == null) {
            plugin.getLogger().warning("[Worlds] hub 未加载,跳过选择器 NPC 放置");
            return;
        }

        // 清理原 PLAYER_HEAD 方块（如果上轮部署留下了），换成空气
        Block b = hub.getBlockAt(SELECTOR_X, SELECTOR_Y, SELECTOR_Z);
        if (b.getType() == Material.PLAYER_HEAD) {
            b.setType(Material.AIR);
            plugin.getLogger().info("[Worlds] 清理 ("
                    + SELECTOR_X + "," + SELECTOR_Y + "," + SELECTOR_Z + ") 原 PLAYER_HEAD 方块");
        }

        // 清理旧版 armor stand 方案留下的实体（如果有）
        for (Entity e : hub.getEntities()) {
            if (e instanceof ArmorStand stand
                    && stand.getLocation().getBlockX() == SELECTOR_X
                    && stand.getLocation().getBlockY() == SELECTOR_Y
                    && stand.getLocation().getBlockZ() == SELECTOR_Z) {
                e.remove();
                plugin.getLogger().info("[Worlds] 移除旧版 armor stand 选择器");
            }
        }

        // 用 NMS 假玩家显示全身皮肤
        try {
            PlayerProfile profile = buildSelectorProfile();
            Location spawnLoc = new Location(hub, SELECTOR_X + 0.5, SELECTOR_Y, SELECTOR_Z + 0.5);
            this.selectorNPC = new FakePlayerNPC(profile, spawnLoc);
            this.selectorNPC.spawn();
            plugin.getLogger().info("[Worlds] 在 ("
                    + SELECTOR_X + "," + SELECTOR_Y + "," + SELECTOR_Z
                    + ") spawn 选择器假玩家 NPC (全身皮肤,右键打开 GUI)");
        } catch (Exception ex) {
            plugin.getLogger().severe("[Worlds] 创建假玩家 NPC 失败: " + ex.getMessage());
            ex.printStackTrace();
        }
    }

    /** 给 armor stand 戴自定义 skin 头颅。失败回退 Steve。 */
    private void equipSelectorHead(ArmorStand stand) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        try {
            meta.setPlayerProfile(buildSelectorProfile());
        } catch (Exception ex) {
            plugin.getLogger().warning("[Worlds] 设置选择器 skin 失败: " + ex.getMessage()
                    + " (fallback Steve head)");
        }
        head.setItemMeta(meta);
        stand.setHelmet(head);
    }

    /**
     * Build a PlayerProfile with the world-selector PNG as inline base64 skin.
     * Falls back to a default UUID if the PNG is missing or malformed.
     */
    private PlayerProfile buildSelectorProfile() throws IOException {
        // 固定 UUID：客户端按 (uuid, 皮肤内容) 缓存纹理，UUID 每次变会让旧缓存失效，
        // 皮肤更新后必须重启服务器才能让客户端重新拉取。固定 UUID + 稳定文件名即可。
        PlayerProfile profile = Bukkit.createProfile(SELECTOR_UUID, "world-selector");
        File skinFile = new File(plugin.getDataFolder(), SELECTOR_SKIN_FILE);
        if (!skinFile.exists()) {
            plugin.getLogger().warning("[Worlds] 找不到选择器皮肤文件: " + skinFile.getAbsolutePath());
            plugin.getLogger().warning("[Worlds] admin 请把 PNG 放到该路径,重启后生效");
            return profile;
        }
        byte[] pngBytes = Files.readAllBytes(skinFile.toPath());

        // 皮肤必须以真实 http:// URL 提供：现代客户端拿到 profile 的 textures
        // 属性后只按 "url" 下载皮肤（Paper 的 CraftPlayerTextures 反编译证实
        // 它只生成/解析 url 字段）。早先用 data:image/png;base64,... 作 url，
        // 客户端下载失败 -> 回退成默认 Steve 皮肤，所以 NPC 一直显示不对。
        //
        // 优先用 Web 应用（80 端口）伺服：Windows 防火墙已放行局域网访问 80，
        // 而插件自己开的 25581 需要管理员权限加规则，客户端可能取不到。
        // Web 应用把 <data>/public/ 目录作为静态资源公开（WebConfig 里的
        // ResourceHandler），所以把 PNG 拷过去即可。
        String skinUrl = null;
        String webBase = readWebBaseUrl();
        if (webBase != null) {
            skinUrl = publishSkinToWebApp(skinFile, webBase);
        }
        if (skinUrl == null) {
            // 退路：插件内置 HTTP 服务（需要防火墙放行 25581）
            if (skinServer == null) {
                skinServer = SkinHttpServer.start(skinFile.toPath(),
                        msg -> plugin.getLogger().info(msg), readForcedHost());
            }
            if (skinServer != null) {
                skinUrl = skinServer.getPublicUrl();
            }
        }

        if (skinUrl == null) {
            plugin.getLogger().warning("[Worlds] 皮肤 URL 不可用，NPC 将显示默认皮肤");
            return profile;
        }

        // 用 Paper 官方 API 设置皮肤，而不是手拼 textures 属性的 JSON。
        // Paper 的 CraftPlayerTextures 会把 URL 转成客户端认识的 "url" 字段格式
        // （反编译确认它只生成/解析 url，不认 base64 内联的 texture 字段）。
        try {
            org.bukkit.profile.PlayerTextures textures = profile.getTextures();
            if (textures == null) {
                textures = Bukkit.createProfile(SELECTOR_UUID, "world-selector").getTextures();
            }
            java.net.URL url = java.net.URI.create(skinUrl).toURL();
            textures.setSkin(url);
            profile.setTextures(textures);
            plugin.getLogger().info("[Worlds] 皮肤 URL 已通过 Paper API 设置: " + url);
        } catch (Exception e) {
            plugin.getLogger().warning("[Worlds] Paper API 设置皮肤失败, 改用手写属性: " + e.getMessage());
            String textureJson = "{\"textures\":{\"SKIN\":{\"url\":\"" + skinUrl + "\"}}}";
            String value = Base64.getEncoder().encodeToString(
                    textureJson.getBytes(StandardCharsets.UTF_8));
            profile.getProperties().add(new ProfileProperty("textures", value, null));
        }
        // 调试：把最终 profile 里所有 textures 属性打印出来，确认发出去的是哪个
        for (ProfileProperty pp : profile.getProperties()) {
            if ("textures".equals(pp.getName())) {
                String v = pp.getValue();
                String decoded = new String(Base64.getDecoder().decode(v), StandardCharsets.UTF_8);
                plugin.getLogger().info("[Worlds][debug] textures 属性内容: " + decoded);
            }
        }
        plugin.getLogger().info("[Worlds] 加载选择器皮肤: " + skinFile.getName()
                + " (" + pngBytes.length + " bytes, url=" + skinUrl + ")");
        return profile;
    }

    /**
     * 读取 Web 应用（80 端口）的对外基地址。
     *
     * 返回 null 表示用不了（Web 应用没跑、或 skins/web-url.txt 没配置）。
     */
    private String readWebBaseUrl() {
        // 显式配置优先：skins/web-url.txt 里写 "http://10.0.0.124:80"
        File cfg = new File(plugin.getDataFolder(), "skins/web-url.txt");
        if (cfg.exists()) {
            try {
                String v = Files.readString(cfg.toPath(), StandardCharsets.UTF_8).trim();
                if (!v.isEmpty() && !v.startsWith("#")) {
                    return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
                }
            } catch (IOException e) {
                plugin.getLogger().warning("[Worlds] 读取 skins/web-url.txt 失败: " + e.getMessage());
            }
        }
        // 否则按 skins/host.txt 里的 host + 80 端口推断
        String host = readForcedHost();
        if (host == null) return null;
        return "http://" + host + ":80";
    }

    /**
     * 把皮肤 PNG 拷到 Web 应用的 public 目录，让它通过 80 端口对外伺服。
     *
     * @return 皮肤的公开 URL；失败返回 null（调用方退回插件内置 HTTP 服务）
     */
    private String publishSkinToWebApp(File skinFile, String webBase) {
        try {
            // 找 Web 应用的 public 目录（Web 应用在这里伺服皮肤 PNG）。
            // 插件和 Web 应用是不同进程，环境变量不一定共享，所以按顺序试：
            //   1) skins/web-public-dir 配置文件里写的绝对路径
            //   2) 系统属性 / 环境变量 STARSTACK_DATA_DIR
            //   3) 安装版默认位置 %LOCALAPPDATA%\StarStack\data\public
            //   4) 开发版相对路径 ./data/public
            java.nio.file.Path pubDir = null;
            String cfgDir = readSkinPublicDir();
            if (cfgDir != null) {
                java.nio.file.Path p0 = java.nio.file.Paths.get(cfgDir).toAbsolutePath().normalize();
                if (java.nio.file.Files.isDirectory(p0)) pubDir = p0;
            }
            if (pubDir == null) {
                String dataDir = System.getProperty("STARSTACK_DATA_DIR");
                if (dataDir == null || dataDir.isBlank()) dataDir = System.getenv("STARSTACK_DATA_DIR");
                if (dataDir != null && !dataDir.isBlank()) {
                    java.nio.file.Path p0 = java.nio.file.Paths.get(dataDir)
                            .toAbsolutePath().normalize().resolve("public");
                    if (java.nio.file.Files.isDirectory(p0)) pubDir = p0;
                }
            }
            if (pubDir == null) {
                java.nio.file.Path p0 = java.nio.file.Paths.get(
                        System.getProperty("user.home"),
                        "AppData", "Local", "StarStack", "data", "public");
                if (java.nio.file.Files.isDirectory(p0)) pubDir = p0;
            }
            if (pubDir == null) {
                java.nio.file.Path p0 = java.nio.file.Paths.get("data", "public")
                        .toAbsolutePath().normalize();
                if (java.nio.file.Files.isDirectory(p0)) pubDir = p0;
            }
            if (pubDir == null) return null;
            // 文件名带内容哈希：客户端按 URL 缓存纹理，URL 不变就不会重新下载。
            // 带哈希后每次皮肤内容变化 URL 就变，客户端必定重新拉取。
            byte[] png = java.nio.file.Files.readAllBytes(skinFile.toPath());
            String hash = java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(png))
                    .substring(0, 12);
            java.nio.file.Path target = pubDir.resolve("world-selector-" + hash + ".png");
            java.nio.file.Files.write(target, png);
            // 顺手清掉旧版本，避免目录堆积
            try (java.nio.file.DirectoryStream<java.nio.file.Path> ds =
                         java.nio.file.Files.newDirectoryStream(pubDir, "world-selector-*.png")) {
                for (java.nio.file.Path old : ds) {
                    if (!old.equals(target)) java.nio.file.Files.deleteIfExists(old);
                }
            }
            String url = webBase + "/public/" + target.getFileName();
            plugin.getLogger().info("[Worlds] 皮肤已发布到 Web 应用: " + url);
            return url;
        } catch (Exception e) {
            plugin.getLogger().warning("[Worlds] 发布皮肤到 Web 应用失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 读取 skins/web-public-dir —— 指定 Web 应用 public 目录的绝对路径。
     * 文件不存在则返回 null（走自动探测）。
     */
    private String readSkinPublicDir() {
        File f = new File(plugin.getDataFolder(), "skins/web-public-dir.txt");
        if (!f.exists()) return null;
        try {
            String v = Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
            if (v.isEmpty() || v.startsWith("#")) return null;
            plugin.getLogger().info("[Worlds] 使用配置的 Web public 目录: " + v);
            return v;
        } catch (IOException e) {
            plugin.getLogger().warning("[Worlds] 读取 skins/web-public-dir.txt 失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 读取 skins/host.txt —— 强制指定皮肤 HTTP 服务的对外 host。
     *
     * 机器上有多块网卡时（VirtualBox 等虚拟网卡也是 192.168.x），自动探测可能
     * 挑到客户端根本访问不到的地址。admin 可以在这个文件里写死本机局域网 IP，
     * 例如 "10.0.0.124"，重启后生效。文件不存在则自动探测。
     */
    private String readForcedHost() {
        File f = new File(plugin.getDataFolder(), "skins/host.txt");
        if (!f.exists()) return null;
        try {
            String v = Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
            if (v.isEmpty() || v.startsWith("#")) return null;
            plugin.getLogger().info("[Worlds] 使用配置的皮肤 host: " + v);
            return v;
        } catch (IOException e) {
            plugin.getLogger().warning("[Worlds] 读取 skins/host.txt 失败: " + e.getMessage());
            return null;
        }
    }

    // ─── 世界选择器 GUI ───────────────────────────────────────────────────

    /**
     * 右键假玩家 NPC（全身皮肤）打开 GUI。这是主要的触发方式。
     */
    @EventHandler
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        if (selectorNPC == null || !selectorNPC.isSameEntity(e.getRightClicked())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.hasPermission("starstack.selector.use")) {
            p.sendMessage("§c你没有使用 §6世界选择器 §c的权限");
            return;
        }
        openWorldSelectorGUI(p);
    }

    /** 后进服的玩家补发 player-info 包，否则看到的假人是默认 Steve 皮肤。 */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        if (selectorNPC != null) selectorNPC.sendInfoTo(e.getPlayer());
    }

    /**
     * 选择器 NPC 不受任何伤害。
     * NMS 侧已经 setPermanentlyInvulnerable(true)，这里再兜一层 Bukkit 事件，
     * 防止 /killall、伤害类插件或岩浆直接把它清掉（假玩家"死"了实体就没了）。
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent e) {
        if (selectorNPC != null && selectorNPC.isSameEntity(e.getEntity())) {
            e.setCancelled(true);
        }
    }

    private void openWorldSelectorGUI(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, GUI_TITLE);

        // Row 1 (slot 0-8): 6 小游戏
        for (int i = 0; i < GAMES.length; i++) {
            inv.setItem(i, buildMinigameItem(GAMES[i], GAME_LABELS[i]));
        }
        for (int i = GAMES.length; i < 9; i++) inv.setItem(i, deco());

        // Row 2 (slot 9-17): 4 区分散到 10-13
        inv.setItem(9,  deco());
        inv.setItem(10, buildZoneItem("survival1", "生存1区"));
        inv.setItem(11, buildZoneItem("survival2", "生存2区"));
        inv.setItem(12, buildZoneItem("creative1", "创造1区"));
        inv.setItem(13, buildZoneItem("creative2", "创造2区"));
        for (int i = 14; i < 18; i++) inv.setItem(i, deco());

        // Row 3 (slot 18-26): hub 返在中央 22
        for (int i = 18; i < 22; i++) inv.setItem(i, deco());
        inv.setItem(22, buildHubReturnItem());
        for (int i = 23; i < 27; i++) inv.setItem(i, deco());

        p.openInventory(inv);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(GUI_TITLE)) return;
        e.setCancelled(true);
        if (e.getCurrentItem() == null) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 27) return;

        // slot 路由
        if (slot >= 0 && slot < GAMES.length) {
            // 小游戏
            String game = GAMES[slot];
            World w = Bukkit.getWorld(game);
            if (w == null) {
                p.sendMessage("§c小游戏世界 §f" + game + " §c未加载");
                return;
            }
            p.closeInventory();
            p.teleport(new Location(w, 0.5, 66, 0.5));
            p.sendMessage("§a已进入小游戏 §b" + GAME_LABELS[slot] + " §7(/" + game + ")");
            return;
        }
        String zoneId = null;
        switch (slot) {
            case 10: zoneId = "survival1"; break;
            case 11: zoneId = "survival2"; break;
            case 12: zoneId = "creative1"; break;
            case 13: zoneId = "creative2"; break;
        }
        if (zoneId != null) {
            ZoneInfo zi = zones.get(zoneId);
            if (zi == null || zi.world == null) {
                p.sendMessage("§c区未加载");
                return;
            }
            if (!p.hasPermission("starstack.zone." + zi.id)) {
                p.sendMessage("§c你没有进入 §e" + zi.signText + "区 §c的权限");
                return;
            }
            if (isZoneFull(zi, p)) {
                String num = zi.id.replaceAll("[a-z]", "");
                String label = zi.mode == GameMode.CREATIVE ? "创造" : "生存";
                p.sendMessage("§c" + label + num + " 区已满 §7("
                        + zi.world.getPlayers().size() + "/" + ZONE_MAX_PLAYERS + ")");
                return;
            }
            p.closeInventory();
            applyZone(p, zi.world, zi.mode, zi.spawn);
            String num = zi.id.replaceAll("[a-z]", "");
            String label = zi.mode == GameMode.CREATIVE ? "创造" : "生存";
            p.sendMessage("§a已进入 §b" + label + num + " 区"
                    + " §7(keepInventory=" + zi.keepInv + ")");
            return;
        }
        if (slot == 22) {
            // hub return
            World hub = Bukkit.getWorld(HUB_NAME);
            if (hub == null) {
                p.sendMessage("§chub 未加载");
                return;
            }
            p.closeInventory();
            applyZone(p, hub, GameMode.SURVIVAL, new Location(hub, 1000.5, 135, 1000.5));
            p.sendMessage("§a已返回 §bhub");
        }
    }

    // ─── GUI 物品构造 ─────────────────────────────────────────────────────

    private ItemStack buildMinigameItem(String name, String label) {
        ItemStack item = new ItemStack(Material.NAME_TAG);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b✦ " + label);
        meta.setLore(Arrays.asList(
                "§7小游戏: §f" + name,
                "§7命令: §f/" + name + " join",
                "§a点击进入"));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack buildZoneItem(String id, String displayName) {
        ZoneInfo zi = zones.get(id);
        Material mat = (zi != null && zi.mode == GameMode.CREATIVE)
                ? Material.DIAMOND_BLOCK
                : Material.GRASS_BLOCK;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§6✦ " + displayName);
        List<String> lore = new ArrayList<>();
        if (zi != null) {
            lore.add("§7模式: §f" + (zi.mode == GameMode.CREATIVE ? "创造" : "生存"));
            lore.add("§7死亡保留: §f" + zi.keepInv);
            lore.add("§7权限: §fstarstack.zone." + zi.id);
        }
        lore.add("§a点击进入");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack buildHubReturnItem() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§e✦ 返回 hub");
        meta.setLore(Arrays.asList("§7主城", "§a点击返回"));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack deco() {
        ItemStack item = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(" ");
        item.setItemMeta(meta);
        return item;
    }
}
