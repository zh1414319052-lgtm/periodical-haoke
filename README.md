# 月经周期日历 · Periodical（浩科社区优化版 / Haoke Community Edition）

> **开源二次修改声明 / Derived Open-Source Notice**  
> 本仓库基于 **Arno Welzel** 原创开源项目 **[Periodical](https://codeberg.org/askaaron/periodical)**（上游版本 `1.97`，提交 `642486d`）进行独立社区体验优化与界面重构，继续遵循 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** 开源发布。  
> This repository is an independent community-enhanced derivative of **[Periodical](https://codeberg.org/askaaron/periodical)** by **Arno Welzel** (upstream `1.97`, commit `642486d`), distributed under **GPL-3.0-or-later**.
>
> **医学提示 / Medical Notice**：本应用采用 Knaus-Ogino 日历法估算周期与易受孕期，仅作个人健康记录参考，**不可作为可靠避孕依据**。  
> WARNING: It is not recommended to use this calendar to avoid pregnancy.

- **浩科工具站软件详情与下载 / Software Page & Downloads**：<https://www.haoke.org/software/6b78767588e04f8d>
- **上游原始仓库 / Upstream Repository**：<https://codeberg.org/askaaron/periodical>
- **当前正式版本 / Release Version**：`1.97-haoke.2` (`versionCode = 112`)
- **许可证 / License**：`GPL-3.0-or-later`（详见根目录 [`COPYING`](COPYING)）

---

## 核心优化与新增特性 / Highlights

### 1. 风格 D「柔雾琉璃 · Frosted Botanical Glass」全界面重构
- **统一毛玻璃视觉语言**：浅色「晨雾微光」与深色「暮夜微光」双主题无缝适配，全屏 Edge-to-Edge 透明状态栏/导航栏。
- **首页重构**：顶部无框悬浮柔雾双圆按钮、带玫瑰-冰川蓝渐变进度环的周期状态卡片、连贯圆角水平阶段条带（已记录经期无缝柔玫条带、预测经期无缝虚线胶囊、易受孕期浅蓝条带、实心冰川蓝「排卵」圆、带琥珀光点的「今天」流光环）与底部双悬浮快捷胶囊（`+ 记录今天详情` / `统计图表`）。
- **同风格自适应图标**：重构 Android Adaptive Icon（圆/方圆/圆角矩形三轮廓安全区校验 + Android 13+ `<monochrome>` 单色主题图标）。
- **单层柔雾弹窗与全页统一**：涵盖单日详情、周期统计与图表、经期列表、详情清单、侧边抽屉、设置页、隐私锁屏、关于/帮助 WebView 与桌面小组件。

### 2. 八大纯本地离线增强功能 / 8 Offline Enhancements
1. **周期状态倒计时卡片**：实时计算经期第几天、周期第几天、距下次预计经期倒计时、推迟天数与暂停状态。
2. **基础体温（BBT）与宫颈黏液记录**：完整启用数据库原生 `eventtemp` / `eventcvx` 字段，兼容上游备份格式。
3. **12 周期趋势柱状图 + BBT 折线图 + 就诊摘要 / 离线 PDF 报告**：一键复制妇科就诊摘要或通过系统文档选择器导出 A4 离线 PDF。
4. **自定义标签与常用标签长按置顶**：支持自定义任意记录标签，长按任意内置或自定义标签置顶至顶部常用区，随备份与 CSV 导出同步保留。
5. **纯本地定时提醒**：经期临近、估算排卵日与每日服药/打卡本地通知，默认采用隐私中性文案（如「日历提醒」）。
6. **本地隐私锁与后台防窥**：本地加盐哈希 PIN 码 + 系统指纹/面容生物识别解锁 + `FLAG_SECURE` 后台多任务隐藏与防截屏。
7. **中国农历与二十四节气 + 暂停周期预测**：可选显示紧凑农历/节气，支持备孕/孕期/产后一键暂停预测并保留历史。
8. **隐私桌面小组件 + 详情检索筛选 + 通用 CSV 导出**：桌面倒计时小组件默认开启隐私伪装文案；详情清单支持搜索与多维筛选；支持离线 CSV 导出与中英双语切换。

### 3. 隐私与签名更新说明 / Privacy & Signed Update Verification
- **健康数据 100% 离线留存本机**：所有经期日期、基础体温、症状、备注、自定义标签及隐私 PIN 均仅存于本地，绝不上传至任何服务器；无广告、无账号、无统计埋点。
- **内置浩科签名更新检查**：应用仅在用户进入首页或手动点击「检查浩科版更新」时，以只读 HTTPS 请求 `https://haoke.org` 获取静态 **Ed25519** 签名版本清单（`haoke-v2-android` 协议），本地验签并校验包名、签名证书指纹、版本防回滚与有效期后，才提示用户前往 `https://haoke.org` 页面自主决定是否下载。

---

## 本地构建与验证 / Build & Verification

需要 **JDK 17/21** 与 **Android SDK (`compileSdk 36`, `minSdk 23`)**。

```bash
# 1. 运行全部 JVM 单元测试（周期计算、双语、农历、自定义标签、CSV 与 Ed25519 签名更新验签）
./gradlew testDebugUnitTest

# 2. 运行 Release Android Lint 检查
./gradlew lintRelease

# 3. 编译正式版 Release APK（R8 混淆与资源优化）
./gradlew assembleRelease
```

---

## 致谢与许可证 / Credits & License

- 原作者 / Original Author：Arno Welzel (<https://codeberg.org/askaaron/periodical>)
- 原上游翻译贡献者 / Upstream Translators：Albert Kannemeyer, Sébastien Gravier, Primokorn, Valerio Bozzolan, Ingrid Spangler, Wjatscheslaw Stoljarski, Pander, Laura Arjona Reina, Naofumi Fukue, Tomasz Terka, Nikoletta Karasmani, Yaron Shahrabani, Inbar Gover, Turan Guliyeva, Enara Larraitz, Rza Sharifi, Mevlüt Erdem Güven, Stanislav Zinchenko
- 本项目依 **GNU General Public License v3.0 or later** 许可分发，不提供任何明示或默示担保。完整许可条款见 [`COPYING`](COPYING)。
