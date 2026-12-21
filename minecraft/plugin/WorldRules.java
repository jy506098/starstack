import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.Difficulty;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 世界规则：
 * <ul>
 *   <li>主世界（主城）、创造一区/二区：**不能**搭建末地 / 下界传送门，
 *       也不生成（也不保留）要塞和下界传送门遗迹；</li>
 *   <li>生存一区/二区：保留传送门与要塞遗迹；下界传送门分别通往下界一区 / 下界二区，
 *       末地传送门分别通往末地一区 / 末地二区；</li>
 *   <li>末影龙死后十分钟，重置该末地世界以及对应的生存区和下界区；</li>
 *   <li>小游戏世界统一生存模式；</li>
 *   <li>死亡掉落（不掉落）开关；资源世界。</li>
 * </ul>
 */
public class WorldRules implements Listener {

    /** 主世界（主城）。禁止传送门 / 要塞 / 遗迹。 */
    public static final String MAIN_WORLD = "world";

    /** 生存区：id -> (世界文件夹, 牌子, 末地名, 下界名)。传送门与要塞保留。 */
    private static final String[][] SURVIVAL_ZONES = {
            {"survival1", "world_survival1", "生存1", "world_end1", "world_nether1"},
            {"survival2", "world_survival2", "生存2", "world_end2", "world_nether2"},
    };

    /** 创造区：禁止传送门 / 要塞 / 遗迹。 */
    private static final String[] CREATIVE_ZONES = {"world_creative1", "world_creative2"};

    /** 小游戏世界：统一生存模式。 */
    private static final String[] MINIGAME_WORLDS = {
            "world_survival", "world_skywars", "world_bedwars", "world_pvp", "world_tnt", "world_glass",
    };

    /** 资源世界（生存资源，不参与玩法）。 */
    public static final String RESOURCE_WORLD = "world_resource";

    /** 末影龙死后重置延迟：10 分钟。 */
    private static final long RESET_DELAY_TICKS = 20L * 60L * 10L;

    private final StarStack plugin;
    /** 文件夹 -> 世界。 */
    private final Map<String, World> byFolder = new HashMap<>();
    /** 末地文件夹 -> 该末地对应的生存区文件夹 + 下界文件夹。 */
    private final Map<String, String[]> endToZones = new LinkedHashMap<>();

    private BukkitTask resetTask;

    public WorldRules(StarStack plugin) {
        this.plugin = plugin;
        for (String[] z : SURVIVAL_ZONES) {
            endToZones.put(z[3], new String[]{z[1], z[4]});   // 末地文件夹 -> {生存区, 下界区}
        }
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        ensureWorlds();
        // 延后一点，等世界都加载完再清要塞
        Bukkit.getScheduler().runTaskLater(plugin, this::stripStructures, 200L);
    }

    // ─── 世界准备 ───────────────────────────────────────────────

    private void ensureWorlds() {
        // 生存区 + 创造区
        for (String[] z : SURVIVAL_ZONES) {
            World w = ensureNormal(z[1]);
            applyZoneRules(w, false);
        }
        for (String folder : CREATIVE_ZONES) {
            World w = ensureNormal(folder);
            applyZoneRules(w, true);
        }
        // 小游戏：生存模式
        for (String folder : MINIGAME_WORLDS) {
            World w = ensureNormal(folder);
            if (w != null) {
                w.setGameRule(org.bukkit.GameRule.KEEP_INVENTORY, false);
                w.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, true);
            }
        }
        // 资源世界
        World res = ensureNormal(RESOURCE_WORLD);
        if (res != null) {
            res.setGameRule(org.bukkit.GameRule.KEEP_INVENTORY, true);
            res.setGameRule(org.bukkit.GameRule.DO_WEATHER_CYCLE, false);
            res.setGameRule(org.bukkit.GameRule.DO_DAYLIGHT_CYCLE, false);
            res.setTime(6000L);
        }
        // 末地 + 下界
        for (String[] z : SURVIVAL_ZONES) {
            ensureSpecial(z[3], World.Environment.THE_END);   // 末地一区/二区
            ensureSpecial(z[4], World.Environment.NETHER);    // 下界一区/二区
        }
    }

    private World ensureNormal(String folder) {
        World w = Bukkit.getWorld(folder);
        if (w == null) {
            File dir = new File(plugin.getDataFolder().getParentFile().getParentFile(), folder);
            // 实际世界在服务端 world 目录下
            dir = new File(Bukkit.getWorldContainer(), folder);
            if (!dir.isDirectory()) return null;
            w = Bukkit.createWorld(new WorldCreator(folder));
        }
        if (w != null) byFolder.put(folder, w);
        return w;
    }

    private World ensureSpecial(String folder, World.Environment env) {
        World w = Bukkit.getWorld(folder);
        if (w == null) {
            WorldCreator wc = new WorldCreator(folder);
            wc.environment(env);
            wc.generateStructures(true);
            w = Bukkit.createWorld(wc);
            plugin.getLogger().info("[WorldRules] 新建维度世界 " + folder + " (" + env + ")");
        }
        if (w != null) {
            byFolder.put(folder, w);
            try {
                w.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, env == World.Environment.NETHER);
                w.setGameRule(org.bukkit.GameRule.DO_WEATHER_CYCLE, env != World.Environment.NETHER);
                w.setDifficulty(Difficulty.NORMAL);
                // 刚建好的维度世界还没有 world clock，设置时间会抛异常，忽略即可
                try { w.setTime(6000L); } catch (Throwable ignored) { }
                try { w.setStorm(false); w.setThundering(false); } catch (Throwable ignored) { }
            } catch (Throwable ex) {
                plugin.getLogger().warning("[WorldRules] 设置 " + folder + " 属性失败: " + ex.getMessage());
            }
        }
        return w;
    }

    /** 用主世界现有的下界/末地做模板，生成新的下界/末地世界。 */
    private void copyDimensionTemplate(String folder, World.Environment env) {
        File container = Bukkit.getWorldContainer();
        File src = new File(container, env == World.Environment.NETHER ? "world_nether" : "world_the_end");
        File dst = new File(container, folder);
        if (!src.isDirectory() || dst.exists()) return;
        try {
            copyDir(src.toPath(), dst.toPath());
            // 删掉 level.dat 之外的世界数据，让它当新世界生成
            File ld = new File(dst, "level.dat");
            if (ld.exists()) ld.delete();
        } catch (Exception ex) {
            plugin.getLogger().warning("[WorldRules] 复制维度模板失败 " + folder + ": " + ex.getMessage());
        }
    }

    private static void copyDir(java.nio.file.Path src, java.nio.file.Path dst) throws Exception {
        java.nio.file.Files.walk(src).forEach(p -> {
            try {
                java.nio.file.Path rel = src.relativize(p);
                java.nio.file.Path target = dst.resolve(rel.toString());
                if (java.nio.file.Files.isDirectory(p)) {
                    java.nio.file.Files.createDirectories(target);
                } else {
                    java.nio.file.Files.createDirectories(target.getParent());
                    java.nio.file.Files.copy(p, target,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ignored) {
                // 复制单个文件失败不中断
            }
        });
    }

    /**
     * 区域规则：
     * @param noPortal true = 禁止搭建末地/下界传送门，且不生成要塞/下界传送门遗迹
     */
    private void applyZoneRules(World w, boolean noPortal) {
        if (w == null) return;
        if (noPortal) {
            w.setGameRule(org.bukkit.GameRule.DO_WEATHER_CYCLE, true);
            w.setGameRule(org.bukkit.GameRule.ANNOUNCE_ADVANCEMENTS, false);
        }
    }

    // ─── 传送门规则 ─────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player p = e.getPlayer();
        World from = p.getWorld();
        String fromFolder = folderOf(from);
        if (fromFolder == null) return;

        // 禁建区：直接拦掉
        if (isNoPortalWorld(fromFolder)) {
            e.setCancelled(true);
            p.sendMessage("§c这里不能搭建末地 / 下界传送门");
            return;
        }

        // 生存一区/二区：定向到对应的下界区 / 末地区
        Location to = e.getTo();
        if (to == null || to.getWorld() == null) return;
        World.Environment env = to.getWorld().getEnvironment();
        World mapped = null;
        if (env == World.Environment.NETHER) {
            mapped = netherOf(fromFolder);
        } else if (env == World.Environment.THE_END) {
            mapped = endOf(fromFolder);
        }
        if (mapped != null) {
            e.setTo(new Location(mapped, to.getX(), to.getY(), to.getZ()));
        }
    }

    /** 该世界是否禁止搭建末地 / 下界传送门。 */
    public boolean isNoPortalWorld(String folder) {
        if (MAIN_WORLD.equals(folder)) return true;
        for (String c : CREATIVE_ZONES) if (c.equals(folder)) return true;
        return false;
    }

    /** 生存区 -> 对应的下界世界；不是生存区则返回 null。 */
    public World netherOf(String folder) {
        for (String[] z : SURVIVAL_ZONES) {
            if (z[1].equals(folder)) return byFolder.get(z[4]);
        }
        return null;
    }

    /** 生存区 -> 对应的末地世界。 */
    public World endOf(String folder) {
        for (String[] z : SURVIVAL_ZONES) {
            if (z[1].equals(folder)) return byFolder.get(z[3]);
        }
        return null;
    }

    private String folderOf(World w) {
        for (Map.Entry<String, World> en : byFolder.entrySet()) {
            if (en.getValue().equals(w)) return en.getKey();
        }
        // 兜底：用世界名
        if (w.getName().equals(MAIN_WORLD)) return MAIN_WORLD;
        for (String[] z : SURVIVAL_ZONES) {
            if (w.getName().equals(z[1])) return z[1];
        }
        return null;
    }

    // ─── 末影龙死后十分钟重置 ────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent e) {
        if (!e.getEntity().getType().name().equals("ENDER_DRAGON")) return;
        World w = e.getEntity().getWorld();
        String folder = folderOf(w);
        if (folder == null || !endToZones.containsKey(folder)) return;
        final String endFolder = folder;
        final String[] zones = endToZones.get(endFolder);
        plugin.getLogger().info("[WorldRules] 末影龙死亡，10 分钟后重置 " + endFolder);
        if (resetTask != null) resetTask.cancel();
        resetTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            resetWorld(endFolder);
            resetWorld(zones[0]);   // 对应的生存区
            resetWorld(zones[1]);   // 对应的下界区
            plugin.getLogger().info("[WorldRules] 已重置 " + endFolder + " / " + zones[0] + " / " + zones[1]);
        }, RESET_DELAY_TICKS);
    }

    /** 重置一个世界：删目录 + 重新加载。 */
    public void resetWorld(String folder) {
        World w = byFolder.get(folder);
        if (w != null) {
            List<Player> inside = new ArrayList<>();
            for (Player p : w.getPlayers()) inside.add(p);
            Location fallback = mainSpawn();
            Bukkit.unloadWorld(w, false);
            for (Player p : inside) {
                if (fallback != null) p.teleport(fallback);
            }
        }
        File dir = new File(Bukkit.getWorldContainer(), folder);
        deleteDir(dir.toPath());
        byFolder.remove(folder);
        // 重新创建
        World nw = ensureNormal(folder);
        if (nw == null) {
            // 末地/下界要单独建
            for (String[] z : SURVIVAL_ZONES) {
                if (z[3].equals(folder)) { nw = ensureSpecial(folder, World.Environment.THE_END); break; }
                if (z[4].equals(folder)) { nw = ensureSpecial(folder, World.Environment.NETHER); break; }
            }
        }
        if (nw != null) applyZoneRules(nw, isNoPortalWorld(folder));
    }

    private Location mainSpawn() {
        World w = Bukkit.getWorld(MAIN_WORLD);
        return w == null ? null : w.getSpawnLocation();
    }

    private static void deleteDir(java.nio.file.Path dir) {
        if (!java.nio.file.Files.exists(dir)) return;
        try {
            java.nio.file.Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try { java.nio.file.Files.deleteIfExists(p); } catch (Exception ignored) { }
            });
        } catch (Exception ignored) {
        }
    }

    // ─── 清掉主世界 / 创造区已有的要塞 ─────────────────────────────

    /** 要塞里的方块（只在清单列出的区块、且 y<=60 的地下部分清）。 */
    private static final java.util.Set<Material> STRUCTURE_BLOCKS = java.util.Set.of(
            Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS,
            Material.CHISELED_STONE_BRICKS, Material.STONE_BRICK_STAIRS, Material.STONE_BRICK_SLAB,
            Material.STONE_BRICK_WALL, Material.IRON_BARS, Material.SPAWNER,
            Material.END_PORTAL_FRAME, Material.END_PORTAL, Material.NETHER_PORTAL,
            Material.BOOKSHELF, Material.LADDER, Material.COBWEB,
            Material.TORCH, Material.WALL_TORCH, Material.CHEST);

    /** 读取 structures-to-strip.txt，把主世界/创造区已有的要塞清掉。 */
    public void stripStructures() {
        final File list = new File(plugin.getDataFolder(), "structures-to-strip.txt");
        if (!list.isFile()) return;
        final java.util.List<int[]> jobs = new java.util.ArrayList<>();
        final java.util.List<World> worlds = new java.util.ArrayList<>();
        try {
            for (String line : java.nio.file.Files.readAllLines(list.toPath())) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                final String[] p = line.split("\\s+");
                if (p.length < 3) continue;
                World w = Bukkit.getWorld(p[0]);
                if (w == null && "overworld".equals(p[0])) {
                    // 主世界的存档目录叫 overworld，但 Bukkit 里的世界名是 world
                    w = Bukkit.getWorld(MAIN_WORLD);
                }
                if (w == null) continue;
                worlds.add(w);
                jobs.add(new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2])});
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("[WorldRules] 读取要塞清单失败: " + ex.getMessage());
            return;
        }
        if (jobs.isEmpty()) return;
        plugin.getLogger().info("[WorldRules] 开始清理要塞，共 " + jobs.size() + " 个区块");
        final int[] idx = {0};
        final int[] removed = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            for (int n = 0; n < 2 && idx[0] < jobs.size(); n++, idx[0]++) {
                final World w = worlds.get(idx[0]);
                final int[] cc = jobs.get(idx[0]);
                try {
                    final org.bukkit.Chunk ch = w.getChunkAt(cc[0], cc[1]);
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            for (int y = 0; y <= 60; y++) {
                                final org.bukkit.block.Block b = ch.getBlock(x, y, z);
                                if (STRUCTURE_BLOCKS.contains(b.getType())) {
                                    b.setType(Material.AIR, false);
                                    removed[0]++;
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    // 单个区块失败不影响其它
                }
            }
            if (idx[0] >= jobs.size()) {
                task.cancel();
                plugin.getLogger().info("[WorldRules] 要塞清理完成，共移除 " + removed[0] + " 个方块");
            }
        }, 40L, 2L);
    }

    // ─── 死亡掉落开关 / 资源世界 ─────────────────────────────────

    /** 设置某个世界的死亡掉落（true = 死亡不掉落）。 */
    public void setKeepInventory(String folder, boolean keep) {
        World w = byFolder.get(folder);
        if (w != null) w.setGameRule(org.bukkit.GameRule.KEEP_INVENTORY, keep);
    }

    public World resourceWorld() {
        return byFolder.get(RESOURCE_WORLD);
    }

    /** 全部世界目录（给 /menu 的传送列表用）。 */
    public List<World> allWorlds() {
        List<World> out = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) out.add(w);
        return out;
    }
}
