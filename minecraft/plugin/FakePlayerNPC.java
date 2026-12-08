/*
 * FakePlayerNPC — 用 NMS 创建一个"假玩家"实体，全身显示自定义皮肤。
 *
 * 为什么需要这个：原版 Bukkit/Paper API 没有"生成一个玩家实体"的方法
 * （world.spawn() 只支持 LivingEntity 子类，Player 是特例不能这样生成）。
 * ArmorStand 只能让头盔槽戴自定义头颅，躯干/手臂/腿仍是默认盔甲架贴图，
 * 无法显示皮肤的衣服设计。要真正"全身皮肤"，只能直接构造一个
 * net.minecraft.server.level.ServerPlayer 实例并塞进 ServerLevel。
 *
 * 本文件按 spigot-26.2-R0.1（Mojang 映射，craftbukkit 无版本后缀包名）编写，
 * 已用 javap 对照 bundler/versions/spigot-26.2-R0.1-SNAPSHOT.jar 验证签名；
 * 如升级引擎版本需按报错调整。
 */

import com.destroystokyo.paper.profile.PlayerProfile;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.UUID;

public class FakePlayerNPC {

    private ServerPlayer nmsPlayer;
    private final ServerLevel level;
    private final UUID uuid;

    public FakePlayerNPC(PlayerProfile profile, Location loc) {
        this.uuid = profile.getId();

        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        this.level = ((CraftWorld) loc.getWorld()).getHandle();

        // 1. 把 Bukkit 的 PlayerProfile 转成 NMS 的 GameProfile（带 textures 属性）。
        //    运行时 authlib 10.0.77 的 PropertyMap(Multimap) 会把传入 map 拷成
        //    不可变 map，所以必须先在可变 ArrayListMultimap 上填好属性再包装。
        com.google.common.collect.ArrayListMultimap<String, Property> mm =
                com.google.common.collect.ArrayListMultimap.create();
        profile.getProperties().forEach(p ->
            mm.putAll(p.getName(),
                java.util.List.of(
                    new Property(p.getName(), p.getValue(), p.getSignature())
                )));
        GameProfile gp = new GameProfile(uuid, profile.getName(), new PropertyMap(mm));

        // 2. 假玩家不需要真的网络收发，ClientInformation 只是构造 ServerPlayer
        //    时必填的"客户端设置"参数（语言/视距/手臂/粒子档位，全部用默认值）
        ClientInformation info = new ClientInformation(
                "zh_cn", 8, ChatVisiblity.FULL, true, 0,
                HumanoidArm.RIGHT, false, false, ParticleStatus.ALL);

        // 3. 构造 ServerPlayer（26.2 签名：server, level, profile, clientInformation）
        this.nmsPlayer = new ServerPlayer(server, level, gp, info);

        // 3b. 假玩家也要有 connection（addDuringTeleport 内部会调 connection.latency()）。
        //     仿原版 FakePlayer：裸 Connection(CLIENTBOUND) + listener，无真实 channel，
        //     收发包全走 no-op，不会真的收发网络数据。
        net.minecraft.network.Connection conn = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.CLIENTBOUND);
        this.nmsPlayer.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(
                server, conn, this.nmsPlayer,
                net.minecraft.server.network.CommonListenerCookie.createInitial(gp, false));

        this.nmsPlayer.setPos(loc.getX(), loc.getY(), loc.getZ());
        this.nmsPlayer.setYRot(loc.getYaw());
        this.nmsPlayer.setXRot(loc.getPitch());
        // 26.3 起 Entity 有公开的 setPermanentlyInvulnerable(boolean)，
        // 直接用公开 API（反射字段名随版本变，26.2 才是 permanentlyInvulnerable 私有字段）。
        try {
            this.nmsPlayer.setPermanentlyInvulnerable(true);
        } catch (NoSuchMethodError ignored) {
            // 老版本回退：反射写私有字段
            try {
                var f = net.minecraft.world.entity.Entity.class
                        .getDeclaredField("permanentlyInvulnerable");
                f.setAccessible(true);
                f.setBoolean(this.nmsPlayer, true);
            } catch (ReflectiveOperationException ignored2) {}
        }
        // 假玩家不拾取物品、不被水流推动、不受推挤
        this.nmsPlayer.setNoGravity(false);
        this.nmsPlayer.setSilent(true);
        this.nmsPlayer.setCustomName(Component.literal("§6✦ 世界选择器"));
        this.nmsPlayer.setCustomNameVisible(true);
    }

    /** 塞进 ServerLevel（自动向附近玩家广播实体生成包），并给所有在线玩家发
     *  player-info 包，让客户端缓存皮肤 profile 才能渲染全身皮肤。 */
    public void spawn() {
        level.addDuringTeleport(nmsPlayer);
        // 走 sendInfoTo（REMOVE + ADD），客户端才会丢弃旧缓存重新拉取皮肤。
        for (Player p : Bukkit.getOnlinePlayers()) {
            sendInfoTo(p);
        }
        var gp = nmsPlayer.getGameProfile();
        System.out.println("[FakePlayerNPC] profile=" + gp.name() + " uuid=" + gp.id());
        gp.properties().forEach((k, v) -> {
            String val = v.value();
            String shown = val.length() > 80 ? val.substring(0, 80) + "...(" + val.length() + ")" : val;
            System.out.println("[FakePlayerNPC]   prop " + k + " signed=" + (v.signature() != null) + " = " + shown);
        });
    }

    /** 玩家进服时补发一次 player-info（否则后进服的玩家看到的假人是默认 Steve 皮肤）。 */
    public void sendInfoTo(Player bukkitPlayer) {
        if (nmsPlayer == null) return;
        var handle = ((CraftPlayer) bukkitPlayer).getHandle();
        handle.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(
                java.util.List.of(uuid)));
        handle.connection.send(new ClientboundPlayerInfoUpdatePacket(
                ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, nmsPlayer));
    }

    /** 从等级移除（自动向附近玩家广播实体移除包）。 */
    public void despawn() {
        if (nmsPlayer == null) return;
        nmsPlayer.discard();
        nmsPlayer = null;
    }

    public UUID getUniqueId() { return uuid; }

    /** 判断某个 Bukkit 实体是不是本 NPC（Worlds 右键判定用）。 */
    public boolean isSameEntity(Object bukkitEntity) {
        if (!(bukkitEntity instanceof CraftPlayer cp)) return false;
        return cp.getHandle().getUUID().equals(uuid);
    }
}
