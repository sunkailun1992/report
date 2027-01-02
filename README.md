# Report 服务说明

`report` 是报告服务后端微服务骨架。

当前项目从现有 Java 微服务工程骨架迁移而来，只保留基础工程、统一异常处理、DDL 入口、CI、脚本和 AI 编码规范；不包含任何历史服务业务代码，也不包含 `user` 服务中的用户、租户、角色、权限资源等业务类。

个人公共库是 `com:utils`（版本以 `build.gradle` 为准）、`com:rpc-api:2.0.0`。个人与美联共用同一阿里云私有 Maven 地址：个人沿用 `com` group，公司保留 `com.kellen` group；artifact 名仍为 `utils` / `rpc-api`，Java package 不随 Maven 坐标改变。公共库须先完成 Maven Local 验证并独立发布私库，消费者再按精确坐标拉取；已有同版制品不得覆盖。

## 启动入口

主应用类为 `com.kellen.ReportApplication`，IDE 可直接运行该类。Gradle `bootRun` 与可执行 JAR 的入口由 `springBoot.mainClass` 统一指定；仍使用 `./gradlew bootRun` 或 `java -jar build/libs/report.jar`，工作目录保持为当前服务仓库根目录。

## 技术基线

- Java 21
- Spring Boot 4.1.3
- Spring Cloud 2025.1.5
- Spring Cloud Alibaba 2025.1.0.0
- Nacos Client 3.3.0
- Seata Server 2.7.0
- Seata Client 2.6.0
- MyBatis-Plus
- 公共能力依赖 `com:utils`
- 测试框架统一使用 JUnit 5

## 服务职责

当前服务定位为报告模块，后续新增业务时优先围绕以下边界展开：

- 报告生成、解析、归档、查询、审核、分享和导出。
- 报告文件、附件、预览图和外部存储访问控制。
- 报告归属、租户隔离、部门/负责人数据权限和字段脱敏。
- 异步生成、重试、补偿、进度记录和任务幂等。
- 按真实需求接入 RocketMQ、Dubbo RPC 或第三方通知能力。

公共工具、认证上下文、多租户、统一返回、统一异常、数据权限、MyBatis-Plus 公共配置等能力不在本服务重复实现，统一复用同级 `utils` 项目。

## 基础设施地址

除 `application.yml` 中连接 Nacos 自身的启动入口外，PostgreSQL、Redis、RocketMQ、Seata、Elasticsearch、Kibana、Zipkin 等基础设施地址统一放在 Nacos `reuse-configuration.yaml`。

蒲公英、Tailscale、节点小宝等组网地址变化时，优先只修改公共配置中的基础设施变量，例如：

```yaml
custom:
  infra-host: <INFRA_HOST>
  infra-nacos-addr: ${custom.infra-host}:8848
  infra-postgresql-addr: ${custom.infra-host}:<POSTGRESQL_PORT>
  infra-redis-addr: ${custom.infra-host}:6379
  infra-seata-addr: ${custom.infra-host}:8091
  infra-elasticsearch-addr: ${custom.infra-host}:9200
  infra-elasticsearch-uri: http://${custom.infra-host}:9200
  local-service-host: <LOCAL_SERVICE_HOST>
```

业务配置只引用公共变量，不直接散落基础设施 IP。

## Nacos 配置

### 普通开发启动

缺省 profile 是 `prod`，直接启动就行：`application-prod.yml` 里写着连 Nacos 的地址、命名空间、账号与口令缺省值，连的是现在唯一的一套环境 `github-dev`。IDE 的 working directory、`./gradlew bootRun` 和 `java -jar build/libs/report.jar` 的当前目录都用本仓库根目录。

要连别处时用进程环境变量 `GITHUB_NACOS_SERVER_ADDR`、`GITHUB_NACOS_NAMESPACE`、`GITHUB_NACOS_GROUP`、`GITHUB_NACOS_USERNAME`、`GITHUB_NACOS_PASSWORD` 覆盖缺省值，本机、服务器、容器与 Kubernetes 都一样，不再建私有的 `config/application-*.yml`。变量设成空串不算没提供，不报错、也不用缺省值，Nacos 客户端把空地址回落到 `127.0.0.1:8848`、把空命名空间当成 public，所以不要留空的键。控制台使用 `18080`，客户端/SDK 使用 `8848`，SDK gRPC 连接使用 `9848`，不能把控制台端口当客户端地址。

灰度实例用 `APP_ENV=prod,canary` 启动：注册名变成 `report-canary-<标签>`，没带有效灰度凭据的请求一律拒绝。谁走灰度由 Nacos `canary.yaml` 的名单与比例决定，怎么开关、代码要守什么见 utils 的 `docs/ai-coding/CANARY_SPEC.md`。

除了引导配置里这一组 Nacos 连接（本仓库公开，靠这台 Nacos 只在内网可达），别的凭据只放在部署方的私有输入里（本机私有文件、目标机的环境文件或集群 Secret）。完整约定见 `docs/ai-coding/ENVIRONMENT_CONFIG_SPEC.md`。

### 远程配置列表

`application.yml` 保留服务入口；`application-prod.yml` 保存 Nacos 连接、远程配置列表与灰度实例的差别。当前 report 加载（完整列表以 `application-prod.yml` 为准）：

```text
logging.yml
reuse-configuration.yaml
traffic-governance.yaml
actuator.yaml
security-auth.yaml
swagger.yaml
report-spring.yaml
mybatis-plus.yaml
redis.yaml
seata.yaml
dubbo.yaml
fleet-security-policy.yaml（FLEET_SECURITY 分组）
canary.yaml
```

## RocketMQ

本服务当前不收发消息。需要时用 `utils` 的消息模块（rocketmq-spring；配置、命名、泳道与禁止事项见 utils 的 `docs/ai-coding/MQ_SPEC.md`）：在 Nacos `report-spring.yaml` 配 `rocketmq.*` 与 `fleet.mq.*`，发送用 `MqTemplate`，消费用 `@RocketMQMessageListener`；不在本服务复制公共 MQ 配置。

## 表结构

当前报告模块暂无业务表，库里只有 Seata AT 的 `undo_log`，不创建历史或占位业务表。表结构只由本服务的 Flyway 迁移维护：

```text
src/main/resources/db/migration/V1__baseline.sql         Seata AT 回滚日志表 undo_log，只在空库执行
src/main/resources/db/migration/V2__drop_ddl_history.sql 删除旧 DDL 方式的执行记录表
```

表结构只由本服务 `src/main/resources/db/migration` 的 Flyway 迁移管理；已提交的迁移文件不修改，改结构只新增 `V<下一个>__<说明>.sql`；新库保持空库，由服务首次启动时的 Flyway 建表，不手工执行任何公共脚本。已有的库由 `baseline-on-migrate` 把版本 1 登记为基线、不执行 V1，再执行 V2 起的迁移。Seata AT 的 `undo_log` 在 `V1__baseline.sql` 里；数据源块固定 `spring.datasource.dynamic.seata: true`，不设总开关；建池时 Seata AT 代理就检查该表，utils 在创建任何 Bean 之前先执行 Flyway 迁移，新空库首次启动即建出该表。

后续新增报告业务表时新增 `V<下一个>__<说明>.sql`，实体继承 utils 的 `TenantEntityBase`，列按 `docs/ai-coding/PROJECT_CODING_SPEC.md` 的公共治理字段补齐；表字段、Entity、BO、Query、VO、ServiceQuery、ServiceResults 和测试同步补齐。

## 接口文档

OpenAPI 原始文档地址：

```text
http://127.0.0.1:7600/v3/api-docs
```

第三方文档 UI 已移除，服务只保留标准 OpenAPI3 `/v3/api-docs`。

Controller 必须使用 OpenAPI3 注解：

```java
@Tag(name = "报告管理", description = "维护报告基础信息、归属、状态和文件访问边界")
@Operation(summary = "分页查询报告", description = "按查询条件分页返回报告数据")
```

需要鉴权的接口使用：

```java
@PreAuthorize("hasAuthority('report:record:list')")
```

权限码命名建议使用 `report:<resource>:<action>`，例如：

```text
report:template:list
report:template:create
report:template:update
report:template:delete
report:record:list
report:record:export
```

## RESTful 接口约定

新增 Controller 必须优先使用 RESTful 风格：

```text
GET    /report/manage/records?current=1&size=10
GET    /report/manage/records/options
GET    /report/manage/records/{id}
POST   /report/manage/records
PUT    /report/manage/records/{id}
DELETE /report/manage/records/{id}
```

规则：

- 不使用 `/save`、`/update`、`/remove`、`/select`、`/page` 等动词路径。
- 查询使用 `GET` URL 参数，不给普通查询接口加 `@RequestBody`。
- 分页接口使用 `@GetMapping(params = {"current", "size"})` 表达分页参数存在性。
- `Query.current` 和 `Query.size` 不使用 `@NotNull(groups = Select.class)`，避免 OpenAPI 工具把复用 Query 的 `/options` 接口也标记为必填。
- `options` 只表示轻量选择项集合，不承接完整管理列表。

## AI 编码规范

AI 编码规范入口：

```text
AGENTS.md
docs/ai-coding/README.md
```

阅读顺序：

```text
docs/ai-coding/AI_CODING_GUIDE.md
docs/ai-coding/PROJECT_CODING_SPEC.md
docs/ai-coding/UTILS_PUBLIC_SPEC.md
docs/ai-coding/examples
```

新增或修改 Java 代码时：

- 类、字段、公开方法和关键业务方法必须补充说明职责、业务含义和边界的注释。
- 方法前优先使用 JavaDoc；复杂逻辑优先使用逻辑块前置说明。
- 关键业务逻辑、认证上下文、租户上下文、权限、Redis、MQ、DDL、事务、异常处理和返回值组装必须解释为什么这样做，避免机械逐行注释。
- 公共能力先检查同级 `utils`，不要在 report 微服务里重复写通用工具类。
- 修改完成后同步更新本 README。

## 验证命令

```bash
./gradlew clean compileJava -x test --no-daemon
./gradlew test --no-daemon
bash scripts/check-secrets.sh
```

如果依赖 `utils` 有调整，先在同级 `utils` 项目执行：

```bash
./gradlew publishToMavenLocal
```

## 服务镜像

`ci.yml` 的 `Service Image` 任务调用 utils 的可复用工作流 `service-image.yml`，把这个仓库构建成镜像，并核对镜像配置、证书能不能并入信任库、应用取不到 Nacos 配置时会不会明确失败。推送到 `main` 才发布到 GHCR（`linux/amd64` 与 `linux/arm64`，带物料清单与签名的来源证明），拉取请求和手动触发不发布。标签、按摘要引用和核对签名的办法见 utils 的 `ops/image/README.md`。

同一个镜像可以部署到任意环境，也能当灰度实例跑（部署时给 `APP_ENV=prod,canary`）。引导配置随 jar 进了镜像，所以镜像里带着连 Nacos 的缺省值，其中有应用账号的口令。部署不靠这些缺省值，`APP_ENV`、`GITHUB_NACOS_*` 等变量都在部署时给：服务器上用 utils 的 `ops/compose/services`，Kubernetes 用 utils 的 `ops/k8s/fleet`。

根目录原来的 `Dockerfile` 与 `deploy.sh` 已删除：前者以 root 运行、基础镜像没有锁定摘要，后者找不到 Gradle 的产物，也不会用 HTTPS 探活。

## 通用安全与架构同步

公共安全依赖是 `com:utils`，版本以 `build.gradle` 为准。Actuator 除 health 外要求运行时配置 `security.actuator.token` 并在 `actuatorReq` 请求头提交令牌；缺失或错误令牌一律拒绝。令牌由独立环境配置提供，不写入仓库。隔离的消费者回归测试只装配真实 MVC/Actuator 与安全链，不连接 Nacos、数据库、MQ 或远程服务；它不替代目标环境验收。

版本由 `1.0.3` 升到 `1.0.4`，保持空业务骨架；未引入医疗报告、患者、问卷、CGA、医院投递与业务 DDL。

公共 RPC 契约固定为 `com:rpc-api:2.0.0`（第5阶段删除了旧的会话与开放签名契约）。本服务不签发、不用共享密钥验签任何令牌：访问令牌由 Keycloak 签发，utils 资源服务器按签发方的公钥（JWKS）校验；测试用本机回环上的假签发方现签 RS256 令牌。

## 本批可观测性接入

可观测性自服务版本 `1.2.2` 接入（当时精确消费 `com:utils:1.6.2`，由公共包传递引入轻量 `com:fleet-observability:0.1.2` 的安全 HTTP 终态事件），当前版本与依赖见文末的版本记录。公共制品先完成 Maven Local 验证，再按对应 main 确定提交发布远端；目标环境的实际采集与全链读回单独验收。九服务共享 `actuator.yaml` 暴露 health/info/prometheus；除 health 外仍要求 `actuatorReq` 运维令牌，空值或错误值失败关闭。`logging.yml` 使用 ECS 固定字段白名单，未知 MDC、原始消息、正文和异常不进入采集结果；OTel agent 标准 `trace_id/span_id` 与业务会话 ID 分开。应用指标带固定 application/environment 标签，禁止动态业务 ID。

Admin/Zipkin 模板与三 profile 的 imports 已退役。服务 JVM 的可选 OTel agent 由统一启动入口负责，不通过全局 JAVA_TOOL_OPTIONS 注入 Gradle 或测试。部署时 Java 指标只由 Micrometer Prometheus 提供，OTEL_METRICS_EXPORTER 与 OTEL_LOGS_EXPORTER 均为 none；监控组件、配置发布和实际采集仍须独立验证。回滚须恢复匹配的制品与配置，先恢复旧 dataId 再回退旧消费者，不能用已删除的配置项假装完成回滚。

个人业务 PostgreSQL 迁移基线服务版本为 `1.2.0`，首版公共库为 `com:utils:1.6.0`（传递安全采集库 `com:fleet-observability:0.1.1`）。版本和本机构建通过不代表目标环境已切库，正式迁移与运行态验收另行记录。

个人 Java 服务已移除 XXL-JOB 依赖、执行器配置与演示任务，不再读取 `xxl-job.yaml`。Conductor OSS 作为 NAS 独立服务通过 REST 接入；当前未接入业务 Java 调度接口，不添加 Java 21 SDK 或虚构任务开关。其他环境仍使用的 NAS 容器不由本次个人源码退役处理。

## PostgreSQL 启动修复补丁

服务补丁版本 `1.2.2` 接入 PostgreSQL/Druid 超时单位修复及事务化、失败即拒绝启动的 DDL 执行（当时公共依赖精确固定 `com:utils:1.6.2`，RPC 契约 `com:rpc-api:1.0.7` 与轻量采集库 `com:fleet-observability:0.1.2` 未变），原定连接 3 秒、读取 30 秒预算保持；当前版本与依赖见文末的版本记录。公共制品、Jar 构建、服务器与 IDEA 原生启动须分别验证，修改依赖不代表目标环境已恢复。

本次公共观测补丁通过 `com:utils:1.6.2` 精确传递 `com:fleet-observability:0.1.2`，修复 Servlet Security 在 ERROR 分派中再次拒绝导致终态缺失的问题；认证和错误响应保持。源码与测试通过后，目标进程和追踪/日志联结仍须单独读回验收。

`1.2.4` 为第1阶段底座升级：Java 21、Gradle 9.9.1、Spring Boot 4.0.9、Spring Cloud 2025.1.4、Nacos 客户端 3.3.0，公共依赖 `com:utils:1.6.6`（传递 `com:fleet-observability:0.1.4`）与 `com:rpc-api:1.0.9`，OTel BOM 1.67.0 对齐 Java agent 2.33.1。业务接口与配置不变；运行环境须为 Java 21。

`1.2.6` 将公共依赖升到 `com:utils:1.6.7`：修复 Dubbo 上下文透传过滤器拿不到 Spring 绑定的灰度与租户配置（提供方误拒全部灰度授权、灰度实例不带授权也放行、自定义租户头名不生效），本服务代码不变。

`1.3.0` 为第5阶段（不兼容）：入站认证换成 Keycloak。`com:utils` 升到 `2.0.3`，服务成为标准资源服务器（只收 RS256、Keycloak 签发方、受众 `github-api`，业务上下文经 user 服务取得），三套 profile 不再导入 `security-jwt.yaml`，`com:rpc-api` 升到 `2.0.0`。report 仍是骨架、没有业务接口。

`1.3.1` 将 `com:utils` 升到 `2.0.5`，修复业务上下文的 Dubbo 引用：此前 utils 把引用写成资源服务器自动配置里的嵌套配置，本服务主类在 `com.kellen` 包、默认组件扫描覆盖 utils，嵌套配置被提前当作普通配置处理，早于 `@EnableDubbo` 登记引用注解处理器，引用建不出来，所有用户令牌都按“用户不存在”返回 401（2.0.4 改为单独的自动配置，只由 imports 文件加载）；引用与本服务其他 Dubbo 引用一样在启动时不初始化（2.0.5，`init = false`），第一次需要业务上下文的请求才初始化并连接。本服务代码不变。

`1.3.2` 去掉 dev、test、prod 三套配置里 Nacos 账号与口令的默认值（原为 `nacos`，即 Nacos 管理员账号）：`custom.nacos-username`、`custom.nacos-password` 只引用 `GITHUB_NACOS_USERNAME`、`GITHUB_NACOS_PASSWORD`，缺值时启动即失败，不再静默以管理员登录（CWE-1392 默认凭据）；值由私有环境提供（IDEA 的 env 文件、Jar 的 application.properties 或容器同名环境变量）。

`1.3.3` 将 `com:utils` 升到 `2.0.6`：服务没配受众时只收受众含 `github-api` 的令牌（落实“受众默认 github-api”，漏配不再变成不校验受众）；本服务的 Nacos 配置照旧显式写受众，行为不变。

`1.3.4` 将 `com:utils` 升到 `2.0.8`（第 5 阶段推迟的小问题）：令牌有效但 user 里没有该用户时由 401 改 403「账号未开通」，网关 BFF 不再反复重新登录；资源服务器核对令牌的 `user_id` 属于它的 `sub`（OIDC Core §5.7），不一致回 403；`iat` 必须有且不能晚于当前时间 60 秒以上；没有业务上下文提供方时启动失败。测试改用 utils 发布的测试夹具 `FakeIssuer`（`com:utils:2.0.8:test-fixtures`），不再自带副本。

`1.3.5` 跟随 `com:utils` `2.0.9` 的排序字段改名（实体基类 `sorting` 改名 `sort`）：本服务库里没有业务表带这一列，不需要迁移；依赖升到 `2.0.9`，表结构测试的基础列清单与编码规范、示例同步改名。

`1.3.6` 将 `com:utils` 升到 `2.1.0`（修 C0110）：资源服务器经 Dubbo 向 user 取业务上下文时，请求还没到 user 的失败（Triple 连接断开待重连的 UNAVAILABLE、没有可用提供方）按指数退避加抖动重试，不再第一次就回 503；接口、配置与 Dubbo 引用不变。

`1.3.7` 将 `com:utils` 升到 `2.1.1`：全部同步 Dubbo 调用改由调用端统一重试——请求没发出（连接待重连、提供方暂被移出可用列表）时在这次调用的超时内退避重试；提供方声明了幂等的方法，请求发出后的连接类失败也重试，最多 3 次并受重试预算约束；超时与业务异常不重试，2.1.0 的业务上下文查询重试随之去掉。

`1.3.8` 将 `com:utils` 升到 `2.1.2`：关掉 Dubbo 自带的 Spring Security 认证传递，调用方的认证对象与访问令牌不再随 Dubbo 调用出服务；灰度授权在认证之前写入，认证阶段取业务上下文的 Dubbo 调用按灰度路由，本机经网关的请求不再因选不到提供方返回 503；业务上下文缓存按灰度和稳定分开（Redis 键加路由段），灰度核验没通过的请求不经过缓存。本服务代码不变。

`1.3.9` 将 `com:utils` 升到 `2.1.3`：加服务身份与 Dubbo mTLS（设计第一期），缺省 `off`、行为与 2.1.2 相同。Nacos 分组 `FLEET_SECURITY` 的策略改成 `permissive` 或 `strict` 并重启后，本服务用 OpenBao 签发的证书（`spiffe://github-dev/report`，24 小时，到期前自动续期）与其他服务做双向 TLS，提供方按策略里的调用方名单放行；私有目录、OpenBao 地址、信任包指纹三个值走 OS 环境变量（`FLEET_SECURITY_IDENTITY_DIRECTORY`、`FLEET_SECURITY_IDENTITY_OPENBAO_URI`、`FLEET_SECURITY_IDENTITY_BUNDLE_SHA256`，见 kellen-workspace `docs/service-environment.md`）。本服务代码不变。

`1.4.0` 将 `com:utils` 升到 `2.1.4`：修 2.1.3 在 `permissive`、`strict` 下拒掉 Dubbo 自己取提供方元数据的调用：元数据引用不带过滤器链，建流时线程上没有期望，2.1.3 按“没有期望”拒绝；2.1.4 起按这次调用自带的接口名用同一规则求期望（框架接口接受信任域内任意身份）。本服务代码不变。版本按 VERSIONING_SPEC 的逢 9 进位从 `1.3.9` 升到 `1.4.0`，不是新的发布线。

`1.4.1` 将 `com:utils` 升到 `2.1.5`：收掉服务身份第一期补审的问题：启动模式不是 `off` 时，服务或引用最终的 filter 配置去掉了身份过滤器就启动失败；不经过滤器链的调用只认 Dubbo 取元数据的 `MetadataService`、`MetadataServiceV2`，其余按“没有期望”拒绝；推送的安全策略按 SPIFFE ID 校验，写错不再中断配置刷新，启动时策略不合法直接启动失败；续期遇到虚拟机错误先记 ERROR，OpenBao 客户端的 HTTP 调试日志会带出凭据时记 WARN。本服务代码不变。

`1.4.2` 将 `com:utils` 升到 `2.1.6`：修 2.1.5 的回归：2.1.5 的身份过滤器守卫把 Dubbo 自己在内部模块导出的 `MetadataService`、`MetadataServiceV2`（Dubbo 固定 `filter=-default`）也拦下了，提供方不导出元数据服务，消费方本地元数据缓存未命中时找不到服务；2.1.6 起守卫只放过内部模块里这两个接口，业务模块里的同名接口与 Dubbo 其他内部服务照常核对。本服务代码不变。

`1.4.3` 将 `com:utils` 升到 `2.1.7`：收掉服务身份第一期推迟的 7 条小问题：建流时连接未就绪（取不到连接、握手没在本次调用剩余时间内完成、握手途中断开）不再算身份拒绝，标“未发出”交给统一重试；injvm 调用按本地放行，引用不是 Triple 协议族（tri、grpc）的远程协议两种模式都拒绝，没写协议的引用限定为 tri,grpc；身份文件换证书刷盘，启动时私钥与证书不配对用 AppRole 重新取证；运行中改用 AppRole 时先核对信任包指纹；换证书刷新连接时保住并发的断线重连。本服务代码不变。

`1.4.4` 将 `com:utils` 升到 `2.2.2`（服务身份第二期：内部 HTTP mTLS）：本服务代码不变。Nacos `FLEET_SECURITY` 策略里 `fleet.security.http.mode` 不是 `off` 时，HTTP 端口（含 Actuator）改 HTTPS、出示本服务证书、要客户端证书但不强制（`client-auth: want`），按策略表的 HTTP 部分核对调用方的 SPIFFE 身份：permissive 只记“本该拒绝”，strict 回 403；原有的访问令牌与运维令牌照旧。启动模式按 JVM 锁定，启动时 off 的 JVM 一直是明文；信任域改读共用键 `fleet.security.trust-domain`。CI 固定到 utils 发布提交 fbe4f86。utils 2.2.2 起身份过滤器挂到每一条安全链，HTTP 启动模式不是 off 时有链缺它就启动失败；内部 HTTP 客户端在 TLS 模式下不按注册中心元数据退回明文。

`1.4.7` 将 `com:utils` 升到 `2.3.0`，Spring Boot 升到 `4.1.3`、Spring Cloud 升到 `2025.1.5`（4.0.x 的免费支持 2026-12-31 结束）：本服务生产代码不变。Boot 4.1 把 OAuth2 资源服务器的自动配置拆成解码器与过滤器链两个类，测试里的类名一换二，行为不变。回滚：退回 `1.4.6`（Boot 4.0.9、utils 2.2.6）。

`1.4.8` 将 `com:utils` 升到 `2.4.0`（S3 兼容存储改用 AWS SDK v2、删除 MinIO，本服务不用对象存储）：生产代码、接口与配置不变。迁移测试移到 `src/integrationTest`，改由 CI 起临时 PostgreSQL 18 容器，不再需要 NAS 上的测试库和 `FLEET_PG_TEST` 开头的环境变量；CI 逐类核对实际执行数，有跳过就失败；本机没有 Docker 时整类跳过。回滚：退回 `1.4.7`（utils 2.3.0），没有数据库变更。

`1.4.9` 将 `com:utils` 升到 `2.5.0`、容器测试夹具 `com:fleet-test-support` 升到 `1.1.0`（服务间熔断、并发上限与超时，kellen-workspace 设计稿 `docs/superpowers/specs/2026-12-15-service-resilience-design.md`）：生产代码不变，没有数据库变更。本服务只改一处配置：借数据库连接最多等待从 3000 毫秒改为 1000 毫秒，比上游等本服务的时限短（经网关进来的请求网关等 9 秒），本服务先放弃、回明确的失败；`DataSourcePoolTest` 在真实建出的两个 Druid 池上核对（键名写错时 Druid 退回不限时等待，用例会失败）。随 utils 对本服务生效的是调用方一侧：经 Dubbo 向 user 取业务上下文、经内部 HTTP 向 user 申请事务令牌和取公钥，都按目标与泳道熔断并限制并发（开关 `fleet.resilience.mode` 在 Nacos `traffic-governance.yaml`，没配时按 off，改了不用重启）；内部 HTTP 连接（2 秒）、取 Keycloak 元数据与公钥（连接 2 秒、整次 5 秒）的超时由 utils 代码的缺省值收紧，Redis 卡住时 Redisson 只重发 1 次（原 4 次）；Redis 命令 1 秒、连接 2 秒写在 Nacos `redis.yaml`，随 Nacos 发布生效；超时类的键改了都要重启。本服务没有 Dubbo 提供方，提供方的并发上限与异常出口整形暂时用不到。键与缺省值见 `docs/ai-coding/ENVIRONMENT_CONFIG_SPEC.md`「服务间熔断与超时」。回滚：熔断或并发上限误伤时 `fleet.resilience.mode` 改 `off`（立即生效）；超时太短就改 Nacos 里的值再重启；退回代码前先把 `mode` 切回 `observe` 或 `off`，再退回 `1.4.8`（utils 2.4.0，等待 3000 毫秒）。

`1.5.0` 去掉 dev、test、prod 三套配置里 Nacos 地址的默认值（原为开发环境 Nacos 的私网地址，公开仓库不该带）：`custom.nacos-ip` 先读 `GITHUB_NACOS_DEV_SERVER_ADDR`、再读 `GITHUB_NACOS_SERVER_ADDR`，两者都缺时启动即失败（Nacos 配置解析报 `illegal URI: http://${GITHUB_NACOS_SERVER_ADDR}/…`），不再静默连到写在仓库里的地址；值由私有引导文件 `config/application-dev.*`、托管启动的 application.properties 或同名环境变量提供。生产代码与接口不变。回滚：退回 `1.4.9`（熔断限流那一版，仍带默认地址）。

`1.6.0` 环境由部署时给：三个 profile 的 Nacos 地址只读 `GITHUB_NACOS_SERVER_ADDR`，命名空间（也就是环境名）只读 `GITHUB_NACOS_NAMESPACE`，都不带默认值，仓库里不再写环境名；`GITHUB_NACOS_DEV_SERVER_ADDR`、`GITHUB_NACOS_DEV_NAMESPACE` 不再读，升级前先把私有引导文件或进程环境里的键名改过来、补上命名空间。同一份制品靠这组变量部署到任意环境：开发机用私有引导文件，服务器与容器用进程环境变量，Kubernetes 用 values 与 Secret。`com:utils` 升到 `2.6.0`（`com:fleet-identity` `1.3.0`：可以用 Kubernetes 服务账号令牌向 OpenBao 取证；策略文件可放行没有证书的存活、就绪探针，缺省关），同一版起 Nacos 里的地址与端口只写在共享地址表 `reuse-configuration.yaml` 一份里，换服务器只改它，生产代码与接口不变。回滚：退回 `1.5.0`（utils `2.5.0`）并把键名改回去（utils 的配置校验脚本只认新键名，各仓库与 utils 一起退），没有数据库变更。

`1.6.1` Nacos 连接信息写回引导配置（维护者 2026-12-25 定）：dev、test、prod 三个 profile 的 `custom.nacos-ip`、`custom.namespace`、`custom.nacos-username`、`custom.nacos-password` 改成 `${变量:缺省值}`，拉下代码、选好 profile 就能连上，不再靠开发机上的私有文件。每个 profile 只连自己的环境：dev 连 `github-dev`、test 连 `github-test`、prod 连 `github-prod`，账号是该环境的应用账号 `<环境名>-app`；dev 与 test 带口令缺省值，生产环境还没有建、prod 的口令仍由部署给。同名变量 `GITHUB_NACOS_SERVER_ADDR`、`GITHUB_NACOS_NAMESPACE`、`GITHUB_NACOS_USERNAME`、`GITHUB_NACOS_PASSWORD` 照旧可以覆盖（OS 环境变量优先于私有引导文件，私有引导文件优先于缺省值），服务器、容器与 Kubernetes 的部署方式不变。本仓库公开，写进来的地址与口令随之公开，靠的是这台 Nacos 只在内网可达；换地址或口令时 9 个服务一起改，utils 的配置校验会点名漏改的服务。生产代码与接口不变，不需要改私有文件，也不需要为这一版重启。回滚：退回 `1.6.0`（utils 的配置校验脚本只认新写法，各仓库与 utils 一起退），没有数据库变更。

`1.6.2` 跟 `com:utils:2.6.1`（`fleet-identity` 1.3.1）：1.3.0 取证书续期抖动用的随机算法在 `jdk.random` 模块里，只带 JRE 的镜像没有这个模块，服务在容器里一启动就失败；1.3.1 改用 `java.util.Random`。开发机跑完整 JDK，行为不变。镜像由 utils 的可复用流水线构建，见“服务镜像”一节。生产代码与接口不变，不需要改私有文件，也不需要为这一版重启。回滚：退回 `1.6.1`（它做成的 JRE 镜像起不来），没有数据库变更。

`1.7.0` 只有一份环境配置，按名单和比例走灰度（维护者 2026-12-26 定；`com:utils` 升到 `2.7.0`）：引导配置只剩 `application.yml` 与 `application-prod.yml`，缺省 profile 就是 `prod`；`application-dev.yml`、`application-test.yml` 删除，再写 `APP_ENV=dev` 或 `test` 会启动失败。连的还是原来 dev 那一套环境，四项缺省值与覆盖用的变量不变；私有引导文件 `config/application-dev.yml` 不再需要，移走。不给 `APP_ENV` 起的是正常实例，灰度实例用 `APP_ENV=prod,canary`；谁走灰度由 Nacos `canary.yaml` 决定，改了不用重启。开发机专用的那一套本机灰度（Nacos `local-canary.yaml`）去掉。本服务代码不变。上线前先发布 Nacos 的 `canary.yaml` 与 `traffic-governance.yaml`。回滚：退回 `1.6.2`，移走的私有引导文件放回去；没有数据库变更。

`1.7.1` 跟 `com:utils:2.7.1`：Dubbo 升到 3.3.8，消费端的 TLS 上下文由 utils 直接交给 Dubbo，两处过渡补丁随之撤掉。本服务代码、接口与配置不变，没有数据库变更；新旧版本能混着跑。回滚：退回 `1.7.0`。

`1.7.2` 跟 `com:utils:2.7.2`：响应已经开始输出以后才出错的，不再当成处理完了：由 utils 自动装上的 `CommittedResponseExceptionResolver` 断开连接、记一条错误，调用方会报错，看得出没收全；对方自己断开的只记 DEBUG。还没开始输出的不变。本服务代码、接口与配置不变，没有数据库变更；新旧版本能混着跑。回滚：退回 `1.7.1`。
