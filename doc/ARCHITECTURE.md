# MelonHub 架构 · V44

## 1. 全局授权与组织关系

```text
RBAC2   用户 ──全局授予──▶ 全局角色 ──权限关联──▶ 各应用权限树 ──映射──▶ API
           基数 / 互斥 / 共现      ↑ 父角色继承      基数 / 互斥 / 共现

组织    用户 ──成员关系──▶ 部门树           数据范围 ──限制──▶ 可操作的记录
```

功能授权从用户和全局角色出发。应用决定读取哪棵权限树。部门只用于组织关系和数据范围，既不拥有角色，也不作为角色或权限的命名空间。

例如，教师在两个部门任职，课程系统的登录权来自一个全局角色。调往另一部门后仍可登录课程系统。若还需查询课程审计，必须另有有效的 `AV` 映射，并被明确授予相应部门的数据范围。仅加入部门不会得到任何角色。员工离职应停用账号并按流程撤销授权，不能只移出部门。

### 控制台如何管理自身

控制台和课程系统共享用户及全局角色，各自有登录节点、菜单和按钮。`melonhub-console` 的四个菜单分组为组织与软件、授权管理、审批与复核、安全与审计。分组和操作页面用于导航与祖先推导，不能代替具体功能码。查看菜单与操作页面是同级节点。只勾选操作按钮会推导登录和结构祖先，不会推导查看全部用户的权利。

1. 三种实现取当前有效权限。`AdminPrincipal.canUse` 结合功能与管理范围过滤可执行项。菜单控制路由，按钮控制操作，后端 `AdminFunctionGuard` 每次独立鉴权。
2. 应用范围只覆盖目标应用。用户、部门、搜索与导出不再把该范围当作全组织范围。本应用的审计记录仍按应用筛选。部门范围限定组织数据，平台范围允许访问全局对象，每种范围都需要对应功能。
3. `ConsoleActionCatalog` 从实际注册的管理接口及 `@RequiresFunction` 生成只读目录。它与鉴权共用声明，排除退役接口。授权范围、角色委派上限和业务对象校验继续在服务端执行。
4. `ConsoleRecovery` 在授权配置锁下检查长期的直接超级管理员授予。停用或删除用户、缩小范围、改为限时、撤权时须保留至少一位账号启用、具登录凭据并配置平台范围的恢复管理员。平台编码、启用状态、内置功能及恢复角色受保护。交接前先用接任者验证实际登录和操作。

## 2. 写入、继承和约束

1. `AuthorizationController` 按功能点和管理范围鉴权。全局授予及约束要求全量范围，应用管理员只维护其有权管理的应用配置。控制台自身高权限的委派还需专门校验。
2. 同步用例按变更后的关系构造候选集合。角色继承在平台范围内形成有向无环图。权限父子关系保持在单一应用内。
3. `USER_ROLE` 和 `ROLE_PERMISSION` 都由 `ConstraintChecker` 插件处理。基数上下界可相等，互斥双向，共现有向。可按应用限定校验对象。若 A 依赖 B，整组授予 A、B 可行，先只授 A 或事后只撤 B 均不允许。
4. 校验通过才保存业务关系、签名和审计。生效中的规则若与已有数据冲突，可在约束状态中查看，不会自动补权。新增类型按现有 `supports`、参数接受和 `validate` 契约注册实现，可复用表和执行流程。三套策略均有独立实现和公共契约测试。
5. 全局变更需考虑所有受影响应用，申请批准时确认应用集合，复核只回收快照对应的 `grantId`。用户授权变化通过事务外盒通知接入方。

## 3. 读取、会话和数据范围

登录验证 BCrypt、用户可用性及目标应用登录权，创建数据库会话并签发带受众的身份令牌。每次读取验证有效会话及目标应用，解析尚未过期的授予和可用父角色，折算权限祖先及 API 映射。停用上级后其后代不能继续生效。角色名称、界面权限及接口操作码分别返回。

MVC 使用无状态 Spring Security `SecurityFilterChain`。框架的 `AuthenticationFilter` 调用项目的认证提供者校验统一控制台会话、兼容管理员会话或应用密钥，授权链要求受保护接口已认证。请求上下文过滤器负责请求编号、响应安全头、登录限流和退役入口的 410 响应。控制台功能与业务对象范围由原用例检查。

组织变更保留会话和全局授予。改登录标识、账号停用、凭据修改及强制下线会撤销相应会话。控制台功能与其可管理对象分别校验。课程内课程、教学班等对象归属继续由课程应用判断。

## 4. 存储、安全和性能

| 位置 | 数据、校验和失败语义 |
|---|---|
| MySQL | `users` 和身份凭据，全局角色、授予、权限映射与角色继承，部门及成员，约束、业务审计和投递队列。Flyway 管理升级 |
| 数据保护 | BCrypt 只保存口令摘要。姓名和电话以独立随机 IV 的 AES-GCM 加密，姓名另有检索值。验签覆盖用户、全局授予和角色权限，角色权限集合另有封签，删除关系也可检出。异常返回 409，禁止直接对可疑数据重签 |
| Redis | Spring Cache 与响应式热读分别按用户、会话、应用等必要维度缓存，失效代号阻止过时结果回填。有效期受授予到期限制。缓存不可用时回源，恢复时更新纪元。跨实例限额在 Redis 不可用时降级为实例内限流 |
| MongoDB | Spring Data MongoDB 按上海自然月写入运行日志，支持跨月、请求编号和操作人查询。写入失败不回滚业务，查询返回可用状态。MySQL 中的业务审计链单独验证 |
| 凭据 | 签名与加密使用独立密钥，按版本读取。Webhook 验签基于原始请求体。禁写令牌、口令、密钥和明文联系方式到日志 |

## 5. 数据库切换

`V41__GlobalRolesOnly` 先核查 13 张待退役表和存量约束。只要有未处理的旧授权数据或非全局规则，就在删除前中止。满足条件后移除旧表及用户的当前部门列，安全版本列改为 `security_version`，迁移控制台功能编码和会话撤销订阅。用户签名序列保留一个固定空位，以便验证历史签名。历史迁移仍可重放，线上没有旧模型运行开关。

## 6. 工程分层与三策略后端（Structured / DDD / FullPower）

同一 Spring 应用按 melonhub.backend-strategy 排他选择 structured、ddd 或 fullpower。默认 structured，正式部署为 fullpower。调用方使用 service.port 的 15 个同步用例。FullPower 另提供 ReactiveIdentityUseCase。各策略目录没有互相转发，入口 DTO、安全上下文、错误映射和底层技术设施仍在模块内共享。

| 阅读问题 | Structured | DDD | FullPower |
|---|---|---|---|
| 角色授权的事务入口 | StructuredAuthorizationService | DddAuthorizationService | FullPowerAuthorizationService |
| 权限树规则 | Service 装载并校验 | ApplicationPermission 校验应用层装载的树 | ApplicationPermission 通过领域仓储加载并校验同应用的节点 |
| 谁组织候选集合 | 事务脚本 | DddAuthorizationCatalog，经领域服务与对象校验 | AuthorizationCatalogService，经领域对象装载关联数据 |
| 谁决定约束是否满足 | StructuredConstraintService 和检查器 | Rbac2DomainService 分配给 UserAggregate 或 RoleAggregate | User、Role 借助 ConstraintDependencies 读取规则并校验 |
| 谁保存角色 | DAO | 应用服务通过领域仓储 | GlobalRole.save 使用注入的仓储 |
| 同步读与审计 | 策略内声明缓存，经端口访问基础设施 | 独立适配器 | 独立适配器及响应式缓存 |

**高频路径**　两组代理在 FullPower 时把 POST /auth/login、GET /auth/me、GET /auth/api-permissions、GET /auth/api-permissions/{operationId}、GET /auth/permissions/{permission} 分发至 Reactor Netty。ReactiveIdentityHandler 调用 FullPowerReactiveIdentityService，数据库适配器使用 Spring DatabaseClient 与独立的 R2DBC 池。BCrypt 工作离开事件循环。注销、管理与治理经 MVC，授权与会话失效要在两个入口同时可见。

FullPower 响应式入口在独立 Reactor Netty 服务上装配 Spring Security `SecurityWebFilterChain`。四条读取接口在认证阶段验证 JWT、活动会话及应用受众，处理器使用同一次认证读取的授权快照。登录继续走既有的账号校验与会话签发用例。

**设计选择**　四种设计的九个维度、授权和共现用例、真实源码及测试入口见[四种设计比较](结构化设计与DDD设计的区别与联系.md)。函数式设计只比较纯计算、组合与外部副作用的边界。已有 record、Stream 和集合工厂可以直接用于三套实现。领域及包关系见[后端 UML 与代码导读](后端UML与代码导读.md)。



### 控制台管理范围与登录

V43 在主部门之外按用户保存附加管理部门。变更范围时替换整个集合，删除部门前同时检查主部门和附加引用。部门只约束可见和可维护的数据，不创建角色或权限。

V44 用统一凭据记录控制台的连续失败次数和锁定截止时间。结构化实现的事务入口、DDD 和 FullPower 的服务外观仅对已计数的凭据错误提交失败状态，其他业务异常仍回滚。按用户和凭据的固定顺序加锁，读取当前密码与二次验证状态。并发请求不能覆盖彼此的失败次数或重复消费同一动态口令。课程身份登录与控制台令牌使用不同受众，控制台锁定不阻止课程登录。

### 控制台 V42

V42 调整内置菜单和按钮的层级，保留权限 ID 与现有授予。控制台操作目录来自 MVC 路由及 `@RequiresFunction`，批量导入同时要求分配和导入权限。应用范围管理员的组织操作与按应用查看审计分别判断。平台恢复角色保持固定，最后一位拥有永久授予、平台范围和登录凭据的启用管理员受保护。

## 7. 证据与限制

[需求规格](requirements.md)按需求链接测试，[接口说明](API.md)列举路由，[验证记录](验证记录.md)区分自动化、备份副本和正式入口验证。生产单后端副本仍有重启窗口。版本回退必须按[部署手册](../deploy/README.md)联合恢复程序、数据库和相应密钥。

<a id="principles"></a>
## 8. 七大设计原则

下面以“申请和审核不能由同一角色同时持有”为例，说明各条原则如何影响本项目的代码。相应的验收条件见[需求规格第 1.2 节](requirements.md)。

| 原则 | 在本项目中的设计选择 | 代码和验证依据 |
|---|---|---|
| 单一职责原则 | `MutualExclusionChecker` 判断两个标识是否同时出现。角色关系由各自的 `ConstraintGraph` 展开，HTTP 409 的映射由 `ApiErrors` 完成 | [互斥规则](../backend/src/main/java/com/melonhub/rbac/service/structured/constraint/MutualExclusionChecker.java)和[异常映射](../backend/src/main/java/com/melonhub/rbac/exception/ApiErrors.java)可分别测试 |
| 开闭原则 | 按 `supports` 选择插件，`accepts` 解释参数，`validate` 处理快照。校验器从 Spring 集合注入。增加规则时为各策略注册实现，既有规则及关系表保持不变 | [校验契约](../backend/src/main/java/com/melonhub/rbac/service/port/constraint/ConstraintChecker.java)。集成测试 `registeredCheckerNeedsNoTableOrEngineChange` 注册时间窗规则。管理页若要编辑新参数，还需添加对应表单 |
| 里氏替换原则 | 同步控制器始终接收相同的用例端口。Structured、DDD 和 FullPower 对同一授权请求遵守相同的状态码、持久化、签名和拒绝语义 | [装配测试](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/StructuredStrategyWiresAllUseCasesExclusivelyUnitTest.java)检查互斥装配。[授权契约测试](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/OneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestorsIntegrationTest.java)在三种运行配置下复用 |
| 依赖倒置原则 | 控制器面向 `AuthorizationUseCase` 与 `ConstraintUseCase`。领域层依赖纯 Java 契约，存储实现负责实体转换，HTTP 适配层接收 `DomainFailure` | [授权端口](../backend/src/main/java/com/melonhub/rbac/service/port/authorization/AuthorizationUseCase.java)、[错误契约](../backend/src/main/java/com/melonhub/rbac/service/port/error/DomainFailure.java)和[架构测试](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/BackendImplementationsHaveNoCrossReferencesUnitTest.java) |
| 接口隔离原则 | 约束管理只依赖规则和快照接口。身份同步读取和异步读取各自有入口，前两种策略无需实现响应式端口。审计写入和运行日志也分开 | [身份端口](../backend/src/main/java/com/melonhub/rbac/service/port/identity)、[审计端口](../backend/src/main/java/com/melonhub/rbac/service/port/audit)与[制品检查](../scripts/verify-strategy-packages.py) |
| 迪米特法则（最少知识原则） | 前端只提交直接父角色和直接权限 ID。控制器把请求交给用例，角色关系、授予与应用范围由策略内部解析。切换存储不需要前端了解关联表 | [角色编辑器](../frontend/src/components/RoleEditor.vue)、[授权控制器](../backend/src/main/java/com/melonhub/rbac/controller/AuthorizationController.java)、[角色关系快照](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/ConstraintGraph.java) |
| 合成复用原则（组合聚合复用原则） | 通过仓储和规则校验器组合行为。DDD 领域服务协调聚合，FullPower 领域对象持有依赖集合，策略之间不继承业务实现 | [DDD 领域服务](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/collaboration/Rbac2DomainService.java)、[FullPower 依赖集合](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/collaboration/ConstraintDependencies.java)和[角色对象](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/model/Role.java) |

### 8.1 继承变更如何校验

并排阅读[结构化](uml/role-hierarchy-sequence.svg)、[DDD](uml/role-hierarchy-ddd-sequence.svg)和 [FullPower](uml/role-hierarchy-fullpower-sequence.svg) 的顺序图。三种实现拥有各自的 `ConstraintGraph`，共享输入和拒绝语义。

1. 在授权配置锁内验证父角色、环路、权限存在性和委派上限。在内存中用新配置替换待修改的角色，保留其他角色关系。新建时用 0 表示尚未分配 ID 的角色。
2. 从被修改的节点沿反向关系找全部后代，再从每个受影响角色沿父链汇总直接配置的权限。多个父角色贡献同一权限时只计一次。按钮带出的默认页面、菜单和登录路径用于展示与访问判断，静态约束只计算配置的关系。
3. 若用户角色规则启用，批量找到受影响角色的持有人，载入完整的有效授予并展开角色继承。检查每个候选集合，按应用限定的规则只检查该应用内的投影。全局规则仍能看到不同应用的关系。
4. 失败时合并相同规则编号，返回 409。校验通过再持久化直接关系、签名、通知和审计。角色、用户和应用状态查询采用相同的继承口径。已有规则与历史分配发生冲突时，状态页显示违规，管理员显式处理。

静态检查保留已配置的继承关系，包括停用角色。运行时会排除停用角色和过期授予。权限树祖先与角色继承是两条不同的路径。例如，提交角色继承查询角色获得列表页，同时直接拥有提交按钮，二者都计入静态集合。自动补齐的登录和菜单不会增加这两项的计数。

### 8.2 单独构建三套实现

架构边界在服务实现。每种策略独立编译、装配和运行，共用 HTTP 契约、用例端口、数据库结构、技术设施和外部验收用例。三个制品无需对方的类或运行实例。默认包保留运行时切换，单策略包用独立输出目录，避免增量编译混入其他实现。

在项目根目录执行以下命令。这里的打包步骤跳过执行测试，完整测试需另行在本机测试库执行。

```powershell
mvn -f backend/pom.xml -Pstructured -DskipTests package
mvn -f backend/pom.xml -Pddd -DskipTests package
mvn -f backend/pom.xml -Pfullpower -DskipTests package
python scripts/verify-strategy-packages.py
```

产物位于 `backend/target/<策略>/rbac-service-1.0.0.jar`。各包默认选择自己的策略，运行环境若已有 `MELONHUB_BACKEND_STRATEGY`，需与制品匹配。数据库与密钥按部署环境单独配置。单策略编译只纳入该制品能引用的测试类。跨实现对照测试使用不带单策略 profile 的默认构建，再按三种运行配置分别执行。制品检查会读取应用类及其引用，检查其他策略是否混入，验证 WebFlux、Spring Data R2DBC 和响应式 MySQL 驱动仅出现在 FullPower 制品。
