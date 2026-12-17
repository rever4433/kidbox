<div align="center">
  <img src="docs/assets/kidbox-logo.png" alt="KidBox Logo" width="180" />
  <h1>KidBox</h1>
  <p><strong>专为 12 岁以下儿童打造的纯净 Android TV &amp; 手机平板影视播放器</strong></p>
  <p>
    Android 7.0 – 15 (API 24–35) · 本地 / U 盘 · 局域网 SMB2/3 · 4K HDR · 可选 B 站家庭管理服务端 · 零广告
  </p>
</div>

---

**KidBox（童趣电视）** 是一款开源、克制、零广告的儿童视频播放与家庭管理应用。它支持直接读取 **本机存储 / U 盘** 与 **局域网 SMB (SMB2/3)** 视频资源，也可按需搭配轻量自托管 **KidBox 家庭服务端** 为孩子精选 B 站内容并远程管控观看时长。

> **开发初衷**：如今的智能电视推荐流与视频平台自动连播充斥着大量 AI 批量生成的低质短视频，持续消耗孩子的专注力与审美。KidBox 选择做减法——**完全不依赖互联网推荐算法**，只呈现家长允许范围内的好动画与纪录片，把客厅大屏的选择权与时长边界交还给家长。

---

## 近期更新 (What's New)

- **全新品牌视觉与项目官网 (`docs/`)**：启用全新 KidBox 品牌 Logo 与适配 Android 自适应规范（Adaptive Icon + 圆形/圆角图标）的 APK 启动图标，并新增项目介绍主页（`docs/index.html`）。
- **B 站片源与家庭服务端管理系统（`server/`，来自 `bilibili_tv_management_system` 分支）**：
  - **Web 家长管理台**：基于 Python FastAPI + SQLite，支持 Docker 一键部署，默认监听 `8099` 端口（支持 `KIDBOX_ADMIN_TOKEN` 管理口令保护）。
  - **B 站精选片库推送**：支持 B 站扫码登录、按 BV 号预览导入多 P 视频、收藏夹预览与订阅同步、自定义分类排序，以及面向全部或指定 TV 设备定向推送。
  - **多设备远程守护**：支持 TV 设备注册与在线心跳监测（实时查看当前播放节目与集数）、跨设备汇总观看记录与近 7–14 天统计，并可远程调整每台 TV 的每日时长与单次连播集数上限。
- **TV & 手机/平板同源双态适配**：
  - 自动识别 Android TV 与手机/平板设备形态；手机/平板支持竖屏单/双列信息流、Edge-to-Edge 全面屏适配、预测性返回（Predictive Back）、Material You 动态取色及应用内 WebView 家长管理后台。
- **后台播放、画中画与定时同步**：
  - 集成 Media3 `MediaSessionService` 前台播放服务与画中画（PiP）模式。
  - 接入 WorkManager 定时后台任务（联网状态下每 15 分钟自动同步服务端片库与限额配置），并新增桌面长按快捷方式（`继续观看`、`同步片库`、`应用设置`）。

---

## 界面预览

### 首页海报墙（TMDB 中文刮削）
![首页海报墙](docs/screenshots/home-tmdb.jpg)

### 离线卡通封面（无网络 / 纯本地）
![离线卡通封面](docs/screenshots/home-offline.jpg)

---

## 核心特性

### 1. 纯净体验与双端自适应
- **离线优先、零广告**：除可选的 TMDB 刮削、在线字幕匹配与家庭服务端同步外，可完全断网使用；无开屏广告、无算法推荐流。
- **TV 极简大海报墙**：首页直达「继续观看」与「全部节目」5 列大海报墙，固定边框焦点零抖动、顺滑遥控器滚屏。
- **手机/平板友好适配**：家长可在手机端以单列或双列信息流浏览片库，支持画中画播放与内置家长管理 Web 入口。

### 2. 高性能本地与局域网流式播放
- **Media3 1.8.0 + 自定义 `smbj` 引擎**：采用 64 KB 首块快速探测 + `6 × 1 MB` 后台异步预读队列 + 同文件句柄复用，无需部署 Jellyfin / Emby 即可流畅直连播放 4K HDR 蓝光原盘与大体积 MP4 / MKV。
- **分辨率与 HDR 状态提示**：起播时右上角低调展示分辨率及 `HDR10 / HLG / Dolby Vision / SDR`，5 秒自动隐藏。
- **后台增量同步**：默认开启启动自动后台扫描，新放入本地或 SMB 的影片打开 App 自动增量入库，保留已有海报与播放进度。

### 3. 智能整理、海报刮削与在线字幕
- **离线目录约定**：子文件夹自动识别剧集并按集数自然排序，散落电影自动清洗片名独立展示；支持本地 `poster.jpg` / `cover.png` 与自动截帧封面。
- **TMDB 中文刮削**：支持 TMDB **JWT Bearer Token** 与 v3 API Key（直连 `api.tmdb.org`），自动补全中文片名、简介与高清海报。
- **一键在线匹配字幕**：播放页按遥控器上下键即可在线匹配中文 / 双语字幕，自动兼容 `UTF-8 / UTF-16 / GB18030` 编码防乱码，并按集持久化。

### 4. 儿童防沉迷与家长守护
- **观看限额管理**：支持设置每日观看时长上限（15–90 分钟或不限）、单次连播集数上限（1–5 集或不限）及自动连播下一集开关。
- **温柔休息锁屏**：到点自动暂停并展示护眼休息锁屏，家长可通过算术题或自定义 PIN 码解锁延长 15 分钟。
- **可选家庭服务端联动**：搭配自托管 `server/` 即可在手机或电脑浏览器端统一为多台电视分配 B 站片单、查看观影记录并远程下发时长限制。

---

## 快速安装与配置

### 方式一：AI Agent 自动安装与配置（推荐）

如果你正在使用 **Antigravity / Claude Code / Codex / Cursor / Gemini CLI** 等 AI Agent，且电视已开启「ADB 网络调试」，直接把下面这段话发给你的 Agent 即可自动完成下载、安装、连接局域网 SMB 与配置写入：

```text
请帮我把 https://github.com/rever4433/kidbox 的最新 Release APK 下载下来，通过 adb 自动发现并安装到我局域网的电视上，然后帮我搜索局域网内可用的 SMB 视频共享目录并配置进电视 App 里。
```

<details>
<summary>供 AI Agent 参考的自动化命令（ADB 发现、安装与免遥控器配置）</summary>

1. **下载最新 Release APK 并安装到局域网电视**：
   ```bash
   # 发现局域网开启 ADB 调试的电视（或直接使用已知电视 IP）
   adb mdns services
   adb connect <电视IP>:5555

   # 下载最新 Release APK 并安装
   curl -L -o kidbox.apk https://github.com/rever4433/kidbox/releases/latest/download/kidbox-v1.0.0.apk
   adb -s <电视IP>:5555 install -r kidbox.apk
   ```

2. **通过 ADB Intent 免遥控器直接添加 SMB 视频源并触发扫描**：
   ```bash
   # 访客免密 SMB 共享（如需账号密码可追加 --es smb_user <用户> --es smb_pass <密码> --es smb_path <子目录>）
   adb -s <电视IP>:5555 shell am start -n com.tvkids.app/.MainActivity \
     --es smb_host <SMB主机IP> \
     --es smb_share <共享名> \
     --es smb_name <显示名称> \
     --ei smb_port 445
   ```

3. **通过 ADB Intent 免遥控器写入 TMDB 密钥并自动刮削海报**（可选）：
   ```bash
   adb -s <电视IP>:5555 shell am start -n com.tvkids.app/.MainActivity \
     --es tmdb_key "<TMDB_BEARER_TOKEN_OR_V3_API_KEY>"
   ```

4. **通过 ADB Intent 绑定 KidBox 家庭服务端**（可选，需服务端已部署）：
   ```bash
   adb -s <电视IP>:5555 shell am start -n com.tvkids.app/.MainActivity \
     --es server_url "http://<服务端IP>:8099" \
     --es device_name "客厅电视"
   ```

</details>

### 方式二：手动下载 APK 安装

直接前往 [Releases 页面](https://github.com/rever4433/kidbox/releases/latest) 下载最新的 `kidbox-v*.apk`，通过 U 盘或 ADB 安装到 Android TV / 电视盒子 / Android 手机平板即可。

### 方式三：从源码编译

```bash
# 编译 Release APK（已配置 debug 签名方便本地安装）
./gradlew assembleRelease

# 通过 ADB 安装到 Android TV / 电视盒子
adb connect <电视IP>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

### 方式四：部署 KidBox 家庭服务端（可选，支持 B 站片源与远程管理）

如需使用 B 站片源管理与多设备时长远程管控，可在 NAS 或局域网主机部署 `server/` 服务（待 `bilibili_tv_management_system` 合入后可用）：

```bash
# 使用 Docker Compose 一键启动（默认监听 8099 端口，数据持久化在 ./data）
cd server
docker compose up -d --build

# 或使用 Python 虚拟环境直接运行
./run.sh
```

启动后在浏览器访问 `http://<主机IP>:8099` 即可打开「KidBox 家长管理后台」，也可在手机端 KidBox 设置中填写服务端地址直接进入管理页面。
