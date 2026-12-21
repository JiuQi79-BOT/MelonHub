# 后端 UML 与代码导读 · V41

先看全局角色和权限的两条关系，再按策略看校验在何处执行。每张图保留 PlantUML、SVG 和 PNG。领域图的四页共用同一份源文件。

| 主题 | 源文件 | 矢量图 | 位图 |
|---|---|---|---|
| 全局角色、应用与组织 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model.svg) | [PNG](uml/domain-model.png) |
| 结构化校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_001.svg) | [PNG](uml/domain-model_001.png) |
| DDD 校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_002.svg) | [PNG](uml/domain-model_002.png) |
| 满血模型校验 | [PlantUML](uml/domain-model.puml) | [SVG](uml/domain-model_003.svg) | [PNG](uml/domain-model_003.png) |
| 模块与端口 | [PlantUML](uml/packages.puml) | [SVG](uml/packages.svg) | [PNG](uml/packages.png) |
| 全局角色继承 · 结构化类图 | [PlantUML](uml/role-hierarchy-class.puml) | [SVG](uml/role-hierarchy-class.svg) | [PNG](uml/role-hierarchy-class.png) |
| 全局角色继承 · 结构化时序图 | [PlantUML](uml/role-hierarchy-sequence.puml) | [SVG](uml/role-hierarchy-sequence.svg) | [PNG](uml/role-hierarchy-sequence.png) |
| 全局角色继承 · DDD类图 | [PlantUML](uml/role-hierarchy-ddd-class.puml) | [SVG](uml/role-hierarchy-ddd-class.svg) | [PNG](uml/role-hierarchy-ddd-class.png) |
| 全局角色继承 · DDD时序图 | [PlantUML](uml/role-hierarchy-ddd-sequence.puml) | [SVG](uml/role-hierarchy-ddd-sequence.svg) | [PNG](uml/role-hierarchy-ddd-sequence.png) |
| 应用 API 授权 · 结构化类图 | [PlantUML](uml/api-permission-class.puml) | [SVG](uml/api-permission-class.svg) | [PNG](uml/api-permission-class.png) |
| 应用 API 授权 · 结构化时序图 | [PlantUML](uml/api-permission-sequence.puml) | [SVG](uml/api-permission-sequence.svg) | [PNG](uml/api-permission-sequence.png) |
| 应用 API 授权 · DDD类图 | [PlantUML](uml/api-permission-ddd-class.puml) | [SVG](uml/api-permission-ddd-class.svg) | [PNG](uml/api-permission-ddd-class.png) |
| 应用 API 授权 · DDD时序图 | [PlantUML](uml/api-permission-ddd-sequence.puml) | [SVG](uml/api-permission-ddd-sequence.svg) | [PNG](uml/api-permission-ddd-sequence.png) |
| 管理员账号 · 结构化类图 | [PlantUML](uml/admin-account-class.puml) | [SVG](uml/admin-account-class.svg) | [PNG](uml/admin-account-class.png) |
| 管理员账号 · 结构化时序图 | [PlantUML](uml/admin-account-sequence.puml) | [SVG](uml/admin-account-sequence.svg) | [PNG](uml/admin-account-sequence.png) |
| 管理员账号 · DDD类图 | [PlantUML](uml/admin-account-ddd-class.puml) | [SVG](uml/admin-account-ddd-class.svg) | [PNG](uml/admin-account-ddd-class.png) |
| 管理员账号 · DDD时序图 | [PlantUML](uml/admin-account-ddd-sequence.puml) | [SVG](uml/admin-account-ddd-sequence.svg) | [PNG](uml/admin-account-ddd-sequence.png) |

## 沿一次角色变更读代码

1. [授权控制器](../backend/src/main/java/com/melonhub/rbac/controller/AuthorizationController.java)校验功能点和管理范围，将完整角色或用户授予请求交给用例。
2. [用例端口](../backend/src/main/java/com/melonhub/rbac/service/port)定义 15 个同步入口和 FullPower 的 1 个响应式入口。三套实现各自装配同一套同步契约。
3. 对比 [structured](../backend/src/main/java/com/melonhub/rbac/service/structured)、[ddd](../backend/src/main/java/com/melonhub/rbac/service/ddd)、[fullpower](../backend/src/main/java/com/melonhub/rbac/service/fullpower) 中授权和约束用例。从 `saveRole`、`grant`、`replaceGrants` 开始读，特别关注共现按最终集合判定。
4. [签名与迁移](../backend/src/main/java/com/melonhub/rbac/security/integrity)覆盖身份和授权关系。[需求测试](../backend/src/test/java/com/melonhub/rbac/requirements)通过调岗、过期、跨应用、签名受损和并发用例验证行为。

管理员账号图描述后台账号管理接口。控制台当前从统一身份登录，业务角色在全局授权页配置。各组织的上下级关系和可查询范围不参与计算角色继承。

## 重新生成

使用支持中文字体的 PlantUML 环境，从仓库根目录执行以下命令。生成后核对 14 份源文件、17 张 SVG 和 17 张 PNG，检查多页图标题与正文。

```powershell
java -jar $env:PLANTUML_JAR -charset UTF-8 -tsvg "doc/uml/*.puml"
java -jar $env:PLANTUML_JAR -charset UTF-8 -tpng "doc/uml/*.puml"
```
