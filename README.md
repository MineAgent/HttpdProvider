# MGHttpdProvider — Minecraft 客户端共享 HTTP 服务（Fabric / Minecraft 26.2 / 26.3）

提供 MineAgent 共享设置主页和本机 HTTP 服务（`127.0.0.1`，默认端口 `3420`）。**游戏启动后默认不监听**：在「选项 → 在线选项... → MineAgent... → HTTP 服务」里手动开始，或者加 `--httpd-port=<端口>` 让本次启动自动监听。26.2 单人世界从「世界选项」进入。其他模组的设置页无需开启 HTTP 即可使用。

| 前缀 | 模组 | 内容 |
| --- | --- | --- |
| `/ctl` | [mcctl](https://github.com/MineAgent/mcctl) | 控制：按键 / 鼠标 / 视角 / 截图 / Baritone / 聊天 |
| `/aif` | [AdvancedInfoFetcher](https://github.com/MineAgent/AdvancedInfoFetcher) | 只读状态：坐标 / 背包 / 聊天 / 声音 / 世界 |
| `/op` | [Craft Command](https://github.com/MineAgent/cmdCraft) | 容器操作：合成 / 快捷栏 / 熔炉 / 箱子 / 转向 |

```
GET  :3420/           当前可用的 endpoint 列表（本服务自己提供）
GET  :3420/ctl/       mcctl 使用说明
POST :3420/ctl/       执行 mcctl 命令
GET  :3420/ctl/prtsc  当前帧 PNG
GET  :3420/ctl/mouse  当前光标位置
GET  :3420/aif/info   玩家状态
GET  :3420/aif/...    AdvancedInfoFetcher 的其它只读接口
GET  :3420/op/        Craft Command 使用说明
POST :3420/op/        执行一条容器操作命令（合成/背包/熔炉/箱子/转向）
```

`GET /` 只列出**当前真的挂载了**的 endpoint：没装 mcctl 就不会有 `/ctl` 那几行。

```bash
curl http://127.0.0.1:3420/
```

## 注册 MineAgent 设置页（1.4.0 起）

在客户端入口 `onInitializeClient()` 注册一次。依赖 `httpdprovider >=1.4.0`，只需编译时引用 provider，不用写菜单 Mixin，不需要注册 HTTP 路由。

```java
import com.example.httpd.MineAgentSettings;
import net.minecraft.network.chat.Component;

// MySettingsScreen 是你实现的 Screen，构造器接收 Screen parent。
MineAgentSettings.register("example:settings", Component.literal("我的设置"), MySettingsScreen::new);
```

`register(String id, Component label, Function<Screen, Screen> factory)` 只登记入口。使用 `modid:path` 形式的唯一 ID；`httpdprovider:http` 保留，非法或重复注册会记录警告并跳过。HTTP 服务固定在首位，其他入口按 ID 排序，重新打开主页可看到新增项。

点击时才在客户端线程调用工厂，传入当前主页。每次创建新页面；子页保存 `parent`，在 `onClose()` 中调用 `minecraft.setScreenAndShow(parent)`，返回按钮也调用 `onClose()`。页面的数据和持久化由各模组管理。工厂失败时主页提示错误，详情见日志。

可选依赖：用 `FabricLoader.getInstance().getModContainer("httpdprovider")` 检查是否安装，并用 Fabric 的 `VersionPredicate.parse(">=1.4.0").test(container.getMetadata().getVersion())` 判断版本（处理 `VersionParsingException`）。通过后再加载引用 `MineAgentSettings` 的独立接入类。不要把旧版 provider 已支持的 HTTP 路由注册也放进这个版本判断。

## 启动、停止与端口（1.3.0）

* **默认不监听**。`HttpdProvider.register(...)` 只登记路径，不再顺便启动服务；游戏每次启动都从「未监听」开始。
* **选项界面**：在「选项 → 在线选项...」列表最后有 `MineAgent...` 按钮。**26.2 进入单人世界后**，请从「暂停 → 选项 → 世界选项... → MineAgent...」进入，按钮在「行为限制...」旁边。点进去可以看到当前状态和按钮：
  * 未监听时显示「开始监听」；点击后要求输入一次端口（`1–65535`），确认后按该端口开始监听。端口合法但被占用时留在输入界面用红字提示原因，可以改端口重试或取消。
  * 监听中只显示「停止监听」，点击后立即关闭端口；再开始监听需要重新输入端口。监听状态和端口都**不持久化**，每次启动游戏都从未监听、默认端口 `3420` 开始。
  * 端口输入只接受 `1–65535`，不写任何配置文件。
* **命令行参数**（加在游戏启动参数里，不是 JVM 参数）：

```text
--httpd-port 4000
--httpd-port=4000
```

  带合法参数时，游戏启动即自动监听该端口；它只对本次启动生效，不持久化。参数非法（缺值、非整数、越界）只记一条警告并保持未监听，不会悄悄改用默认端口。指定端口被占用时同样保持未监听，界面和日志会显示原因。
* **API**：`HttpdProvider.start()` 显式开始监听；`start(int)` 以指定端口开始/切换；`setPort(int)` 在内存中选择端口（监听中立即切换，不持久化）；`stop()` 只停止监听并保留登记和当前会话的端口；`isRunning()`、`port()`（当前会话选中的端口）、`listeningPort()`（实际监听端口，未监听为 `-1`）、`lastError()`。`PORT` 仍是默认值 `3420`，其他模组显示实际端口应使用 `listeningPort()`。
* 停止后再次开始不需要重启游戏：之前登记的所有前缀会在新服务器上重新挂载。启动后新登记的路径如果服务器已在监听会立即挂载。

## 窗口标题里的端口

监听成功后，游戏窗口标题会被追加当前实际端口，例如 ` - 3420` 或 ` - 4000`：

```
Minecraft* 26.2 / 26.3 - 3420
```

启动、停止、切换端口都会立即刷新标题：未监听或端口没绑上时标题原样不动（`HttpdProvider.isRunning()` 为 false，`WindowTitle.decorate` 直接返回原字符串）；监听中只有真正绑到端口的那一个实例带后缀。多开时另一个实例看着自己的日志就知道是被占了。

实现上**没有任何平台分支**，也不需要 Fabric API：

* 写标题只依赖 Minecraft 的 `Window#setTitle`；26.2 的窗口后端是 GLFW，26.3 是 SDL，所有标题
  设置都走同一个 Java 方法，所以代码里既没有 GLFW/SDL 调用，也没有 `user32!SetWindowText`、
  X11/Wayland 分支。读取原生窗口标题则因两代后端不同而完全不使用，日志只记录后缀已应用。
* 光调用一次不够：Minecraft 每次进出世界都会重新算一遍标题（`Minecraft#updateTitle` → `Window#setTitle`），
  会把后缀盖掉。所以用一个 Mixin（`com.example.httpd.mixin.WindowTitleMixin`，
  Mixin 由 Fabric Loader 自带）在 `Window#setTitle` 的参数上做一次改写：**所有**标题设置都从这里过，
  后缀不会被覆盖，重复设置也不会叠加（已经以当前 `" - <端口>"` 结尾就不再追加）。
* 窗口标题在入口点**之前**就算好了，窗口也是用它创建的（入口点跑在 `Minecraft` 构造器里，那时窗口还不存在），
  所以开始监听、停止监听、切换端口后都会把一次 `updateTitle()` 排到渲染线程上（`WindowTitle.refresh()` → `Minecraft#execute`），
  在第一个 tick、窗口已经有时执行。标题操作本来就只能在主线程做，这样也顺带满足了。

## 如何接入这个 lib（写自己的模组）

一句话：在自己的 `ClientModInitializer` 里调一次 `HttpdProvider.register(...)`，剩下的（路由、
`GET /` 索引、关游戏时的清理）都由 provider 负责。**开始监听由玩家在 MineAgent 界面或 `--httpd-port` 启动参数决定**，你的模组不需要也不应该自己启动服务。下面是完整步骤。

### 1. 拿到 API jar

HTTP API 包括 `com.example.httpd.HttpdProvider`（注册入口 + `HttpdProvider.Endpoint`）和
`com.example.httpd.PathHandler`（你要实现的接口）。1.3.0 起注册的语义仍是「登记路径」，但不再自动启动服务；
`HttpdProvider.isRunning()`、`port()`、`listeningPort()`、`start()`、`setPort()`、`stop()` 可用于查询和显式控制
（例如检测是否已开始监听）。自己构建 provider：

```bash
git clone https://github.com/MineAgent/HttpdProvider
cd HttpdProvider && ./gradlew build
# -> build/libs/httpdprovider-1.4.0.jar
```

把 `httpdprovider-1.4.0.jar` 复制进你的仓库（惯例是 `libs/`），作为 **`compileOnly`** 依赖 ——
不要把 provider 打进你的 jar，Fabric Loader 会从 `.minecraft/mods/` 加载真正的那一份。

### 2. build.gradle

```groovy
repositories {
    mavenCentral()
}

dependencies {
    // 26.1+ 不混淆，不需要 mappings
    minecraft "com.mojang:minecraft:26.3"
    implementation "net.fabricmc:fabric-loader:0.20.1"

    // provider 的 API, 只编译时用
    compileOnly files('libs/httpdprovider-1.4.0.jar')
}
```

只依赖 Fabric Loader，**不需要 Fabric API**（provider 自己也不需要）。

### 3. fabric.mod.json 里声明依赖

```json
{
	"depends": {
		"fabricloader": ">=0.19.5",
		"minecraft": ">=26.2 <26.4",
		"java": ">=25",
		"httpdprovider": ">=1.4.0"
	}
}
```

写上 `httpdprovider` 之后，玩家只装你的模组、没装 provider 时 Fabric Loader 会直接报缺少依赖，
而不是运行到一半才发现没人监听。玩家开始监听后你的前缀就会出现在 `GET /` 里。

### 4. 入口点里注册一个前缀

一个模组用一个前缀，把前缀 / 名字 / 索引条目做成 endpoint 类的常量（三个现有模组都是这个写法）：

```java
package com.example.mymod;

import com.example.httpd.HttpdProvider;
import net.fabricmc.api.ClientModInitializer;

public final class MyMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HttpdProvider.register(MyEndpoint.PREFIX, MyEndpoint.NAME, MyEndpoint.ENDPOINTS, new MyEndpoint());
	}
}
```

```java
public static final String PREFIX = "/my";
public static final String NAME = "MyMod — 一句话说明";
public static final List<HttpdProvider.Endpoint> ENDPOINTS = List.of(
		new HttpdProvider.Endpoint("GET", "/my/", "使用说明"),
		new HttpdProvider.Endpoint("POST", "/my/", "执行命令 (text/plain, UTF-8)"));
```

* 端口由玩家决定（默认 `127.0.0.1:3420`），不要自己传端口或写死端口；调用方应读取 `HttpdProvider.listeningPort()` 或界面/日志里的实际端口。
* 注册顺序无关紧要：服务启动时会把已登记的前缀全部挂载；启动后再 `register` 也会立即挂载。**`register` 本身不会启动服务。**
* 端口被占用（例如开了两个游戏）只会在开始监听时记一条错误日志并在 MineAgent 界面显示原因，不会让游戏崩；已登记的前缀保留，玩家重新点「开始监听」输入其它端口或释放端口后可重试。

### 5. 实现 PathHandler

```java
public final class MyEndpoint implements PathHandler {
	@Override
	public void handle(HttpExchange exchange, String path) throws IOException {
		try {
			if (!"/".equals(path)) {
				respond(exchange, 404, "no endpoint at /my" + path + "\n\n" + Help.text());
				return;
			}

			switch (exchange.getRequestMethod()) {
				case "GET", "HEAD" -> respond(exchange, 200, Help.text());
				case "POST" -> handlePost(exchange);
				case "OPTIONS" -> { /* Allow 头 + 204 */ }
				default -> { /* Allow 头 + 405 */ }
			}
		} catch (Exception e) {
			LOG.log(Level.WARNING, "request failed", e);
			respond(exchange, 500, "internal error: " + e + "\n");
		}
		// provider 在 handle 返回后关闭 exchange, 这里不要自己 close
	}
}
```

要点：

* `path` 是**去掉你的前缀之后**的子路径，总是以 `/` 开头：请求 `/my` 和 `/my/` 到这里都是 `"/"`，
  `/my/info` 到这里是 `"/info"`。
* **前缀按路径边界匹配**：只有 `/my` 本身和 `/my/...` 会到你这里。`/myinfo` **不是** `/my` 下的路径，
  provider 直接回 `404`，不会把它切成 `/info` 交给你。（`HttpServer` 的 context 匹配是裸字符串前缀，
  1.1.1 起 provider 在分发前自己挡掉了这种请求；别指望靠意外拼写兜住 endpoint。）
* 每次请求都由你写响应（`sendResponseHeaders` + body）；provider 只负责 `exchange.close()`。
* 你在 `handle` 里抛异常也不会让服务挂掉：provider 记一条日志并尝试回 500。不过响应头已经发出去时
  它写不了正文，所以最好还是自己 try/catch。

### 6. 线程规则（最容易踩的坑）

`handle` 跑在 provider 的 HTTP 线程池上（`httpd-http`，daemon），**不是**游戏线程：不能在这里直接
读游戏状态，更不能碰容器 / GUI。需要 `Minecraft` 状态时，把工作丢到客户端线程，HTTP 线程等结果：

```java
Minecraft client = Minecraft.getInstance();          // static, 任何线程都能读
if (client == null) { respond(exchange, 409, "client not running\n"); return; }

CompletableFuture<String> result = new CompletableFuture<>();
client.execute(() -> {                               // 在客户端(渲染)线程上执行
	try {
		result.complete(readGameState());
	} catch (Throwable t) {
		result.completeExceptionally(t);
	}
});

String body = result.get(3, TimeUnit.SECONDS);       // HTTP 线程阻塞等待
```

* `Minecraft#isSameThread()` 可以用来兼容"调用方本来就在游戏线程上"的情况。
* **一定要有超时**：客户端卡住或正在退出时，不能把 HTTP 线程永久挂死（`/aif` 用 3 秒，
  `/op` 的合成用大约 2 分钟）。
* 只读快照建议在客户端线程上一口气拼好字符串再回传；增量队列（聊天、声音这类）用 `synchronized`
  的缓冲区，让 HTTP 线程直接 drain，不必等下一个 tick（见 `/aif` 的 `LineBuffer`）。
* 需要多个 tick 才完成的任务（例如 `/op` 的合成）不要让 HTTP 线程空转：任务自己记住一个
  "完成回调 / latch"，由客户端 tick 驱动，完成时唤醒 HTTP 线程。

### 7. 不要自己起服务，也不要把非 daemon 线程留给别人

* 服务只有一份，由 provider 在玩家开始监听或 `--httpd-port` 启动时创建；你自己 `new HttpServer` 只会端口冲突。
* **你自己的线程必须是 daemon，或者退出时收干净**：JVM 只有在所有非 daemon 线程结束后才会退出，
  漏一个，Minecraft 的 post-main 看门狗 15 秒后就会写一份 `Client shutdown from post-main` 崩溃报告并
  `System.exit(-8)`。provider 只负责自己那个 `HTTP-Dispatcher`，**不会**替你收尾，也**不会**用
  `System.exit` 把这份报告藏掉——那份报告的 `Thread Dump` 分类里有每个活线程的名字和栈，点名点得到你。
* 只有确实持有需要释放的资源时（例如 mcctl 按着不放的按键、`/op` 里已经在跑的 tick 任务），
  才加一个 `Runtime.getRuntime().addShutdownHook(...)` 做清理；正常退出时的服务 teardown 交给 provider。

### 8. 约定与建议

* **前缀**：短、全小写、以 `/` 开头，注意 `TrieMap` 是排好序的，`GET /` 索引按前缀字母序展示。
* **`GET <前缀>/`**：返回使用说明纯文本 —— 人、脚本、agent 都靠它，务必写。
* **`POST <前缀>/`**：请求体是纯文本命令（`text/plain; charset=utf-8`），响应正文也用纯文本。
* **状态码**：`200` 成功、`400` 参数/命令错误、`404` 前缀下没有该路径、`405` 方法不允许、
  `409` 客户端没启动/没进世界、`413` 请求体过大、`500` 内部错误、`504` 超时。
  让调用方只看状态码就能分支，正文给人看。
* **限制请求体**：边读边限长（`/ctl` 用 64KB，`/op` 用 16KB），超了回 `413`。
* **索引**：`ENDPOINTS` 里列的每一行都会出现在 `GET /` 里，别漏；也别列没实现的路径。
* **别名路径**：给常用 endpoint 加 `.txt` / 简写别名（如 `/aif/inv`、`/ctl/mouse.txt`）很便宜，
  手工 curl 时很省事。
* **不要缓存**：provider 在把请求交给 handler **之前**就设好 `Cache-Control: no-store`，所以每个响应
  （包括 `404` / `405` 这些它自己回的）都带；你自己再设一遍也无害。

### 9. 现有实现可以抄

| 模组 | 前缀 | 入口 / endpoint | 值得参考的地方 |
| --- | --- | --- | --- |
| mcctl | `/ctl` | `McCtlClientMod` / `ControlEndpoint` | POST 命令 + JSON 回执、同步等待、PNG 与光标等二进制/只读 GET |
| AdvancedInfoFetcher | `/aif` | `AdvancedInfoFetchMod` / `InfoEndpoint` | 只读 GET、`CompletableFuture` hop 到客户端线程、增量队列 drain |
| Craft Command | `/op` | `CraftCmdMod` / `OpEndpoint` | 复用 Brigadier 命令树、异步任务完成后才回响应 |

脱离游戏先验证路由、索引和前缀边界（不需要 Minecraft）：

```bash
# provider 用 log4j2 记日志；脱离游戏跑时把 Minecraft 自带的那份 log4j-api 放进 classpath 即可
# （没有 log4j-core，log4j 会退回到 SimpleLogger，stderr 上有一行
#  "Log4j API could not find a logging provider." 属正常，provider 那几行不打印，
#  但下面这些结果照常在 stdout）。
LOG4J_API=$(ls ~/.minecraft/libraries/org/apache/logging/log4j/log4j-api/*/log4j-api-*.jar | head -1)

javac --release 25 -encoding UTF-8 -cp "$LOG4J_API" -d /tmp/httpd-verify \
  src/main/java/com/example/httpd/{HttpdProvider,PathHandler,LaunchOptions}.java tools/VerifyProvider.java tools/VerifyLifecycle.java tools/VerifyTitleRefresh.java
java -cp "/tmp/httpd-verify:$LOG4J_API" com.example.httpd.VerifyTitleRefresh  # 仅实际监听端口变化时通知刷新标题
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyProvider          # 自检路由/索引，注册后需显式 start，全过才退 0
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyProvider --serve  # 保持服务，手动 curl
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyLifecycle         # 启停、换端口回滚、登记保留、--httpd-port 解析
```

退出时的线程语义（谁负责收谁的线程、以及"不掩盖别人"意味着什么）也能脱离游戏验证，
见下面[「退出时只收拾自己的摊子」](#退出时只收拾自己的摊子)。

（你自己的 endpoint 如果依赖 Minecraft，可以像 mcctl 的 `tools/LoaderSmokeTest.java` 那样，
用真实的 Minecraft 运行时 classpath 起一个"没有游戏"的 JVM 来加载入口点并 curl；本仓库验证
`ClientExitWatcher` 用的是更省的桩类，见 `tools/stub/`。）

## 退出时只收拾自己的摊子

关游戏时渲染线程返回后，`Main` 会启动一个 post-main 看门狗：**15 秒内 JVM 还没结束**，它就写一份
`Client shutdown from post-main` 崩溃报告（里面带**全线程 dump**，有每个活线程的名字、状态、栈），
然后 `System.exit(-8)`。而 JVM 只有**所有非 daemon 线程**都结束后才会自己退出。

`com.sun.net.httpserver` 的服务带一个非 daemon 的 `HTTP-Dispatcher` 线程，是**本模组自己**留下的。
所以渲染线程（`Minecraft#getRunningThread()`）结束后，`ClientExitWatcher` 只做一件事：停掉自己的服务
（`HttpServer#stop(0)`），`HTTP-Dispatcher` 随之消失。此后如果没有别的非 daemon 线程，JVM 自己就退了，
看门狗不会开火——正常退出仍然是正常退出，也不会多出一份崩溃报告。

**它不调用 `System.exit`，也不去动别人的线程。** 别的模组留下的非 daemon 线程（Baritone 的 worker
pool 就是：`new ThreadPoolExecutor(4, MAX, 60s, new SynchronousQueue<>())`，用的默认线程工厂，所以
是非 daemon 且 core 线程不会超时退出）会让 JVM 退不掉——那是**它们的 bug**，看门狗那份带线程 dump 的
报告是**真报告**，本模组不去掩盖它：JVM 就一直等着，15 秒后 vanilla 照常写报告、照常 `-8`。

需要说清楚的取舍：

* **代价**：装了会泄漏非 daemon 线程的模组时，每次退出仍会多一份崩溃报告、退出码 `-8`。这是**如实报告**，
  不是本模组没做好——报告里的 `Thread Dump` 分类会直接点名是谁。
* **换来的是**：本模组不再替别人背锅（不会因为"强制退出"把别人的泄漏静音），也不会在自己的 teardown
  出问题时假装没事——那种情况下 `ClientExitWatcher` 会打一行 `ERROR`，把还活着的自家线程列出来。
* `ClientExitWatcher` 是 **daemon** 线程，它自己绝不会成为 JVM 退不掉的原因；provider 的
  `httpd-http` 线程池也是 daemon；唯一非 daemon 的自家线程就是那个 `HTTP-Dispatcher`，而它会被
  `stop()` 收掉。`ProviderThreads` 就是用来核对这一点的（见下）。

1.0.1 起的一处细节仍然保留：退出处理在服务启动**之前**安装，未开始监听或端口被占用时也照常生效——
`HttpdProvider::stop` 是幂等的，本模组没起服务时 teardown 什么也不做。

不需要启动客户端也能验证（`tools/VerifyExit.java` 查线程面，`tools/VerifyExitWatcher.java` 用桩
`Minecraft` 跑真的 `ClientExitWatcher`）：

```bash
LOG4J_API=~/.minecraft/libraries/org/apache/logging/log4j/log4j-api/2.26.0/log4j-api-2.26.0.jar

# 1) 线程面：JDK 真的留非 daemon 的 HTTP-Dispatcher、provider 的池是 daemon、stop() 能收干净
javac --release 25 -encoding UTF-8 -cp "$LOG4J_API" -d /tmp/httpd-verify \
  src/main/java/com/example/httpd/{HttpdProvider,PathHandler,ProviderThreads}.java tools/VerifyExit.java
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExit          # 全部 ok 才退 0

# 2) 真 watcher：clean 应约 0.5 s 自然退出（码 0），foreign 必须活到 3 s 且不掩盖
javac --release 25 -encoding UTF-8 -cp "$LOG4J_API" -d /tmp/httpd-verify \
  src/main/java/com/example/httpd/{HttpdProvider,PathHandler,ProviderThreads,ClientExitWatcher}.java \
  tools/VerifyExitWatcher.java tools/stub/net/minecraft/client/Minecraft.java
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExitWatcher clean
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExitWatcher foreign
```

`foreign` 模式的期望输出（`foreign-worker` 代表别的模组的泄漏）：

```
MARK teardown ran
MARK non-daemon threads at 1 s: [DestroyJavaVM, foreign-worker]   ← 自家的 HTTP-Dispatcher 已经没了
MARK this mod's own dispatcher is gone
MARK still alive after 3 s - the JVM was not ended for us          ← 没有强制退出，没掩盖
```

同样的 `foreign` 场景下，把 1.1.1 的无条件 `System.exit(0)` 放回去，进程会在 ~0.5 s 就结束、上面后三行
永远不会出现——那就是"掩盖"。`clean` 模式下没有任何别人的线程，约 0.5 s 自然退出、码 `0`，说明本模组的
线程确实收干净了（如果没收干净，JVM 会一直挂着，直到测试自己的 3 秒看门狗报警）。

## 构建 / 安装

需要 JDK 25（Minecraft 26.2 / 26.3 要求）。26.1 起官方代码不再混淆，所以 Loom 不需要 mappings 配置。
构建仍以 26.3 为编译目标，生成的 jar 同时支持 26.2 和 26.3。

```bash
./gradlew build      # 产物: build/libs/httpdprovider-1.4.0.jar
```

把 jar 放进 `.minecraft/mods/`，再放上要用的模组（mcctl / AdvancedInfoFetcher / Craft Command）。
**不传参数**启动时日志是下面这样，`3420` 不会被绑定；进游戏后在选项 → `MineAgent...` 里手动开始：

```
[00:20:14] [Render thread/INFO]: registered /aif (AdvancedInfoFetcher — 只读状态 (坐标/背包/聊天/声音/世界)) - not listening yet
[00:20:14] [Render thread/INFO]: registered /ctl (mcctl — 客户端远程控制 (按键/鼠标/视角/截图/Baritone)) - not listening yet
[00:20:14] [Render thread/INFO]: MGHttpdProvider is not listening at startup; use Options > MineAgent or --httpd-port=<port>
```

**带 `--httpd-port=4050`** 启动时则会自动监听并更新标题：

```
[00:20:14] [Render thread/INFO]: MGHttpdProvider listening on http://127.0.0.1:4050
[00:20:15] [Render thread/INFO]: window title now carries the " - 4050" suffix
```

在界面里点「开始监听」同样会记 `MGHttpdProvider listening on http://127.0.0.1:<port>` 并让标题带上后缀；
停止监听记 `MGHttpdProvider stopped listening on http://127.0.0.1:<port>`，标题恢复原样。1.2.1 起不再读原生窗口标题，只记录后缀已经应用。

### 日志去哪了

provider 用游戏自带的 log4j2（`LogManager.getLogger("httpd")`；log4j-api 随 Minecraft 一起来，
`build.gradle` 不用加依赖），所以这几行经过 Minecraft 的根 logger，**同时进控制台 stdout 和
`logs/latest.log`**。1.1.0 及以前用的是 `java.util.logging`：它的默认 handler 只写 stderr，又不经过
log4j，于是控制台和 latest.log 里都看不到"到底注册了哪几个前缀"——排查"模组挂上没有"时很别扭，
1.1.1 换掉了。

其余模组现在也统一了：mcctl、AdvancedInfoFetcher、MGBaritoneConnector、NoAutoPause，以及
cmdCraft / KillAura 的 HTTP 端点，都已从 `java.util.logging` 换成 log4j2 / slf4j；`WARNING`
对应 `warn`，`FINE` 对应 `debug`，所以这些警告也会进控制台和 `logs/latest.log`（`debug` 仍受
Minecraft 根 logger 的 INFO 级别限制，默认不显示）。

mcctl、AdvancedInfoFetcher 和 Craft Command 都通过 `fabric.mod.json` 的 `depends` 依赖本模组
（`httpdprovider >= 1.0`），只装它们、不装本模组时 Fabric Loader 会直接报缺少依赖。

## 目录

```
src/main/java/com/example/httpd/
  HttpdProviderMod.java   Fabric 客户端入口, 装退出处理 / 解析 --httpd-port 并按需自动监听
  HttpdProvider.java      服务 / 动态端口 / 启停与换端口 / 前缀路由 / GET / 索引 / 登记 API
  LaunchOptions.java      --httpd-port 参数解析 (不依赖 Minecraft)
  MineAgentScreen.java    共享设置主页与分页导航
  MineAgentSettings.java  模组设置页注册 API
  HttpSettingsScreen.java HTTP 服务状态、端口与启停
  PathHandler.java        模组实现的接口 (exchange, 去掉前缀的子路径)
  ClientExitWatcher.java  守候渲染线程, 客户端退出后停掉自己的服务 (不结束 JVM, 不掩盖别人的线程)
  ProviderThreads.java    核对"还活着的非 daemon 线程里有没有自己的" (无 Minecraft 依赖)
  WindowTitle.java        窗口标题后缀 (只经 Window#setTitle, 后端无关) + 启动后刷一次标题
  mixin/WindowTitleMixin.java  Window#setTitle 的参数改写 (标题每次变化都带上当前端口后缀)
  mixin/OnlineOptionsScreenMixin.java  在「在线选项」列表末尾加 MineAgent... 按钮
  mixin/WorldOptionsScreenMixin.java   26.2 单人世界的「世界选项」入口
src/main/resources/
  fabric.mod.json         模组元数据 (entrypoints / mixins / depends)
  httpdprovider.mixins.json   Mixin 配置 (client 侧 WindowTitleMixin / OnlineOptionsScreenMixin)
tools/VerifyProvider.java 脱离游戏自检路由/索引/前缀边界/no-store (--serve 可手动 curl)
tools/VerifyLifecycle.java 脱离游戏验证手动启停、换端口回滚、登记保留和 --httpd-port 解析
tools/VerifyExit.java     脱离游戏验证线程面 (JDK dispatcher / daemon 池 / stop() / ProviderThreads)
tools/VerifyExitWatcher.java  用桩 Minecraft 跑真的 ClientExitWatcher (clean | foreign)
tools/stub/net/minecraft/client/Minecraft.java  仅测试用的 Minecraft 桩, 不进 jar
```

脱离游戏验证路由层（不需要 Minecraft，退出监听只在入口点里碰）：

```bash
LOG4J_API=$(ls ~/.minecraft/libraries/org/apache/logging/log4j/log4j-api/*/log4j-api-*.jar | head -1)

javac --release 25 -encoding UTF-8 -cp "$LOG4J_API" -d /tmp/httpd-verify \
  src/main/java/com/example/httpd/{HttpdProvider,PathHandler}.java tools/VerifyProvider.java
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyProvider          # 自检路由/索引/前缀边界/no-store（先显式 start）
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyProvider --serve  # 保持服务，手动 curl
curl http://127.0.0.1:3420/           # 索引
curl http://127.0.0.1:3420/one/echo   # 前缀分发
curl http://127.0.0.1:3420/oneside    # 404：/one 的兄弟路径不属于 /one
```

退出时的线程语义也能脱离游戏验证（`VerifyExit` 查线程面，`VerifyExitWatcher` 用桩 Minecraft 跑真的
`ClientExitWatcher`）：

```bash
javac --release 25 -encoding UTF-8 -cp "$LOG4J_API" -d /tmp/httpd-verify \
  src/main/java/com/example/httpd/{HttpdProvider,PathHandler,ProviderThreads,ClientExitWatcher}.java \
  tools/VerifyExit.java tools/VerifyExitWatcher.java tools/stub/net/minecraft/client/Minecraft.java
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExit
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExitWatcher clean
java -cp "/tmp/httpd-verify:$LOG4J_API" VerifyExitWatcher foreign
```

## 安全说明

服务只绑定 `127.0.0.1`，没有鉴权。1.3.0 起默认不监听；监听期间，本机其他进程也能调用已注册的游戏控制接口。不使用时请在 MineAgent 界面点「停止监听」。

## 版本

* **1.4.0** — 开放 MineAgent 共享设置主页，新增 `MineAgentSettings.register`；原监听控制移入「HTTP 服务」子页。

* **1.3.0** — 默认不自动监听：`register` 只登记，`HttpdProviderMod` 启动时不读取端口配置；「在线选项」列表新增 `MineAgent...` 按钮和独立页面，未监听时点「开始监听」要求输入一次端口，监听中只有「停止监听」，端口和监听状态都不持久化；新增游戏启动参数 `--httpd-port 4000` / `--httpd-port=4000`，合法时本次启动自动监听且不写配置。窗口标题改用实际监听端口并随启停刷新；`GET /` 和 `HttpdProvider.listeningPort()` 反映实际端口，`PORT` 保留为默认值。新增脱离游戏的 `tools/VerifyLifecycle.java`。
* **1.2.2** — 重新验证并记录 Minecraft 26.2 / 26.3 同装集成结果；行为与依赖范围不变。
* **1.2.1** — 26.3 兼容：标题后缀只依赖 `Window#setTitle`，不再读取原生窗口标题（26.2 是 GLFW，26.3 是 SDL），
  因而同一个 jar 在 26.2 / 26.3 都能加载；`minecraft` 依赖放宽到 `>=26.2 <26.4`。
* **1.2.0** — 只做分内的事：退出时**不再 `System.exit(0)`**，也删掉了那个只为它服务的 `shuttingDown`
  标记与守护钩子。`ClientExitWatcher` 现在只做一件事——渲染线程结束后停掉自己的服务，让
  `HTTP-Dispatcher` 消失；此后 JVM 自己就会退出，正常退出不会产生任何崩溃报告。别的模组留下的非 daemon
  线程（Baritone 的 worker pool 等）本模组不再替它兜底，vanilla 的 post-main 看门狗会照常写一份带
  `Thread Dump` 的报告并 `System.exit(-8)`——那是**真报告**，1.1.1 及以前把这个场景一并静音了，等于
  替别人遮丑。新增 `ProviderThreads`（无 Minecraft 依赖，核对"还活着的非 daemon 线程里有没有自己的"，
  teardown 没收干净时打 `ERROR`）和 `tools/VerifyExitWatcher.java`（桩 `Minecraft` + 真 watcher：
  `clean` 应约 0.5 s 自然退出，`foreign` 必须活到 3 s、不掩盖）。注册与路由 API 未变，依赖方
  （`depends httpdprovider >= 1.0`）照旧可用。
* **1.1.1** — 三处"代码和文档/直觉不一致"的地方。① `dispatch` 在交给 handler 前统一设
  `Cache-Control: no-store`：1.1.0 其实只有 provider 自己的响应带，模组自己写的响应没有（README
  却承诺了）；② 前缀改成**按路径边界匹配**：`HttpServer` 的 context 是裸字符串前缀匹配，`/aifinfo`
  会被塞进 `/aif` 再切成 `/info`，等于用一个意外拼写调通了 `/aif/info`——现在直接 `404`；③ 日志从
  `java.util.logging`（只写 stderr、进不了 latest.log）换成游戏自带的 log4j2，注册 / 监听 / 标题
  这几行**同时进 stdout 和 `logs/latest.log`**。注册与路由 API 未变，依赖方（`depends httpdprovider
  >= 1.0`）照旧可用，不必重新 vendored 那个 compileOnly jar。`tools/VerifyProvider.java` 也从
  "起服务等 curl" 变成自检 + `--serve`。
* **1.1.0** — 窗口标题带上端口：服务正常起来后标题追加 ` - 3420`，一眼看出哪个实例在提供
  `127.0.0.1:3420`。用 GLFW + 一个 `Window#setTitle` 的 Mixin 实现，**没有平台分支**，也不需要
  Fabric API；端口没绑上（第二个实例）时标题不动。`HttpdProvider.isRunning()` 变成 public，
  注册 / 路由 API 未变，依赖方（`depends httpdprovider >= 1.0`）照旧可用。
* **1.0.1** — 退出处理的两处加固：在 `start()` 之前安装（端口被占用也能干净退出，1.0 时会写
  `Client shutdown from post-main` 崩溃报告并 `System.exit(-8)`）；已经在关闭中时不再抢着
  `System.exit`，不覆盖真正的失败退出码。新增脱离游戏的 `tools/VerifyExit.java`。API 未变，
  依赖方（`depends httpdprovider >= 1.0`）照旧可用，不必重新 vendored 那个 compileOnly jar。
* **1.0** — 第一个版本：`127.0.0.1:3420` 上的共享 HTTP 服务、前缀路由、`GET /` 索引、
  `ClientExitWatcher` 退出处理。

## 许可证

LGPL-3.0-only：完整文本见 [`LICENSE`](LICENSE)，其中引用的 GPL-3.0 见 [`LICENSE.GPL-3.0`](LICENSE.GPL-3.0)。
源码文件头部标有 `SPDX-License-Identifier: LGPL-3.0-only`。
