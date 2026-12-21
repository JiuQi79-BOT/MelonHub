# MelonHub 结构化设计与 DDD 设计的区别与联系

本文以当前 RBAC1 实现为准。图和源码入口见 [后端 UML 与代码导读](后端UML与代码导读.md)。项目在同一个 Spring Boot 工程中保留了 `structured`、`ddd` 和 `fullpower` 三种后端实现，便于比较三种设计方式在同一业务契约下的差异。

## 1. 先理解两个概念

### 结构化设计

结构化设计按照业务用例和处理步骤组织代码。一个服务方法通常负责读取数据、校验前置条件、执行写入、处理事务和触发审计或缓存失效。规则会被拆成方法或过程，由调用顺序保证一次操作的完整性。

这种设计适合流程清晰、规则主要表现为步骤的功能。它并不等于“没有对象”，服务、DAO、DTO 和接口仍然是对象和抽象；区别在于业务行为主要由服务过程协调，数据对象通常不承担完整的业务决策。

### DDD 设计

领域驱动设计以业务领域概念和不变量为中心。实体、值对象、聚合和领域服务持有与自身状态相关的行为，应用服务负责组织用例、事务和外部协作，仓储端口隔离持久化实现，基础设施适配器连接 JPA、Redis 和其他技术设施。

DDD 不是简单地把类放进 `domain` 包，也不是把每个数据库表都改名为实体。判断是否采用了 DDD，要看业务规则是否归属于能够解释这些规则的领域对象，以及领域层是否尽量不依赖具体数据库和 Web 框架。

### 二者的关系

二者都可以使用分层、接口、依赖倒置和面向对象技术，也都需要应用服务来完成一个完整用例。主要区别是业务规则的组织中心不同：结构化设计以流程为中心，DDD 以领域状态、行为和不变量为中心。DDD 仍然包含流程编排，结构化设计也可以有良好的封装，不能只看类的数量、包名或是否使用接口下结论。

## 2. 项目中的两套实现

MelonHub 在一个 Spring Boot 工程里提供三种可选实现。控制器依赖 `service.port` 的用例接口，启动时按 `melonhub.backend-strategy` 选择 `structured`、`ddd` 或 `fullpower`；它们使用同一 MySQL 业务库、HTTP 契约及共享设施。MongoDB 只接收独立运行日志。

| 比较点 | 结构化实现 | DDD 实现 |
| --- | --- | --- |
| 分解依据 | 以业务用例的步骤组织过程，服务串联读取、校验和写入 | 将部分业务状态与规则封装到领域模型，由应用服务协调事务和外部交互 |
| 管理员创建 | `StructuredAuthService` 调用静态 `StructuredAdminHierarchyProcedures`，节点与角色功能作为参数输入 | `DddAuthService` 构造持有节点和角色功能的 `AdminHierarchy`，调用 `validateCreate` |
| 范围判断 | 过程遍历记录及集合 | `AdminScope` 封装部门/软件范围，提供包含关系判断 |
| API 权限查询 | 服务查询操作映射、读取权限并判断集合包含 | 静态目录负责操作映射，账号模型判断权限，服务通过仓储端口读取数据 |
| 持久化依赖 | 服务直接依赖 DAO | 应用服务依赖领域仓储端口，基础设施适配器委托共享 DAO |
| 并发一致性 | 服务事务、统一锁序与 DAO 锁配合过程校验 | 同样需要服务事务与仓储锁；领域对象负责内存中的规则判断 |
| 测试重点 | 输入数据与过程输出、事务和持久化效果 | 领域决策、应用编排、适配器与事务效果，以及同契约回归 |
| FullPower | 领域对象通过仓储引用自行加载关联对象并完成协作，应用服务保留事务边界和结果转发 | 领域对象、Dependencies、Gateway 和 Repository 的协作是否独立于 JPA 与 Web |

三套实现都由控制器依赖 `service.port` 用例接口，启动时通过 `melonhub.backend-strategy` 选择实现，因此 HTTP 路由、数据库表和对外响应保持一致。结构化实现的主要入口是 `Structured*Service`，DDD 实现的主要入口是 `Ddd*Service`、`domain` 下的模型和 `infrastructure` 下的适配器，FullPower 实现位于 `service.fullpower.application`、`domain` 和 `infrastructure`。

项目采用的是面向部分复杂规则的 DDD 实践，不宣称已经完整实施战略 DDD，也不宣称所有 DDD 应用服务都很薄。`DddRbacService` 等仍然包含用例编排和部分校验，这是当前实现的实际边界。

## 3. 用管理员层级说明差异

创建或修改管理员时，结构化实现由 `StructuredAuthService` 读取账号、角色功能、部门和软件范围，再调用 `StructuredAdminHierarchyProcedures` 按步骤完成校验和写入。规则以过程参数和返回结果的形式传递。

DDD 实现由 `DddAuthService` 组装 `AdminHierarchy`，再调用 `validateCreate`、`validateUpdate` 和 `violations`。`AdminHierarchy` 持有节点、子节点索引和角色功能，负责检查父子关系、角色功能边界和管理范围。`AdminScope` 封装部门与软件集合，并提供范围包含判断。

这体现了同一业务规则的两种组织方式。前者便于沿着业务步骤阅读，后者让层级和范围不变量靠近掌握这些信息的对象。

## 4. 项目中哪些对象属于领域模型

| 当前类型 | 可以据代码说明的性质 | 不应夸大的说法 |
| --- | --- | --- |
| [AdminScope](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/value/AdminScope.java) | 不可变 record，构造时复制集合；按内容比较，封装范围包含关系，是值对象的直接示例 | 不因有一组字段就把所有 DTO 称作值对象 |
| [AdminHierarchy](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/AdminHierarchy.java) | 持有节点、子节点索引和角色功能，检查树结构与授权不变量；可解释为以管理员层级为范围的一致性模型 | 代码注释称“聚合根”，但完整树的读锁和事务在外围；它不是独立持久化实体，也不能单独保证并发一致性 |
| [IdentityAccountAggregate](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/IdentityAccountAggregate.java) | 持有身份、角色和权限快照并提供判断方法 | 名字含 Aggregate 不等于具备完整聚合生命周期、持久化和所有权设计 |
| [CoursePermissionCatalog](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/value/CoursePermissionCatalog.java) | 静态操作映射目录及查询方法 | 它没有实例值语义，不能称为值对象 |
| [PasswordPolicy](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/value/PasswordPolicy.java) | 静态密码规则工具 | 规则工具不是密码值对象 |
| [SystemStatusReport](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/SystemStatusReport.java) | 静态状态结果组装函数 | 不因位于 model 包就称为聚合根 |

因此，不能把 `model` 包的类全部称为聚合根，也不能把 `value` 包的类全部称为值对象。聚合表示业务一致性边界和对象所有权，不能按文件数量计算。

## 5. 面向对象责任分配

**Information Expert（信息专家）**：`AdminHierarchy` 拥有父子节点和角色功能，负责 `validateCreate` / `validateUpdate` / `violations`；`AdminScope` 拥有部门和软件集合，负责 `coversDepartmentsOf` / `coversApplicationsOf`。判断交给掌握所需信息的对象，而不是让控制器复制规则。

**High Cohesion（高内聚）**：层级与范围规则分别集中在上述两个模型。`DddAuthService` 负责用例流程，但仍包含前置校验和审计描述，不能说“所有规则都已从应用服务移出”。

**Low Coupling（低耦合）和 Indirection（中介）**：`DddAuthService` 使用 `AdminAccountRepositoryPort`，实际由 `JpaAdminAccountRepositoryAdapter` 委托 `AuthDao`。更换存储实现时，可以保留领域模型及端口契约；仍需保证锁语义和事务行为，接口本身不会自动保证替换正确。

具体链路：`AccountController.create → AuthUseCase.createAccount → DddAuthService → AdminHierarchy.validateCreate → AdminAccountRepositoryPort`。禁止越界时，在写账号前抛出领域异常，由 `DddBoundary` 转为 HTTP 层使用的异常；事务回滚。

## 6. API 权限查询与双策略体现哪些原则？

**Controller（控制器）**：`IdentityController.apiPermission` 接受系统事件、读取协议参数并委托 `IdentityUseCase`。它不直接查询数据库或复制权限判定逻辑。GRASP Controller 是责任分配概念，不能只凭类带 `@RestController` 注解就认定实现合理。

**Polymorphism（多态）和 Protected Variations（受保护变化）**：`StructuredIdentityService` 与 `DddIdentityService` 实现同一 `IdentityUseCase`。HTTP 调用方保持同一契约，启动配置选择实现。变化被隔离在接口后，但新增功能时仍须维护两套实现并执行回归。

**Information Expert（信息专家）**：DDD 查询中，`IdentityAccountAggregate.hasUiPermission` 持有当前权限集合，所以可负责权限包含判断。这个 API 的领域逻辑较简单，主要差异在责任位置和基础设施隔离；管理员层级 API 更适合展示复杂领域约束。

**Pure Fabrication（纯虚构）**：仓储适配器不是业务世界中的实体，而是为了存储职责和降低耦合设计的软件对象。无需为了凑齐全部 GRASP 原则，为每个 API 强行附会所有原则。

## 7. 两套实现如何保持可比较

- [ArchitectureBoundaryUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/ArchitectureBoundaryUnitTest.java) 检查源码依赖边界；它不能证明领域建模质量或所有运行行为。
- [BackendStrategyWiringUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/BackendStrategyWiringUnitTest.java) 检查两种配置的用例端口装配。
- [DddDomainAndDualStrategyParityUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/nfr_reliability/DddDomainAndDualStrategyParityUnitTest.java) 与 [R19_AdminTreeUnitTest](../backend/src/test/java/com/melonhub/rbac/requirements/e_admin_security/R19_AdminTreeUnitTest.java) 检查选定领域规则和同输入的决策。
- PR #8 复审已执行后端 65 项单测，以及 `structured`、`ddd` 各 109 项 MySQL 集成测试。Redis 两个集成类排除，前端只有 1 项会话竞态自动测试；不能由此宣称全部需求或两种实现“100% 等价”。详见 [需求与测试矩阵](requirements.md#5-需求与测试代码对照矩阵) 和 [验证记录](验证记录.md)。

比较两套实现时，不能只比较返回值，还要同时看事务、锁顺序、缓存失效、审计和异常映射。项目用同一组用例接口、数据库契约和回归场景约束两套实现；在已执行场景中结果一致，但这不等于证明所有未覆盖场景都完全等价。

可以这样概括项目的设计选择：结构化实现提供一条以用例流程为中心的清晰基线，DDD 实现把复杂的管理员层级、授权范围、身份权限和审计规则进一步放入领域模型。两套实现共享契约和基础设施约束，便于验证规则变化，也保留了根据业务复杂度选择实现方式的空间。
