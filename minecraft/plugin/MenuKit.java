import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.persistence.PersistentDataContainer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端玩法：
 * <ul>
 *   <li>首次进入服务器发一套工具：石剑、石斧、石矛、石镐、石锄，外加
 *       <b>菜单</b>（时钟，蓝色字）和 <b>圈地工具</b>（粉色字）；</li>
 *   <li>菜单：右键「菜单」物品、右键 NPC、或在聊天里发 /menu（Shift+F 会预填 "/"）都能打开。
 *       菜单里可以直接执行指令，传送页只列出本服务器有的世界；</li>
 *   <li>圈地工具：左键选第一个点、右键选第二个点（也可用 /res 指令选点），
 *       领地每个面每隔一块显示一个红色粒子点。</li>
 * </ul>
 */
public class MenuKit implements Listener {

    private final StarStack plugin;
    private final WorldRules rules;

    /** 菜单标题。 */
    private static final String MENU_TITLE = "§6✦ StarStack 菜单";

    /** 菜单物品的 PDC key。 */
    private static final String KEY_MENU = "starstack_menu";
    private static final String KEY_CLAIM = "starstack_claim";
    /** 首次发放记录（避免重发）。 */
    private static final String KEY_GIVEN = "starstack_given";

    /** 圈地选点：玩家 -> 第一个点。 */
    private final Map<UUID, Location> firstPoint = new HashMap<>();
    /** 玩家 -> 第二个点。 */
    private final Map<UUID, Location> secondPoint = new HashMap<>();
    /** 玩家 -> 等待输入参数的指令模板（菜单里点了带 %s 的指令）。 */
    private final Map<UUID, String> pendingInput = new HashMap<>();
    /** 玩家 -> 已选中的两个点构成的领地范围（方块坐标）。 */
    private final Map<UUID, int[]> claims = new HashMap<>();

    private static final NamespacedKey KEY_MENU_NBT = new NamespacedKey("starstack", "menu_item");
    private static final NamespacedKey KEY_CLAIM_NBT = new NamespacedKey("starstack", "claim_item");
    private static final NamespacedKey KEY_GIVEN_NBT = new NamespacedKey("starstack", "given");

    public MenuKit(StarStack plugin, WorldRules rules) {
        this.plugin = plugin;
        this.rules = rules;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("[MenuKit] 已注册（菜单 / 首次道具 / 圈地工具）");
    }

    // ─── 首次进入发放道具 ────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // 延后一点发，避免和登录流程冲突
        Bukkit.getScheduler().runTaskLater(plugin, () -> giveStarterKit(p), 40L);
    }

    private void giveStarterKit(Player p) {
        if (!(p.getPersistentDataContainer().has(KEY_GIVEN_NBT, PersistentDataType.BYTE))) {
            p.getPersistentDataContainer().set(KEY_GIVEN_NBT, PersistentDataType.BYTE, (byte) 1);
            for (ItemStack item : starterItems()) {
                Map<Integer, ItemStack> leftover = p.getInventory().addItem(item);
                for (ItemStack left : leftover.values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), left);
                }
            }
            p.sendMessage("§6✦ 欢迎来到星栈！已发放初始工具：石剑 / 石斧 / 石矛 / 石镐 / 石锄");
            p.sendMessage("§7右键【菜单】打开菜单，§7左键/右键【圈地工具】选择领地两个点");
        }
    }

    /** 首次进服的整套物品。 */
    public List<ItemStack> starterItems() {
        List<ItemStack> list = new ArrayList<>();
        list.add(named(Material.STONE_SWORD, "§f石剑"));
        list.add(named(Material.STONE_AXE, "§f石斧"));
        list.add(named(Material.TRIDENT, "§f石矛"));
        list.add(named(Material.STONE_PICKAXE, "§f石镐"));
        list.add(named(Material.STONE_HOE, "§f石锄"));
        list.add(menuItem());
        list.add(claimItem());
        return list;
    }

    /** 菜单物品：时钟贴图 + 蓝色字。 */
    public ItemStack menuItem() {
        ItemStack it = named(Material.CLOCK, "§9§l菜单");
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(KEY_MENU_NBT, PersistentDataType.BYTE, (byte) 1);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        it.setItemMeta(meta);
        return it;
    }

    /** 圈地工具：粉色字。 */
    public ItemStack claimItem() {
        ItemStack it = named(Material.STICK, "§d§l圈地工具");
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(KEY_CLAIM_NBT, PersistentDataType.BYTE, (byte) 1);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack named(Material mat, String name) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        it.setItemMeta(meta);
        return it;
    }

    private static boolean isMenuItem(ItemStack it) {
        return it != null && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(KEY_MENU_NBT, PersistentDataType.BYTE);
    }

    private static boolean isClaimItem(ItemStack it) {
        return it != null && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(KEY_CLAIM_NBT, PersistentDataType.BYTE);
    }

    // ─── 打开菜单 ──────────────────────────────────────────────

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR) return;
        ItemStack it = e.getItem();
        if (isMenuItem(it)) {
            e.setCancelled(true);
            openMenu(p);
            return;
        }
        if (isClaimItem(it)) {
            e.setCancelled(true);
            selectPoint(p, e.getClickedBlock() == null ? p.getLocation() : e.getClickedBlock().getLocation());
        }
    }

    /**
     * Shift+F 直接开菜单（不需要打指令）。
     *
     * <p>服务器收不到客户端按键，但 Shift+F = 潜行 + 交换主副手物品，
     * 这个动作服务端能收到（PlayerSwapHandItemsEvent），所以用它当快捷键。
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent e) {
        final Player p = e.getPlayer();
        if (!p.isSneaking()) return;   // 只有 Shift+F 触发，普通 F 还是交换物品
        e.setCancelled(true);
        openMenu(p);
    }

    /** 右键 NPC 也开菜单（NPC 改名「菜单」）。 */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (e.getRightClicked() instanceof org.bukkit.entity.LivingEntity le
                && le.getCustomName() != null
                && ChatColor.stripColor(le.getCustomName()).contains("菜单")) {
            e.setCancelled(true);
            openMenu(p);
        }
    }

    /** Shift+F 会在聊天框预填 "/"，玩家发出后当作打开菜单。 */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        String msg = e.getMessage().trim();
        if (msg.equals("/menu") || msg.equals("/菜单")) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> openMenu(e.getPlayer()));
            return;
        }
        // 输入模式：这条聊天就是指令参数
        final String template = pendingInput.remove(e.getPlayer().getUniqueId());
        if (template != null) {
            e.setCancelled(true);
            if (msg.equalsIgnoreCase("cancel")) {
                e.getPlayer().sendMessage("§7已取消");
                return;
            }
            final String cmd = template.replace("%s", msg).replaceFirst("^/", "");
            Bukkit.getScheduler().runTask(plugin, () -> {
                Bukkit.dispatchCommand(e.getPlayer(), cmd);
                e.getPlayer().sendMessage("§a已执行: §f/" + cmd);
            });
        }
    }

    /** 打开菜单。 */
    public void openMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, MENU_TITLE);
        // 传送页：本服务器有的世界
        int slot = 0;
        for (World w : rules.allWorlds()) {
            if (w.getName().endsWith("_resource")) continue;
            ItemStack it = named(Material.COMPASS, "§b传送：§f" + w.getName());
            ItemMeta meta = it.getItemMeta();
            meta.getPersistentDataContainer().set(new NamespacedKey("starstack", "tp"),
                    PersistentDataType.STRING, w.getName());
            it.setItemMeta(meta);
            inv.setItem(slot++, it);
        }
        // 指令页
        // 带 %s 的是需要参数的：点了之后在聊天框输入，插件帮你执行
        String[][] cmds = {
                {"§f/help", "查看帮助"},
                {"§f/hub", "回到主城"},
                {"§f/home", "回自己的家"},
                {"§f/sethome", "设置家的位置"},
                {"§f/tpa %s", "传送请求（输入玩家名）"},
                {"§f/msg %s", "私聊（输入 玩家 内容）"},
                {"§f/res", "圈地（两个点）"},
                {"§f/deathdrop", "死亡掉落开关"},
                {"§f/market list", "全球市场：在售商品"},
                {"§f/market sell hand %s", "全球市场：上架手中物品（输入价格）"},
                {"§f/market buy hand %s", "全球市场：购买（输入数量）"},
                {"§f/market find %s", "全球市场：搜索（输入关键词）"},
                {"§f/market history", "全球市场：交易记录"},
        };
        int c = 36;
        for (String[] cmd : cmds) {
            ItemStack it = named(Material.PAPER, cmd[0]);
            ItemMeta meta = it.getItemMeta();
            meta.setLore(java.util.List.of("§7" + cmd[1]));
            meta.getPersistentDataContainer().set(new NamespacedKey("starstack", "cmd"),
                    PersistentDataType.STRING, cmd[0].replace("§f", ""));
            it.setItemMeta(meta);
            inv.setItem(c++, it);
        }
        p.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onClick(InventoryClickEvent e) {
        if (e.getClickedInventory() == null) return;
        if (!MENU_TITLE.equals(e.getView().getTitle())) return;
        e.setCancelled(true);
        ItemStack it = e.getCurrentItem();
        if (it == null || !it.hasItemMeta()) return;
        PersistentDataContainer pdc = it.getItemMeta().getPersistentDataContainer();
        String tp = pdc.get(new NamespacedKey("starstack", "tp"), PersistentDataType.STRING);
        if (tp != null) {
            World w = Bukkit.getWorld(tp);
            if (w != null) {
                e.getWhoClicked().teleport(w.getSpawnLocation());
                e.getWhoClicked().sendMessage("§b已传送到 §f" + tp);
            }
            return;
        }
        String cmd = pdc.get(new NamespacedKey("starstack", "cmd"), PersistentDataType.STRING);
        if (cmd != null) {
            final Player p = (Player) e.getWhoClicked();
            p.closeInventory();
            if (cmd.contains("%s")) {
                pendingInput.put(p.getUniqueId(), cmd);
                p.sendMessage("§e请在聊天框输入参数，插件会替你执行：§f" + cmd.replace("%s", "<参数>"));
                p.sendMessage("§7输入 §fcancel §7取消");
            } else {
                Bukkit.dispatchCommand(p, cmd);
            }
        }
    }

    // ─── 圈地工具 ──────────────────────────────────────────────

    /** 左键第一个点、右键第二个点。 */
    private void selectPoint(Player p, Location loc) {
        boolean left = true;
        // 通过点击手判断左右键： sneak = 右键
        if (p.isSneaking()) left = false;
        if (left) {
            firstPoint.put(p.getUniqueId(), loc);
            p.sendMessage("§d已选择第一个点：§f" + fmt(loc) + "§d，右键选择第二个点");
        } else {
            Location a = firstPoint.get(p.getUniqueId());
            if (a == null) {
                p.sendMessage("§c请先左键选择第一个点");
                return;
            }
            secondPoint.put(p.getUniqueId(), loc);
            int[] box = boxOf(a, loc);
            claims.put(p.getUniqueId(), box);
            p.sendMessage("§d领地已选定：" + fmt(a) + " → " + fmt(loc));
            showClaimPoints(p, box);
        }
    }

    /** /res 指令选点：第一次选第一个点，第二次选第二个点。 */
    public boolean handleRes(Player p, String[] args) {
        if (args.length == 0) {
            Location a = firstPoint.get(p.getUniqueId());
            Location b = secondPoint.get(p.getUniqueId());
            p.sendMessage("§d圈地：第一个点 §f" + (a == null ? "未选" : fmt(a))
                    + "§d，第二个点 §f" + (b == null ? "未选" : fmt(b)));
            return true;
        }
        if (args.length >= 3) {
            try {
                int x = Integer.parseInt(args[0]);
                int y = Integer.parseInt(args[1]);
                int z = Integer.parseInt(args[2]);
                Location loc = new Location(p.getWorld(), x, y, z);
                if (firstPoint.containsKey(p.getUniqueId())
                        && !firstPoint.get(p.getUniqueId()).equals(loc)) {
                    Location a = firstPoint.get(p.getUniqueId());
                    int[] box = boxOf(a, loc);
                    claims.put(p.getUniqueId(), box);
                    p.sendMessage("§d领地已选定：" + fmt(a) + " → " + fmt(loc));
                    showClaimPoints(p, box);
                } else {
                    firstPoint.put(p.getUniqueId(), loc);
                    p.sendMessage("§d已选择第一个点：§f" + fmt(loc) + "§d，再执行一次 /res <x> <y> <z> 选第二个点");
                }
            } catch (NumberFormatException ex) {
                p.sendMessage("§c坐标格式不对：/res <x> <y> <z>");
            }
            return true;
        }
        p.sendMessage("§d用法：/res  查看当前选点，/res <x> <y> <z>  选择一个点");
        return true;
    }

    private static int[] boxOf(Location a, Location b) {
        return new int[]{
                Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()),
                Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()),
                Math.max(a.getBlockZ(), b.getBlockZ())};
    }

    private static String fmt(Location l) {
        return l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
    }

    /** 领地每个面每隔一块显示一个红色粒子点。 */
    public void showClaimPoints(Player p, int[] box) {
        Location base = p.getLocation();
        for (int x = box[0]; x <= box[3]; x++) {
            for (int y = box[1]; y <= box[4]; y++) {
                for (int z = box[2]; z <= box[5]; z++) {
                    boolean edge = (x == box[0] || x == box[3] || y == box[1] || y == box[4] || z == box[2] || z == box[5]);
                    if (!edge) continue;
                    // 每个面每隔一块一个点
                    if (((x - box[0]) % 2 == 0) && ((z - box[2]) % 2 == 0)) {
                        p.spawnParticle(Particle.DUST, new Location(p.getWorld(), x + 0.5, y + 1.0, z + 0.5), 1, 0, 0, 0,
                                new Particle.DustOptions(org.bukkit.Color.RED, 1.0f));
                    }
                }
            }
        }
    }

    /** 领地范围（供其它插件查询）。 */
    public int[] claimOf(Player p) {
        return claims.get(p.getUniqueId());
    }
}
