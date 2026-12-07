# KidBox

专为 **12 岁以下儿童** 设计的开源 Android TV 影视播放应用，支持直接读取 **本机存储 / U 盘** 与 **局域网 SMB (SMB2/3)** 视频资源，零广告、无需部署后台服务端。开发的初衷是目前电视的视频推荐、B站的自动播放等充斥着大量AI生成的低质短视频，影响儿童的专注力和审美。因此开发了一个完全不依赖互联网的视频聚合App，完全让孩子看家长允许范围内的视频。

## 界面预览

### 首页海报墙
![首页海报墙](docs/screenshots/home-tmdb.jpg)

### 离线卡通封面
![离线卡通封面](docs/screenshots/home-offline.jpg)

## 核心特性

- **纯净播放**： 除了TMDB刮削和在线字幕匹配之外可以完全离线。
- **极简大海报首页**：首页直接展示「继续观看」与「全部节目」5 列大海报墙，固定边框焦点零抖动、顺滑遥控滚屏。
- **本地 & SMB2/3 高性能流式播放**：基于 **AndroidX Media3 1.8.0 (ExoPlayer)** + `smbj` 自定义异步预读 `DataSource`（64 KB 首块快速探测 + 6 × 1 MB 后台预读队列 + 同文件句柄复用），流畅直连播放 4K HDR 蓝光原盘与大体积 MP4/MKV。
- **离线目录约定 + TMDB 中文刮削**：
  - 离线模式：子文件夹自动识别剧集并按集数自然排序，散落电影自动清洗片名并独立展示；支持本地 `poster.jpg` / `cover.png` 与自动截帧。
  - 在线刮削：支持 TMDB **JWT Bearer Token** 与 v3 API Key（使用 `api.tmdb.org` 直连），自动补全中文片名、简介与高清海报。
- **在线匹配字幕**：播放页按上下键一键在线匹配中文 / 双语字幕，自动处理 `UTF-8 / UTF-16 / GB18030` 编码防乱码，并按集持久化。
- **分辨率与 HDR 状态提示**：起播时右上角低调展示分辨率及 `HDR10 / HLG / Dolby Vision / SDR`，5 秒自动隐藏。
- **启动自动后台扫描**：默认开启（可在设置中关闭），新放入 SMB 的影片打开 App 自动增量同步，保留已有海报与播放进度。
- **儿童防沉迷与护眼**：支持设置每日观看时长上限、单次连播集数上限、自动连播下一集；到点暂停并展示休息锁屏，家长可通过算术题或自定义 PIN 延长 15 分钟。

---

## 快速安装

### 方式一：Agent 安装与配置

如果你正在使用 **Antigravity / Claude Code / Codex / Cursor / Gemini CLI** 等 AI Agent，且电视已开启「ADB 网络调试」，直接把下面这段话发给你的 Agent 即可自动完成下载、安装、连接局域网 SMB 与海报刮削：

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

</details>

### 方式二：手动下载 APK 安装

直接前往 [Releases 页面](https://github.com/rever4433/kidbox/releases/latest) 下载最新的 `kidbox-v*.apk`，通过 U 盘或 ADB 安装到 Android TV / 电视盒子即可。

### 方式三：从源码编译

```bash
# 编译 Release APK（使用 debug 签名方便本地安装）
./gradlew assembleRelease

# 通过 ADB 安装到 Android TV / 电视盒子
adb connect <电视IP>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```
