# 中文（简体）支持

Thor AoK 的中文支持分三层，全部免费、开源，不用任何商业字体。

## 一、命令面板和启动器：跟随系统语言

`android/app/src/main/res/values-zh/strings.xml` 是简体中文翻译，
覆盖全部字符串（命令面板的资源、编队、页面，启动器的提示）。
Android 系统语言设为中文时自动生效，不用任何设置。

面板字体：`ThorDeck.java` 会先试 `assets/fonts/` 里的 Noto Sans SC，
没有就用系统 serif 字体，中文字符由系统自带的 CJK 字体
（Thor 上是 Noto Sans CJK）兜底显示。启动器不指定字体，
直接用系统默认字体显示中文。

## 二、游戏内文字的字体：Noto Sans SC（免费，OFL 协议）

### 为什么选这个字体

Noto Sans SC 是 Google 的免费开源中文字体（SIL Open Font License，
可自由使用、分发、修改），笔画清晰、字怀开阔，小字号下也好认。
它的常规体（Regular 400）即使在引擎的 1-bit 单色渲染下，
8–12pt 的汉字笔画也不会糊成一团；粗体文件单独提供，
需要时用描边加粗模拟，不依赖系统字体。

**没有用微软雅黑**：它是微软的商业字体，禁止随仓库、APK 或
数据包分发。仓库里没有任何雅黑文件，也不接受雅黑文件。

### 字体文件从哪来（仓库里没有，需要你自己放）

字体文件不进 git、不进 APK、不进数据包。请自己下载：

- 首选：[Noto Sans SC（Google Fonts）](https://github.com/google/fonts/tree/main/ofl/notosanssc)，
  取 `NotoSansSC[wght].ttf`（可变字体，默认就是常规体）或
  [Noto CJK](https://github.com/notofonts/noto-cjk) 的
  `NotoSansSC-Regular.otf` / `NotoSansSC-Bold.otf`（静态版）。
- 放到下面任一位置，引擎启动时按顺序找，第一个找到的生效：
  1. 桌面：`original_game_1999/SYSTEM/FONTS/NotoSansSC-Regular.otf`
     （粗体同目录放 `NotoSansSC-Bold.otf`）
  2. Android：打包后 `OpenAoK-data/fonts/NotoSansSC-Regular.otf`
     （`package_data.py` 打包时如果在本机找得到，会自动复制过去；
     也可以打包后手动放进 `OpenAoK-data/fonts/`，再走启动器的
     文件夹校验——manifest 是打包时生成的，事后加文件会被
     校验拒绝，请在打包前放好）

### 引擎是怎么用它的

`src/rendering/Text.cpp` 里，某个字体的字形表里没有某个字符
（所有拉丁字体都没有汉字）时，会按需打开同字号的 Noto Sans SC
来画这个字，再按 CJK 字体的 advance 排版和量宽度。
找不到字体文件时行为和原来一样：中文显示为空白，不会崩溃，
拉丁文字不受任何影响。

已知限制：

- 1-bit 单色渲染：8pt、9pt 的小字汉字笔画密，个别字可能发虚，
  属于渲染方式本身的限制，不是字体问题。
- 图集上限：所有字形共享一张 2048×2048 的图集；中文常用字
  几千个，长时间游戏可能把图集塞满，塞满后新字显示为空白。
  遇到时重启游戏即可清空图集。
- 基线：CJK 字形借用拉丁字体的基线画，上下可能差一两个像素。
- 换行：`Wrap` 只在空格处断行，中文没有空格，一长串中文
  会独占一行；界面文案请保持简短。

## 三、游戏内中文文本：`--lang zh`

游戏内文字全部来自 `strings.json`，由你自己的 HD 副本生成：

```sh
python3 android/package.py --hd "<path to>/steamapps/common/Age2HD" --lang zh
```

`--lang` 就是 HD 文件夹 `resources/` 下的语言文件夹名。
**先确认你的 HD 副本里有没有中文**：

```sh
ls "<path to>/steamapps/common/Age2HD/resources/"
```

如果里面没有 `zh`（或类似的中文文件夹），说明这份 HD 没有中文
字符串，第三阶段做不了——这是 Steam HD 副本自带的限制，
不是本项目能翻译出来的。中文字符串有几千条，本项目不手写翻译；
只有你自己的 HD 副本里有中文文件，`extract_language.py` 才能
把它转成中文 `strings.json`。

只想生成中文 `strings.json`（不重新打包）也可以：

```sh
python3 tools/data/extract_language.py "<Age2HD>/resources/zh/strings/key-value/key-value-strings-utf8.txt"
```

注意：

- 战役文本、AI 脚本、地图名等不在 `strings.json` 里，仍是英文。
- 换了中文 `strings.json` 之后，字体必须是上面第二层的
  Noto Sans SC，否则中文字符全部显示为空白。
- 字体表（strings.json 里 id 110–211 的字体名、字号）不要手工改，
  引擎的回退逻辑会自动处理汉字，不需要把字体名改成中文。
