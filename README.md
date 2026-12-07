# 童趣电视 (KidBox)

专为 **12 岁以下儿童** 设计的开源 Android TV 影视播放应用，支持直接读取 **本机存储 / U 盘** 与 **局域网 SMB (SMB2/3)** 视频资源，零广告、无需部署后台服务端。

## 界面预览

### 首页海报墙（开启 TMDB 自动刮削）
![首页海报墙](docs/screenshots/home-tmdb.jpg)

### 离线默认卡通封面（无网络 / 未开启刮削）
![离线卡通封面](docs/screenshots/home-offline.jpg)

## 核心特性

- **极简大海报首页**：首页直接展示「继续观看」与「全部节目」5 列大海报墙，固定边框焦点零抖动、顺滑遥控滚屏。
- **本地 & SMB2/3 高性能流式播放**：基于 **AndroidX Media3 1.8.0 (ExoPlayer)** + `smbj` 自定义异步预读 `DataSource`（64 KB 首块快速探测 + 6 × 1 MB 后台预读队列 + 同文件句柄复用），流畅直连播放 4K HDR 蓝光原盘与大体积 MP4/MKV。
- **离线目录约定 + TMDB 中文刮削**：
  - 离线模式：子文件夹自动识别剧集并按集数自然排序，散落电影自动清洗片名并独立展示；支持本地 `poster.jpg` / `cover.png` 与自动截帧。
  - 在线刮削：支持 TMDB **JWT Bearer Token** 与 v3 API Key（使用 `api.tmdb.org` 直连），自动补全中文片名、简介与高清海报。
- **在线匹配字幕**：播放页按上下键一键在线匹配中文 / 双语字幕，自动处理 `UTF-8 / UTF-16 / GB18030` 编码防乱码，并按集持久化。
- **分辨率与 HDR 状态提示**：起播时右上角低调展示分辨率及 `HDR10 / HLG / Dolby Vision / SDR`，5 秒自动隐藏。
- **启动自动后台扫描**：默认开启（可在设置中关闭），新放入 SMB 的影片打开 App 自动增量同步，保留已有海报与播放进度。
- **儿童防沉迷与护眼**：支持设置每日观看时长上限、单次连播集数上限、自动连播下一集；到点暂停并展示休息锁屏，家长可通过算术题或自定义 PIN 延长 15 分钟。

## 下载安装

直接前往 [Releases 页面](https://github.com/rever4433/kidbox/releases/latest) 下载最新的 `kidbox-v*.apk`，通过 U 盘或 ADB 安装到 Android TV / 电视盒子即可。

## 编译与安装

```bash
# 编译 Release APK（使用 debug 签名方便本地安装）
./gradlew assembleRelease

# 通过 ADB 安装到 Android TV / 电视盒子
adb connect <电视IP>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```
