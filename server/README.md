# AllMusic BiliAPI（服务端）

为 AllMusic 提供 B 站搜索、点歌和**客户端侧播放**支持。本分支（3.6）把服务端进度跟踪也合并进同一个 `biliapi.jar`：只放这一个 API jar，就能完成 B 站歌曲下发和每客户端进度记录，不再需要额外的 Paper 插件。

## 工作方式

- 服务端仍通过 B 站 `view` 接口获取标题、UP 主、封面、cid 和时长。
- `getPlayUrl` 默认不再下载音频、不调用 ffmpeg，而是返回 `bili://BV...`。
- 客户端安装配套的 AllMusicBili 伴生模组后，由客户端下载 DASH 音频、用纯 Java 转成 MP3、缓存 3 天，再交给 AllMusic 的播放器。
- 同一个 jar 通过运行时反射拿到 AllMusic 插件实例，注册 `allmusic_bili:progress` 通道和 `/allmusicbili` 命令，按玩家记录当前播放的 BV、标题、封面、进度和播放状态。
- 服务端**不下载视频、不转码、不提供音频文件**。

因此玩家必须同时安装 AllMusic 和 AllMusicBili 客户端模组。原版 AllMusic 客户端无法解析 `bili://`，不能播放。

## 要求

- Java 21
- AllMusic 服务端（Paper/Spigot；Fabric 服务端没有 Bukkit，进度跟踪会自动跳过，只保留搜索和下发）
- 客户端：AllMusic + AllMusicBili（Fabric 1.20.1 / 1.21.4 / 1.21.11 / 26.1 / 26.2 / 26.3；见 [客户端说明](../client/README.md)）
- 只有把 `legacyServerFfmpeg` 设为 `true` 的旧模式才需要 ffmpeg 和 HTTP 文件服务

## 构建

项目包含编译用的 AllMusic API：`libs/server-4.2.0-all.jar`；Adventure API 也放在 `libs/` 下。

```bash
./gradlew build
```

Windows 使用 `gradlew.bat build`。产物：

```text
build/libs/biliapi-3.6.jar
```

## 安装

1. 把 `biliapi-3.6.jar` 放进：

   ```text
   <server>/plugins/allmusic/api/
   ```

   替换旧的 biliapi。**不要**再同时安装 `allmusic-bili-paper` 插件：两者会重复注册同一个自定义通道，导致后注册的一方启动失败。

2. 启动一次服务器，生成 `plugins/allmusic/api/bili.json`。默认已经是客户端侧播放，不需要设置 `serveUrl`。
3. 在 `plugins/allmusic/config.json` 中把默认音乐源设为：

   ```json
   {
     "defaultApi": "bili"
   }
   ```

4. 执行 `/music reload` 或重启服务器。日志出现：

   ```text
   [BiliAPI] B站API已加载（客户端侧播放，服务端不下载/转码）
   [BiliAPI] 进度跟踪已启用：通道 allmusic_bili:progress，命令 /allmusicbili
   ```

即表示单 jar 已生效。

## 配置

默认配置：

```json
{
  "cacheDir": "music_cache",
  "serveUrl": "http://localhost:8090/",
  "cleanupInterval": 60,
  "ffmpegPath": "ffmpeg",
  "maxAudioLength": 45,
  "maxCacheSize": 512,
  "quality": 4,
  "legacyServerFfmpeg": false,
  "progressTracking": true,
  "advanced": {
    "configVersion": 7,
    "debug": false,
    "http": {
      "enabled": true,
      "port": 8090,
      "listenAddresses": ["0.0.0.0"]
    },
    "preserveMinutes": 5,
    "streamMode": "dash",
    "transcodeMinTimeoutSeconds": 60,
    "transcodeDurationMultiplier": 0.75,
    "maxRetry": 3,
    "retryDelay": 1500,
    "userAgent": "Mozilla/5.0 ..."
  }
}
```

### 客户端侧模式（默认）

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `legacyServerFfmpeg` | `false` | `false`（默认）：客户端侧播放，`getPlayUrl` 直接返回 `bili://BV...`，服务端不下载/转码，也不启动 HTTP 文件服务；`true`：旧的服务端 ffmpeg 模式。 |
| `progressTracking` | `true` | 注册 `allmusic_bili:progress` 通道和 `/allmusicbili` 命令。 |
| `cacheDir` | `music_cache` | 仅旧模式使用；客户端侧模式仍会尝试创建，但不需要缓存音频。 |
| `maxAudioLength` | `45` | 服务端仍用它限制可点播的视频时长（分钟，`0` 为不限）。 |
| `advanced.configVersion` | `7` | 配置结构版本，由插件维护，不要手改。 |

### 旧的服务端转码模式

把 `legacyServerFfmpeg` 设为 `true` 即回到原行为：服务端下载 DASH/MP4、调用 ffmpeg 转 MP3、启动内置 HTTP 服务，并下发 `serveUrl` 地址。此时需要：

- 可执行的 `ffmpegPath`
- 客户端可访问的 `serveUrl`（以 `/` 结尾）
- 可选的内置 HTTP 服务 `advanced.http`

详细字段和旧模式说明见 [配置说明](docs/config.md)。

## 命令

```text
/allmusicbili                 查看自己的当前播放进度
/amb                          同上（别名）
/allmusicbili list            列出在线玩家的进度（allmusicbili.admin）
/allmusicbili info <玩家>     查看指定玩家（allmusicbili.admin）
/allmusicbili clear           清空进度缓存（allmusicbili.admin）
/allmusicbili help            帮助
```

`self` 对所有玩家开放，不需要权限；`list/info/clear` 需要 `allmusicbili.admin`（默认 OP）。控制台始终有权限。

## 进度协议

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

服务端会校验通道、载荷长度（1–32767 字节）和 BV 号格式，只做内存存储，不执行客户端传来的任何指令。为兼容早期使用 `FriendlyByteBuf.writeUtf` 的客户端，解析时也接受 VarInt 长度前缀。

## 已知限制

- 必须使用 AllMusicBili 客户端；原版 AllMusic 客户端拿到 `bili://` 无法播放。
- 进度保存在内存里，服务器重启后清空；玩家退出后记录会保留到 `/allmusicbili clear`，`list` 只显示在线玩家。
- 非 Bukkit 服务端（Fabric 等）没有 Bukkit 插件实例，进度跟踪会自动跳过，不报错。
- B 站接口可能限流、需要 Cookie 或受地区/大会员限制；字幕只有视频本身带字幕时才有。
- 不支持歌词和歌单。

## 相关项目

- [AllMusic](https://github.com/Coloryr/AllMusic)
- [netapi](https://github.com/Coloryr/netapi)
- [AllMusicBili 客户端模组](../client/README.md)（与本 API 配套）

## 许可证

MIT（沿用原 biliapi 项目）。
