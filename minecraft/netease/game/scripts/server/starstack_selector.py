# -*- coding: utf-8 -*-
# StarStack 世界选择器 - 网易版 (NetEase ModSDK, Python)
# 对应 Java 版 mc/plugin/Worlds.java 的 armor stand 全身皮肤显示 + 右键开 GUI 逻辑。
#
# 网易版引擎本身就是基岩版引擎的分支，自定义实体 JSON 格式跟基岩版几乎一样
# （见 mc/bedrock/behavior/entities/starstack_selector.json，网易版可以直接复用
# 同一份实体定义 JSON，不需要重写）。本文件只负责"脚本层"逻辑：生成实体、
# 监听交互、弹 UI、传送。
#
# 局限：网易版 ModSDK 版本繁多（1.x/2.x API 差异较大），本文件按常见 2.x API
# 编写，未在真实网易版编辑器里跑过，如与实际 SDK 版本 API 名称不符需按报错调整。

import mod.server.core as core
import mod.common.const as const
from mod.common.component import CreateComponent
from mod.server.entityComponentFactory import CreateEntityComponent

SELECTOR_ENTITY_TYPE = "starstack:selector"
SELECTOR_SPAWN = (1015.5, 135.0, 1000.5)
HUB_SPAWN = (1000.5, 135.0, 1000.5)

ZONES = [
    {"id": "survival1", "mode": 0, "keepInv": False, "label": "生存1区"},
    {"id": "survival2", "mode": 0, "keepInv": True,  "label": "生存2区"},
    {"id": "creative1", "mode": 1, "keepInv": True,  "label": "创造1区"},
    {"id": "creative2", "mode": 1, "keepInv": True,  "label": "创造2区"},
]
GAMES = [
    {"id": "bedwars",  "label": "床战"},
    {"id": "skywars",  "label": "空岛"},
    {"id": "pvp",      "label": "PVP"},
    {"id": "survival", "label": "小游戏生存"},
    {"id": "tnt",      "label": "TNT"},
    {"id": "glass",    "label": "玻璃"},
]

ZONE_POINTS = {
    "survival1": (200, 64, 200),
    "survival2": (300, 64, 200),
    "creative1": (400, 64, 200),
    "creative2": (500, 64, 200),
    "bedwars":   (600, 64, 200),
    "skywars":   (700, 64, 200),
    "pvp":       (800, 64, 200),
    "survival":  (900, 64, 200),
    "tnt":       (1000, 64, 200),
    "glass":     (1100, 64, 200),
}


class StarStackSelectorServer(core.ServerSystem):
    """服务端系统：负责在世界加载完成后生成选择器 NPC，并监听右键交互。"""

    def __init__(self):
        super(StarStackSelectorServer, self).__init__()
        self.selectorEntityId = None

    def onStart(self):
        self._ensureSelectorSpawned()

    def _ensureSelectorSpawned(self):
        # 网易版没有 Java 版 Bukkit 那种"查所有实体"的简单 API，这里用
        # GetEngineEntityByName 查一个固定命名实体，查不到就创建。
        entity = serverApi.GetEngineEntityByName(self.selectorEntityId or "", "starstack_selector_npc")
        if entity is not None:
            self.selectorEntityId = entity.GetEntityId()
            return
        createdId = serverApi.CreateEngineEntityByTypeStr(SELECTOR_ENTITY_TYPE, SELECTOR_SPAWN, (0, 0))
        if createdId is not None:
            self.selectorEntityId = createdId
            serverApi.SetName(createdId, "starstack_selector_npc")
            print("[StarStack] 选择器 NPC 已生成于", SELECTOR_SPAWN)

    def onEntityInteract(self, args):
        """玩家右键点击选择器 NPC 时触发（具体事件名以实际 SDK 为准，
        常见为 EventEntityTryPlaceBlock / EventRightClickEntity 等）。"""
        targetId = args.get("targetId")
        if targetId != self.selectorEntityId:
            return
        playerId = args.get("playerId")
        self._openSelectorForm(playerId)

    def _openSelectorForm(self, playerId):
        # 网易版 UI 通常用 WebUI（HTML/JS 页面）实现，这里用简化伪代码示意，
        # 真实项目需要建一个 ui/starstack_selector/*.html + *.js 页面。
        options = [g["label"] for g in GAMES] + [z["label"] for z in ZONES] + ["返回 hub"]
        # 伪代码：真实 API 名可能是 CreateWebUI / SetUiMotion / NotifyClient 等
        self._showChoiceList(playerId, "§6✦ 世界选择器", options,
                              lambda idx: self._handleChoice(playerId, idx))

    def _handleChoice(self, playerId, idx):
        allEntries = GAMES + ZONES + [{"id": "hub", "label": "返回 hub"}]
        if idx is None or idx >= len(allEntries):
            return
        chosen = allEntries[idx]
        point = ZONE_POINTS.get(chosen["id"])
        if point is None:
            point = HUB_SPAWN
        serverApi.SetPos(playerId, point, 0)
        serverApi.NotifyOneMessage(playerId, u"§a已传送到 §b" + chosen["label"], "actionbar")
