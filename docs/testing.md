# 自动测试

CI 只打签名包，不跑测试。改了代码，推送前在本地跑一遍：

```bash
./gradlew testDebugUnitTest assembleDebug
```

只跑一类：`./gradlew testDebugUnitTest --tests '*.PanelEditTest'`。第一次跑要下载 Robolectric 用的 Android 系统文件（约 200 MB）。

## 有哪些

- **逻辑测试**：配置、尺寸计算、配色、导入导出、检查更新等，不涉及界面。
- **界面测试**（2026-12-22 加）：用 Robolectric 在电脑上运行真正的 SlideX，像人一样点按、滑动、打字，再看屏幕上有什么、存下了什么。都继承 `UiTest`：

| 测试 | 管什么 |
|---|---|
| `PanelTest` | 看面板和用面板：每种卡片的内容、打开应用、开关、返回键、应用抽屉、翻页、点旁边关闭 |
| `PanelEditTest` | 在面板里编辑：添加每种卡片、改名、删除、拖动排序、并排、添加和整理图标、页面、配色、情景模式 |
| `CardSheetTest` | 卡片的设置（面板底部那块）：每种卡片有哪些选项、改了有没有存下、多高、怎么打开和关闭、打字时让位给键盘，上面的页面怎么跟着滚动 |
| `LongPageTest` | 一页内容比屏幕还长时的拖动：卡片和图标拖到屏幕上下边缘，页面跟着滚动 |
| `OtherPageTest` | 整张卡片拖到左右边缘移到别的页：什么时候翻页、什么时候不翻，落在哪里，中途松手，别的手指碰到屏幕 |
| `ColorChoiceTest` | 每个能选颜色的地方都用同一套颜色库，渐变真的画了出来，上面的字看得清，自己加的颜色到处都有 |
| `PanelServiceTest` | 边缘条、悬浮图标和它的快捷菜单、通知里的临时隐藏、启动后提前准备面板 |
| `SettingsTest` | 设置页：每页能打开和返回、总开关、触发方式、配色、多套配置、黑名单 |

## 测不到的

这些要在手机上试：画面好不好看、动画顺不顺、模糊效果，无障碍动作，别家应用的小部件，HyperOS 自己的限制，R8 处理过的 release 包。

## 写界面测试时要知道的

- 面板是服务的悬浮窗，里面不能开 `AlertDialog` / `Dialog`（手机上会闪退），要用 `PanelDialog`。Robolectric 不会报错，所以 `UiTest` 每次点按后自己检查有没有这种窗口。
- 用 `UiTest` 的 `waitForIdle()`，不用 `compose.waitForIdle()`：屏幕上没有 Compose 界面时，后者每次空等 2 秒。
- 后台线程读取的内容要用 `waitForText()` 或 `waitFor { }` 等它出现。
- 测试的屏幕高 5000 像素，一页内容放得下，不用滚动。不能再高：8192 像素以下的位置点不到。要测滚动，就像 `LongPageTest` 那样换成手机的高度。
- 点滑块时，两头各留出 10dp 以上：滑块报告的范围比能点到的宽，见 `CardSheetTest` 的 `slide()`。
- 键盘不会真的出现。要测键盘弹出后的样子，就告诉面板键盘有多高，见 `CardSheetTest` 的 `showKeyboard()`。
- 一次 `performTouchInput { }` 里面，界面不会重新排布。拖动时页面会跟着变的，要拆成很多次，每次之后让时钟走一帧，见 `LongPageTest` 的 `drag()`。
- 卡片换到别的页后，按住的 ≡ 就不在屏幕上了，之后的移动要发给整个面板（`onRoot()`），见 `OtherPageTest` 的 `pickUp()` 和 `move()`。
- 电量要测试自己发广播；系统时钟不会跟着 `pass()` 走，所以测不了「N 分钟后自动恢复」。
- 测试从没失败过时，先故意改坏对应的代码，看它会不会报错。

## 在云端运行真的 Android

想看真实系统里的样子或量速度时，云端可以开一台虚拟的 Android 14 手机（没有硬件加速，很慢，开机约 7 分钟）。脚本和步骤在项目文件 `tools/android-emulator/`。
