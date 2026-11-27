# AllMusicBili 客户端模组

AllMusic 的 B 站伴生客户端模组：客户端从 B 站拉取音频并在本地转成 MP3、缓存 3 天；服务端只用一个改造后的 `biliapi.jar` 下发 `bili://BV...` 并记录每个客户端当前播放进度。它复用 AllMusic 的 HUD、OpenAL 播放器和声音设置界面，不修改 AllMusic 本身。

本目录是整合仓库的 `client/` 部分；服务端 API 插件在 [`../server/`](../server/README.md)，预构建文件见 [GitHub Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest)。

## 它做什么

- 拦截 AllMusic 下发的 `bili://BV...` 播放地址。
- 客户端直接访问 B 站 `view` / `playurl` 接口，取标题、UP 主、封面、时长和 DASH 音频流。
- 用纯 Java（jump3r / LAME）把 AAC 转成 MP3，不需要玩家安装 ffmpeg。
- 缓存到 `.minecraft/allmusic-bili/cache/<BV>.mp3`，元数据和字幕分别存为 `<BV>.json`、`<BV>.subs.json`，默认 3 天过期。
- 由本地回环 HTTP 服务把 MP3 交给 AllMusic 的播放器，AllMusic 继续负责 OpenAL 播放、进度和 seek。
- 用 Mixin 接管 AllMusic 的 `PLAY` / `TIME` / `POS` / `LYRIC` 包：本地播放时不让服务端的全局时间覆盖本地进度，字幕按本地播放位置逐行显示。
- 按 `progressIntervalMs` 把 `bvid/title/artist/cover/positionMs/durationMs/playing/state` 作为 `allmusic_bili:progress` 自定义包发给服务端。
- 在 Minecraft 的“音乐和声音”设置界面底部、Done 按钮左侧加一个 `AllMusic mm:ss / mm:ss` 拖动条，松手时跳转本地播放位置。

服务端**不下载视频、不转码、不提供音频文件**。改造后的 biliapi 同时负责进度通道和 `/allmusicbili` 查询命令，因此不需要额外安装 Paper 插件。

## 目录

```text
client/
  common/            与平台无关的核心（BiliSync、B 站 API、缓存、转码、Mixin、本地 HTTP）
  platform-common/   共用 Minecraft 界面代码（SeekSlider、ScreenHooks、ScreenAccessor）
  stubs/             仅编译用的 AllMusic codec 类
  fabric-1.21.4/     Fabric 1.21.4 客户端模组
  fabric-1.21.11/    Fabric 1.21.11 客户端模组（独立界面实现）
  fabric-26.1/       Fabric 26.1 客户端模组
  fabric-26.2/       Fabric 26.2 客户端模组
  fabric-26.3/       Fabric 26.3 客户端模组
  fabric-1.20.1/     Fabric 1.20.1 客户端模组
  paper-plugin/     旧方案：独立 Paper 进度插件（单 jar 方案下不再需要）
  libs/jump3r-1.0.5.jar
```

服务端 B 站 API 插件在 `../server/`，本地构建产物为 `../server/build/libs/biliapi-3.6.jar`；预构建版本见 [Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest) 中的 `biliapi-3.6.jar`。

## 已构建产物

| 文件 | 用途 |
| --- | --- |
| `fabric-1.21.4/build/libs/allmusic-bili-fabric-1.21.4-1.1.0.jar` | Fabric 1.21.4 客户端 |
| `fabric-1.21.11/build/libs/allmusic-bili-fabric-1.21.11-1.1.0.jar` | Fabric 1.21.11 客户端 |
| `fabric-26.1/build/libs/allmusic-bili-fabric-26.1-1.1.0.jar` | Fabric 26.1 客户端 |
| `fabric-26.2/build/libs/allmusic-bili-fabric-26.2-1.1.0.jar` | Fabric 26.2 客户端 |
| `fabric-26.3/build/libs/allmusic-bili-fabric-26.3-1.1.0.jar` | Fabric 26.3 客户端 |
| `fabric-1.20.1/build/libs/allmusic-bili-fabric-1.20.1-1.1.0.jar` | Fabric 1.20.1 客户端 |
| [Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest) 中的 `biliapi-3.6.jar` | 改造后的 biliapi：客户端播放 + 进度跟踪 |
| `paper-plugin/build/libs/allmusic-bili-paper-1.1.0.jar` | 旧方案，可选；不要和上面的 biliapi 同时安装 |

## 安装

### 客户端

1. 安装对应版本的 Fabric Loader、Fabric API 和 Java：
   - 1.20.1：Fabric Loader 0.19.3+，Java 17+；
   - 1.21.4 / 1.21.11：Fabric Loader 0.19.3+，Java 21+；
   - 26.1 / 26.2：Fabric Loader 0.19.3+，Java 25+；
   - 26.3：Fabric Loader 0.19.5+，Java 25+。
2. 安装 AllMusic 客户端模组（普通版 `allmusic_client` 或 onejar；1.21.4 的 onejar mod id 是 `allmusic`）。
3. 把对应版本的 `allmusic-bili-fabric-*.jar` 放进 `mods/`。每个 jar 的 `minecraft` 依赖已锁定到自己的版本段（`~1.20.1`、`~1.21.4`、`~1.21.11`、`~26.1`、`~26.2`、`~26.3`），装错版本会被 Fabric 直接拒绝，而不是进游戏后崩溃。
4. 启动游戏。首次播放会在聊天栏上方显示下载/转码进度。

> 本模组通过 Mixin 注入 AllMusic 的类，**必须安装 AllMusic** 才能播放 B 站歌曲。1.1.0 起 Mixin 不再带“检测不到 AllMusic 就静默跳过”的前置插件：缺少 AllMusic 时会在启动阶段报错，而不是进游戏后才发现 `bili://` 没有被拦截。

### 服务端（Paper/Spigot）

1. 把 `biliapi-3.6.jar` 放进 `plugins/allmusic/api/`，替换旧的 biliapi。
2. **不要**再安装 `allmusic-bili-paper-1.1.0.jar`：单 jar 已包含进度通道和命令，同时安装会重复注册同一个通道。
3. 启动一次服务器，确认 `plugins/allmusic/api/bili.json` 中 `legacyServerFfmpeg` 为 `false`，`progressTracking` 为 `true`。这是默认值。
4. 在 `plugins/allmusic/config.json` 里把 `defaultApi` 设为 `bili`。
5. 重启服务器。玩家播放 B 站歌曲时，服务端不再生成 MP3，只接收进度。

服务端不需要 ffmpeg；只有把 `legacyServerFfmpeg` 设为 `true` 时才需要旧版依赖。

> **重要**：默认（`legacyServerFfmpeg=false`）服务端下发的播放地址是 `bili://BV...`，只有安装了本模组的客户端才能解析。原版 AllMusic 客户端会把它当成无效 URL，无法播放。如果还有原版客户端，请把 `legacyServerFfmpeg` 设为 `true`，保留服务端转码。

## 命令

命令由 `biliapi-3.6.jar` 动态注册，不需要 Paper 插件：

```text
/allmusicbili                 查看自己的当前进度
/amb                          同上（别名）
/allmusicbili list            列出在线玩家上报的进度（allmusicbili.admin）
/allmusicbili info <player>   查看指定玩家（allmusicbili.admin）
/allmusicbili clear           清空进度缓存（allmusicbili.admin）
/allmusicbili help            帮助
```

`self` 对所有玩家开放；`list/info/clear` 需要 `allmusicbili.admin`（默认 OP），控制台始终有权限。

示例输出：

```text
[BiliAPI] Steve: 【官方 MV】Never Gonna Give You Up - Rick Astley [BV1GJ411x7h7] 0:42/3:33 播放中 (playing) 更新于 1s 前
```

## 客户端配置

首次启动生成 `.minecraft/allmusic-bili/config.json`：

```json
{
  "cacheDays": 3,
  "mp3Bitrate": 192,
  "maxDownloadMb": 80,
  "syncToServer": true,
  "subtitles": true,
  "progressIntervalMs": 1000,
  "bilibiliCookie": "",
  "userAgent": "Mozilla/5.0 ... Chrome/131.0.0.0 Safari/537.36"
}
```

| 字段 | 说明 |
| --- | --- |
| `cacheDays` | 缓存有效期，默认 3 天；最小 1 |
| `mp3Bitrate` | LAME 比特率，64–320 kbps |
| `maxDownloadMb` | 单个音频下载上限 |
| `syncToServer` | 是否按服务端 `TIME` 对齐起始位置，并上报进度 |
| `subtitles` | 是否获取/显示 B 站字幕 |
| `progressIntervalMs` | 进度上报间隔，最小 500 ms |
| `bilibiliCookie` | 可选，B 站登录 Cookie；部分视频/字幕需要 |
| `userAgent` | 请求 B 站时使用的 UA |

缓存文件在 `.minecraft/allmusic-bili/cache/`。每个 MP3 带一个同名 `.json`，里面存 `expiresAt`；启动时和读取时会清理过期项。字幕写入 `<BV>.subs.json`，空数组表示“已确认无字幕”，避免每次重播都请求接口。

## 协议

客户端 -> 服务端，通道 `allmusic_bili:progress`，载荷是**裸 UTF-8 JSON**（没有 VarInt 长度前缀）：

```json
{
  "bvid": "BV1GJ411x7h7",
  "title": "【官方 MV】Never Gonna Give You Up",
  "artist": "Rick Astley",
  "cover": "https://i1.hdslb.com/...jpg",
  "positionMs": 42000,
  "durationMs": 213000,
  "playing": true,
  "state": "playing"
}
```

`state` 取值：`preparing`、`playing`、`idle`、`error`。服务端只做长度/JSON/BV 校验和内存存储，不执行客户端传来的任何指令；同时兼容早期客户端的 VarInt 长度前缀。

## 构建

要求 JDK 26（各模块用 `--release 25` / `21` / `17` 编译）。Fabric 模块用 Loom，首次构建需要能访问 Fabric/Mojang Maven。

```powershell
# 在 client 目录
.\gradlew.bat :fabric-1.21.4:build :fabric-1.21.11:build :fabric-26.1:build :fabric-26.2:build :fabric-26.3:build :fabric-1.20.1:build :paper-plugin:build

# 服务端 API
cd ..\server
.\gradlew.bat build
```

如果使用本机已有的 Gradle 缓存，可设置 `GRADLE_USER_HOME`。Loom 默认会下载依赖源码；CI 或离线构建可设置 `-Dfabric.loom.ci=true` 跳过 sources 下载。

26.x 的 Minecraft jar 已经是未混淆的 Mojang 名称，Loom 找不到 official mappings。因此 `fabric-26.1`、`fabric-26.2`、`fabric-26.3` 各自带一个空的 `empty.tiny`，通过 `loom.layered { mappings(file("empty.tiny")) }` 做身份映射；这不是遗漏，删掉会构建失败。

26.x 的 Fabric API 把 `PayloadTypeRegistry.playC2S()` 改名为 `serverboundPlay()`，`LocalPlayer.displayClientMessage` 改为 `sendOverlayMessage`；26.2 起 `Minecraft.screen` 字段改为 `Minecraft.gui.screen()`。各模块已按版本分别处理。

## 已验证

- `:fabric-1.21.4:build`、`:fabric-1.21.11:build`、`:fabric-26.1:build`、`:fabric-26.2:build`、`:fabric-26.3:build`、`:fabric-1.20.1:build`、`:paper-plugin:build` 均通过。
- `biliapi-3.6.jar` 构建通过；配置迁移、裸 JSON/VarInt 解码、大小写不敏感查询已用 harness 验证。
- 用 `BiliCli` 对 `BV1GJ411x7h7` 做过端到端验证：取到标题、cid、时长、封面，下载 5.4 MB DASH 音频，解出 9952 个 AAC 样本（48 kHz 双声道），转出 5.1 MB MP3。
- 六个 Fabric jar 内均已确认包含 `fabric.mod.json`、Mixin 配置、全部 `com/allmusicbili/*` 类和 `de/sciss/jump3r/*`；1.21.11 的 Mixin 级别为 JAVA_21，26.x 为 JAVA_25。
- biliapi jar 已通过 `javap` 确认包含 `legacyServerFfmpeg` 分支和 `ProgressBridge`。

未做真实 Paper 服务端运行测试：Paper 1.20.1 build 68 下载已 410，且本地没有 AllMusic 服务端 jar。

## 已知限制

- **只提供 Fabric 客户端**。NeoForge/Forge 版本未包含：本机构建时 `maven.neoforged.net` 持续超时；代码主体已平台无关，补一个模块即可。
- **26.x 是逐版本适配**。已构建并校验 26.1 / 26.2 / 26.3；26.4 及更高版本若 Mojang/Fabric 再改 API，需要新增模块，不能直接混用 26.3 的 jar。
- **1.21.11 与 26.x 未做游戏内实测**。编译、打包和 metadata 已校验，但本机没有对应客户端实例，实际播放/滑条/进度上报仍需进游戏验证。
- **必须装 AllMusic**。AllMusic 的 onejar 1.21.4 mod id 是 `allmusic`，普通版是 `allmusic_client`，所以本模组把两者都放在 `suggests` 里，没有硬依赖任何一个 id；但运行时仍需要其中一个。
- **必须装 AllMusicBili 客户端**。服务端只下发 `bili://`，原版 AllMusic 无法播放。
- **服务端全局时间**：AllMusic 的 `TIME` 是全局的，本模组在开始播放时用它对齐一次；多个客户端各自拖动进度不会改变服务端时钟，这是 AllMusic 的既有设计。
- **B 站限制**：部分视频需要登录 Cookie、地区限制或大会员；接口也可能限流。字幕只有视频本身带字幕时才有。
- **缓存清理**：过期文件在启动和读取时清理，不会后台定时扫描；长期不启动游戏时文件会留在磁盘上。
- **不代理视频**：只下载 DASH 音频轨，不下载视频画面；`maxDownloadMb` 默认 80 MB，足够绝大多数音频。

## 许可证

本项目以 **GPL-3.0** 发布，见 [LICENSE](LICENSE)。原因：`com.allmusicbili.aac` 包复用自 AllMusic（GPL-3.0），MP3 编码使用 jump3r（LGPL/LAME）。改造后的 biliapi 仍沿用其原项目的 MIT 许可证。

## 相关

- [AllMusic](https://github.com/Coloryr/AllMusic)
- [AllMusic BiliAPI](https://github.com/Coloryr/AllMusic-BiliAPI)
