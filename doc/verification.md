# 首版验证记录

验证日期：2026-11-05。

## 构建

- `./gradlew assembleDebug`：通过。
- `./gradlew lintDebug`：通过，无错误；剩余警告涉及备份配置、封面绘制时对象分配和存储空间检查建议。
- 上传页面 JavaScript：`node --check` 语法检查通过。

## Android 13 模拟器

- 安装 APK、启动首页，检查首页与全屏播放器截图。
- 启动局域网接收服务，用 ADB 端口转发进行 HTTP 集成验证。
- 缺少或错误 token 返回 403。
- 上传页返回 200，包含文件选择入口。
- 不支持扩展名、伪音频文件返回 415。
- 非同源上传返回 403。
- 生成的 30 秒 WAV 测试音频上传返回 201。
- 确认文件保存于 `files/music/`，目录没有无效音频和临时文件。
- 确认音乐库显示歌曲标题、时长，并能进入播放界面。
- 系统媒体会话显示播放状态；切回系统首页后播放服务保持前台运行。
- 系统媒体暂停指令成功，媒体会话转为暂停。
- App 进入后台后接收端口断开。
- 测试期间未发现 AndroidRuntime 崩溃日志。

上传协议测试脚本：`scripts/smoke_upload.py`。

## 尚未验证

真实手机与电脑的 Wi-Fi 互通、不同厂商后台限制、所有音频编码、物理耳机断开与来电音频焦点、Android 8–12 及 14+、浏览器拖放与进度的完整 UI 自动化。当前测试使用接口验证网页上传协议。

# v1.2 参考图功能与 Android 16 升级验证

## 构建与平台

- compile/target SDK 36；APK versionCode 3、versionName 1.2。
- JDK 17、Gradle 8.13、Android Gradle Plugin 8.11.1。
- `assembleDebug assembleDebugAndroidTest lintDebug` 通过，Lint 无错误（仍有静态绘图对象分配、工具版本与空间检查建议）。
- Android 16 / API 36 ARM64 模拟器正常安装并启动，无旧版目标 SDK 警告；系统栏和底部手势区域有正确边距。
- Android 13 上验证 API 36 APK 可覆盖安装，原 App 音乐文件夹内容保留。

## 已执行的 UI/协议检查

- 欢迎页、首页、上传页；上传地址严格为 5 位数字 token。
- 在 Android 16 执行 HTTP 上传脚本：页面、有效音频、无效音频、不支持扩展名、错误 token、跨站请求。
- 歌曲/歌手/专辑/文件夹四种分类；App 音乐文件夹能找到上传歌曲。
- 添加收藏、添加到歌单、新建歌单、重命名，列表与详情正确显示。
- 全屏播放器、均衡器、播放设置、播放模式选择、六套主题选择。
- 已检查实际页面截图，存于 `doc/screenshots/v1.2/`。

## 设备集成检查

测试入口：`app/src/androidTest/java/com/xyu/music/FeatureChecks.java`。

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/Local-Music.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# 先上传一首测试音频，再运行；请只在测试模拟器执行。
adb shell am instrument -w com.xyu.music.test/com.xyu.music.FeatureChecks
```

已验证歌单持久化/重命名/删除、搜索历史去重、真实淡入淡出、Equalizer 的预设与自定义增益、LRC 时间戳解析、ZIP 备份与恢复（音乐不重复）。定时停止检查结果见后续记录。

## 未覆盖的设备差异

实体手机的 Wi-Fi 网络隔离、厂商后台省电限制、所有编码、蓝牙/USB 物理输出、物理耳机拔出和来电场景仍需真机验证。均衡器频段随设备而异，测试设备为 5 段。备份测试走真实 ZIP 与恢复逻辑，但未自动操作所有文件提供商的系统选择器。浏览器上传协议已测试，浏览器完整拖放交互未做自动化。

定时停止最终结果：通过。一分钟计时到期后，实际播放器进入暂停状态，计时状态清零。完整 FeatureChecks 输出为 `All feature integration checks passed.`。

最终覆盖安装检查：Android 13 与 Android 16 均安装成功，原音乐保留；设备包信息确认 `versionCode=3 minSdk=26 targetSdk=36 versionName=1.2`。

# v1.2.1 播放波形修复

- 原因：旧 Wave 只绘制固定正弦图案，没有播放时间输入与帧刷新。
- 新 PlaybackWaveView 按播放位置更新相位，在可见且播放时以约 30 fps 刷新；暂停静止，隐藏/移除时清理回调。没有增加录音权限；这是播放状态装饰动画，不是真实采样频谱。
- 构建和 Lint 通过。
- Android 16 设备测试读取实际屏幕波形区域像素：播放时两帧不同，暂停后两帧相同；拖动进度更新相位，继续播放恢复动画；离开页面和后台状态无残留动画回调，返回后恢复。
- 专项命令：`adb shell am instrument -w -e waveform true com.xyu.music.test/com.xyu.music.FeatureChecks`。
- 结果：`All waveform checks passed.`
- APK：versionName 1.2.1，versionCode 4，targetSdk 36。

# v1.2.4 迷你播放器火焰与关闭按钮

- 火焰采用可复用 Path 和渐变绘制，复用播放动画的时间与可见性调度；没有新增录音权限。
- Android 16 实际屏幕像素检查通过：播放变化、暂停稳定、拖动/继续播放更新、离开/返回/后台正确管理回调。
- 通过实际“关闭 App”按钮验证：播放服务销毁、上传接收关闭、播放通知移除、Activity 退出、音乐文件保留。
- 专项命令：`adb shell am instrument -w -e flame true com.xyu.music.test/com.xyu.music.FeatureChecks`。
- 构建、Lint 和专项设备测试通过。测试重开页面采用 CLEAR_TASK 避免 startActivitySync 等待已存在 Activity。
- 版本 1.2.4（versionCode 7），截图 `doc/screenshots/mini-flame-v1.2.4.png`。

# v1.2.6 恢复 App 内迷你播放器

- 恢复封面、标题、播放/暂停、下一首，移除 App 内火焰与关闭按钮；保留四项底部导航。
- 构建、Lint 通过；Android 16 覆盖安装并检查实际截图和 UI 层级，确认没有“关闭 App”按钮，播放控制保留。
- 通知栏的系统波形未改动：Android SystemUI 自行绘制 SquigglyProgress，普通应用未获得替换此 Drawable 的公开接口。火焰静态封面替代方案等待用户选择。
- 截图：`doc/screenshots/mini-restored-v1.2.6.png`。

# v1.2.7 通知栏火焰封面与关闭按钮

- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 专项设备测试通过：MediaSession 与通知均有静态火焰封面；暂停/恢复保留封面和歌曲信息；系统关闭动作销毁服务、移除通知，音乐文件不变。
- 专项命令：`adb shell am instrument -w -e artwork true com.xyu.music.test/com.xyu.music.FeatureChecks`。
- 实际通知栏截图确认火焰背景、系统波形与右下角 × 按钮：`doc/screenshots/notification-flame-v1.2.7.png`。
- 版本 1.2.7（versionCode 10）。

## v1.2.8 正在播放导航

- 底部导航顺序：首页、音乐库、正在播放、播放列表、设置。
- 正在播放页保留底部导航和选中状态，不重复显示迷你播放器；未选歌曲时提供音乐库入口。
- Android 16 实际点击验证：导航顺序、无歌曲提示、跳转音乐库、从首页返回当前歌曲和选中状态均通过。构建与 Lint 通过。
- 截图：`doc/screenshots/home-nav-v1.2.8.png`、`doc/screenshots/playing-nav-v1.2.8.png`。

## v1.2.11 真实音频波形

- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 专项 waveform 测试通过：播放实际 PCM 有声—静音—有声样本，验证有声振幅、静音收平、seek 后恢复。
- 暂停画面稳定且释放 Visualizer；恢复、切歌绑定正确音轨；离开/返回页面和后台正确释放/恢复，后台音乐继续。
- 命令：`adb shell am instrument -w -e waveform true com.xyu.music.test/com.xyu.music.FeatureChecks`（测试设备需授予 RECORD_AUDIO）。
- 最终构建复测通过。实际 UI 验证未授权可播放、说明对话框、系统录音授权以及授权后入口消失；未授权不调度波形刷新。

## v1.2.12 三星关闭按钮适配

- 构建与 Lint 通过；Android 16 模拟器专项 artwork 测试通过。
- 验证三星分支发布顺序为循环、关闭；非三星仍仅关闭。验证循环动作实际切换模式且不中断播放，关闭动作销毁服务并移除通知、保留音乐。
- 测试覆盖配置与 MediaSession 动作；模拟器不是 One UI，不能代替 Flip 7 实机确认最终左右位置。

## v1.2.13 歌曲信息编辑验证

- 构建、Lint、Android 16 editor 专项测试通过。
- 实际编辑 Activity 校验空名称拒绝；向图片返回处理传入测试图片，验证 1600×1200 缩至 800×600，保存名称/歌手/专辑/封面，重新扫描后保留。
- 正在播放的曲目名称与 MediaSession 同步且播放未中断；取消不保存；ZIP 恢复自选封面；恢复原封面正常。
- 专项命令：`adb shell am instrument -w -e editor true com.xyu.music.test/com.xyu.music.FeatureChecks`。

## v1.2.14 上传域名验证

- 构建、Lint、Android 16 uploadName 专项测试通过。
- 真实发送 mDNS A 查询并收到设备 IP；带单词 Host 的 HTTP GET 返回 200，错误 token 返回 403。
- 修正提前显示域名问题：只有主机公告完成才公布地址。停止后 HTTP socket、DNS 实例与组播锁均释放。
- 命令：`adb shell am instrument -w -e uploadName true com.xyu.music.test/com.xyu.music.FeatureChecks`。此测试在模拟器内发送实际 UDP 查询，未代替 Flip 7 与电脑间的真实 Wi-Fi 网络测试。
- 实际 UI 显示 .local 地址和五位 token；上传回归通过认证、非法扩展名、无效音频、跨源拒绝与有效 WAV 上传。截图 `doc/screenshots/upload-hostname-v1.2.14.png`。

## v1.2.16 网页编辑验证

- assembleDebug 与 lintDebug 通过。
- `scripts/smoke_web_edit.py`：实际 HTTP 编辑名称/歌手/专辑和 PNG 封面；1200×900 缩到 800×600；恢复原封面、空名称/无效图片拒绝、错误 token/跨源请求拒绝、路径越界拒绝通过。
- 原上传回归测试通过：合法 WAV、非法格式、无效音频与跨源拒绝。
- Chrome 浏览器自动化通过：编辑/取消，实际文件输入和封面保存，刷新后持久化，断网模拟下保留输入并重试，HTML 字符按文本显示，390px 手机布局无横向溢出。
- Android 音乐库 UI 已显示浏览器保存的新名称。截图：`doc/screenshots/web-editor-v1.2.16.png`、`doc/screenshots/web-editor-mobile-v1.2.16.png`。

## v1.2.17 路径 token

- 构建和 Lint 通过；上传和网页编辑 HTTP 回归、真实 Chrome 编辑与图片保存均通过。
- 验证 `/五位token` 和带尾斜杠首页可访问，无 token、错误 token、额外 token 字符、旧 query-token 地址返回 403；跨源拒绝保留。
- 上传 URL 与备用 IP 均不再带问号，前端全部接口使用同一路径前缀。

## v1.2.18 网页标签验证

- 构建、Lint 通过；真实 Chrome 验证默认上传、点击/键盘切换、歌曲编辑弹窗保留。
- 实际 WAV 上传中切换到音乐标签，上传完成后列表显示新歌；返回上传标签仍保留成功状态。
- 390px 布局无横向溢出；截图 `web-upload-tab-v1.2.18.png` 与 `web-library-tab-v1.2.18.png`。

## v1.2.19 文件夹复制

- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 测试模拟器运行 `am instrument -w -e copy true com.xyu.music.test/com.xyu.music.FeatureChecks` 通过。
- 验证批内及再次复制跳过重复、同名不同内容保留、源文件字节不变、名称保留、无效音频失败并清理临时文件。
- 验证播放列表筛选按真实 App 文件路径判断，不依赖“App 音乐”显示名称；外部文件被排除。
- 未在 Samsung Flip 7 真机执行本次测试。

## v1.2.20 App 音乐删除

- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 模拟器 `-e delete true` 集成验证通过：外部文件拒绝删除，App 文件删除及歌单/收藏/最近播放/自定义信息/歌词清理，当前/非当前/重复队列项移除，最后一首移除后停止并撤销通知。
- UI 验证：音乐库 → 文件夹 → App 音乐 → 歌曲更多 → 删除音乐文件，确认提示明确，取消返回列表。
- 未在 Samsung Flip 7 真机验证。

## v1.2.21 文件名排序

- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 模拟器 `-e sort true` 验证 A–Z 排序忽略大小写与 UUID 存储前缀，并验证实际 App 扫描顺序和网页音乐接口顺序一致。
- 文件夹复制时读取 MediaStore 的 DISPLAY_NAME，保留文件名供排序使用。

## v1.2.22 显示歌名排序修复

- 原文件名可能与显示歌名不同，旧复制文件也可能使用数字名称；改为按 TrackEdits 生效后的显示歌名排序，App 和 Web 使用同一个比较器。
- App 文件夹每次渲染重新排序，网页编辑完成重新获取有序列表；忽略大小写和重音差异。
- 构建和 Lint 通过。Android 16 模拟器排序测试以截图的十首歌名配上随机 UUID + 数字文件名复现，验证 Abi/Always/Ava/Cavalleria/Chandelier/Close/Come/Encore/facile/The 顺序。
- 验证重命名为 aardvark 后排到最前，以及 App 扫描和 Web 列表在改名前后顺序一致。

## v1.2.23 音乐库歌曲范围

- “音乐库 → 歌曲”使用 App 路径筛选后的列表，数量、行点击播放队列与空状态一致，保留显示歌名排序。
- 文件夹浏览及复制入口保留。
- assembleDebug 与 lintDebug 通过；本次未执行真机验证。

## v1.2.24 歌手、专辑范围

- 音乐库的歌曲、歌手和专辑统一使用 App 音乐列表，计数、分组详情和播放全部均限定此范围；文件夹标签保留完整扫描结果以供复制。
- App 音乐为空时显示导入或从其他文件夹复制的提示。
- assembleDebug、lintDebug 通过；本次未执行真机验证。

## v1.2.25 通知白方块修复

- 原 setSmallIcon 使用含全画布不透明紫色矩形的启动图标，系统单色着色会产生白方块。
- 改用独立透明背景、白色音符矢量 ic_notification_music；启动图标不变。
- assembleDebug 与 lintDebug 通过；Samsung One UI 顶部播放胶囊尚未真机验证。

## v1.2.26 首页随机封面卡片

- 首页“我的音乐”后台读取 App 音乐真实封面（自定义封面或内嵌封面），每 8 秒随机轮换并淡入展示歌名、歌手；有其他候选时不连续重复。无候选时保留默认入口。
- 点击播放当前展示歌曲，播放队列限定 App 音乐；离开首页、后台或销毁时取消定时任务并丢弃过期封面结果。
- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 模拟器 `-e hero true` 验证：排除外部音乐及无封面歌曲、选择不重复、实际等待自动轮换、点击播放对应歌曲、离开首页清理卡片引用。

## v1.3.0 英语与法语

- 新增共享界面翻译表，默认英语；Settings → Language 可选择 English、Français、简体中文，选择立即持久化。主题保持第一项。
- 本地化主界面、歌曲编辑、菜单/弹窗、权限解释、播放通知及错误提示。内部页面/播放模式/主题等存储键保持兼容；用户填写的歌曲信息和歌词不翻译。
- 网页跟随 App 语言，英文和法文 HTML 从原模板及同一翻译表生成；网页动态提示、弹窗和无障碍标签一并翻译。
- 底部导航拆分图标与单行标签，文字自动缩放，法语 Bibliothèque 不截断。
- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 `-e language true`：默认英语、英法主要页面、音乐库四个分类、网页文字覆盖、通知动作、选择保存、主题/播放模式/歌单保留验证通过。
- 实际 UI 点击英语/法语切换并强制停止重启，语言保留。截图 settings-en-v1.3.0.png、settings-fr-v1.3.0.png。
- Chrome 实际访问法语上传页，上传 WAV、编辑含法语重音的歌名并保存成功；英语页标签与空状态正常；390px 宽度两种语言无横向溢出，无 JavaScript 错误。截图 web-fr-v1.3.0.png、web-en-v1.3.0.png。
- Samsung Flip 7 真机未测试。

## 0.1（versionCode 35）歌词自动滚动

- 播放页增加固定高度的多行歌词区域，当前句高亮并自动居中；读取实际播放进度，支持暂停和前后跳转。保留隐藏滚动条及独立导入/清除入口。
- LRC 支持多时间标签、毫秒、整体 offset、相同时间的多行歌词；无时间戳的 TXT 只手动滚动。
- 手动滑动后短暂暂停自动定位；离开页面清理待执行滚动回调。
- assembleDebug、assembleDebugAndroidTest、lintDebug 通过。
- Android 16 `-e lyrics true` 验证实际播放自动滚动、当前句高亮、暂停静止、向前/向后 seek 后定位，以及 TXT 与清除歌词场景。

## 0.1（versionCode 36）歌词动画样式

- 移除歌词区域背景及描边，与播放页背景融合。
- 当前句在 320ms 内放大至 1.16 倍并渐变为主题高亮色，其他句子恢复原尺寸并淡化。两侧预留空间避免放大后裁切，离开页面取消动画。
- 构建与 Lint 通过；Android 16 歌词集成测试确认背景为空、当前句放大及上一句恢复，并回归自动滚动、暂停和前后跳转。

## 0.1（versionCode 37）统一卡片样式

- 新增共享 CardStyle：无描边圆角、顶部柔光渐变、轻阴影及按压反馈，随主题配色。
- 应用于首页快捷入口、设置项/开关、音乐库与歌单分组、迷你播放器、上传面板、均衡器预设及滑杆区、歌曲编辑表单；地址/搜索输入采用内嵌表面，歌词保持透明无框。
- 主背景降低中间亮度，开关轨道跟随主题；保留主操作与选中预设的亮色渐变。
- assembleDebug、lintDebug 通过；模拟器实测切换主题、设置、音乐库、均衡器、上传及编辑页面，取消编辑未更改歌曲。
- 已查看 settings、equalizer、editor 截图，法语长文字未溢出。截图保存在 doc/screenshots/cards-*-0.1.png。

## 0.1（versionCode 38）滚动内容越界修复

- 卡片阴影调整放宽了父容器裁切，导致长列表绘制到固定底部区域。主页面根布局恢复裁切，所有主页面共享的 ScrollView 明确裁切到布局边界。
- 歌曲编辑页同样限定滚动内容边界，保护底部保存/取消按钮。卡片内部阴影仍保留。
- assembleDebug、lintDebug 通过。
- 新增 scripts/smoke_scroll_bounds.py：在 Android 16 上滑动首页、音乐库、播放列表、设置，对滚动前后底部区域解码像素进行比较，四页均保持一致。首页内容确实发生滚动。
- 已查看修复后的截图 doc/screenshots/bottom-clipping-fixed-0.1.png，无列表内容穿透到底部导航。

## 2026-11-07 Web 备份与恢复

- 手机设置与欢迎页恢复入口改为打开 Web 接收页；网页新增中英法三语“备份与恢复”标签。
- `GET /<token>/backup` 使用 chunked ZIP 下载，不在手机生成 ZIP 文件；`PUT /<token>/restore` 流式接收、解压并校验，完整上传后再应用设置。
- Android 16 专用模拟器集成测试通过：下载响应与 ZIP 条目、恢复音频字节一致、设置恢复、重复恢复不增加文件、错误 token、跨站 Origin、路径穿越、HTTP body 截断、暂存目录清理。
- 测试入口：`adb shell am instrument -w -e webBackup true com.xyu.music.test/com.xyu.music.FeatureChecks`。
- 大于 2 GB 的真实备份、低存储设备及真实 Wi-Fi 长时间传输尚未实测。

## 通知栏返回原页面

Android 16 模拟器执行 `am instrument -w -e notificationReturn true com.xyu.music.test/com.xyu.music.FeatureChecks` 通过：点击通知复用已有主页面，停留在设置页时不返回首页；已打开的歌曲编辑页面及未保存文本保留。构建与 Lint 通过。

### 系统 mini 播放器与歌单详情返回

Android 16 模拟器再次执行 `am instrument -w -e notificationReturn true com.xyu.music.test/com.xyu.music.FeatureChecks` 通过：媒体会话和通知使用相同的返回 PendingIntent；进入歌单详情、退到桌面后调用媒体会话返回入口，仍显示原歌单；Activity 重建后保留歌单名称及返回播放列表的导航记录；编辑页未保存文本保留。构建与 Lint 通过。实体设备的系统 mini 播放器点击仍需验证。
