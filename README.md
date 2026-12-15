<p align="center">
  <img src="docs/logo.svg" width="108" height="108" alt="HyperPodsExt">
</p>

# HyperPodsExt

让小米手机识别 AirPods 5 的 LSPosed 模块。开盖后，桌面弹窗和超级岛会显示耳机电量。想切换降噪、通透或调整佩戴检测，打开系统蓝牙设置，点进耳机详情页即可。

弹窗、动画和蓝牙通信都由 HyperOS 处理。模块只在小米蓝牙进程里补充型号和功能支持，不需要单独打开 App。

## 兼容性

目前只在小米 18（HyperOS 4.0.6.0.XEQCNXM）和 AirPods 5 普通款（A3533，型号代码 `3620`）上做过实机测试。测试使用的是改名前的 AirPods Native 0.7.0-alpha。新包还需要实机复测。

需要 Android 17（API 37）及支持 Modern API 102 的 LSPosed。其他机型和系统版本可能使用不同的蓝牙插件。

## 安装

1. 从 [Releases](https://github.com/kuonji-arisu/HyperPodsExt/releases) 下载 APK。如果用过 AirPods Native 或 HyperPods-X，先在 LSPosed 中停用旧模块，避免同时接管同一副耳机。
2. 安装 HyperPodsExt，在 LSPosed 中启用。作用域只选小米蓝牙（`com.xiaomi.bluetooth`）。
3. 重启手机。首次使用请在系统蓝牙设置里配对。已经配对的耳机可以直接开盖测试。

模块没有桌面图标。首次配对时不一定会弹出发现卡片。开盖后短暂显示“正在连接”属于正常现象。

## 使用限制

- 佩戴检测沿用系统设置。摘下再戴上可以恢复播放，放回充电盒后可能需要手动播放。
- 模块不强制开启空间音频或自适应音频。可用选项取决于当前系统。
- 系统更新后如果弹窗消失，请反馈手机型号、完整系统版本、耳机型号和复现步骤。请勿附上蓝牙地址或配对信息。

## 从源码构建

准备 JDK 21、Android SDK Platform 37 和 Build Tools 37.0.0。设置好 `ANDROID_HOME` 后，在项目根目录运行以下命令。

```sh
./gradlew verifyHost :app:assembleDebug
```

Windows 使用 `.\gradlew.bat verifyHost :app:assembleDebug`。生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

`verifyHost` 在 JVM 上模拟模块加载、型号匹配、插件重载和异常回退。它不连接手机。要检查 APK 签名和 LSPosed 入口，把 Android Build Tools 加入 PATH，再运行 `python checks/verify_apk.py app/build/outputs/apk/debug/app-debug.apk`。

## 打包

用 `./gradlew :app:assembleRelease :app:lintRelease` 构建精简版。R8 会移除未使用的代码和资源，保留 LSPosed 入口。默认产物 `app/build/outputs/apk/release/app-release-unsigned.apk` 还没有签名。签名后再用 `checks/verify_apk.py` 核验最终文件。

运行 `python checks/package_source.py` 可在 `dist/` 生成源码压缩包，包含 Gradle Wrapper、测试和维护说明。需要 Python 3.10 或更高版本。

## 许可

项目代码采用 [MIT 许可证](LICENSE)。Gradle Wrapper 等第三方组件保留各自的许可。
