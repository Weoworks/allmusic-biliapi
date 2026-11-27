# AllMusicBili 整合仓库

把 AllMusic 的 B 站服务端 API 插件和 Fabric 客户端模组放在同一个仓库里：

- `server/`：改造后的 `biliapi`（3.5）。服务端只负责解析 B 站元数据、下发 `bili://BV...`，并记录每个客户端的播放进度；不下载音频、不转码、不需要 ffmpeg。
- `client/`：AllMusicBili 客户端模组。客户端下载 DASH 音频、用纯 Java（jump3r/LAME）转 MP3、缓存 3 天，并复用 AllMusic 的播放器和 HUD。
- [GitHub Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest)：预构建 jar 与 `SHA256SUMS.txt`（不提交进仓库）。

## 目录

```text
server/              biliapi 3.5 服务端 API 插件（Gradle 工程）
  src/                bili 包：API、配置、进度通道/命令
  libs/               编译用 AllMusic API、Adventure API
client/              Fabric 客户端模组（Gradle 工程）
  common/             与平台无关的 B 站下载、缓存、转码、Mixin
  platform-common/    共用界面代码
  fabric-1.20.1/      Fabric 1.20.1
  fabric-1.21.4/      Fabric 1.21.4
  fabric-1.21.11/     Fabric 1.21.11
  fabric-26.1/        Fabric 26.1
  fabric-26.2/        Fabric 26.2
  fabric-26.3/        Fabric 26.3
  paper-plugin/       旧方案，单 jar 模式下不要安装
```

## 快速安装

### 服务端

1. 安装 AllMusic 服务端插件（Paper/Spigot）和 Java 21。
2. 从 [Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest) 下载 `biliapi-3.5.jar`，放到：

   ```text
   <server>/plugins/allmusic/api/
   ```

3. 启动一次服务器，在 `plugins/allmusic/config.json` 里设置：

   ```json
   {"defaultApi": "bili"}
   ```

4. 重启或执行 `/music reload`。日志出现 `B站API已加载（客户端侧播放...）` 和 `进度跟踪已启用` 即生效。

不要同时安装 `client/paper-plugin` 构建出的旧 Paper 插件：两者会重复注册 `allmusic_bili:progress` 通道。

### 客户端

1. 安装 AllMusic 客户端模组（普通版或 onejar）。
2. 从 [Releases](https://github.com/Weoworks/allmusic-biliapi/releases/latest) 按游戏版本下载对应 jar，放进 `mods/`：

| 游戏版本 | Fabric Loader | Java | 客户端 jar |
| --- | --- | --- | --- |
| 1.20.1 | 0.19.3+ | 17+ | `allmusic-bili-fabric-1.20.1-1.0.0.jar` |
| 1.21.4 | 0.19.3+ | 21+ | `allmusic-bili-fabric-1.21.4-1.0.0.jar` |
| 1.21.11 | 0.19.3+ | 21+ | `allmusic-bili-fabric-1.21.11-1.0.0.jar` |
| 26.1 | 0.19.3+ | 25+ | `allmusic-bili-fabric-26.1-1.0.0.jar` |
| 26.2 | 0.19.3+ | 25+ | `allmusic-bili-fabric-26.2-1.0.0.jar` |
| 26.3 | 0.19.5+ | 25+ | `allmusic-bili-fabric-26.3-1.0.0.jar` |

每个 jar 的 `minecraft` 依赖已锁定到自己的版本段（`~1.20.1`、`~1.21.4`、`~1.21.11`、`~26.1`、`~26.2`、`~26.3`），装错版本会被 Fabric 拒绝加载。26.4 及更高版本尚未适配。

## 重要兼容性

`clientSidePlayback=true` 时，服务端下发的是 `bili://BV...`，只有安装了 AllMusicBili 客户端的玩家才能播放。原版 AllMusic 客户端无法解析这个地址。

如果服务器还有未安装本模组的玩家，请把 `server` 的 `bili.json` 中 `clientSidePlayback` 改为 `false`，退回到服务端下载 + ffmpeg 转码的旧模式。

## 构建

### 服务端

```powershell
cd server
.\gradlew.bat build
```

产物：`server/build/libs/biliapi-3.5.jar`。

### 客户端

```powershell
cd client
.\gradlew.bat :fabric-1.20.1:build :fabric-1.21.4:build :fabric-1.21.11:build :fabric-26.1:build :fabric-26.2:build :fabric-26.3:build
```

要求 JDK 26（各模块用 `--release 25` / `21` / `17` 编译）。26.x 没有 official mappings，三个模块各自带空 `empty.tiny` 做身份映射；Loom 下载依赖源码较慢时可加 `-Dfabric.loom.ci=true`。

## 文档

- [服务端 API 说明](server/README.md)
- [服务端配置字段](server/docs/config.md)
- [客户端说明](client/README.md)
- [预构建产物与校验和](https://github.com/Weoworks/allmusic-biliapi/releases/latest)

## 许可证

- 服务端 `server/`：MIT（沿用原 biliapi 项目）。
- 客户端 `client/`：GPL-3.0。
