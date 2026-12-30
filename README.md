# CDRProbe
#此模块针对于词达人内的校园竞赛 一道题目只有10s的限制 截图搜题再回填是完全来不及的 针对这种情况开发了此模块

一个运行在 **LSPosed（libxposed API 102）** 下的微信 H5 页面探测与答题辅助模块。

- 作用域：`com.tencent.mm`（微信）
- 监控 H5：`app.vocabgo.com`（词达人）、`vocab.sflep.com`（SFL... 词汇量测试）
- 运行方式：Hook WebView 的 `loadUrl`，周期注入 JS 读取当前页面 Vue 状态中的题目，调用 OpenAI 兼容接口，在微信页面底部用 Toast 弹出答案
- 不包含任何 API Key；模型接口、模型名、API Key 由用户在客户端设置页自行填写

> 仅建议在自有账号、自有设备及获得许可的测试环境中使用。请遵守平台服务条款与当地法律。  
> 本项目使用 MIT License，见 [LICENSE](LICENSE)。

---

## 目录结构

```
AndroidManifest.xml                 现代版模块清单
build-lx.sh                         一键构建脚本（aapt → javac → d8 → 打包 → zipalign → 签名）
lxsrc/com/yg/cdrprobe/
├── Entry.java                      模块入口：Hook、轮询、调用模型、答案 Toast、可选的登录态回传
├── MainActivity.java               模块设置界面（接口地址 / 模型 / API Key / 登录态回传地址）
├── ProbeJs.java                    词达人题页探测 JS（由 js/probe_v3.js 生成）
├── SflepJs.java                    SFL TestPage 探测 JS（由 js/sflep_v1.js 生成）
├── FileLog.java                    MediaStore 文件日志（Download/DSH-Go/CDRProbe.log）
└── XposedLog.java                  日志桥
lxmeta/META-INF/xposed/
├── java_init.list                  模块入口类
├── module.prop                     libxposed 元数据
└── scope.list                      默认作用域：com.tencent.mm
js/                                 JS 探针源码
tools/gen_probejs.py                把 js 转成 Java 字符串常量类
res/values/strings.xml              应用名称
libs/                               （需自行放入 libxposed API jar，见下文）
```

## 一、环境要求

1. 已 Root 的 Android 手机（建议 Android 10+），安装 **LSPosed**（支持 libxposed API 102）。
2. 已安装微信（`com.tencent.mm`），并登录好自己的账号。
3. 一个 OpenAI 兼容的 `/chat/completions` 接口及 API Key（示例中默认空 Key，不内置任何 Key）。
4. 构建时需要：JDK 8+、Android SDK Build-Tools（`aapt`、`zipalign`）、`d8.jar`（Android Build-Tools 的 `lib/d8.jar` 或 R8 jar）、`android.jar`（API 34 平台包）、Python 3。

## 二、获取依赖并构建

### 1）准备 libxposed API 102
从 libxposed 官方发布 / Maven Central 下载 API 102 的 AAR（坐标 `io.github.libxposed:api:102.0.0`），取出其中的 `classes.jar`：

```bash
mkdir -p libs
# 示例：从 Maven Central 下载 AAR（如果网络可达）
curl -L -o /tmp/api-102.0.0.aar \
  https://repo1.maven.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.aar
unzip -p /tmp/api-102.0.0.aar classes.jar > libs/libxposed-api-102.jar
```

如该地址不可达，请从 libxposed 的 releases/源码构建取得同名 AAR，并同样取出 `classes.jar` 放到 `libs/libxposed-api-102.jar`。

### 2）构建 APK

```bash
export ANDROID_JAR=/path/to/android-sdk/platforms/android-34/android.jar
export D8_JAR=/path/to/android-sdk/build-tools/34.0.0/lib/d8.jar

# 可选：传入 uber-apk-signer.jar 则自动签名；不传则输出 unsigned APK
export SIGNER=/path/to/uber-apk-signer.jar

./build-lx.sh
```

产物：

- 已签名：`dist/CDRProbe-v1.1.apk`
- 未配置 SIGNER：`dist/CDRProbe-v1.1-unsigned.apk`（使用 Android Studio Build-Tools 的 `apksigner` 自行签名）

> `build-lx.sh` 默认使用 `aapt`、`zipalign`、`javac`、`java`、`python3`，请保证它们在 PATH 中。

### 3）修改 JS 探针后重新生成 Java 常量

```bash
python3 tools/gen_probejs.py js/probe_v3.js lxsrc/com/yg/cdrprobe/ProbeJs.java ProbeJs
python3 tools/gen_probejs.py js/sflep_v1.js lxsrc/com/yg/cdrprobe/SflepJs.java SflepJs
```

## 三、安装、配置与使用（详细步骤）

完整图文步骤见 [docs/使用教程.md](docs/使用教程.md)。核心流程：

1. **安装 APK**，打开一次 `CDRProbe` 应用（创建配置界面）。
2. 打开 **LSPosed 管理器 → 模块**，启用 **CDRProbe**，作用域勾选 **微信（com.tencent.mm）**。
3. **强行停止微信 → 重新打开微信**（模块只有在新微信进程中才会加载）。
4. 在 `CDRProbe` 中填写：
   - 接口地址：例如 `https://api.deepseek.com/chat/completions`
   - 模型名称：例如 `deepseek-flash`（以你的接口支持为准）
   - API Key：你自己的 Key（不会写进源码或本仓库）
   - 登录态回传地址（可选）：**普通答题不需要，直接留空**；只有你需要提取 token 到外部程序/服务器时才填。这不是模型接口地址，详见下文。
   点击 **保存并发送给模块**。
5. 进入微信里的目标 H5 页面：
   - 词达人：`https://app.vocabgo.com/student/`（竞赛/作业题页）
   - 等 1–2 秒，题目数据会被轮询到，模型返回后底部弹出 `答案: ...`
6. 查看日志：`/sdcard/Download/DSH-Go/CDRProbe.log.txt`（MediaStore 显示名 `CDRProbe.log` 时实际文件会带 `.txt`）。

> 配置保存后需确认微信中已加载过页面并收到配置广播；若出现 `config ack timeout ... HOST_SILENT`，重新打开微信后再点一次保存。

## 四、关键配置与行为

- `cdrprobe_cfg`（微信进程内 SharedPreferences）：接口地址、模型、API Key、可选回传地址。
- `cdrprobe_ui`（CDRProbe 应用内）：配置界面回显。
- 轮询间隔：约 1.2 秒；页面状态变化才写日志。
- 对词达人题页：从 Vue 组件读取 `topicData`，取题干、选项、题型、`topic_code`、`max_test_time` 等字段，调模型，解析 JSON 答案并用 Toast 显示。
- 拼写类题型（`topic_mode` 51–56、73）答案每 3 秒续显，直到题目切换。
### 登录态回传地址怎么填

> **普通答题用户：留空即可，完全用不到这一项。** 只有需要把词达人登录态 token 提取到自己的服务器/外部程序（PC 客户端、扫码配对、接口自动化等）时才需要填。

- **不需要登录态同步（只用答题弹答案）**：留空即可。
- **自己部署了接收服务器**：填写完整 URL，例如 `https://your.domain/api/cdr_report`；不要只填域名，也不要填模型接口地址。
- **使用别人提供的接收地址**：确认对方可信；该地址会收到你的词达人登录态 token。
- 接收端要求：能接受 `POST`、`Content-Type: application/json`，返回 2xx 即可。
- 触发时机：微信里打开词达人 H5 后，页面出现 `localStorage.CDR_USER_TOKEN` / `CDR_USER_SESSION` / `sessionStorage.CDR_LOGIN_INFO` 中的一个，模块会向该地址 POST 一次（同一个 token 只发一次）。若 `登录态回传地址` 为空，不上报也不影响答题。
- 接收到的 JSON 字段：`state`（二维码/OAuth 配对 state，可空）、`token`、`session`（localStorage JSON 字符串）、`loginInfo`（sessionStorage JSON 字符串）、`href`、`at`。
- 安全：这是登录凭证；请仅使用你自己的 HTTPS 服务，不要把地址填成陌生域名。服务端请勿公开日志。
- 快速测试：运行仓库内 `examples/cdr_report_server.py`：
  ```bash
  python3 examples/cdr_report_server.py 8080
  ```
  然后在 CDRProbe 中填 `http://<服务器IP>:8080/api/cdr_report`；保存后打开词达人页面，服务器同目录生成 `cdr_report.json`。

#### 提取 token 的完整使用方法
1. 准备一个接收端（自己的 HTTPS 服务，或测试时用 `examples/cdr_report_server.py`）。
2. 打开 CDRProbe：**接口地址**填模型接口（如 `https://api.deepseek.com/chat/completions`）；**登录态回传地址**填 `https://你的域名/api/cdr_report`；点「保存并发送给模块」。
3. 微信里打开已登录的词达人页面，等 2–5 秒；模块读到 `CDR_USER_TOKEN` 后向你的地址 POST 一次 JSON。
4. 你的服务器拿到返回的 `token`（以及 `session` / `loginInfo`），用它调用词达人接口，例如请求头 `UserToken: <token>`：
   ```text
   GET https://app.vocabgo.com/student/api/Student/Main?app_type=1&timestamp=<ms>&version=2.7.0.261109_01
   UserToken: <token>
   ```
5. 想再次回传：重启微信（模块会重置“已回传”状态），或重新登录使 token 变化。
6. 不需要提取 token 时，把「登录态回传地址」清空即可恢复为纯答题模式。

## 五、常见问题

| 现象 | 排查 |
|---|---|
| 没有弹答案 | LSPosed 中模块是否启用；作用域是否勾微信；是否强停微信后重开；CDRProbe 是否点过「保存并发送」；API Key 是否为空；查看日志 |
| `config ack timeout ... HOST_SILENT` | 微信未运行或模块未加载；先打开微信，再回 CDRProbe 点保存 |
| HTTP 400 / 接口错误 | 检查接口地址必须是兼容 `/chat/completions` 的 URL；检查模型名是否该接口支持 |
| 页面无变化或 H5 改版 | 检查日志 `JS_RESULT` / `topicFull` 字段是否仍存在；必要时更新 `js/probe_v3.js` |
| 日志文件找不到 | 路径为 `/sdcard/Download/DSH-Go/CDRProbe.log.txt`；MediaStore 下显示名可能为 `CDRProbe.log` |
| `no draw-over-apps permission` | 仅影响状态胶囊叠加显示，不影响答案逻辑 |

## 六、安全与隐私

- 本仓库**不含**任何 API Key、Token、Cookie、日志或用户数据。
- 你在 CDRProbe 界面填写的 API Key 仅保存在本机（应用 SharedPreferences、以及发送给微信进程的配置中），请使用单独的低权限 Key，不要提交到任何仓库或分享日志。
- `CDRProbe.log.txt` 可能包含页面文本；对外分享前请自行脱敏。
- 登录态回传会发送 token 等凭据，仅在你自己的可信服务器上使用。

## 七、致谢 / 依赖

- [libxposed API](https://github.com/libxposed/api)（本仓库不包含其 jar，请按上文自行获取）
- 其余代码为本项目原创，MIT License。
