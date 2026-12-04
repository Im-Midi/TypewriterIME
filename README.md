<div align="center">

# 打字机输入法 · TypewriterIME

**把精密机械打字机装进现代安卓手机——复古工业拟物美学 × 现代大众中英输入习惯**

[English README](README_EN.md) · [参与贡献](CONTRIBUTING.md) · [开源协议 (MIT)](LICENSE) · [第三方词库声明](NOTICE.md)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![Privacy: Zero Network](https://img.shields.io/badge/%E7%BD%91%E7%BB%9C%E6%9D%83%E9%99%90-0_%E7%BA%AF%E7%A6%BB%E7%BA%BF-D82C2C.svg)

</div>

---

## 真机 / 模拟器实拍预览

<p align="center">
  <img src="docs/screenshots/01_olivetti_day_en.png" width="23%" alt="奥利维蒂银白日间模式" />
  <img src="docs/screenshots/02_chinese_pinyin.png" width="23%" alt="26键中文全拼整句联想" />
  <img src="docs/screenshots/03_leica_night.png" width="23%" alt="徕卡暗夜黑金夜间模式" />
  <img src="docs/screenshots/04_retro_t9_and_app.png" width="23%" alt="复古九宫格与伴侣配置台" />
</p>

---

## 核心特性

### 1. 精密 2.5D 机械拟物外观与物理联动
* **16 槽机械连杆阵列**：顶部机身精密铣槽内伸出圆柱形拉丝钢连杆，贯穿键盘底层。
* **真实键帽下沉 + 连杆弹簧联动**：按下任意键帽（如 `N` 键），陶瓷白银边键帽物理下沉 `+4.2dp`、阴影收紧、顶面微暗，对应列金属连杆同步向上抽动回弹；彻底抛弃廉价塑料放大气泡。
* **点睛工业红退格键（`⌫`）**：致敬博朗 / 奥利维蒂经典工业设计，支持长按加速连删与左滑删词。
* **双生工业主题**：
  * **奥利维蒂银白（日间）**：浅灰哑光机身 + 陶瓷白银边圆键 + 工业红退格；
  * **徕卡暗夜黑金（夜间）**：深枪灰机身 + 哑光黑键帽 + 拉丝香槟金包边 + 琥珀红退格，支持跟随系统深色模式自动切换。

### 2. 专为现代大众打磨的输入手感与习惯
* **视觉圆形，热区方形（防误触）**：视觉上保留独立圆键呼吸感以露出金属连杆，底层采用零缝隙连续矩形热区 + 根据拼音/英文词频动态扩展高频下一字母热区，盲打手感跟手不误触。
* **现代中文离线输入引擎（MIT 开源词库）**：
  * 内置 **9,500 常用规范单字 + 52,000 现代词组 + 9,899 高频英文词**；
  * 支持 **26 键全拼整句拼接**（如 `jintiantianqizhenhao` → `今天天气真好`）、**超级简拼**（`nhsj` → `你好世界`、`dzj` → `打字机`）、**分步选词**、**中英混输**与**本地词频自学习**；
  * 内置 **小鹤双拼 / 自然码双拼 / 微软双拼**；
  * 内置 **复古 9 宫格（T9）**：收银机风圆角宽键帽 + 左侧拼音音节筛选栏。
* **现代手势的机械化转译**：
  * **空格键滑移光标**：按住空格左右滑动即可精准移动文本光标，空格下方的**金属平衡卡扣随手指物理平移**，配合线性马达棘轮微震；
  * **按键上滑输符号**：字母键上滑直接输入数字（`1–0`）及常用中英文标点；
  * **极简顶部候选栏 + 效率抽屉（`⊞`）**：内置**打孔便签纸风离线剪贴板**（支持置顶与一键粘贴）、Emoji / 颜文字面板、独立数字行开关与单手模式。

### 3. 声 + 震 + 画多模态手感引擎
* 通过 `tools/generate_sounds.py` 物理声学建模合成 9 轨零延迟 WAV 机械音效：
  * 5 组微差击键声随机轮播（避免电子复读味）、厚重空格空腔音、退格棘轮声、上档连杆声；
  * **回车键（`⏎`）保留灵魂黄铜归位铃声「叮——（Carriage Return Bell）」**！
* 适配安卓线性马达（`VibrationEffect`）短促段落震感，支持一键切换三档：**沉浸打字机（声+震）/ 办公室纯震（静音）/ 深夜静谧**。

### 4. 纯净开源、绝对离线隐私
* `AndroidManifest.xml` 中 **零 `INTERNET` 网络权限**（仅申请 `VIBRATE` 震动权限），杜绝任何云端上传或隐私窥探。

---

## 本地构建指南

```bash
# 1. 运行中英输入引擎单元测试
./gradlew testDebugUnitTest

# 2. 编译 Release APK
./gradlew assembleRelease
```

如需重新生成机械音效或离线词库（仅需 Python 3.10+ 标准库，零外部依赖）：

```bash
python tools/generate_sounds.py   # 物理合成 9 轨打字机 WAV 音效
python tools/build_lexicon.py     # 拉取并编译 MIT 开源中英词库
```

## 安装启用步骤
1. 安装编译生成的 `TypewriterIME-v1.0.0.apk`；
2. 打开桌面 **打字机输入法** App，按首页两步引导在系统设置中启用并切换为当前输入法；
3. 直接在首页的「复古便签试打区」体验敲击、空格滑动光标与回车「叮」声！

## 开源协议
本项目基于 [MIT License](LICENSE) 开源，词库致谢见 [NOTICE.md](NOTICE.md)。欢迎提交 PR 新增复古配色主题、双拼方案或机械音效包！
