# MelonHub 三套后端实现 / RBAC2 / 安全 / 高频接口 Worklist

- 代码基线：`main` @ `9db1247`。

## 当前验收索引

| 清单 | 现行实现和验收范围 |
|---|---|
| W01 三套后端 | 15 个同步用例按策略独立装配，FullPower 另有响应式用例。三份制品已分别构建和检查，同步 HTTP 契约和策略依赖边界有测试。三套仍共享 JPA 映射等技术基础设施。[架构与独立打包](ARCHITECTURE.md) |
| W02 MySQL 业务库 | 已切换为 MySQL，MongoDB 独立承载运行日志。历史数据有对账及按主键补缺流程。[/api/health 与部署记录](../deploy/README.md) |
| W03 RBAC2 约束 | 两种关系均支持基数、互斥和共现，三策略分别实现校验。支持约束配置和状态查询，测试注册了时间窗校验器以核对开闭原则。[需求与测试](requirements.md) |
| W04 BCrypt、AES、HMAC | 三类业务记录已验签并覆盖篡改后的 409，历史数据由 Flyway 分批回填。验签失败可从运行日志追踪。未核实失败必定另写独立的业务审计事件。[数据保护](ARCHITECTURE.md) |
| W05 MongoDB 日志 | 独立日志库按月保存，支持按请求号、操作人和时间查找，写入失败有降级测试。三层日志取决于请求实际经过的组件，认证阶段直接拒绝的请求不会进入控制器或持久化层。[日志与回归](验证记录.md) |
| W06 Redis 读缓存 | 三策略使用 Spring Cache，覆盖命中、撤权失效、到期和故障回源。FullPower 响应式热读也有数据库查询次数断言。[缓存验收](需求与验收对照.md) |
| W07 WebFlux 与 R2DBC | FullPower 已分流五条身份接口，有 HTTP 契约、k6 对比和 Redis 热读验证。历史正式日志只有 35 条 HTTP 完成事件，两条单项查询按同一鉴权调用链纳入，缺少独立频次样本。[选取与负载验证](验证记录.md) |
| W08 领域模型图 | [领域模型总图](uml/domain-model.svg)与[三策略视角](后端UML与代码导读.md)均已生成。总图还未标注 V43 的 `console_scope_extra_departments` 表。 |
| W09 需求与测试 | 需求追踪覆盖 41 个编号，含正常、异常与边界。测试包含真实 HTTP、后端单元测试和前端组件测试。覆盖率有 V41 对比记录，Spring Security 变更后有专项回归，暂无同口径的全量覆盖率对比。[需求追踪矩阵](需求追踪矩阵.md) |
| W10 四种设计比较 | 比较九个维度，已复核 29 段示例及其源码定位。[四种后端设计比较](四种后端设计比较.md) |

## 2026-12-22 验收状态 · V42

本轮核对 W01、W03、W06、W08、W09。服务实现之间没有引用，使用三个 Maven profile 构建并启动独立 JAR。服务层复用的缓存名称位于 [service.port.common](../backend/src/main/java/com/melonhub/rbac/service/port/common/MelonHubCacheNames.java)，各自声明缓存操作。旧清单中的 `service.common.cache` 为拟定路径。三套角色约束均按继承后集合判断，覆盖父角色修改和既有持有人。详见[架构与七大原则](ARCHITECTURE.md#principles)、[图件和课程技能](后端UML与代码导读.md)、[真实页面验收](验证记录.md)。

## 2026-12-22 验收状态 · V41

全局 RBAC2 是唯一功能授权模型。部门管理组织与数据范围。V41 增补回归覆盖多部门调岗、跨应用授予、旧表及路由移除、控制台功能码和课程映射。下方原始背景保留作历史依据。

当前本地提交基于 3f616a5。W01 至 W10 的落地代码、用例、分层边界和分批迁移已核对。详细结果见[验证记录](验证记录.md)、[需求与验收对照](需求与验收对照.md)及[部署与恢复步骤](../deploy/README.md)。以下交接描述与各项“现状”保留原始背景。

| 清单 | 验收入口 |
|---|---|
| W01 | 15 个同步用例与 FullPower 响应式用例，三策略装配及架构测试 |
| W02 | 业务 MySQL，历史补缺、对账和健康契约。接手时已迁移的数据避免重复覆盖 |
| W03 | 两种关系、三类校验器、审批等写入口与管理页，R35 |
| W04 | BCrypt、AES-GCM、用户与全局授权 HMAC，V37 至 V41，R36 |
| W05 | MongoDB 月度审计集合和按请求查询，R37 |
| W06 | Spring Cache 与 Redis 缓存失效、降级及恢复，R38 |
| W07 | 五条身份接口分流、热读 SQL 计数、契约及 k6，R39 |
| W08 | 领域图、三种视角、包图和代码导读 |
| W09 | R35–R40 等价类与边界值矩阵、后端三策略和前端测试 |
| W10 | 九个比较维度、29 段真实源码及函数式设计取舍 |

## 原交接状态

- 正式环境已切换至 MySQL 业务库，16 张迁移表已核对。MelonHub 与课程入口均返回 HTTP 200，课程教师和学生登录及权限查询通过。
- MongoDB 使用独立的 `melonhub_log` 库，日志写入已验证。旧 `melonhub_formal` 的 22 个业务集合已备份并清空，备份保存在服务器。
- 下文的“现状”保留改造开始时的基线。FullPower 分层、RBAC2 三套实现接入、字段加密和签名落库与回填、Spring Cache 替换、高频接口与压测、测试矩阵和设计比较仍由接手人按各项结束标准核验。

- **数据库定位（以此为准）**：业务数据库统一使用 **MySQL**；**MongoDB 只负责日志功能（存储日志）**。当前代码里的 `MELONHUB_STORAGE=mongodb` 业务库模式是对老师需求的误读，本 worklist 的目标状态是：业务数据在 MySQL，MongoDB 仅承载日志。
- 参考分层：`https://gitee.com/mingqcn/course-project-mgt/tree/master/backend/src/main/java/cn/edu/xmu/projectmgt/service`（本地副本 `D:\PersonalStudy\course-project-mgt` 停在 `1507444`，**没有 fullpower**，codex 需按上述 gitee master 为准，或先 `git pull`）。
- 参考仓库已确认的结构：`service/{common,port,structured,ddd,fullpower}`，按业务功能分子包；`fullpower/application/<feature>/FullPower*Service` 只做事务边界和转发，同包有 `<Feature>CatalogService` 做集合级编排；`fullpower/domain/{model,collaboration,gateway,repository}`，领域对象通过构造时注入的 Repository 自行加载关联对象，`collaboration/*Dependencies` 是 record 形式的依赖集合。
- 本机可用 skill：`~/.codex/skills/uml-class-sequence-diagrams`（UML）、`~/.codex/skills/course-project-tdd`（测试先行）、`~/.codex/skills/projectmgt-code-conventions`（代码规范）。

## 现状说明（codex 开工前必读）

当前 MelonHub 后端的业务实现现状：

| 路径 | 触发条件 | 数据访问 | 覆盖的 Port |
|---|---|---|---|
| `service.structured.Structured*Service`（11 类） | `backend-strategy=structured` | JPA DAO | 全部 13 个 UseCase |
| `service.ddd.application.Ddd*Service`（53 类） | `backend-strategy=ddd` | DDD adapter → JPA | 全部 13 个 UseCase |
| `service.fullpower` | — | — | **不存在，需要新建完整实现** |
| `MELONHUB_STORAGE=mongodb` 分支（`MongoServerConfiguration` + 7 个 `Mongo*Store`） | 正式环境当前配置 | `MongoTemplate` | 仅 5 个 UseCase，且绕过 `service.port` 的策略选择 |

`MELONHUB_STORAGE=mongodb` 分支是误读需求产生的：MongoDB 只应承担日志，不应承载业务数据。本 worklist 完成后，业务数据全部在 MySQL（V1–V34 迁移），`MongoServerConfiguration`、`Mongo*Store`、`application-mongodb.yml` 等业务库 Mongo 代码删除，只保留日志用的 MongoDB 连接（W05）。
`service.port` 目前是平铺的 16 个文件，没有按功能分子包，也没有 Command/Result 对象。

## 通用约束

1. 严格遵循参考仓库 `projectmgt-code-conventions` skill：API 层做输入校验、DTO/VO 分离、禁用 `var`、中文 Javadoc、事务边界在 Service、DDD/FullPower 的 application 与 domain 不引用 JPA/Mongo 技术类、业务日志走统一 AOP。
2. 三套实现只允许复用 `service.port.*`。Adapter、领域对象、运算逻辑、测试夹具全部独立；禁止把任何业务判断抽到 `service.common` 或工具类里被两套以上实现共用。
3. 不修改 Flyway V1–V34；MySQL 新迁移从 V35 起。
4. 每项任务一次提交；先写失败测试再实现（`course-project-tdd` skill）。
5. 不提交、不打印真实凭据和员工个人信息。
6. 每项完成后更新 `doc/requirements.md`、`doc/需求与验收对照.md`、`doc/答辩整改验收记录.md` 对应条目，不新建文档。

---

## W01 按参考仓库重新分层，三套完整实现（P0，前置）

**用户原话**：melonhub后端同一套业务分别用 Struc、DDD、FullPower 实现，重点对比 Service 层。Struc 由 Service 获取数据并完成全部业务运算，DDD 由领域对象负责自身业务，跨对象的业务由领域服务协调，FullPower 由领域对象自行获取关联对象并完成业务协作。DDD 和 FullPower 的 Service 只保留接口。三套代码仅复用 Port。Adapter、业务对象、运算逻辑全部独立，禁止抽取公共业务方法。melonhub 后端的代码分层规范严格按照 https://gitee.com/mingqcn/course-project-mgt/tree/master 这个项目，尤其是对于业务的三套实现。

**要做**

1. `service.port` 按功能拆子包：`port.rbac`、`port.authorization`、`port.identity`、`port.console`、`port.context`、`port.governance`、`port.audit`、`port.webhook`、`port.maintenance`、`port.admin`、`port.common`、`port.error`。每个用例配 `XxxCommand` / `XxxResult` record，参考 `port/term/{TermUseCase, CreateTermCommand, UpdateTermCommand, TermResult}`。
2. `service.structured.<feature>`、`service.ddd.application.<feature>` 随 port 一起移动，**只移动不改行为**。
3. 新建 `service.fullpower.application.<feature>.FullPower*Service`（实现 `service.port` 接口，`@ConditionalOnProperty(name="melonhub.backend-strategy", havingValue="fullpower")`，方法体只做事务注解、缓存注解和转发）和同包 `<Feature>CatalogService`（集合级编排、领域对象加载、Result 映射）。
4. 新建 `service.fullpower.domain.{model,collaboration,gateway,repository}`。领域对象为 `final` 类，静态工厂 `create(..., Repository)`，实例方法 `save()/update(...)/delete(...)` 内部调用注入的 Repository；`collaboration/*Dependencies` 为 `@Component` record；`gateway/*Gateway` 为跨聚合协作接口，实现在 `infrastructure`。
5. `backend-strategy` 配置项从 `structured|ddd` 扩为 `structured|ddd|fullpower`；`BackendStrategyWiringUnitTest` 和 `ArchitectureBoundaryUnitTest` 增加 fullpower 分支。
6. **FullPower 必须覆盖 `service.port` 下的全部用例**，与 structured、ddd 的覆盖范围一致，不允许只做部分功能。structured 与 ddd 现有 13 个 UseCase 的全部方法，在 fullpower 中都要有对应实现和对应测试；不得留 TODO、不得抛 `UnsupportedOperationException`、不得把方法转调 structured/ddd 的类。
7. 三套实现各自的 Adapter、业务对象、运算逻辑全部独立。`ArchitectureBoundaryUnitTest` 增加规则：`service.structured`、`service.ddd`、`service.fullpower` 三个包两两之间零引用；三者只能引用 `service.port` 和 `infrastructure` 中的技术组件（事务、缓存、加密、日志），不得共用任何含业务判断的类。

**验收**

- 三种策略各自启动成功，`ArchitectureBoundaryUnitTest` 对 fullpower 增加“domain/application 不引用 JPA、Spring Data”规则并通过；三包零互相引用规则通过。
- `mvn test` 三种策略各跑一遍全绿，fullpower 下测试数量与 structured、ddd 对齐（同一组契约测试三套各跑一遍）。
- 移动前后 HTTP 契约（`R31_ApiContractIntegrationTest`、`api-shapes.json`）不变。

---
## W02 业务数据回归 MySQL，删除业务库 Mongo 分支（P0，前置）

**用户原话**：实际上 mongodb 只负责实现日志功能，也就是存储日志，数据库还是使用 mysql。

**现状**：正式环境以 `MELONHUB_STORAGE=mongodb` 运行，业务数据（用户、角色、授予、应用、API 目录等）都在 MongoDB；`MongoServerConfiguration` 直接 new 了 5 个 bean，绕过 `service.port`，且 13 个 UseCase 中有 8 个在 Mongo 模式下没有实现。这是对老师需求的误读。

**要做**

1. 业务库统一为 MySQL：`RbacApplication` 删除按 `MELONHUB_STORAGE` 分支启动的逻辑，只保留 `backend-strategy=structured|ddd|fullpower` 三选一。
2. 删除业务库 Mongo 代码：`com.melonhub.mongo` 包（`MongoServerConfiguration`、`MongoManagementController`）、`rbac/dao/Mongo*Store.java`、`application-mongodb.yml`、`MongoCourseAuditStore` 中承载业务数据的部分、`IdentityConfiguration` 中的 Mongo 装配分支。
3. 现有 MySQL 迁移 V1–V34 是业务库的唯一 schema。正式环境切换前，用 `scripts/export-mongodb-to-mysql.py`（新建，参考 `import-employees-mongodb.py` 的连接与事务写法）把 `melonhub_formal` 中的用户、角色、授予、应用、API 目录导入 MySQL，导入前后逐表计数对账。**先在备份副本演练，再对正式库执行。**
4. 部署：`deploy/stack-mongodb.yml` 与 `deploy/README.md` 中的 `MELONHUB_STORAGE`、业务 Mongo 连接串、Mongo Secret 全部移除；新增 MySQL 连接与 Secret；保留一个仅用于日志的 MongoDB 连接（W05 使用）。正式环境切换步骤写入 `deploy/README.md`。
5. 健康接口 `/api/health` 的 `storage` 字段改为固定 `mysql`，`database` 检查改为 MySQL。
6. 清理后 `ArchitectureBoundaryUnitTest` 增加“`com.melonhub.rbac` 下不得出现 `org.springframework.data.mongodb` 引用”规则（W05 的日志适配器放在 `com.melonhub.logging` 包下，不受此规则限制）。

**验收**

- 代码库中除日志模块外无 Mongo 业务访问；`grep -r "MongoTemplate" backend/src/main` 只命中日志适配器。
- 正式环境以 MySQL 为业务库运行，`/api/health` 200 且 `storage=mysql`；`admin` 登录、19 项管理功能、课程系统 `/auth/me`、`/auth/api-permissions` 行为与切换前一致。
- 导入脚本幂等：重复执行不新增、不覆盖已变更的记录。

---
## W03 RBAC2 约束（P0）

**用户原话**：实现 RBAC2，即在用户与角色的关系和角色与权限的关系上实现约束。要求至少实现基数、互斥和共现（用户有角色A，需同时有角色B；角色有权限A，需同时有权限B）三种约束。要求在约束的设计和实现达成系统的开闭原则。

**要做**

1. 新增约束模型（MySQL 迁移 `V35__rbac2_constraints.sql`）：`{id, kind, scope(USER_ROLE | ROLE_PERMISSION), type, params, enabled}`。`type` 初期为 `CARDINALITY`（用户最多/最少持有 N 个角色，或角色最多/最少包含 N 个权限，可限定应用范围）、`MUTUAL_EXCLUSION`（A 与 B 不能同时持有）、`CO_OCCURRENCE`（有 A 必须有 B）。`params` 为按 `type` 解释的结构化字段，**新增约束类型不改表结构**。
2. 开闭原则落地方式：定义 `ConstraintChecker` SPI（`supports(ConstraintType)` + `validate(ConstraintContext)`），每种 `type` 一个实现类，通过 Spring 自动收集 `List<ConstraintChecker>`；校验引擎遍历 `supports` 的 checker，**新增类型只需新增一个类**。禁止 `switch(type)`。
3. 校验时机：授予角色、回收角色、角色配置权限、导入清单、审批通过、复核回收六个入口，在写入前统一调用引擎；失败返回 409 + 稳定错误码 + 受影响约束列表；成功后 `@CacheEvict`。
4. 管理接口与页面：约束 CRUD、启用停用、按用户/角色/应用查看"当前受哪些约束、是否满足"。
5. 三套实现各自独立编写校验逻辑：structured 在 Service 内按 checker 列表循环；ddd 由 `UserAggregate`/`RoleAggregate` 各自实现 `checkConstraints(checkers)`，跨聚合由 `Rbac2DomainService` 协调；fullpower 由 `User`/`Role` 领域对象通过注入的 `ConstraintRepository` 自行加载约束并校验。
6. 三套实现（structured、ddd、fullpower）同步实现，不缺任何一套。

**验收**

- 等价类与边界值：基数 N=0、N=1、N=上限、N=上限+1；互斥 A+B 同时授予、先 A 后 B、先 B 后 A；共现 A 单独授予拒绝、A+B 同时授予通过、回收 B 时 A 仍在则拒绝。
- 新增一种约束类型（如 `TIME_WINDOW`）只新增一个类 + 一条数据，不改引擎代码，有单元测试证明。
- 三套实现各跑一遍同一组契约测试（放 `service.port` 下的共享契约测试基类）。

---

## W04 BCrypt / AES / HMAC（P0）

**用户原话**：要求将用户密码采用 BCrypt 算法加密，用户姓名、电话号码用 ASE 算法加解密。用户的信息，用户与角色的关系，角色与权限的关系需要用 HMAC 算法签名以防止篡改。签名需要存库时计算、读出时校验，密钥走 Spring Security 配置，没有签名就全部迁移回填。

**要做**

1. 密码：`IdentityConfiguration` 已有 `BCryptPasswordEncoder`，核对三套实现中全部密码写入点都经过它；补充强度参数配置（`melonhub.security.bcrypt-strength`，默认 10）。
2. AES：新增 `infrastructure.security.crypto.FieldCipher`（AES/GCM/NoPadding，IV 随机，密钥来自 `melonhub.security.aes-key`），对 `User.name`、`User.phone` 在持久化前加密、读出后解密。三套实现各自在 Adapter（structured：DAO 层；ddd：`infrastructure` 适配器；fullpower：`gateway`/`repository` 实现）完成，**领域对象里看到的是明文**。查询姓名时的模糊搜索改为精确匹配或在前端解密后过滤，文档说明取舍。
3. HMAC：新增 `infrastructure.security.integrity.RecordSigner`（HmacSHA256，密钥 `melonhub.security.hmac-key`，签名覆盖记录全部业务字段 + 版本号），为 `users`、`global_role_grants`、`global_role_permissions` 三类记录增加 `signature` 字段（MySQL 迁移 `V36`）。写入时计算，读出时校验；校验失败按篡改处理：拒绝该条记录、写审计事件（不含记录内容）、接口返回 409 `INTEGRITY_VIOLATION`。
4. 密钥统一放 `melonhub.security.*`，通过 Spring Security 配置类绑定，支持从 Swarm secret 文件读取；轮换时记录 `keyVersion`，允许旧版本密钥校验通过并异步重签。
5. 迁移回填：Flyway `V36` 加字段 + 一次性 `ApplicationRunner` 分批回填（`scripts/backfill-signatures.py` 亦可），对正式库中的全部用户、授予、角色权限关联逐条签名，回填前后计数对账。**正式库回填前先在备份副本演练。**
6. 三套实现（structured、ddd、fullpower）同步实现；签名校验在 Port 层不变，各实现在自己的 Adapter 内完成。

**验收**

- 库中 `name`/`phone` 为密文，API 返回明文；直接改库中 `name` 后读取被拒。
- 直接改库中 `global_role_grants.expires_at`、`global_role_permissions` 增删一行后，相关权限查询返回 409 并出现审计事件。
- 回填脚本幂等：重复执行不改变签名、不新增记录。
- 日志、Git diff、测试输出中无明文姓名、电话、密钥。

---

## W05 MongoDB 日志（P0）

**用户原话**：采用 MongoDB 数据库实现日志功能。

**要做**

1. 定义 `service.port.audit.AuditLogPort`（`record(AuditLogEntry)`、`query(AuditLogQuery)`），三套实现只依赖此 Port。
2. `infrastructure.logging.mongodb.MongoAuditLogAdapter` 实现 Port，写入独立 MongoDB 库 `melonhub_log`（与业务库分离，连接串 `MELONHUB_LOG_MONGODB_URI`），集合按月分表 `audit_YYYY_MM`，字段：`timestamp, level, layer, className, methodName, durationMs, exceptionType, requestId, actorId, action, targetType, targetId, result`。索引 `{requestId}`、`{actorId, timestamp}`、`{timestamp}`。
3. 参考仓库的 `LayerLoggingAspect` 模式，在本项目 `infrastructure.logging` 实现统一 AOP，覆盖 `controller`、`service`、`infrastructure`；业务类不得散落 `@Slf4j`。
4. 现有审计哈希链（`AuditSeal`、`AuditEvent`）保持不变，仍走原存储；本任务只接管运行日志与操作日志。
5. 业务库是 MySQL，日志库是 MongoDB，两者是不同的数据库实例/连接；日志库连接串独立配置，不与业务库共用 Secret。
6. 管理台"审计日志"页面增加按 requestId / actor / 时间范围查询 MongoDB 日志的入口。

**验收**

- 任一 HTTP 请求可在日志库中按 `X-Request-Id` 查到 controller/service/infrastructure 三层记录。
- 日志中无密码、token、姓名、电话。
- MongoDB 日志库不可用时业务请求仍成功（日志降级为 warn 输出到控制台），有测试证明。

---

## W06 Redis 读缓存（P0）

**用户原话**：高频访问的 api 需要采用 Redis 读缓存。

**要做**

1. 先完成 T01（`doc/codex-task-list.md`）：正式环境启用 Redis。本任务在其之上。
2. 用 Spring Cache 抽象（`@Cacheable`/`@CacheEvict`）替换现有手写 `PermissionCache` 调用点，缓存名集中在 `service.common.cache.MelonHubCacheNames`（参考仓库 `ProjectCacheNames`）。保留现有 epoch 失效机制作为 `CacheManager` 的自定义实现。
3. 读缓存对象：应用信息与密钥、权限树、角色有效权限、用户在某应用的有效权限、API 目录映射。写操作（授予、回收、角色/权限/API 变更、应用启停）在事务提交后按受影响应用 `@CacheEvict`。
4. 三套实现各自声明缓存注解与 key，不共用缓存工具类。
5. 三套实现（structured、ddd、fullpower）同步实现，不缺任何一套。

**验收**

- 缓存命中时 MySQL 查询次数为 0（用 SQL 日志或 `DataSource` 代理断言）。
- 全局角色变更后两个受影响应用缓存同时失效，无关应用缓存保留。
- Redis 停止后判定结果不变，健康接口 `cache=DOWN`，恢复后自动回到缓存。
- 继承 `R14_R28_PermissionCacheIntegrationTest`、`R28_PermissionCacheOutageUnitTest` 全部通过。

---

## W07 WebFlux + R2DBC 实现高频 API（仅 FullPower，P0）

**用户原话**：用WebFlux+R2DBC 实现高频访问的api。以上 2，3，4，5 点需要在结构化设计和领域驱动的设计中同步实现。第 6 点仅仅需要在满血模型中实现。交由 codex 读日志判断哪些是高频的 API，R2DBC 没有 MongoDB 驱动的话那就只能连 MySQL。

**要做**

1. 判定高频 API：读取正式后端 `docker service logs melonhub_melonhub-backend` 与 MongoDB 日志库（W05 完成后），按 `route` 聚合最近 7 天的调用次数和 P95 耗时，输出 `doc/高频接口判定.md` 的表格片段（追加到现有文档，不新建），取 Top N（建议 N 由用户确认，默认 5）。当前已知候选：`GET /auth/me`、`GET /auth/api-permissions`、`GET /auth/api-permissions/{operationId}`、`GET /auth/permissions/{code}`、`POST /auth/login`。
2. 新增 `melonhub-webflux` 模块或在现有模块内用 `spring-boot-starter-webflux` + `spring-boot-starter-data-r2dbc` + `r2dbc-mysql`（`io.asyncer:r2dbc-mysql`），仅在 `backend-strategy=fullpower` 时装配。数据源为 **MySQL**（R2DBC 无 MongoDB 驱动），与 JPA 共用同一业务库、不同连接池。
3. 高频 API 在 FullPower 下改为 `RouterFunction` + `HandlerFunction`（或 `@RestController` 返回 `Mono/Flux`），响应式链路全程不阻塞：`AuthorizationRepository`（R2DBC `DatabaseClient`）→ `FullPowerAuthorizationService`（返回 `Mono<Result>`）→ `@Cacheable`（响应式 cache manager，W06）。
4. 同一 Port 接口在 FullPower 下返回 `Mono<XxxResult>`：在 `service.port` 中为高频用例单独定义 `ReactiveXxxUseCase`，structured/ddd 不实现（或返回 `Mono.fromCallable` 包装阻塞实现，便于契约测试复用）。
5. WebFlux 与 MVC 并存：按请求路径分流，只有高频 API 走响应式，其余仍走 MVC。两者共用 `ApiGuard` 鉴权逻辑（把 `ApiGuard` 的判定抽成可被两种栈调用的 `service.port.common.Authorizer`）。
6. 契约：响应 JSON 结构与 MVC 版完全一致，用 `R31_ApiContractIntegrationTest` 的 `api-shapes.json` 同时校验两种栈。

**验收**

- `doc/高频接口判定.md`（或追加到 `验证记录.md`）有 Top N 表格和判定依据。
- FullPower 下高频 API 走 R2DBC，线程名含 `reactor-tcp`/`reactor-http`，不占用 Tomcat 线程池（用日志断言）。
- 用 `wrk` 或 `k6` 对比 MVC 版和 WebFlux 版的 P95，记录数字到 `doc/验证记录.md`。
- Redis 命中时 R2DBC 查询为 0。

---

## W08 Domain 图（P0）

**领域模型总图**　[SVG](uml/domain-model.svg) · [PNG](uml/domain-model.png) · [PlantUML 四页源文件](uml/domain-model.puml)。分策略查看[结构化](uml/domain-model_001.svg)、[DDD](uml/domain-model_002.svg)和[FullPower](uml/domain-model_003.svg)的约束类图。

**V42 验收**　采用课程参考仓库 `c2301ef` 中的 `uml-class-sequence-diagrams` 技能。[代码导读](后端UML与代码导读.md)也提供包图、角色继承顺序图、技能来源和导出命令。

**用户原话**：绘制 Domain 图，按业务职责划分对象，一个领域对象对应多张表（按照 UML 图 skill）。

**要做**

1. 使用 `~/.codex/skills/uml-class-sequence-diagrams` skill。
2. 在 `doc/uml/` 新增 `domain-model.puml`（更新 `packages.puml` 和 `后端UML与代码导读.md`，不新建文档），按业务职责划分：身份与凭据、组织、应用、全局角色与继承、权限树、API 目录与映射、RBAC2 约束、会话与上下文、审批与复核、审计与日志、Webhook。
3. 每个领域对象在类图注释里列出对应的多张 MySQL 表（例如 `GlobalRole` ↔ `global_roles` + `global_role_inheritances` + `global_role_permissions`；`User` ↔ `users` + `memberships` + `identity_credentials`）。
4. 分别给出 structured / ddd / fullpower 三种视角的领域类图（同一业务对象在三套里的形态不同：structured 是 DTO + Service，ddd 是聚合 + 仓储端口，fullpower 是带仓储引用的领域对象 + Dependencies record）。
5. 渲染 svg/png（`scripts/render-uml.ps1`）。

**验收**

- 图中每个类、字段、依赖都能在源码中定位；每张表/集合都在某个领域对象的注释里出现。

---

## W09 需求规格说明书与前后端测试代码（P0）

**用户原话**：更新需求规格说明书和权限管理系统前后端测试代码，要求按照需求设计测试用例，覆盖正常空间和异常空间的等价类和边界值（参考写测试用例的 skill）。

**要做**

1. 更新 `doc/requirements.md`（不新建）：新增 R35–R40 分别对应 RBAC2 约束、加密与签名、MongoDB 日志、Redis 读缓存、WebFlux 高频接口、三套实现分层；每条含参与者、前置条件、输入、正常结果、拒绝条件、数据变化、测试入口。
2. 测试设计：每条需求在 `doc/requirements.md` 第 5 节矩阵旁增加"等价类表"（正常空间 / 异常空间）和"边界值表"，再对应到测试方法。`course-project-tdd` skill 只讲流程，等价类/边界值划分按下例格式自行设计：

   | 等价类 | 输入 | 预期 |
   |---|---|---|
   | 正常：基数上限内 | 用户已有 2 个角色，上限 3，再授 1 个 | 200 |
   | 边界：恰好等于上限 | 已有 3 个，上限 3，再授第 3 个... 第 4 个 | 第 3 个 200，第 4 个 409 |
   | 异常：互斥 | 已有 A，再授 B（A⊥B） | 409 `CONSTRAINT_MUTUAL_EXCLUSION` |

3. 后端测试：新增 `backend/src/test/java/com/melonhub/rbac/requirements/h_constraints/`、`i_security/`、`j_cache_reactive/`，每个需求至少覆盖正常 1 条 + 每个异常等价类 1 条 + 每个边界 2 条（边界内/外）。三套实现用共享契约测试基类（参考 `DddDomainAndDualStrategyParityUnitTest`）各跑一遍。
4. 前端测试：`frontend/tests/` 增加 RBAC2 约束管理页、用户姓名/电话显示、审计日志查询页的组件测试（`node --test`）；覆盖表单校验的等价类（空值、长度上限、格式错误）。
5. 全部走 HTTP 入口（延续 T03 的要求）。

**验收**

- 每条新需求在矩阵中有至少一个测试方法，且矩阵中不存在没有等价类对应的测试。
- `mvn test` 三策略 + `npm test` 全绿；覆盖率不下降。

---

## W10 设计文档：四种设计比较（P1）

**用户原话**：更新权限管理系统设计文档，要求按照课程项目管理工程中的，重点在于比较结构化设计、领域驱动设计、满血模型设计和函数式设计的不同。函数式设计只比较就行，不需要实现，而且前三种设计的代码也可能会混杂部分函数式设计。

**要做**

1. 更新 `doc/四种后端设计比较.md`（不新建），扩写为四种设计比较；同步更新 `doc/ARCHITECTURE.md` 与 `doc/后端UML与代码导读.md` 的对应章节。
2. 比较维度：职责归属（数据+行为放哪）、跨对象业务如何协调、数据访问从哪里发起、事务边界在哪、可测试性、对存储技术更换的抵抗力、代码量、团队理解成本、与课程参考仓库的一致性。
3. 每个维度用一个**本项目真实代码片段**对照（同一用例在三套实现中的写法，例如"授予角色并校验 RBAC2 共现约束"），不要用伪代码。
4. 函数式设计一节：只比较，不实现。说明其核心（不可变数据、纯函数、组合、代数效应）与前三种的异同；并指出 structured/ddd/fullpower 现有代码中已经出现的函数式痕迹（Java record、`Stream` 用法、`Map.of`、无副作用静态工厂等），给出具体类名和方法名。
5. 结尾给出选型建议：什么场景用哪种，以及本项目的取舍理由。

**验收**

- 文档中每个代码引用都能在源码中找到，且片段与源码一致（抽查 10 处）。
- 文档与 W01–W09 完成后的代码状态一致，不描述已被替换的旧结构。

---

## 执行顺序与依赖

| 批次 | 任务 | 依赖 | 说明 |
|---|---|---|---|
| 1 | W01 | — | 按参考仓库分层，structured / ddd / fullpower **三套完整实现**，覆盖全部用例 |
| 2 | W02 | W01 | 业务数据回归 MySQL，删除业务库 Mongo 分支；正式环境切换前先演练 |
| 3 | W04 → W03 | W02 | 先有签名和加密，再加约束（约束记录也要签名） |
| 4 | W05 → W06 | W02 | 日志库独立；Redis 依赖 T01 |
| 5 | W07 | W01、W06 | 仅 FullPower，R2DBC 连 MySQL |
| 6 | W08、W09 | W03–W07 | 图和测试随功能补齐，此处为全量收口 |
| 7 | W10 | 全部 | 最后写比较 |

W03、W04、W06 每项都要在 **structured、ddd、fullpower** 三套中同步落地（第 7 条原话：以上 2，3，4，5 点需要在结构化设计和领域驱动的设计中同步实现。第 6 点仅仅需要在满血模型中实现。），并在 `doc/答辩整改验收记录.md` 分别记录。
