# GeoLocation 3.0.0 候选版维护说明

## 配置与服务

- App 创建并共享 PreferencesRepository、PlaybackCoordinator 和播放状态。地图与设置页从同一份状态判断当前模式、启动中和运行中。
- PreferencesRepository 负责配置读写。涉及服务的修改由 PlaybackCoordinator 串行处理，保存成功后再按已保存的模式同步 Mock Provider。新增入口也应走同一流程。
- BroadcastControl 管理外部控制开关与组件启用状态。保留签名权限和默认关闭策略。

## 地图页面

- 三家地图模板共用 assets/map/map_runtime.js。改动通信协议时，检查三个模板和 WebMapController。
- 页面进入后台后暂停交互，丢弃待执行的搜索和地址查询，最多保留 WebView 12 秒。页面销毁或超过保留时间会释放资源。加载期间每种命令只保留最后一条。
- 改动后应在真机验证短暂切换、长时间切后台、切换供应商和渲染进程恢复。单元测试不能替代真实 SDK 与凭据验证。

## 系统适配

- FrameworkPackageReader 读取框架对象中的包信息，SystemLocationAuthorization 负责授权判断。反射元数据可以重用，动态权限仍需在运行时检查。
- 定位参数通过不可变的 LocationValues 传递。随机偏移共用 RandomPoint，保留原来两种模式的半径参数。
- 系统适配仍依赖 Android 版本和厂商实现。历史 REVIEW 文档记录当时的验证范围，不能作为当前候选包的真机结果。

## 验证

GitHub Actions 的单元测试、Lint 和签名检查用于筛选候选包。实际安装后还要验证配置迁移、启停、前后台切换、权限撤回和系统开关。相同版本号的候选包按提交号和 APK 的 SHA-256 区分。
