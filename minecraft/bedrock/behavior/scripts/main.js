// StarStack 世界选择器 - 基岩版 (Bedrock Script API)
// 对应 Java 版 mc/plugin/Worlds.java 的 armor stand 全身皮肤显示 + 右键开 GUI 逻辑。
//
// 局限：基岩版没有 Bukkit 那种 Inventory 格子 GUI，用 ActionFormData 弹一个
// 按钮列表代替；没有 LuckPerms，权限门用 isOp() 近似（基岩版没有细粒度权限节点
// 系统，只能靠 op/非op 二元判断，或自己维护一张白名单表）。
//
// 未验证：本文件未在真实基岩版服务器/游戏内跑过，UUID/坐标/事件名如与实际
// 引擎版本不符，需要按报错调整。

import {
    world,
    system,
    GameMode,
} from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";

const SELECTOR_ENTITY_TYPE = "starstack:selector";
// 与 Java 版 SELECTOR_X/Y/Z 保持一致（基岩版坐标和 Java 版坐标一致，无需换算）
const SELECTOR_SPAWN = { x: 1015.5, y: 135, z: 1000.5 };

const HUB_SPAWN = { x: 1000.5, y: 135, z: 1000.5 };

// 4 个区 + 6 小游戏，和 Java 版 ZONES/GAMES 表保持一致
const ZONES = [
    { id: "survival1", mode: GameMode.Survival, keepInv: false, label: "生存1区" },
    { id: "survival2", mode: GameMode.Survival, keepInv: true,  label: "生存2区" },
    { id: "creative1", mode: GameMode.Creative, keepInv: true,  label: "创造1区" },
    { id: "creative2", mode: GameMode.Creative, keepInv: true,  label: "创造2区" },
];
const GAMES = [
    { id: "bedwars",  label: "床战" },
    { id: "skywars",  label: "空岛" },
    { id: "pvp",      label: "PVP" },
    { id: "survival", label: "小游戏生存" },
    { id: "tnt",      label: "TNT" },
    { id: "glass",    label: "玻璃" },
];

// 基岩版没有 per-world 存档切换（一个世界就是一个存档，切换维度靠传送，
// 不像 Java 版有多个独立 level.dat）。这里用"传送点"近似"世界"概念：
// 每个 zone/game 对应本存档内一个已探明的固定坐标点。admin 需要自己
// 在存档里先建好这些点（本脚本不负责生成地形）。
const ZONE_POINTS = {
    survival1: { x: 200,  y: 64, z: 200 },
    survival2: { x: 300,  y: 64, z: 200 },
    creative1: { x: 400,  y: 64, z: 200 },
    creative2: { x: 500,  y: 64, z: 200 },
    bedwars:   { x: 600, y: 64, z: 200 },
    skywars:   { x: 700, y: 64, z: 200 },
    pvp:       { x: 800, y: 64, z: 200 },
    survival:  { x: 900, y: 64, z: 200 },
    tnt:       { x: 1000, y: 64, z: 200 },
    glass:     { x: 1100, y: 64, z: 200 },
};

/** 世界加载完成后，如果选择器 NPC 还没生成，就生成一个。 */
function ensureSelectorSpawned() {
    const existing = [...world.getEntities({ type: SELECTOR_ENTITY_TYPE })];
    if (existing.length > 0) return;
    try {
        world.spawnEntity(SELECTOR_ENTITY_TYPE, SELECTOR_SPAWN, { isSpawnEvent: true });
        world.sendMessage(`[StarStack] 选择器 NPC 已生成于 (${SELECTOR_SPAWN.x},${SELECTOR_SPAWN.y},${SELECTOR_SPAWN.z})`);
    } catch (e) {
        world.sendMessage(`[StarStack] 生成选择器 NPC 失败: ${e}`);
    }
}

/**
 * 打开世界选择器菜单（ActionFormData 按钮列表，代替 Java 版 27 格 Inventory GUI）。
 */
function openSelectorForm(player) {
    const form = new ActionFormData()
        .title("§6✦ 世界选择器")
        .body("选择一个世界传送：");

    const buttons = [];
    for (const g of GAMES) {
        buttons.push({ kind: "game", id: g.id, label: g.label });
    }
    for (const z of ZONES) {
        buttons.push({ kind: "zone", id: z.id, label: z.label });
    }
    buttons.push({ kind: "hub", id: "hub", label: "返回 hub" });

    for (const b of buttons) {
        form.button(b.label, `§7${b.kind}: ${b.id}`);
    }

    form.show(player).then((response) => {
        if (!response.cancelled) {
            const chosen = buttons[response.selection];
            handleSelectorChoice(player, chosen);
        }
    }).catch((err) => {
        player.sendMessage(`§c打开选择器菜单失败: ${err}`);
    });
}

function handleSelectorChoice(player, chosen) {
    if (!chosen) return;
    if (chosen.kind === "hub") {
        player.teleport(HUB_SPAWN);
        player.sendMessage("§a已返回 §bhub");
        return;
    }
    const point = ZONE_POINTS[chosen.id];
    if (!point) {
        player.sendMessage(`§c未配置传送点: ${chosen.id}`);
        return;
    }
    const zone = ZONES.find((z) => z.id === chosen.id);
    if (zone && player.getGameMode() !== zone.mode) {
        player.setGameMode(zone.mode);
    }
    player.teleport(point);
    player.sendMessage(`§a已传送到 §b${chosen.label}`);
}

// ---- 生命周期 ----

system.run(() => {
    ensureSelectorSpawned();
});

// 监听实体被右键交互（entityHitEntity 是"实体被攻击"，不是"被右键"；
// 基岩版没有直接的 "PlayerInteractEntityEvent" 等价物，最接近的是
// 自定义组件的 on_interact 事件里 run_command 触发一个自定义命令，
// 这里用 system.run 轮询 + 命令块方式简化处理，见下方 runCommand 监听）。
world.afterEvents.entityRunCommandAfter?.subscribe((event) => {
    if (event.command === "starstack_selector_interact") {
        const player = event.entity;
        if (player?.typeId === "minecraft:player") {
            openSelectorForm(player);
        }
    }
});
