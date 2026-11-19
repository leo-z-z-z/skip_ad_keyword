# 付费功能设计方案：15天试用 + 设备绑定 + 离线激活

> 🎯 **核心约束**：应用**纯本地、无 INTERNET 权限**，激活必须支持**离线验证**。
> 📱 **Android 限制**：Android 6+ 非系统应用**无法获取真实 MAC 地址**（返回 `02:00:00:00:00:00`），需使用**设备指纹**替代。

---

## 🏗 整体架构

```
┌─────────────────────────────────────────────────────────────┐
│                    LicenseManager (单例)                     │
├─────────────────────────────────────────────────────────────┤
│  1. 设备指纹生成 (DeviceFingerprint)                         │
│     - Android ID + 序列号 + 硬件信息 + 包名盐值 → SHA-256    │
│  2. 试用期管理 (TrialManager)                                │
│     - 首次安装时间戳存储 (加密 SharedPreferences)            │
│     - 15天倒计时，过期拦截核心功能                            │
│  3. 激活码验证 (ActivationValidator)                         │
│     - RSA-2048 签名验证（公钥内置，私钥服务端签发）          │
│     - 激活码格式：BASE64(JSON{device_id, expiry, features}) │
│  4. 状态持久化 (LicenseState)                                │
│     - TRIAL / ACTIVATED / EXPIRED 三态                       │
│     - 防篡改：关键数据 AES-256 加密存储                      │
└─────────────────────────────────────────────────────────────┘
```

---

## 📋 核心数据结构

### 1. 设备指纹生成
```kotlin
// 生成规则：SHA-256(Android_ID + SERIAL + MANUFACTURER + MODEL + PACKAGE_NAME + SALT)
// 输出：64位十六进制字符串，作为唯一设备标识
```

### 2. 激活码结构 (License Payload)
```json
{
  "device_id": "a1b2c3d4...",      // 设备指纹
  "issued_at": 1705238400000,      // 签发时间戳
  "expires_at": 0,                 // 0 = 永久，>0 = 到期时间戳
  "features": ["ad_skip", "multi_app", "custom_keywords"],
  "version": 1,
  "nonce": "random_string"         // 防重放
}
```

### 3. 激活码格式
```
DRAMA-ASIST-{BASE64_URL_SAFE(payload)}.{BASE64_URL_SAFE(signature)}
例：DRAMA-ASIST-eyJkZXZpY2VfaWQiOiJhMWIyYzNkNCJ9.MEUCIC...
```

---

## 🔐 密钥管理

| 密钥 | 用途 | 存储位置 |
|------|------|----------|
| **RSA-2048 公钥** | 验证激活码签名 | 内置在 `LicenseManager.kt` 常量中 |
| **RSA-2048 私钥** | 服务端签发激活码 | **仅服务端持有**，绝不打包进 APK |
| **AES-256 密钥** | 加密本地存储（试用开始时间、激活状态） | 运行时动态派生：PBKDF2(设备指纹 + 固定盐值) |

---

## 📦 实现模块清单

### 新增文件
```
app/src/main/java/com/example/dramaassist/license/
├── LicenseManager.kt              # 核心单例，对外统一入口
├── DeviceFingerprint.kt           # 设备指纹生成
├── TrialManager.kt                # 试用期管理
├── ActivationValidator.kt         # 激活码验证（RSA签名验证）
├── LicenseState.kt                # 状态机：TRIAL/ACTIVATED/EXPIRED
├── SecureStorage.kt               # AES-256 加密 SharedPreferences 封装
├── model/
│   ├── LicensePayload.kt          # 激活码载荷数据类
│   └── LicenseStatus.kt           # 状态枚举 + 过期信息
└── ui/
    ├── ActivationDialog.kt        # 激活码输入弹窗
    ├── TrialExpiredDialog.kt      # 试用过期拦截弹窗
    └── LicenseStatusView.kt       # 设置页显示授权状态
```

### 修改文件
```
MainActivity.kt                    # 集成试用期检查、激活入口
AdSkipAccessibilityService.kt      # 核心功能前插 LicenseManager.checkAccess()
build.gradle.kts                   # 新增依赖：kotlinx-serialization-json, bcrypt (可选)
```

---

## 🔄 业务流程

### 1. 首次启动 / 每次冷启动
```mermaid
flowchart TD
    A[App 启动] --> B{LicenseManager.init()}
    B --> C[读取本地状态]
    C --> D{状态判断}
    D -->|ACTIVATED| E[验证激活码有效性] --> E1[有效 → 正常运行]
    D -->|TRIAL| F[计算试用剩余天数] --> F1[>0 天 → 正常运行 + 显示倒计时]
    D -->|EXPIRED| G[弹窗：试用结束，请激活] --> G1[仅允许进入激活页]
    D -->|FIRST_RUN| H[记录首次安装时间] --> H1[进入试用期]
```

### 2. 核心功能拦截点
```kotlin
// AdSkipAccessibilityService.onAccessibilityEvent() 入口
override fun onAccessibilityEvent(event: AccessibilityEvent) {
    when (LicenseManager.checkAccess()) {
        LicenseAccess.GRANTED -> { /* 正常执行广告跳过逻辑 */ }
        LicenseAccess.TRIAL_EXPIRED -> { 
            LogCollector.add("试用期已过，拦截广告跳过")
            // 可选：发送通知引导激活
        }
        LicenseAccess.NOT_ACTIVATED -> { /* 同过期 */ }
    }
}
```

### 3. 激活流程
```mermaid
sequenceDiagram
    用户->>App: 点击"激活"按钮
    App->>用户: 弹窗输入激活码
    用户->>App: 粘贴激活码
    App->>ActivationValidator: validate(code)
    ActivationValidator->>ActivationValidator: 1. 解码 Base64
    ActivationValidator->>ActivationValidator: 2. 分离 payload + signature
    ActivationValidator->>ActivationValidator: 3. RSA 公钥验签
    ActivationValidator->>ActivationValidator: 4. 校验 device_id 匹配
    ActivationValidator->>ActivationValidator: 5. 校验版本/字段完整性
    alt 验证通过
        ActivationValidator->>SecureStorage: 保存激活状态 + 激活码
        App->>用户: Toast "激活成功，享受无限使用"
    else 验证失败
        App->>用户: 错误提示（码无效/设备不匹配/格式错误）
    end
```

---

## 💰 变现模式设计

| 授权类型 | 激活码字段 | 价格建议 | 适用场景 |
|---------|-----------|---------|---------|
| **永久授权** | `expires_at: 0` | ¥29.9 / ¥49.9 | 个人用户一次性买断 |
| **年费授权** | `expires_at: +1年` | ¥19.9/年 | 订阅制、持续更新 |
| **设备授权** | 绑定单设备指纹 | 含在上述价格 | 防止一码多用 |
| **多设备授权** | `device_id: []` 数组 | +¥10/额外设备 | 家庭/多手机用户 |

> **激活码分发渠道**：
> - 官网支付页（支付宝/微信支付回调 → 服务端签发 → 邮件/页面展示）
> - 发卡网/卡密平台（批量生成激活码导入）
> - 微信小程序商城（虚拟商品自动发货）

---

## 🛡 安全加固策略

| 攻击向量 | 防护措施 |
|---------|---------|
| **反编译提取公钥/逻辑** | R8 全模式混淆 + 关键字符串加密 + 核心逻辑Native化 |
| **Hook 绕过检查** | 关键路径多点校验（Service + Activity + 定时器）+ 完整性校验 |
| **修改本地存储绕过试用期** | AES-256 加密存储 + 关键字段完整性哈希校验 |
| **系统时间回调作弊** | 启动时记录 `SystemClock.elapsedRealtime()` 基准，结合壁钟时间双重校验 |
| **一码多设备使用** | 激活码强绑定设备指纹，验证时强制匹配 |
| **激活码泄露/破解** | 服务端可吊销（维护黑名单）、定期轮换密钥对、限制激活次数 |

---

## 📱 设备指纹实现细节

```kotlin
object DeviceFingerprint {
    private const val SALT = "DramaAutoAssist_2025_License_Salt_ChangeThisInProduction"
    
    fun generate(context: Context): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        val serial = Build.getSerial() // Android 9+ 需 READ_PHONE_STATE，否则返回 UNKNOWN
        val manufacturer = Build.MANUFACTURER
        val model = Build.MODEL
        val packageName = context.packageName
        
        val raw = "$androidId|$serial|$manufacturer|$model|$packageName|$SALT"
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
```

> ⚠️ **注意**：Android 10+ `Build.SERIAL` 需 `READ_PRIVILEGED_PHONE_STATE` 权限（系统应用才有）。普通应用获取到的是 `"unknown"`。建议组合：`Android ID + 硬件特征（CPU/内存/屏幕）+ 包名`。

---

## 📋 实施里程碑

| 阶段 | 任务 | 产出 | 预估工时 |
|------|------|------|---------|
| **Phase 1: 核心库** | 设备指纹、AES存储、RSA验签、试用期逻辑 | `license/` 包完整可测 | 2-3 天 |
| **Phase 2: 集成拦截** | Service 入口拦截、MainActivity 状态展示、激活弹窗 | 功能完整可跑通 | 1-2 天 |
| **Phase 3: UI 打磨** | 试用倒计时显示、激活引导页、设置页授权状态 | 体验达标 | 1 天 |
| **Phase 4: 服务端** | 激活码签发 API、订单回调、管理后台 | 可生产激活码 | 2-3 天 |
| **Phase 5: 加固测试** | 混淆配置、完整性校验、Hook 防护、压力测试 | Release 包可上架 | 1-2 天 |
| **总计** | | | **7-11 天** |

---

## 🔧 关键依赖

```kotlin
// build.gradle.kts
dependencies {
    // JSON 序列化（激活码载荷解析）
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    
    // 可选：更安全的加密存储（SQLCipher）
    // implementation("net.zetetic:android-database-sqlcipher:4.5.3")
    
    // 可选：完整性校验
    // implementation("com.github.guardsquare:proguard:7.4.0") // 已含 R8
}
```

```kotlin
// 启用 Kotlin Serialization 插件
plugins {
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.22"
}
```

---

## 💡 替代方案对比

| 方案 | 优点 | 缺点 | 推荐度 |
|------|------|------|-------|
| **本方案：离线 RSA 激活码** | 纯离线、无服务器依赖、一次性实现永久可用 | 需妥善保管私钥、无法实时封禁 | ⭐⭐⭐⭐⭐ **推荐** |
| **在线授权服务器** | 实时控制、可封禁、支持订阅制 | 需 INTERNET 权限、服务器成本、断网不可用 | ⭐⭐⭐ |
| **Google Play Billing** | 官方标准、用户信任度高 | 仅限 GP 上架、手续费 15-30%、需联网验证 | ⭐⭐ (不适用国内分发) |
| **第三方授权 SDK** (如 码支付/虎皮椒) | 接入快、支持多支付渠道 | 依赖第三方、可能植入广告/统计、费率高 | ⭐⭐ |

---

## 📝 待确认决策项

请确认以下选择，我将按确认方案落地代码：

1. **激活码分发方式**：
   - [ ] 官网自建支付 + 服务端签发 API
   - [ ] 发卡网/卡密平台（批量导入预生成码）
   - [ ] 微信小程序商城（虚拟商品自动发货）

2. **授权模式**：
   - [ ] 仅永久授权（一次买断）
   - [ ] 永久 + 年费订阅双轨制
   - [ ] 仅年费订阅

3. **设备绑定策略**：
   - [ ] 严格单设备（一码一机）
   - [ ] 允许 2-3 设备（家庭用户友好）
   - [ ] 支持设备迁移（旧设备解绑、新设备绑定）

4. **试用期过期后行为**：
   - [ ] 完全禁用核心功能（仅保留激活入口）
   - [ ] 降级：仅保留基础功能、高级功能锁定
   - [ ] 允许继续用但弹窗强提醒（体验优先）

5. **加固等级**：
   - [ ] 基础：R8 混淆 + 字符串加密
   - [ ] 进阶：核心逻辑 Native (JNI) + 完整性校验
   - [ ] 高级：引入 VMP/代码虚拟化保护

---

请回复确认上述决策项，我将开始实现 **Phase 1: 核心库** 代码。