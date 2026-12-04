# Pixelin

<p align="left">
  <a href="../README.md">English</a> ｜ 
  <a href="README_JP.md">日本語</a>
  ｜ <strong>简体中文</strong>
</p>

---

## 引言

Pixelin 是一款面向 Android 的像素画编辑器，提供像素绘图、图层管理、逐帧动画和调色板工具。界面支持简体中文、英语和日语，软件使用Kotlin开发，主要功能受[Aseprite](https://github.com/aseprite/aseprite)启发，针对移动设备进行了大量交互逻辑适配。

> 项目仍在开发中。功能和界面可能随版本变化。

---

## 功能

- **绘图**：画笔、橡皮擦、填充、取色、选区和移动工具，以及直线、曲线、矩形、椭圆和等距绘图工具。
- **编辑操作**：撤销/重做、画布缩放与适配、像素网格和多种显示主题。
- **图层**：新建、复制、重命名、合并图层，调整可见性与不透明度，并使用图层分组。
- **动画**：管理多帧和帧时长，预览动画、使用洋葱皮辅助绘制，并为帧添加标签。
- **调色板**：使用内置调色板、编辑颜色、创建自定义调色板，或导入 JASC-PAL、GIMP Palette、十六进制颜色列表和 RGB 文本。
- **文件**：导入 PNG、JPEG 和 WebP 图片；将项目保存为 Pixelin 原生 `.pixelin` 文件，并导出 PNG 图像。

目前暂时不支持导入 Aseprite 文件，也不支持导出 GIF 或精灵表。

---

## 构建与运行

如果您想获取最新版本，请访问[项目仓库](https://github.com/Abcd2024abc/Pixelin)。

设备要求：Android 7.0或更高版本。

如果您想从源码构建，请参照以下方式。

### 环境要求

- Gradle Wrapper 9.9.2、Android Gradle Plugin 9.5.1
- Android SDK：API 37
- JDK 25

### 从源码构建

您可以使用 Android Studio 打开仓库根目录，等待 Gradle 同步完成后即可运行 `app` 配置。也可以自行搭建环境快速测试：

```powershell
# Windows：构建 Debug APK
.\gradlew.bat :app:assembleDebug

# 运行本地单元测试
.\gradlew.bat :app:testDebugUnitTest
```

macOS / Linux 使用 `./gradlew` 替代 `.\gradlew.bat`。

---

## 问题与解答

如果您发现了问题，可以[提交BUG](https://github.com/Abcd2024abc/Pixelin/issues/new?q=is%3Aissue+state%3Aopen)。
或者您对于功能存在建议也可以[提交功能](https://github.com/Abcd2024abc/Pixelin/issues/new?q=is%3Aissue+state%3Aopen)。

## 相关文档

- [工具说明文档](TOOL_DOSC_CN.md)