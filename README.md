# Anictl

Anictl 是 [aniflow](https://github.com/yuioto/aniflow) 的 Android 客户端，支持 Android 12L（API 32）及以上版本，内置简体中文和英文。可以查看下载、做种、历史记录和节点，预演 RSS 订阅，编辑任务 Facts。

## 从源码安装

在开发电脑上准备 Git、JDK 17 和 Android SDK。在 Android Studio 的 SDK 管理器中安装 Android SDK Platform 37.1、Build-Tools 36.0.0 和 Platform-Tools。设置 `JAVA_HOME` 与 `ANDROID_HOME`，或用本机 `local.properties` 中的 `sdk.dir` 指定 SDK 路径。首次构建需要联网下载 Gradle 和依赖。

```sh
git clone https://github.com/yuioto/anictl.git
cd anictl
./gradlew :app:assembleDebug
```

将 `app/build/outputs/apk/debug/app-debug.apk` 传到手机安装。也可以只连接一台已开启 USB 调试的设备，运行 `./gradlew :app:installDebug`。Windows 使用 `gradlew.bat`。仓库包含 Gradle Wrapper，无需另外安装 Gradle。

## 首次连接

### 1. 在 Linux 服务器上启动 aniflow

使用普通用户和 Go 1.27.4 或更高版本。已有服务可跳过安装，直接运行 `aniflow check` 确认套接字路径。更新已有服务前应停服并备份程序、配置和数据库。

```sh
git clone https://github.com/yuioto/aniflow.git
cd aniflow
mkdir -p "$HOME/.local/bin"
CGO_ENABLED=0 go build -mod=readonly -trimpath -o "$HOME/.local/bin/aniflow" ./cmd/aniflow
"$HOME/.local/bin/aniflow" init
"$HOME/.local/bin/aniflow" run
```

保持服务运行，另开一个同用户的终端，用 `"$HOME/.local/bin/aniflow" status` 验证。首次启动允许没有订阅，任务列表为空是正常的。需要开机运行或启用 RSS 时参阅 [服务端部署文档](https://github.com/yuioto/aniflow#run-on-linux)。

### 2. 给手机单独授权

1. 在服务器上运行 `"$HOME/.local/bin/aniflow" check`，记下 `Socket` 后面的完整路径。首次启动应用会进入设置，选 SSH，填写服务器主机名或 IP、SSH 端口、用户名和上述路径。SSH 端口通常是 22，42069 用于 BitTorrent。
2. 选择“私钥”，留空私钥和口令，点“在本机生成 Ed25519 密钥”。复制 **SSH 公钥**，离开设置页前先保存。授权完成前连接可能暂时失败。不要把私钥发送到服务器。
3. 在服务用户的可信终端中运行下面的命令，按提示粘贴一行以 `ssh-ed25519` 开头的公钥，按回车。此示例适用于支持 `restrict` 的 OpenSSH 服务器和默认授权文件。

```sh
umask 077
mkdir -p "$HOME/.ssh"
touch "$HOME/.ssh/authorized_keys"
chmod 700 "$HOME/.ssh"
chmod 600 "$HOME/.ssh/authorized_keys"
printf '\n' >> "$HOME/.ssh/authorized_keys"
"$HOME/.local/bin/aniflow" ssh-key >> "$HOME/.ssh/authorized_keys"
```

4. 回到应用点“测试连接”，确认成功后保存。服务端将公钥限定到当前套接字的应用接口，包括刷新订阅和修改 Facts。不要再单独追加未经限制的公钥。更换二进制路径或套接字时，按[配对说明](https://github.com/yuioto/aniflow#pair-an-android-device)替换这条授权。

### 其他连接方式和排查

- 使用已有的 SSH 账号密码或导入私钥时，远端用户须能访问套接字并运行支持 `--unix-socket` 的 curl。使用上面的受限密钥时无需 curl。应用预填的 `/run/user/1000/aniflow.sock` 只是示例，实际值以服务器为准。
- 选择 HTTP 或 HTTPS 时，填写反向代理基础地址，可包含路径前缀，客户端会追加 `/api/…`。可单独填写 Bearer 令牌。使用私有网络或带认证的 HTTPS 代理，避免公开暴露服务套接字。
- 在 Android 17 及以上，连接局域网服务器时可以从应用内设置申请“附近的设备”权限。如果系统不再弹出授权请求，可通过“前往系统应用设置”重新授权，返回应用即生效。只访问公网无需申请。

首次 SSH 连接会记录该主机和端口的主机密钥，包括测试连接。请在可信网络下完成首次连接。后续密钥不一致时会拒绝连接。确认服务器确实更换了密钥后，再使用设置中的重置功能。重置会清除所有主机的信任记录。凭据用 Android Keystore 加密后保存，未保存的草稿不会跨页面保留。

## 日常使用

- Android 13 及以上的应用内语言选项与系统的应用语言设置同步。升级时优先保留已有的系统应用语言，否则迁移旧版的选择。Android 12L 仍可在应用内切换语言。
- 总览的下载、做种和封禁数字可以进入对应的完整列表。底栏切换和从详情返回会保留搜索条件。
- 订阅预演用当前任务、历史和已处理记录评估 RSS，展示候选标题、目录及暂缓数。实际刷新会重新拉取订阅，种子元数据、去重和可用空间可能改变最终新增数量。
- 任务页的“全部”包含活动及历史任务。仅存于数据库的任务会标明未加载。详情中的 Facts 编辑使用 JSON 对象，按顶层字段合并，省略字段不会删除原值。
- 防护页支持搜索节点、按规则筛选封禁，以及手动更新服务端配置的规则库。订阅预演和规则库更新按钮仅在服务端声明支持时出现。
- 自动刷新间隔可设为 0 到 300 秒。0 关闭周期轮询。应用回到前台或更改配置后会先同步一次，离开前台会停止轮询。

## 测试与打包

```sh
./gradlew :app:test :app:lintDebug :app:lintRelease
./gradlew :app:assembleRelease :app:bundleRelease
```

连接测试用模拟器后，可运行 `./gradlew :app:connectedDebugAndroidTest`。界面测试使用内存配置和测试响应，不依赖真实订阅或服务器凭据。

Release APK 位于 `app/build/outputs/apk/release/app-release.apk`，AAB 位于 `app/build/outputs/bundle/release/app-release.aab`。当前构建使用本机调试签名，适合自用测试。不同电脑默认生成的签名可能不同，无法直接覆盖安装。正式分发前需要配置并妥善保管发行密钥。
