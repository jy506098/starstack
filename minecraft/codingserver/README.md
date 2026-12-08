# StarStack Coding Server — 可被 Python / Java 控制的 MC 核心

这个目录里是一个独立的"核心（core）"服务：它常驻运行，暴露一个 TCP 命令接口，
任何语言（Python / Java / 任何能发 TCP 的东西）都能连上来指挥它。

核心做的事：把收到的指令翻译成 Minecraft 服务端的控制命令，通过 **RCON** 发到
正在运行的 Paper 服务器（`mc/playserver`），并把执行结果返回给调用方。

```
  Python / Java / 脚本
          │  TCP 文本协议（每行一条指令）
          ▼
  CodingCore  (Java, JDK 17+, 零第三方依赖)
          │  RCON 协议
          ▼
  Paper 26.3 服务器 (mc/playserver, 25575)
```

## 快速开始

```bash
# 1. 编译核心（需要 JDK 17+）
cd mc/codingserver
javac -d out core/CodingCore.java core/RconClient.java core/Config.java

# 2. 启动（默认监听 127.0.0.1:25580）
java -cp out CodingCore

# 3. 用 Python 控制
python clients/python_client.py "status"
python clients/python_client.py "mc op jy_jy"
python clients/python_client.py "give jy_jy minecraft:diamond 64"

# 4. 或用 Java 控制
java -cp out:clients clients/Client.java "status"
```

## 指令集

| 指令 | 说明 |
|---|---|
| `status` | 核心状态：开关状态、MC 服务器是否在线、已执行指令数 |
| `open` / `close` | 水龙头开 / 关（关闭时拒绝所有 MC 指令，只保留 status/help） |
| `help` | 指令列表 |
| `mc <任意 MC 控制台指令>` | 原样转发给 MC 服务器（如 `mc op jy_jy`、`mc say hi`） |
| `give <玩家> <物品> [数量]` | 快捷方式，等价 `mc give ...` |
| `tp <玩家> <x> <y> <z>` | 快捷传送 |
| `cmd <玩家> <指令...>` | 让玩家执行一条游戏内指令 |

## 协议

一行一条指令，UTF-8 文本；服务端逐行返回 `OK: ...` / `ERR: ...` / `数据行`。
每条指令以 `\n` 结束。

```
-> status
<- OK: open=true mc=online commands=12
-> mc op jy_jy
<- OK: Made jy_jy a server operator
-> close
<- OK: faucet closed
-> mc op jy_jy
<- ERR: faucet is closed
```

## 配置

`mc/codingserver/core/config.properties`（可选，默认值即可用）：

```properties
core.port=25580
core.bind=127.0.0.1
rcon.host=127.0.0.1
rcon.port=25575
rcon.password=starstack
```

## 安全

核心默认只监听 127.0.0.1，外部访问不了。
若要放开，把 `core.bind` 改成 `0.0.0.0` 并务必设置 `core.token`
（客户端需带 `token=xxx` 前缀，见 `Config.requireToken`）。
