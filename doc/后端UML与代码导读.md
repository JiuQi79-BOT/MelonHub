# 后端 UML 与代码导读 · V42

先看全局角色和权限的两条关系，再按策略看校验在何处执行。每张图保留 PlantUML、SVG 和 PNG。领域图的四页共用同一份源文件。

**领域模型总图**　[直接打开 SVG](uml/domain-model.svg) · [打开 PNG](uml/domain-model.png)。图中按业务对象标注 MySQL 表与 MongoDB 日志集合。

| 主题 | 源文件 | 矢量图 | 位图 |
|---|---|---|---|
| 全局角色、应用与组织 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model.svg) | [PNG](uml/domain-model.png) |
| 结构化校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_001.svg) | [PNG](uml/domain-model_001.png) |
| DDD 校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_002.svg) | [PNG](uml/domain-model_002.png) |
| 满血模型校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_003.svg) | [PNG](uml/domain-model_003.png) |
| 模块与端口 | [PlantUML](uml/packages.puml) | [SVG](uml/packages.svg) | [PNG](uml/packages.png) |
| 全局角色继承 · 结构化类图 | [PlantUML](uml/role-hierarchy-class.puml) | [SVG](uml/role-hierarchy-class.svg) | [PNG](uml/role-hierarchy-class.png) |
| 全局角色继承 · 结构化顺序图 | [PlantUML](uml/role-hierarchy-sequence.puml) | [SVG](uml/role-hierarchy-sequence.svg) | [PNG](uml/role-hierarchy-sequence.png) |
| 全局角色继承 · DDD 类图 | [PlantUML](uml/role-hierarchy-ddd-class.puml) | [SVG](uml/role-hierarchy-ddd-class.svg) | [PNG](uml/role-hierarchy-ddd-class.png) |
| 全局角色继承 · DDD 顺序图 | [PlantUML](uml/role-hierarchy-ddd-sequence.puml) | [SVG](uml/role-hierarchy-ddd-sequence.svg) | [PNG](uml/role-hierarchy-ddd-sequence.png) |
| 全局角色继承 · FullPower 类图 | [PlantUML](uml/role-hierarchy-fullpower-class.puml) | [SVG](uml/role-hierarchy-fullpower-class.svg) | [PNG](uml/role-hierarchy-fullpower-class.png) |
| 全局角色继承 · FullPower 顺序图 | [PlantUML](uml/role-hierarchy-fullpower-sequence.puml) | [SVG](uml/role-hierarchy-fullpower-sequence.svg) | [PNG](uml/role-hierarchy-fullpower-sequence.png) |
| 应用 API 授权 · 结构化类图 | [PlantUML](uml/api-permission-class.puml) | [SVG](uml/api-permission-class.svg) | [PNG](uml/api-permission-class.png) |
| 应用 API 授权 · 结构化顺序图 | [PlantUML](uml/api-permission-sequence.puml) | [SVG](uml/api-permission-sequence.svg) | [PNG](uml/api-permission-sequence.png) |
| 应用 API 授权 · DDD 类图 | [PlantUML](uml/api-permission-ddd-class.puml) | [SVG](uml/api-permission-ddd-class.svg) | [PNG](uml/api-permission-ddd-class.png) |
| 应用 API 授权 · DDD 顺序图 | [PlantUML](uml/api-permission-ddd-sequence.puml) | [SVG](uml/api-permission-ddd-sequence.svg) | [PNG](uml/api-permission-ddd-sequence.png) |
| 管理员账号 · 结构化类图 | [PlantUML](uml/admin-account-class.puml) | [SVG](uml/admin-account-class.svg) | [PNG](uml/admin-account-class.png) |
| 管理员账号 · 结构化顺序图 | [PlantUML](uml/admin-account-sequence.puml) | [SVG](uml/admin-account-sequence.svg) | [PNG](uml/admin-account-sequence.png) |
| 管理员账号 · DDD 类图 | [PlantUML](uml/admin-account-ddd-class.puml) | [SVG](uml/admin-account-ddd-class.svg) | [PNG](uml/admin-account-ddd-class.png) |
| 管理员账号 · DDD 顺序图 | [PlantUML](uml/admin-account-ddd-sequence.puml) | [SVG](uml/admin-account-ddd-sequence.svg) | [PNG](uml/admin-account-ddd-sequence.png) |

## 沿一次角色变更读代码

1. [授权控制器](../backend/src/main/java/com/melonhub/rbac/controller/AuthorizationController.java)校验功能点和管理范围，将完整角色或用户授予请求交给用例。
2. [用例端口](../backend/src/main/java/com/melonhub/rbac/service/port)定义 15 个同步入口和 FullPower 的 1 个响应式入口。三套实现各自装配同一套同步契约。
3. 对比 [structured](../backend/src/main/java/com/melonhub/rbac/service/structured)、[ddd](../backend/src/main/java/com/melonhub/rbac/service/ddd)、[fullpower](../backend/src/main/java/com/melonhub/rbac/service/fullpower) 中授权和约束用例。从 `saveRole`、`grant`、`replaceGrants` 开始读，特别关注共现按最终集合判定。
4. [签名与迁移](../backend/src/main/java/com/melonhub/rbac/security/integrity)覆盖身份和授权关系。[需求测试](../backend/src/test/java/com/melonhub/rbac/requirements)通过调岗、过期、跨应用、签名受损和并发用例验证行为。

管理员账号图描述后台账号管理接口。控制台当前从统一身份登录，业务角色在全局授权页配置。各组织的上下级关系和可查询范围不参与计算角色继承。

## 对照角色变更的三条路径

角色顺序图选取已有角色修改父角色、已启用角色权限规则的场景，省略管理范围检查、审计与通知。图中的 `ids` 表示相应步骤的权限 ID 集合。校验器使用候选关系图找出所有受影响的角色，依次合并各自显式和继承的权限。若还启用了用户角色规则，`holders(changed)` 会查出这些角色的持有人，按用户重新检查所有有效授予。完整规则与七大设计原则见[架构说明](ARCHITECTURE.md#principles)。

| 实现 | 谁负责校验 | 校验通过后如何持久化 |
|---|---|---|
| Structured | [StructuredConstraintService](../backend/src/main/java/com/melonhub/rbac/service/structured/constraint/StructuredConstraintService.java) 组织关系快照并依次调用校验器 | 授权服务调用 `dao.save(role, false)` |
| DDD | [Rbac2DomainService](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/collaboration/Rbac2DomainService.java) 将校验交给用户或角色聚合 | 授权服务通过 DDD 自己的仓储端口保存 |
| FullPower | [ConstraintCatalogService](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/constraint/ConstraintCatalogService.java) 将协作依赖交给用户或角色对象 | `GlobalRole.save()` 调用它持有的仓储 |

`ConstraintConflict` 从实际抛出异常的执行条返回调用者。发生冲突时不会进入保存分支。API 图以有效令牌、已有目标应用登录权为前提，展示操作码检查及权限集合计算。分级账号图只展示与当前校验分支相关的调用。

## 绘图依据与复现

类图和顺序图采用课程指定的 [uml-class-sequence-diagrams 技能](https://gitee.com/mingqcn/course-project-mgt/blob/c2301ef67515bc5aa84f66a3c2cf312c060a55e2/uml-class-sequence-diagrams-skill.zip)及其检查表。使用课程仓库历史版本，技能压缩包的 SHA-256 为 `6656caa03c8f633a17e326b3e2e8bed299c52ad8e193c6ce38d72b5a6eb18aa7`。包图和领域首页的持久化映射沿用 PlantUML 布局。

在 Windows 上准备 JDK 17、PlantUML、Graphviz、微软雅黑、Python 3.11、Playwright 和 Edge。本次使用 PlantUML 1.2024.7。设置 `PLANTUML_JAR` 后从仓库根目录执行以下命令。

```powershell
python -m pip install playwright
./scripts/render-uml.ps1 -PlantUmlJar $env:PLANTUML_JAR
```

[导出入口](../scripts/render-uml.ps1)校验 16 份图源的语法。[布局脚本](../scripts/render-uml.py)读取同一份 PlantUML 中的方位注释、字段、操作、关联、消息与激活区间，生成居中布局的 10 张实现类图和 7 张顺序图。方位注释中 `C` 表示中心服务，`N`、`S`、`E`、`W` 及其组合表示周围方位。修改时编辑图源，保留脚本支持的语法和注释。直接运行 PlantUML 可以查看内容，排版以脚本导出为准。

图源共导出 19 对 SVG 与 PNG。脚本检查类框间距、无关连线穿框、消息编号、激活区间和文字宽度。导出后还要逐张打开 PNG，确认接口实现三角朝向、关联名位置、异常返回路径、循环边界及执行条端点。
