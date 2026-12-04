<div align="center">

# 打字机输入法 · TypewriterIME

**把精密机械打字机装进现代安卓手机——复古工业拟物美学 × 现代大众中英输入习惯 × 👻 幽灵语音代打**

[English README](README_EN.md) · [参与贡献](CONTRIBUTING.md) · [开源协议 (MIT)](LICENSE) · [第三方词库声明](NOTICE.md)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Version: v1.2.0](https://img.shields.io/badge/Version-v1.2.0-252931.svg)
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

### 1. Nano Banana 实物级 PBR 材质贴图 × 120Hz 动态弹簧摆动物理
* **镜面滚边不锈钢 × 乳白厚亚克力**：键帽、CNC 铣槽、拉丝钢连杆与带弹簧螺丝的冲压金属平衡卡扣均采用 90° 正俯视微距摄影级 PBR RGBA 精灵切片（支持零畸变三段式胶囊合成与预烘焙棚拍双层高斯软投影），平铺真实喷砂铝微颗粒机身，彻底告别扁平 2D 渐变感。
* **欠阻尼弹簧下沉 + 摇臂微摆动（The keys swing as you type）**：按下并释放任意键帽时，键帽不仅物理下沉 `+4.8dp`、投影收紧进入环境遮蔽阴影、对应列不锈钢连杆向上抽动，还带有真实的机械连杆微幅横向摆动回弹；切换 `123` / `ABC` / 九宫格时，整排键帽呈列波浪式机械起伏。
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

### 4. 10 轨物理声学合成 WAV + 线性马达手感引擎
* 通过 [tools/generate_sounds.py](tools/generate_sounds.py) 物理声学建模合成 10 轨零延迟 WAV 机械音效：
  * 5 组微差随机击键声、**松手弹簧回弹声（`key_release.wav`）**、厚重空格空腔音、退格棘轮音、上档换页连杆声；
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
1. 安装编译生成的 `TypewriterIME-v1.2.0.apk`；
2. 打开桌面 **打字机输入法** App，按首页引导在系统设置中启用并切换为当前输入法（可选授权麦克风以开启 `👻` 幽灵语音代打）；
3. 直接在首页的「复古便签试打区」体验敲击、点击「👻 演示幽灵自动敲字」、空格滑移光标与回车「叮」声！

## 开源协议
本项目基于 [MIT License](LICENSE) 开源，词库致谢见 [NOTICE.md](NOTICE.md)。欢迎提交 PR 新增复古配色主题、双拼方案或机械音效包！
