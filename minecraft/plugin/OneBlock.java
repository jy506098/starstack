import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 单方块空岛（小游戏「空岛生存」）。
 *
 * <p>世界里只有一块草方块。挖掉它会随机掉落资源并在 1 秒后长回来，
 * 玩家要靠挖这一块方块把岛铺起来。掉进虚空会被拉回方块上。
 */
public class OneBlock implements Listener {

    public static final String WORLD = "survival";
    public static final int X = 0;
    public static final int Y = 60;
    public static final int Z = 0;

    private final StarStack plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Integer> mined = new HashMap<>();

    public OneBlock(StarStack plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("[OneBlock] 单方块空岛已注册（" + WORLD + "）");
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        final Block b = e.getBlock();
        if (!WORLD.equals(b.getWorld().getName())) return;
        if (b.getX() != X || b.getY() != Y || b.getZ() != Z) return;
        e.setCancelled(true);

        final Player p = e.getPlayer();
        final int n = mined.merge(p.getUniqueId(), 1, Integer::sum);
        final Material drop = roll();
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 1.0, 0.5),
                new ItemStack(drop, 1 + rnd.nextInt(2)));
        try {
            p.sendActionBar("§b已挖掘 §f" + n + " §b次 · 获得 §a" + drop.name());
        } catch (Throwable ignored) {
            p.sendMessage("§b已挖掘 §f" + n + " §b次 · 获得 §a" + drop.name());
        }

        // 1 秒后把方块补回来
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (b.getType() == Material.AIR) b.setType(Material.GRASS_BLOCK);
        }, 20L);
    }

    /** 掉什么：越稀有的越少。 */
    private Material roll() {
        final int r = rnd.nextInt(100);
        if (r < 30) return Material.DIRT;
        if (r < 45) return Material.OAK_LOG;
        if (r < 55) return Material.OAK_SAPLING;
        if (r < 70) return Material.STONE;
        if (r < 78) return Material.COAL_ORE;
        if (r < 84) return Material.IRON_ORE;
        if (r < 88) return Material.GOLD_ORE;
        if (r < 91) return Material.DIAMOND_ORE;
        if (r < 95) return Material.SAND;
        if (r < 98) return Material.GRAVEL;
        return Material.OBSIDIAN;
    }

    /** 掉进虚空就拉回方块上。 */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        final Player p = e.getPlayer();
        if (!WORLD.equals(p.getWorld().getName())) return;
        if (p.getLocation().getY() < 0) {
            p.teleport(new Location(p.getWorld(), 0.5, Y + 1.0, 0.5));
            p.sendMessage("§b已把你拉回方块上");
        }
    }
}
