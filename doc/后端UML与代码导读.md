# MelonHub 后端 UML 与代码导读

本导读以 V40 及 R35–R40 的三套实现为准。业务数据统一使用 MySQL，按 `melonhub.backend-strategy=structured|ddd|fullpower` 选择实现。MongoDB 只由 `com.melonhub.logging` 提供独立运行日志适配器。

## 1. 包依赖

![后端包依赖](uml/packages.png)

[SVG](uml/packages.svg) · [PlantUML 图源](uml/packages.puml)

箭头表示主要源码依赖，不表示 HTTP 请求或调用时序；图按职责合并了部分包。`controller/security/config` 经 `service.port` 使用用例；结构化实现直接使用 DAO 等共享设施；DDD 与 FullPower 应用服务使用各自的领域模型和仓储端口。领域层不依赖 Spring/JPA。应用层仍使用共享 DTO、管理员身份及范围契约，例如 `DddBoundary` 将 `service.port.common.Visibility` 转为领域 `DomainVisibility`；这与直接调用 DAO 查询不同。三套策略是同一应用的实现选择，不是独立部署的微服务。

边界检查见 [ArchitectureBoundaryUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/ArchitectureBoundaryUnitTest.java)，启动装配见 [BackendStrategyWiringUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/BackendStrategyWiringUnitTest.java)。包与职责清单见 [架构说明](ARCHITECTURE.md#10-工程分层与三策略后端structured--ddd--fullpower)。

### 1.1 领域对象与三种实现视角

![MelonHub 统一身份、授权、治理、审计与日志领域模型](uml/domain-model.png)

[SVG](uml/domain-model.svg) · [PlantUML 图源](uml/domain-model.puml)

同一图源还包含三个实现视角，分别展示 structured 的 Service + DTO + DAO、DDD 的领域聚合与仓储端口、FullPower 的领域对象与仓储端口：

- [Structured 实现视角 PNG](uml/domain-model_001.png) · [SVG](uml/domain-model_001.svg)
- [DDD 实现视角 PNG](uml/domain-model_002.png) · [SVG](uml/domain-model_002.svg)
- [FullPower 实现视角 PNG](uml/domain-model_003.png) · [SVG](uml/domain-model_003.svg)

领域模型图中的注释列出每个对象对应的 MySQL 表，运行日志对象对应 MongoDB `melonhub_log` 下按月分表的集合。FullPower 类图按当前源码绘制，显示应用服务、领域模型、仓储 Port 和 JPA Adapter 的关系。

## 2. API 权限查询

`GET /auth/api-permissions/{operationId}`：认证 JWT 和活动会话，查询操作映射，再判断当前用户是否具有对应权限。已登记操作返回 `{operationId, allowed}`；未登记返回 `404 API_OPERATION_NOT_FOUND`；认证失败返回 `401`。

这是 MelonHub 提供的接口，可用于比较设计。当前老师课程后端实际通过 `/auth/me` 获取权限集合，不能把本接口时序图称作课程系统实际请求链路，证据见 [课程权限接入核对](课程权限接入核对.md)。

### 2.1 结构化实现

![结构化 API 权限类图](uml/api-permission-class.png)

[SVG](uml/api-permission-class.svg) · [图源](uml/api-permission-class.puml)

![结构化 API 权限时序图](uml/api-permission-sequence.png)

[SVG](uml/api-permission-sequence.svg) · [图源](uml/api-permission-sequence.puml)

代码阅读顺序：

1. [IdentityController.apiPermission](../backend/src/main/java/com/melonhub/rbac/controller/IdentityController.java) 接收 HTTP 参数并委托 [IdentityUseCase](../backend/src/main/java/com/melonhub/rbac/service/port/identity/IdentityUseCase.java)。
2. [StructuredIdentityService.checkApiPermission](../backend/src/main/java/com/melonhub/rbac/service/structured/identity/StructuredIdentityService.java) 调用 `authenticatedUser`；辅助方法展开了令牌校验和会话、用户读取。
3. 同一服务用 `API_PERMISSION_CODES.get(operationId)` 取映射，通过 [IdentityDao.permissions](../backend/src/main/java/com/melonhub/rbac/dao/IdentityDao.java) 查询权限并做 `contains` 判断。

图聚焦有效令牌之后的会话、用户、操作映射分支；Bearer 格式、哈希工具和 JWT 内部算法不展开。类图只展示相关成员。

### 2.2 DDD 实现

![DDD API 权限类图](uml/api-permission-ddd-class.png)

[SVG](uml/api-permission-ddd-class.svg) · [图源](uml/api-permission-ddd-class.puml)

![DDD API 权限时序图](uml/api-permission-ddd-sequence.png)

[SVG](uml/api-permission-ddd-sequence.svg) · [图源](uml/api-permission-ddd-sequence.puml)

代码阅读顺序：

1. [DddIdentityService.checkApiPermission](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/identity/DddIdentityService.java) 仍承担只读事务和流程协调，`authenticatedUser` 经仓储/加密网关读取身份。
2. 静态目录 [CoursePermissionCatalog.requirePermissionForOperation](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/value/CoursePermissionCatalog.java) 决定操作对应权限；[IdentityAccountAggregate.hasUiPermission](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/IdentityAccountAggregate.java) 根据账号权限快照判断。
3. [IdentityRepositoryPort](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/repository/IdentityRepositoryPort.java) 的实际实现是 [JpaIdentityRepositoryAdapter](../backend/src/main/java/com/melonhub/rbac/service/ddd/infrastructure/JpaIdentityRepositoryAdapter.java)，内部委托共享 `IdentityDao`。
4. [DddBoundary.execute](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/common/DddBoundary.java) 捕获 `DomainException` 并调用 [ApiErrors](../backend/src/main/java/com/melonhub/rbac/exception/ApiErrors.java) 转为 `ApiException`。

时序图省略认证成功路径的展开，重点展示领域判断与异常转换。`action.get()` 表示服务方法内传给 `DddBoundary` 的 Supplier lambda，不是服务类声明的新公开方法。

## 3. 创建分级管理员

`POST /api/admin/accounts`：控制器先经过功能鉴权与参数校验，服务在事务内锁定管理员账号行，读取层级和角色功能，校验候选节点，保存账号及范围并审计。非法候选层级返回 `409 CONFLICT`；正常返回 `200 {id, username}`。缺权限、非法参数等前置错误另有 `403/400`，不应统称 409。

### 3.1 结构化实现

![结构化管理员类图](uml/admin-account-class.png)

[SVG](uml/admin-account-class.svg) · [图源](uml/admin-account-class.puml)

![结构化管理员时序图](uml/admin-account-sequence.png)

[SVG](uml/admin-account-sequence.svg) · [图源](uml/admin-account-sequence.puml)

[AccountController.create](../backend/src/main/java/com/melonhub/rbac/controller/AccountController.java) 经 [AuthUseCase](../backend/src/main/java/com/melonhub/rbac/service/port/console/AuthUseCase.java) 调用 [StructuredAuthService.createAccount](../backend/src/main/java/com/melonhub/rbac/service/structured/console/StructuredAuthService.java)。服务协调 [AuthDao](../backend/src/main/java/com/melonhub/rbac/dao/AuthDao.java) 加锁/读写，以及 [AdminRoleDao](../backend/src/main/java/com/melonhub/rbac/dao/AdminRoleDao.java) 读取功能。私有 `with`/`requireConsistent` 调用静态过程集 [StructuredAdminHierarchyProcedures.replaceNode/findViolations](../backend/src/main/java/com/melonhub/rbac/service/structured/admin/StructuredAdminHierarchyProcedures.java)，把数据作为参数传入规则过程。

### 3.2 DDD 实现

![DDD 管理员类图](uml/admin-account-ddd-class.png)

[SVG](uml/admin-account-ddd-class.svg) · [图源](uml/admin-account-ddd-class.puml)

![DDD 管理员时序图](uml/admin-account-ddd-sequence.png)

[SVG](uml/admin-account-ddd-sequence.svg) · [图源](uml/admin-account-ddd-sequence.puml)

[DddAuthService.createAccount](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/console/DddAuthService.java) 经 [AdminAccountRepositoryPort](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/repository/AdminAccountRepositoryPort.java) 加锁并加载节点，结合角色功能构造 [AdminHierarchy](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/AdminHierarchy.java)。候选节点包含不可变范围 [AdminScope](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/value/AdminScope.java)，由 `tree.validateCreate` 判断层级一致性。存储实现为 [JpaAdminAccountRepositoryAdapter](../backend/src/main/java/com/melonhub/rbac/service/ddd/infrastructure/JpaAdminAccountRepositoryAdapter.java)。

两幅时序图都聚焦前置角色、目标上级和范围解析成功后的候选一致性分支；省略的前置步骤在图内注明。模型负责规则，事务与数据库锁仍由应用服务和基础设施保障，不能声称领域对象独自保证并发一致性。GRASP 与概念边界见 [结构化设计与 DDD 设计的区别与联系](结构化设计与DDD设计的区别与联系.md)。


## 4. RBAC1 角色继承

角色继承属于业务角色授权模型。当前规则定义为子角色继承父角色的权限，继承关系限定在同一部门 × 软件隔离域内。用户分配子角色后，权限上下文、统一身份权限查询、权限反查和模拟结果沿父角色链展开并去重。循环继承和跨域继承在应用层拒绝，V17 的复合外键负责数据库域一致性。

### 4.1 structured 实现

![structured RBAC1 角色继承类图](uml/role-hierarchy-class.png)

[SVG](uml/role-hierarchy-class.svg) · [图源](uml/role-hierarchy-class.puml)

![structured RBAC1 角色继承时序图](uml/role-hierarchy-sequence.png)

[SVG](uml/role-hierarchy-sequence.svg) · [图源](uml/role-hierarchy-sequence.puml)

[StructuredRbacService.roleParents](../backend/src/main/java/com/melonhub/rbac/service/structured/rbac/StructuredRbacService.java) 校验父角色属于当前域，并用 `RbacDao.inheritedRoleIds` 检测循环，再整体替换 `role_inheritances`。上下文读取由 [ContextDao](../backend/src/main/java/com/melonhub/rbac/dao/ContextDao.java) 展开继承链。

### 4.2 DDD 实现

![DDD RBAC1 角色继承类图](uml/role-hierarchy-ddd-class.png)

[SVG](uml/role-hierarchy-ddd-class.svg) · [图源](uml/role-hierarchy-ddd-class.puml)

![DDD RBAC1 角色继承时序图](uml/role-hierarchy-ddd-sequence.png)

[SVG](uml/role-hierarchy-ddd-sequence.svg) · [图源](uml/role-hierarchy-ddd-sequence.puml)

[DddRbacService.roleParents](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/rbac/DddRbacService.java) 通过 [RbacRepositoryPort](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/repository/RbacRepositoryPort.java) 访问继承关系。当前 DDD 代码把角色层级校验和事务编排放在应用服务，端口适配器委托 `RbacDao`；权限闭包在权限上下文仓储读取路径中展开。图中没有虚构独立的领域聚合。

## 5. FullPower 与日志层

FullPower 的入口位于 `service.fullpower.application`，领域对象和仓储端口位于 `service.fullpower.domain`，JPA 适配器位于 `service.fullpower.infrastructure`。它与 structured、ddd 通过 `service.port` 选择性装配，三套实现之间没有源码依赖。

运行日志由 `LayerLoggingAspect` 记录 controller、service 和 infrastructure 层调用摘要，`MongoAuditLogAdapter` 写入独立 MongoDB 数据库 `melonhub_log` 的月度集合。业务审计哈希链仍由 MySQL 的 `AuditEvent` 和 `AuditSeal` 保存。日志 MongoDB 不可用时适配器异常被吞掉，业务请求继续执行。

### 5.1 以同一条授权规则读四种设计

对照[四种设计比较](结构化设计与DDD设计的区别与联系.md)中的真实代码，先找到 AuthorizationController 的约束管理入口，再跟踪以下路径。

| 视角 | 适合观察的调用 |
|---|---|
| 结构化 | StructuredConstraintService.evaluate 筛选规则后交给 checkConstraints |
| DDD | DddConstraintService 传入投影函数，Rbac2DomainService.check 选择聚合 |
| 满血模型 | User.checkConstraints 或 Role.checkConstraints 从 ConstraintDependencies 加载规则和检查器 |
| 函数式 | 观察各自的 CoOccurrenceChecker.validate 对同一集合的判断，以及外层读取和保存产生的副作用 |

高频 API 的另一条调用链从 ReactiveIdentityHandler 经 ReactiveIdentityUseCase 到 FullPowerReactiveIdentityService，按需调用 ReactiveReads 和 IdentityGateway，由 R2dbcIdentityRepository 访问 MySQL。第 2 节原有的 MVC 时序图仍适用于兼容入口。四种设计中前三种可启动，函数式部分没有独立部署或图中服务。

## 6. 重新生成

十四份 `.puml` 是图源，每份同时输出 PNG 与 SVG。安装 Java 并准备 PlantUML JAR 后，在仓库根目录执行：

```powershell
./scripts/render-uml.ps1 -PlantUmlJar '<已有 PlantUML JAR 的绝对路径>'
```

也可设置 `PLANTUML_JAR` 后直接运行脚本。图使用 Microsoft YaHei；导出后需打开 PNG 核对字体、连线、执行条与布局。生成器见 [render-uml.ps1](../scripts/render-uml.ps1)。

## 按职责读图

[领域与存储](uml/domain-model.svg) 从用户、组织和应用出发，按注释定位关系表和日志集合。图内无包前缀的字段以 entity 包持久化对象为准。ApplicationApi.permissionIds 对应集合表两列，日志视图位于 service.port.audit。迁移记录由 Flyway 维护。

同一个 RBAC2 决策可沿三条路径阅读。[结构化](uml/domain-model_001.svg) 在服务中投影候选集合并调用插件。[DDD](uml/domain-model_002.svg) 把快照交给领域服务和两个聚合。[FullPower](uml/domain-model_003.svg) 在 User 和 Role 内使用构造时注入的仓储与校验器。这里的 User 是规则对象，与首图同名 JPA 实体分属两个包。[包图](uml/packages.svg) 另列出高频鉴权网关及适配器。

### 授权写入与验签

从 FullPowerConstraintService 到 ConstraintCatalogService，再到 User 或 Role。ConstraintDependencies 提供仓储和校验器。业务网关通过 fullpower.domain.gateway.PlatformGatewayPorts 定义。对照读取时可以从 RbacDao 的 DOMAIN_ASSIGNMENTS 进入，映射结果附带关系实体供 SignedRows 验签，Jpql 不把校验用的列写入 HTTP 协议。WebFlux 兼容查询在 R2dbcIdentityRepository.legacy 验证相同的字段。
