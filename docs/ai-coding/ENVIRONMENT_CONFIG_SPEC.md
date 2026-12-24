# GitHub 环境配置入口规范

个人项目与美联公司开发环境分别维护。代码只用 main（正式主干）和短功能分支，不再建 test、preprod 长期分支（见 `BRANCHING_SPEC.md`）；Git 阶段不自动切换 Spring profile 或 Nacos namespace，也不代表环境已部署。

| profile | 默认 namespace | Nacos 地址变量 |
|---|---|---|
| dev | github-dev | GITHUB_NACOS_DEV_SERVER_ADDR → GITHUB_NACOS_SERVER_ADDR（不带默认地址，两者都缺时启动失败） |
| test | github-dev | 同 dev |
| prod | github-dev | 同 dev |

按用户当前决定，三个 profile 均连接个人 `github-dev`，统一接受 `GITHUB_NACOS_DEV_NAMESPACE` 显式覆盖，不再接受旧 `NACOS_NAMESPACE` 回退。`test`、`prod` profile 名称不代表已经建立或部署对应环境；不得指向公司 dev 临时替代。未来建立独立环境时，需同时调整 profile、契约测试与本规范。

application.yml 仅保留端口、服务名、默认 APP_ENV=dev 与 GITHUB_NACOS_GROUP。application-*.yml 同时声明连接地址、namespace、config/discovery 绑定和本 profile 的 spring.config.import。真实中间件、业务开关和密钥仍在对应 Nacos；不将业务配置搬回本地 profile。

config 与 discovery 共用 custom.nacos-ip/custom.namespace。Dubbo、Nacos AI Registry 和 Prompt SDK 也必须显式引用它们；独立 SDK 的 username/password 不能假设继承 Spring Cloud 配置。Gateway 不承担业务认证。

个人环境的可提交模板、私有渲染、CAS 发布、数据库与统一 X File Storage 入口统一见同级 utils/ops/github-dev/README.md。私有配置保存在 ~/.config/kellen-github/，本机 dev 引导文件首选各服务根目录的 config/application-dev.yml（也可用 .yaml，旧的 config/application-dev.properties 仍兼容），三种文件名都已加入 .gitignore，权限必须为 0600；两者都不进 Git。前端不连接 Nacos，后端 base URL 沿用 http://localhost:7100。

本机直接启动时，Spring Boot 自动读取私有引导文件中的 GITHUB_NACOS_DEV_SERVER_ADDR、GITHUB_NACOS_DEV_NAMESPACE、GITHUB_NACOS_GROUP、GITHUB_NACOS_USERNAME、GITHUB_NACOS_PASSWORD；同目录 yml 与 properties 并存时，同名属性以 properties 为准。IDE working directory 必须为当前服务仓库根；bootRun 默认使用该目录，java -jar 也从该目录执行。无需修改 application.yml 或预先 export；OS 环境变量仍可覆盖私有文件。显式启用 test/prod 时不读取 dev 文件，但仍沿用个人 dev 的 Nacos 连接变量（namespace 缺省 github-dev）。地址不带默认值：两个地址变量都没提供时启动失败，不会连到 localhost 或任何写在仓库里的地址。变量设成空串不算没提供：不报错、也不再读下一个变量，Nacos 客户端回落到 127.0.0.1:8848，所以私有文件与环境里不要留空的地址键。

当前个人 Nacos 的控制台使用 18080，Spring Cloud/SDK server-addr 使用 8848，客户端 gRPC 使用 9848；控制台 URL 不能直接作为 server-addr。命名空间 ID 为 github-dev，与显示名一致。真实地址及账号密码只填入上述本机私有文件。

只读校验：在 utils 运行 python3 ops/github-dev/scripts/verify_configuration.py。发布前读回旧配置，已有内容更新必须 CAS；发布后逐项读回，不能以命令成功代替运行验收。

## 服务间熔断与超时（1.4.9 起，utils 2.5.0）

下表是随 utils 2.5.0 对本服务生效的键。用到它们的调用：经 Dubbo 向 user 取业务上下文；经内部 HTTP 向 user 申请事务令牌、取事务令牌公钥（整次 5 秒写在 utils 代码里）；取 Keycloak 元数据与公钥；Redis；数据库连接池。只有 `fleet.resilience.*` 改了不用重启（Nacos 推送后整组重读，校验通过才换上）；其余在建客户端或连接池时读一次，改了要重启本服务。“没配时”指 Nacos 与本地都没写这个键时的取值，模板值是 utils `ops/github-dev/nacos` 里提交的值。

| 键 | 在哪 | 没配时 | 模板值 | 改后 |
|---|---|---|---|---|
| `fleet.resilience.mode` | `DEFAULT_GROUP/traffic-governance.yaml` | off | enforce（2026-12-23 起；上线时先 observe） | 不用重启 |
| `fleet.resilience.breaker.window-type`、`window-size`、`minimum-calls`、`failure-rate`、`open-duration` | 同上 | count、10、5、50、10s | 同左 | 不用重启 |
| `fleet.resilience.max-concurrent-calls`（调用方，每个目标、每个泳道） | 同上 | 50 | 50 | 不用重启 |
| `fleet.resilience.targets."[目标]".*`（个别目标另设） | 同上 | 无 | `{}` | 不用重启 |
| `fleet.http.internal.connect-timeout` | `report-spring.yaml`（模板未写） | 2s | — | 重启 |
| `fleet.security.oauth2.jwk-set.connect-timeout`、`read-timeout`（读是整次请求的时限） | `report-spring.yaml`（模板未写） | 2s、5s | — | 重启 |
| `spring.data.redis.timeout` | `DEFAULT_GROUP/redis.yaml` | Redisson 3 秒（本服务的 Redis 只走 Redisson） | 1s | 重启 |
| `spring.data.redis.connect-timeout` | 同上 | 10 秒 | 2s | 重启 |
| `spring.datasource.dynamic.druid.max-wait`（毫秒） | 本仓库 `application.yml`：1000（原 3000）；`report-spring.yaml` 写同名键可覆盖 | Druid 不限时等待 | — | 重启（改 `application.yml` 要重新打包） |

- 开关只管熔断与并发上限，表里的超时不随它变。
- Redisson 只重发 1 次（原 4 次）、间隔 100–200 毫秒，写在 utils 代码里，不是配置项；按模板的命令超时 1 秒，Redis 卡住时一条命令最坏约 2.2 秒。
- 本服务对 user 有两个熔断目标：Dubbo 的 `com.kellen.security.oauth2.UserContextRpcService` 与内部 HTTP 的 `user`。在 `fleet.resilience.targets` 里另设时用这两个名字，带点的接口全名写成 `"[com.kellen.security.oauth2.UserContextRpcService]"`。
- 本服务没有 Dubbo 提供方，`fleet.resilience.max-concurrent-requests` 与提供方异常的出口整形暂时用不到；内部 HTTP 只有上面两处 `restClient`，都自带 5 秒时限，`fleet.http.internal` 除连接超时外的键不影响本服务。全部键见 utils 的 `docs/ai-coding/ENVIRONMENT_CONFIG_SPEC.md`「服务间熔断与超时（2.5.0 起）」。
