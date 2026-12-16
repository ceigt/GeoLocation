# 公开发布说明

本文用于将 GeoLocation 发布到 GitHub，并提交至 LSPosed 模块仓库。源码仓库为 <https://github.com/ceigt/GeoLocation>，包名为 `io.github.ceigt.geolocation`。

## 发布前安全检查

发布前确认下列文件和信息没有进入 Git 暂存区：

- `local.properties`（包含 `BAIDU_WEB_AK`）
- `keystore.properties`、`keystore/`、`*.jks`、`*.keystore`、`*.p12`
- 密码、Token、私钥、账号、服务器地址及其他个人资料
- 构建产物目录 `app/build/`、`.gradle/`、`.kotlin/`

可在 PowerShell 中检查：

```powershell
git status --short
git check-ignore local.properties keystore.properties
git diff --cached --check
```

`local.properties` 与 `keystore.properties` 应显示为已忽略。若曾意外公开密钥或密码，请立即在对应服务端轮换，而非仅从仓库历史中删除。

## 首次上传 GitHub

在项目根目录执行。以下命令只暂存、提交并推送当前项目；请先自行核对 `git status` 输出。

```powershell
git remote set-url origin https://github.com/ceigt/GeoLocation.git
git branch -M main
git add .
git status
git commit -m "Prepare GeoLocation public release"
git push -u origin main
```

如果希望先保留现有 `self-development` 分支，可将最后两行改为：

```powershell
git commit -m "Prepare GeoLocation public release"
git push -u origin self-development
```

随后在 GitHub 创建 Pull Request 合并到 `main`。不要在未检查 `git status` 的情况下直接执行 `git add .`。

## 版本与 GitHub Release

版本号由 `app/build.gradle.kts` 计算：`major.minor.patch` 映射为 `major * 10000 + minor * 100 + patch`。因此 `1.0.0` 的 `versionCode` 是 `10000`。

LSPosed Release 标签固定采用：

```text
versionCode-versionName
```

例如首次公开版本：

```text
10000-1.0.0
```

建议在 GitHub Release 中使用：

```text
标题：GeoLocation 1.0.0
标签：10000-1.0.0
附件：GeoLocation-1.0.0-YYYYMMDD.apk
```

APK 必须使用你自己的正式签名。没有 `keystore.properties` 的本地 Release 保持未签名，不能作为可安装的正式发布包。

## GitHub Actions 自动构建

使用「Verify changes」进行构建。普通候选构建和拉取请求不使用正式签名密钥。仓库所有者向 `fixes/signed` 或 `main` 推送或在这些分支上手动运行时，测试和 Lint 通过后，独立签名任务下载本次构建生成的 APK，核对包名、构建类型和签名证书，生成保留 14 天的 `signed-apk-<提交哈希>` 附件。附件包含可安装的 APK 和 SHA-256 文件，不会自动创建 Release。

在 GitHub 仓库 Settings → Environments 中将 `android-signing` 限制到上述两个分支，使用环境 Secrets 保存以下四项。不要把签名材料存入普通变量、工作流文件、构建产物或构建日志。保留离线备份，保护有权推送签名分支的账号，审核工作流变更。

- `GEOLOCATION_KEYSTORE_BASE64` 保存正式密钥库的 Base64 数据
- `GEOLOCATION_KEYSTORE_PASSWORD` 保存密钥库口令
- `GEOLOCATION_KEY_ALIAS` 保存密钥别名
- `GEOLOCATION_KEY_PASSWORD` 保存密钥口令

测试通过后，再单独决定是否发布。手动执行「Build and attach release APK」时，从 `main` 运行，指定已经存在的版本标签，上传目标必须是草稿。地图凭据由用户在设备上配置。

## 提交 LSPosed 模块仓库

1. 确认公开 GitHub 仓库默认分支已包含 `README.md`、`SUMMARY`、`SOURCE_URL`、`LICENSE`，并已有带有效 APK 附件的 GitHub Release。
2. 打开 <https://modules.lsposed.org/submission/>，提交包名 `io.github.ceigt.geolocation`。
3. 按页面提示在 `Xposed-Modules-Repo/submission` 创建提交；机器人会创建对应包名仓库并邀请维护者。
4. 在创建的模块仓库中保留同步的 `README.md`、`SUMMARY`、`SOURCE_URL`、`LICENSE`，并按 `versionCode-versionName` 标签提交后续 Release。

提交描述建议：

```text
GeoLocation — Android Xposed/LSPosed location simulation module for lawful testing.
```

## 合规提示

公开仓库与 Release 仅应描述合法、已授权的测试、开发调试和学习研究用途。不要将项目宣传为绕过规则、虚假签到、获得不当利益或侵犯他人权益的工具。
