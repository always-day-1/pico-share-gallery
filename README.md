# 空间相册+ (PICO Share Gallery · v1.2.1)

专为 **PICO OS 6（Android 14–16 ARM64）** 打造的原生云晶空间相册与跨端快享工具。基于 `com.pico.spatial:bom:6.3.4` 构建，采用高对比深烟熏云晶玻璃 + 薄荷青绿品牌视觉语言，提供空间媒体浏览、全渠道直达分享、局域网扫码传图、Mac 剪贴板直传与独立第二空间窗「3 键薄荷冬瓜悬浮胶囊」。

---

## 核心特性

### 1. 深烟熏云晶空间相册（v1.2.1 视觉对比度与薄荷主题统一）
- **高对比深烟熏云晶美学**：主内容区（`#BF101826`）与左侧栏（`#D40C1320`）兼顾空间玻璃微透光感与亮暗环境锐利可读性；选中态、核心按键与品牌微光统一为薄荷青绿家族色（`#34D399` / `#2DD4BF`），与「薄荷微笑镜头」图标自然呼应，避免嵌套 3D 材质引起的 Z-fighting 闪烁。
- **高效空间浏览**：左侧 7 分类导航（全部、照片、视频、3D 空间、360° 全景、录屏、收藏），支持按文件名/格式/文件大小/3D 空间过滤、日期分组全选与多选悬浮坞。
- **空间媒体识别与播控**：≤64KB 轻量文件头检测器精准识别 3D 空间照片（Stereo HEIC）、3D 空间视频（MV-HEVC）、360° 全景与 HDR；内置 Media3 ExoPlayer 沉浸式视频播放与倍速控制。

### 2. 全渠道直达分享与跨端快传
- **双模式导出**：支持「智能兼容 2D」（自动转换为 sRGB JPEG 或 Media3 OpenGL HDR→SDR 转码 24MB / 1080p 兼容视频）与「原文件直发」一键切换。
- **多应用直达与系统兜底**：基于合规 `<queries>` 与 `FileProvider` + `ClipData` 支持飞书 / Lark / 微信 / WhatsApp / Instagram / Messenger / Meta 套件及全部已安装分享应用，并附带发前格式与张数护栏提醒。
- **局域网扫码直传**：内置零依赖局域网 HTTP 传图服务与高清二维码，手机连同一 Wi-Fi 即可原图/原视频直下，全程不经过第三方服务器。
- **Mac 剪贴板直传**：配合 [`tools/mac_clipboard_receiver.py`](tools/mac_clipboard_receiver.py) 通过 USB `adb reverse` 本地回环（`127.0.0.1:18765`）将截图与照片直传 Mac 剪贴板，按 `Cmd+V` 即可粘贴。

### 3. 独立第二空间窗「3 键薄荷冬瓜胶囊」与严格单实例
- **紧凑 3 键高对比造型（246×64dp，R32 / R26 同心圆角）**：深烟熏磨砂玻璃底（`#E6131B28` + 浅薄荷/白高光细描边），仅保留「截屏 / 2s 延时 / 打开相册」3 枚高频按键；在 PICO OS 320×180dp 窗口内贴底居中对齐（距底 12dp），紧贴系统拖动手柄并以 `+10dp` 紧凑停靠主窗右侧。
- **Mac 自动同步默认开启**：将「截屏后自动复制到 Mac 剪贴板」开关收归设置页并默认开启（用户随时可手动关闭）；Mac 接收端自动解析 `adb devices -l` 优先锁定 USB 物理 PICO 真机并强制透传 `-s <serial>`（支持 `--serial` 与 `PICO_ADB_SERIAL` 指定），彻底消除多 ADB 设备冲突。
- **零无障碍隐私合规**：不声明无障碍服务，不读取屏幕内容。连 Mac 时可在胶囊一键触发系统原生截屏；离线使用头显时，直接按下系统截屏快捷键即可在 5 秒内自动识别新截图，支持自由拖拽裁剪与快捷分享。
- **三层防线严格单实例**：`singleTask` + 胶囊独立 `taskAffinity` + `WindowInstanceArbiter` 进程仲裁（Shared Space 下静默跳过无效的 `restoreWindowContainer` 噪音调用）+ Activity `onCreate` 认领与 `onResume` 去重，确保全生命周期最多共存 **1 个主相册窗 + 1 个悬浮胶囊窗**。

---

## 环境要求与构建

- **JDK**: JDK 17
- **Android SDK**: `compileSdk = 35`, `minSdk = 33`, `targetSdk = 35`, ABI `arm64-v8a`
- **依赖源**: 仅使用公开仓库（Volcengine 公开源、`google()`、`mavenCentral()`、`gradlePluginPortal()`）

### 1. 标准云端 / 本地无签名 Release 构建（适配 Vibe Lab 平台统一签名）
```bash
./gradlew testDebugUnitTest lintDebug assembleRelease
```
未设置签名环境变量时，构建将正常产出标准未签名 Release APK：`app/build/outputs/apk/release/app-release-unsigned.apk`。

### 2. 本地环境变量签名构建与全量自检
如需本地装机测试，可通过环境变量显式注入本地 keystore（切勿将 keystore 或密码提交至 Git 仓库）：
```bash
export PICO_KEYSTORE_PATH="/path/to/your-release.jks"
export PICO_KEYSTORE_PASSWORD="***"
export PICO_KEY_ALIAS="***"
export PICO_KEY_PASSWORD="***"

./scripts/build_and_verify.sh
```

### 3. 可选：启动 Mac 配套剪贴板与截屏桥接端
```bash
adb reverse tcp:18765 tcp:18765
python3 tools/mac_clipboard_receiver.py
```

---

## 隐私政策

本应用完全在本地设备运行，不收集任何个人身份信息，不接入第三方统计或广告 SDK，亦不向外部服务器上传用户照片与视频。完整说明请参阅 [`docs/privacy-policy.md`](docs/privacy-policy.md)。
