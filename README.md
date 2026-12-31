# AudioMass Android Editor

基于开源项目 [AudioMass](https://github.com/pkalogiros/AudioMass) 构建的安卓离线音频编辑器，内置：
- `WebViewAssetLoader` 虚拟 HTTPS 加载（解决 Web Worker 跨域）
- 512KB 分片流式导出保存至 `音乐/AudioMass`
- 单指触摸拖拽框选波形 + 双指捏合缩放（`mobile-touch.js`）
- 移动端触控热区放大与弹窗适配（`mobile-ui.css`）
- AndroidX Media3 Transformer 原生音频裁剪能力（`NativeAudioTrimmer.kt`）

## GitHub Actions 云端一键打包 APK

1. 在 GitHub 上新建一个空仓库（Public 或 Private 均可）。
2. 将本项目解压后的**全部文件和文件夹**（包含隐藏目录 `.github/`）推送或上传到该仓库。
3. 打开仓库顶部的 **Actions** 页面，点击左侧 **Build AudioMass Android APK** -> 右侧 **Run workflow**。
4. 等待约 2~4 分钟构建完成，在页面底部 **Artifacts** 中下载 `AudioMass-Android-APK`，解压即可得到 `app-debug.apk`。
