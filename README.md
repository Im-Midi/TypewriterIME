<div align="center">

# 打字机输入法 · TypewriterIME

**把精密机械打字机装进现代安卓手机——复古工业拟物美学 × 现代大众中英输入习惯 × 👻 幽灵语音代打**

[在线交互试打](https://im-midi.github.io/TypewriterIME/preview/) · [下载最新 APK](https://github.com/Im-Midi/TypewriterIME/releases/latest) · [English README](README_EN.md) · [参与贡献](CONTRIBUTING.md) · [开源协议 (MIT)](LICENSE) · [第三方词库声明](NOTICE.md)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Version: v1.3.0](https://img.shields.io/badge/Version-v1.3.0-252931.svg)
![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![Privacy: Zero Network](https://img.shields.io/badge/%E7%BD%91%E7%BB%9C%E6%9D%83%E9%99%90-0_%E7%BA%AF%E7%A6%BB%E7%BA%BF-D82C2C.svg)

</div>

---

## 真机 / 模拟器实拍预览

<p align="center">
  <img src="docs/screenshots/01_olivetti_day_en.png" width="19%" alt="奥利维蒂银白日间模式" />
  <img src="docs/screenshots/02_remington_noir_ghost.png" width="19%" alt="雷明顿熊猫黑键 × 幽灵语音代打" />
  <img src="docs/screenshots/03_chinese_pinyin.png" width="19%" alt="26键中文全拼整句联想" />
  <img src="docs/screenshots/04_leica_night.png" width="19%" alt="徕卡暗夜黑金夜间模式" />
  <img src="docs/screenshots/05_retro_t9.png" width="19%" alt="复古九宫格 T9 机械形态" />
</p>

---

## 核心特性

### 1. Nano Banana 实物级 PBR 材质贴图 × 10 列 19 轴机械联动物理
* **纤细滚边不锈钢 × 丝缎哑光亚克力**：键帽、CNC 铣槽、拉丝钢连杆与带弹簧螺丝的冲压金属平衡卡扣均采用 90° 正俯视微距摄影级 PBR RGBA 精灵切片（支持零畸变三段式胶囊合成与预烘焙棚拍双层高斯软投影），将金属边框精雕至纤细 `11.5%` 比例并彻底消除内圈暗沟，平铺真实喷砂铝微颗粒机身。
* **10 列 × 19 轴黄金对齐网格 + 真实下坠连杆联动（The keys swing as you type）**：全部圆键与胶囊键（`⇧`、`123`、红色 `⌫`、空格、`⏎`）共享统一键高 `D`，实现 `S-Z-😊` 严格垂直对齐与左右精准镜像；按下任意键帽时，键帽呈 `0.935×` 透视缩放并下沉 `+5.0dp`，对应列不锈钢连杆在顶部 CNC 暗槽内**真实向下拉动 `+5.2dp`**（露出上方更深暗槽腔体并带动连杆套环与微螺旋弹簧位移），空格键同步下压底部双冲压卡扣；松手时触发**二阶欠阻尼弹簧微回弹超调**与摇臂微幅摆动，切换 `123` / `ABC` / 九宫格时整排键帽呈列波浪式起伏。
* **零依赖交互式网页体验台**：点击体验 [**在线交互试打页（GitHub Pages）**](https://im-midi.github.io/TypewriterIME/preview/) 或双击打开仓库中的 [`preview/index.html`](preview/index.html)，即可在浏览器中直接按压或用实体键盘试打，支持 0.25× 慢放力学检视、双段 WebAudio 机械音效、空格拖移光标卡扣与 `👻` 幽灵自动打字。
* **三套经典工业配色**：
  * **奥利维蒂银白（Olivetti Day）**：浅灰哑光机身 + 陶瓷白银边圆键 + 博朗红退格；
  * **雷明顿熊猫黑键（Remington Noir）**：浅银哑光机身 + 炭黑圆键 + 拉丝枪灰银边 + 酒红退格；
  * **徕卡暗夜黑金（Leica Night）**：深枪灰机身 + 哑光黑键 + 拉丝香槟金包边 + 琥珀红退格（支持跟随系统深色模式自动切换）。

### 2. 👻 幽灵代打模式（Haunted Ghost Typewriter）
* 点击顶部候选栏最右侧的 **小幽灵图标（`👻`）**，候选栏即刻化身为**手写连笔草书波形条（`CurlyScribbleWaveformView`）**，墨水线圈随说话音量或敲击节奏起伏舞动！
* **实体键帽自动跳动敲字**：说话（调用安卓本机 `SpeechRecognizer` 离线语音识别）或在伴侣 App / 剪贴板触发幽灵代打时，键盘上的对应机械键帽会**自己一个个按下去、带动连杆抽动并发出清脆打字机敲击与回车「叮」声**——*“我说话，键盘里的小幽灵替我敲字！”*

### 3. 专为现代大众打磨的输入手感与习惯
* **视觉圆形，热区方形（防误触）**：视觉保留独立圆键呼吸感以露出金属连杆，底层采用零缝隙连续矩形热区 + 根据词频动态扩展高频下一字母隐形热区，盲打手感跟手不误触。
* **现代中文离线输入引擎（MIT 开源词库）**：
  * 内置 **9,500 规范单字 + 52,000 现代词组 + 9,899 高频英文词**；
  * 支持 **26 键全拼整句拼接**（如 `jintiantianqizhenhao` → `今天天气真好`）、**超级简拼**（`nhsj` → `你好世界`、`dzj` → `打字机`）、**分步选词**、**中英混输**与**本地词频自学习**；
  * 内置 **小鹤双拼 / 自然码双拼 / 微软双拼**；
  * 内置 **复古 9 宫格（T9）**：收银机风圆角宽键帽 + 左侧拼音音节筛选栏。
* **现代手势的机械化转译**：
  * **空格键滑移光标**：按住空格左右滑动即可精准移动文本光标，空格下方的**金属平衡卡扣随手指物理平移**，配合线性马达棘轮微震；
  * **按键上滑输符号**：字母键上滑直接输入数字（`1–0`）及常用中英文标点；
  * **极简顶部候选栏 + 效率抽屉（`⊞`）**：内置**打孔便签纸风离线剪贴板**（支持置顶与一键粘贴）、Emoji / 颜文字面板、独立数字行开关与单手模式。

### 4. FFT 声学标定 10 轨 WAV + 线性马达手感引擎
* 通过 [tools/generate_sounds.py](tools/generate_sounds.py) 对标真实机械打字机频谱合成 10 轨零延迟 WAV 双段音效：
  * 5 组微差随机干脆击键声（`12ms` `6.75kHz` 脆响 + `136Hz` 机身闷击）、**松手弹簧回弹嘀声（`8ms` `7.2kHz` `key_release.wav`）**、厚重 `112Hz` 空格卫星轴敲击与 `+44ms` 棘爪回落声、双棘爪退格声、`204ms` 四段级联上档换页棘轮声；
  * **回车键（`⏎`）保留灵魂棘轮归位拉链音 + 黄铜归位铃声「叮——」**！
* 适配安卓 X 轴线性马达（`VibrationEffect`），一键切换三档：**沉浸打字机 / 办公室纯震（静音）/ 深夜静谧**。

### 5. 纯净开源、绝对零网络隐私
* `AndroidManifest.xml` 中 **零 `INTERNET` 网络权限**（仅申请 `VIBRATE` 震动与可选的 `RECORD_AUDIO` 幽灵语音听写权限），杜绝任何云端上传或隐私窥探。

---

## 本地构建指南

```bash
# 1. 运行中英输入引擎单元测试
./gradlew testDebugUnitTest

# 2. 编译 Release APK
./gradlew assembleRelease
```

如需重新生成 10 轨机械音效或离线词库（仅需 Python 3.10+ 标准库，零外部依赖）：

```bash
python tools/generate_sounds.py   # 物理合成 10 轨打字机 WAV 音效
python tools/build_lexicon.py     # 拉取并编译 MIT 开源中英词库
```

## 安装启用步骤
1. 从 [GitHub Releases](https://github.com/Im-Midi/TypewriterIME/releases/latest) 下载或本地编译安装 `TypewriterIME-v1.3.0.apk`；
2. 打开桌面 **打字机输入法** App，按首页引导在系统设置中启用并切换为当前输入法（可选授权麦克风以开启 `👻` 幽灵语音代打）；
3. 直接在首页的「复古便签试打区」体验敲击、点击「👻 演示幽灵自动敲字」、空格滑移光标与回车「叮」声！

## 开源协议
本项目基于 [MIT License](LICENSE) 开源，词库致谢见 [NOTICE.md](NOTICE.md)。欢迎提交 PR 新增复古配色主题、双拼方案或机械音效包！
