# 配置说明

配置文件：`plugins/allmusic/api/bili.json`。修改后执行 `/music reload` 或重启服务器。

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
    "userAgent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
  }
}
```

这是插件生成的默认配置。默认启用客户端侧播放：服务端只返回 `bili://BV...`，不下载音频、不调用 ffmpeg、不启动 HTTP 文件服务。客户端必须安装 AllMusicBili 模组。

## 基本配置

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `legacyServerFfmpeg` | `false` | `false`（默认）：`getPlayUrl` 返回 `bili://BV...`，服务端不下载/转码；`true`：回到服务端下载、ffmpeg 转码、HTTP 分发的旧模式。 |
| `progressTracking` | `true` | 是否注册 `allmusic_bili:progress` 通道和 `/allmusicbili` 命令。非 Bukkit 服务端会自动跳过。 |
| `cacheDir` | `music_cache` | MP3 缓存目录，可使用绝对路径。只在 `legacyServerFfmpeg=true` 时用于服务端缓存；客户端侧模式仍会尝试创建，但不保存音频。 |
| `serveUrl` | `http://localhost:8090/` | 旧模式的音频根地址，必须以 `/` 结尾。客户端侧模式忽略。 |
| `ffmpegPath` | `ffmpeg` | 旧模式的 ffmpeg 可执行文件或绝对路径。客户端侧模式忽略。 |
| `maxAudioLength` | `45` | 单曲时长上限，单位分钟；`0` 表示不限。客户端侧模式仍由服务端用它限制点播。 |
| `maxCacheSize` | `512` | 旧模式缓存上限，单位 MB；`0` 表示不限。 |
| `quality` | `4` | 旧模式 ffmpeg MP3 质量参数，范围 `0–9`；数值越小音质越高。 |
| `cleanupInterval` | `60` | 旧模式缓存清理间隔，单位分钟，必须大于 `0`。 |

## `advanced` 配置

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `advanced.configVersion` | `7` | 配置结构版本，由插件维护，不要手动修改。缺失或不匹配时会补齐缺少项，并保留已有值。 |
| `advanced.debug` | `false` | 是否输出详细调试日志。 |
| `advanced.http.enabled` | `true` | 旧模式是否启动内置 HTTP 文件服务。客户端侧模式不启动。 |
| `advanced.http.port` | `8090` | 内置 HTTP 服务端口，范围 `1–65535`；无效值回退为 `8090`。 |
| `advanced.http.listenAddresses` | `["0.0.0.0"]` | HTTP 服务监听地址列表。所有地址共用 `advanced.http.port`。 |
| `advanced.preserveMinutes` | `5` | 清理时保留最近修改的 MP3 文件时间，单位分钟。 |
| `advanced.streamMode` | `dash` | 旧模式下载方式：`dash` 下载 DASH 音频轨；`mp4` 使用混合 MP4。无效值回退为 `dash`。 |
| `advanced.transcodeMinTimeoutSeconds` | `60` | 旧模式转码超时公式中的固定秒数，必须大于 `0`。 |
| `advanced.transcodeDurationMultiplier` | `0.75` | 旧模式超时公式中的视频时长倍数，必须为有限正数。 |
| `advanced.maxRetry` | `3` | B 站搜索最大尝试次数，必须大于 `0`。 |
| `advanced.retryDelay` | `1500` | 搜索重试间隔，单位毫秒，必须大于 `0`。 |
| `advanced.userAgent` | Chrome UA | 请求 B 站时使用的 User-Agent。 |

## 客户端侧模式

默认 `legacyServerFfmpeg=false`：

- `getMusic` 仍请求 B 站接口取标题、UP 主、封面、cid、时长；
- `getPlayUrl` 在通过 `checkId` 后直接返回 `bili://BV...`；
- 不检查 ffmpeg、不访问 `serveUrl`、不启动 `advanced.http`；
- 服务端只保留搜索、歌曲信息和进度跟踪；
- 客户端 AllMusicBili 负责下载 DASH 音频、纯 Java 转 MP3、3 天缓存和本地播放。

如果还有未安装 AllMusicBili 的原版客户端，请把 `legacyServerFfmpeg` 设为 `true`，否则它们无法播放。

## 进度跟踪

`progressTracking=true` 时，biliapi 会：

1. 通过反射找到名为 `allmusic` 的 Bukkit 插件实例；
2. 注册 `allmusic_bili:progress` 的 incoming/outgoing 通道；
3. 动态注册 `/allmusicbili`（别名 `/amb`）命令；
4. 把客户端上报的 BV、标题、封面、位置、时长和播放状态保存在内存。

命令：

```text
/allmusicbili                 查看自己
/allmusicbili list            在线玩家列表（allmusicbili.admin）
/allmusicbili info <玩家>     指定玩家（allmusicbili.admin）
/allmusicbili clear           清空（allmusicbili.admin）
```

客户端载荷为裸 UTF-8 JSON，服务端兼容旧的 VarInt 长度前缀。通道名必须完全一致：`allmusic_bili:progress`。

## 旧模式（服务端转码）

`legacyServerFfmpeg=true` 时恢复原有流程：

```text
B 站 DASH/MP4 -> 服务端下载 -> ffmpeg 转 MP3 -> cacheDir -> 内置 HTTP -> serveUrl/BV.mp3
```

此时：

- `serveUrl` 必须是客户端可访问的根地址并以 `/` 结尾；
- `ffmpegPath` 必须可执行；
- `advanced.http.enabled=true` 时由插件提供 MP3，否则需自行把 `cacheDir` 发布到 `serveUrl`；
- 转码超时为 `transcodeMinTimeoutSeconds + 视频时长秒数 × transcodeDurationMultiplier`。

## HTTP 服务（仅旧模式）

音频 URL 格式为 `http://主机:端口/BVxxxx.mp3`。默认由插件内置 HTTP 服务提供缓存文件，可将 Cloudflare Tunnel 等外部隧道转发到插件监听端口。若 `advanced.http.enabled` 设为 `false`，插件不会监听端口；需自行将 `cacheDir` 中生成的 MP3 发布到 `serveUrl` 对应地址。插件自身不提供 HTTPS、反向代理或目录浏览。

仅支持根路径 MP3：

- 非 MP3 或带额外路径的请求：`403`
- 不存在的 MP3：`404`
- 不支持的 HTTP 方法：`405`（允许 `GET`、`HEAD`）

## 常见问题

- **API 未启用**：客户端侧模式检查日志是否出现“客户端侧播放”；旧模式检查 `serveUrl`、ffmpeg、缓存目录权限和端口占用。
- **客户端无法播放**：确认客户端安装了 AllMusicBili；`legacyServerFfmpeg=false` 时原版客户端不能解析 `bili://`。
- **没有 /allmusicbili**：确认服务端是 Paper/Spigot、AllMusic 插件已启用，且日志没有“未启用 Bukkit 进度跟踪”。
- **进度不更新**：确认客户端版本支持裸 UTF-8 进度包；服务端也兼容旧的 VarInt 前缀。
- **通道冲突**：不要同时安装旧的 `allmusic-bili-paper` 插件和本 biliapi。
- **搜索失败**：检查服务端到 B 站的网络；可开启 `advanced.debug` 查看请求日志。
- **Windows 路径**：建议使用正斜杠，例如 `D:/Minecraft/music_cache`、`C:/ffmpeg/bin/ffmpeg.exe`。
