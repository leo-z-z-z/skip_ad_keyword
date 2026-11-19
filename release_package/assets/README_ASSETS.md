# Assets 素材目录说明

> 📁 此目录存放官网下载页（`07_官网下载页_index.html`）所需的所有静态素材。
> **请将以下占位文件替换为真实生成的图片/二维码**，文件名保持不变。

---

## 📋 素材清单（必备）

| 文件名 | 规格 | 用途 | 生成方式 |
|--------|------|------|----------|
| `icon_512.png` | 512×512 PNG，不透明背景 | 应用图标源文件，最高规格 | Android Studio "New → Image Asset" 或 Figma/PS 导出 |
| `icon_192.png` | 192×192 PNG | PWA manifest 图标、官网 favicon | 由 `icon_512.png` 缩放生成 |
| `icon_144.png` | 144×144 PNG | PWA manifest | 由 `icon_512.png` 缩放生成 |
| `icon_128.png` | 128×128 PNG | PWA manifest | 由 `icon_512.png` 缩放生成 |
| `icon_96.png` | 96×96 PNG | PWA manifest | 由 `icon_512.png` 缩放生成 |
| `icon_72.png` | 72×72 PNG | PWA manifest | 由 `icon_512.png` 缩放生成 |
| `screenshot_01.jpg` | 1080×1920 JPG/PNG | 首页：无障碍状态卡片 + 语言切换按钮 | 真机截图 → 裁剪/压缩 |
| `screenshot_02.jpg` | 1080×1920 JPG/PNG | 管理应用：横向标签栏 + 添加弹窗 | 真机截图 |
| `screenshot_03.jpg` | 1080×1920 JPG/PNG | 规则配置：提示型/倒计时型双卡片展开态 | 真机截图 |
| `screenshot_04.jpg` | 1080×1920 JPG/PNG | 合规声明：可折叠面板展开状态 | 真机截图 |
| `screenshot_05.jpg` | 1080×1920 JPG/PNG | 诊断日志：列表 + 复制按钮 | 真机截图 |
| `banner_portrait.jpg` | 1080×1920 JPG/PNG | 官网竖版宣传图 / 应用商店宣传大图 | 设计出图 |
| `banner_landscape.jpg` | 1920×1080 JPG/PNG | 官网横版宣传图 / 华为/应用宝专用横幅 | 设计出图 |
| `qr_download.png` | 300×300~500×500 PNG | 官网下载页“扫码直接下载”二维码 | 在线二维码生成器（指向 APK 下载直链） |
| `qr_home.png` | 300×300~500×500 PNG | 官网下载页“官网主页”二维码 | 在线二维码生成器（指向官网首页） |

---

## 🛠 批量生成脚本（Node.js + Sharp）

```bash
# 安装依赖
npm install sharp qrcode

# 1. 图标批量导出（需先准备 icon_master_1024.png）
node scripts/export-icons.js

# 2. 截图批量压缩/重命名（需准备 source 目录下的原图）
node scripts/export-screenshots.js

# 3. 二维码生成
node scripts/generate-qrcodes.js
```

### `scripts/export-icons.js`
```javascript
const sharp = require('sharp');
const fs = require('fs');
const path = require('path');

const SOURCE = 'icon_master_1024.png'; // 请先放入 1024x1024 源文件
const SIZES = [512, 192, 144, 128, 96, 72];
const OUT_DIR = '../assets';

async function main() {
  if (!fs.existsSync(SOURCE)) {
    console.error('❌ 缺少源文件:', SOURCE);
    process.exit(1);
  }
  if (!fs.existsSync(OUT_DIR)) fs.mkdirSync(OUT_DIR, { recursive: true });

  for (const size of SIZES) {
    await sharp(SOURCE)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(OUT_DIR, `icon_${size}.png`));
    console.log(`✅ icon_${size}.png`);
  }
  console.log('🎉 所有图标导出完成');
}
main();
```

### `scripts/export-screenshots.js`
```javascript
const sharp = require('sharp');
const fs = require('fs');
const path = require('path');

const SOURCE_DIR = 'source_screenshots'; // 请将真机原图放入此目录
const OUT_DIR = '../assets';
const TARGETS = [
  { file: 'screenshot_01.jpg', w: 1080, h: 1920 },
  { file: 'screenshot_02.jpg', w: 1080, h: 1920 },
  { file: 'screenshot_03.jpg', w: 1080, h: 1920 },
  { file: 'screenshot_04.jpg', w: 1080, h: 1920 },
  { file: 'screenshot_05.jpg', w: 1080, h: 1920 },
  { file: 'banner_portrait.jpg', w: 1080, h: 1920 },
  { file: 'banner_landscape.jpg', w: 1920, h: 1080 },
];

async function main() {
  if (!fs.existsSync(OUT_DIR)) fs.mkdirSync(OUT_DIR, { recursive: true });

  for (const { file, w, h } of TARGETS) {
    const src = path.join(SOURCE_DIR, file);
    if (!fs.existsSync(src)) {
      console.warn(`⚠️ 缺少源文件: ${src}`);
      continue;
    }
    await sharp(src)
      .resize(w, h, { fit: 'cover' })
      .jpeg({ quality: 90, mozjpeg: true })
      .toFile(path.join(OUT_DIR, file));
    console.log(`✅ ${file} (${w}x${h})`);
  }
  console.log('🎉 截图/宣传图处理完成');
}
main();
```

### `scripts/generate-qrcodes.js`
```javascript
const QRCode = require('qrcode');
const fs = require('fs');
const path = require('path');

const OUT_DIR = '../assets';
const APK_DOWNLOAD_URL = 'https://cdn.your-domain.com/drama-assist-v1.0.0.apk'; // 替换为真实 CDN 地址
const HOME_URL = 'https://your-domain.com'; // 替换为真实官网地址

async function main() {
  if (!fs.existsSync(OUT_DIR)) fs.mkdirSync(OUT_DIR, { recursive: true });

  // 下载二维码
  await QRCode.toFile(
    path.join(OUT_DIR, 'qr_download.png'),
    APK_DOWNLOAD_URL,
    { width: 400, margin: 2, color: { dark: '#1E293B', light: '#FFFFFF' } }
  );
  console.log('✅ qr_download.png');

  // 官网二维码
  await QRCode.toFile(
    path.join(OUT_DIR, 'qr_home.png'),
    HOME_URL,
    { width: 400, margin: 2, color: { dark: '#1E293B', light: '#FFFFFF' } }
  );
  console.log('✅ qr_home.png');
}
main();
```

---

## ✅ 素材自查清单（提交前逐项核对）

```
图标：
[ ] icon_512.png 存在、512×512、PNG、无透明、无圆角、主体居中、背景色与主色调一致
[ ] icon_192/144/128/96/72.png 均存在、尺寸正确、PNG

截图（竖屏 1080×1920，5 张）：
[ ] screenshot_01.jpg - 首页无障碍卡片清晰可见、语言按钮可辨
[ ] screenshot_02.jpg - 标签栏交互态、+号按钮可见
[ ] screenshot_03.jpg - 双卡片展开、开关/输入框/帮助文案清晰
[ ] screenshot_04.jpg - 折叠面板展开、使用说明+合规声明完整
[ ] screenshot_05.jpg - 日志列表、复制按钮可见
[ ] 所有截图无第三方商标（红果/抖音等）、无真实用户数据、无敏感词
[ ] 截图文字清晰可读（中文 ≥14sp、英文 ≥12sp）

宣传图：
[ ] banner_portrait_1080x1920.jpg - 竖版，含应用名/核心卖点/下载引导
[ ] banner_landscape_1920x1080.jpg - 横版，适配华为/应用宝横幅位

二维码：
[ ] qr_download.png - 扫码可直接下载 APK（测试真机扫码验证）
[ ] qr_home.png - 扫码跳转官网首页

文件完整性：
[ ] assets/ 目录结构完整、无缺失
[ ] 所有文件可正常打开、无损坏
[ ] 总大小 < 50MB（便于部署）
```

---

## 📐 设计规范参考

| 元素 | 规范 |
|------|------|
| **主色调** | `#4A90D9`（蓝） |
| **辅助色** | `#10B981`（绿-成功）、`#F59E0B`（橙-警告）、`#EF4444`（红-错误） |
| **字体** | 中文：PingFang SC / MiSans / Microsoft YaHei<br>英文：Inter / System UI |
| **圆角** | 卡片 16px、按钮 10px、图标 24px（512 源文件） |
| **阴影** | `0 4px 20px rgba(0,0,0,0.08)`、悬停 `0 8px 30px rgba(0,0,0,0.12)` |
| **间距** | 基础 8px 倍数（8/16/24/32） |

---

## 🔗 相关文档

- `../04_各市场截图规格表.md` - 详细规格对照表
- `../07_官网下载页_index.html` - 素材引用位置
- `../10_签名配置指引.md` - 应用图标生成（Android Studio Image Asset）

---

> **提示**：建议先在 `source_screenshots/` 和 `icon_master_1024.png` 准备好源文件，再运行上述脚本批量生成，确保尺寸/格式/命名 100% 规范。