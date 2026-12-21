# 四种设计如何处理同一笔授权

控制台要为员工授予角色 A。A 要求同时持有 B。只提交 A 应返回 409 和规则编号，整组提交 A、B 可以通过，之后单独撤销 B 也要被拒绝。换成角色与权限，规则变成权限 A 依赖权限 B。两者都看变更后的集合，和请求中元素的排列顺序无关。

本项目提供 structured、ddd 和 fullpower 三套可运行后端。函数式设计只参与比较。以下片段摘自同一版本的 Java 源文件，链接指向片段首行。校验链从全局授权的 grant、replaceGrants 进入 ConstraintUseCase，保存角色权限则从 saveRole 进入。跨应用规则还会选择所属应用的子集。

## 一、谁拥有数据和判断

结构化版本由 StructuredConstraintService.evaluate 收集规则，调用同一事务脚本中的过程，返回统一结果。

[StructuredConstraintService.java 第 104 行](../backend/src/main/java/com/melonhub/rbac/service/structured/constraint/StructuredConstraintService.java#L104)

```java
        return new ConstraintResult(rules, checkConstraints(rules, projected));
```

DDD 版本从应用层交出规则快照和计算变更后集合的函数。领域服务选择承担判断的聚合，用户、角色分别处理自己的不变量。

[DddConstraintService.java 第 104 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/constraint/DddConstraintService.java#L104)

```java
        return new ConstraintResult(rules, new com.melonhub.rbac.service.ddd.domain.collaboration.Rbac2DomainService()
                .check(scope, rules, projected, checkers));
```

FullPower 的 User 自行通过依赖获取规则及校验器。调用方要理解读取何时发生。函数式方案可显式传入已加载的规则和最终集合，直接返回违规列表。

[User.java 第 16 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/model/User.java#L16)

```java
        List<ConstraintDefinition> rules = dependencies.repository().all().stream().filter(applies).toList();
        List<ConstraintChecker> checkers = dependencies.checkers();
```

## 二、如何协调多个对象

单条共现判断只需要两个集合成员测试。复杂度集中在先合并增删、筛除无关范围、选择用户或角色。结构化实现扫描规则并逐项收集违规，DDD 让 Rbac2DomainService.check 选择聚合，FullPower 由携带仓储依赖的业务对象继续协作。

[StructuredConstraintService.java 第 116 行](../backend/src/main/java/com/melonhub/rbac/service/structured/constraint/StructuredConstraintService.java#L116)

```java
            checker.validate(rule, projected.apply(rule)).ifPresent(violations::add);
```

[Rbac2DomainService.java 第 12 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/collaboration/Rbac2DomainService.java#L12)

```java
        return scope == ConstraintScope.USER_ROLE
                ? new UserAggregate(rules, projected).checkConstraints(checkers)
                : new RoleAggregate(rules, projected).checkConstraints(checkers);
```

[ConstraintCatalogService.java 第 106 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/constraint/ConstraintCatalogService.java#L106)

```java
        return scope == ConstraintScope.USER_ROLE
                ? new com.melonhub.rbac.service.fullpower.domain.model.User(dependencies).checkConstraints(applies, projected)
                : new com.melonhub.rbac.service.fullpower.domain.model.Role(dependencies).checkConstraints(applies, projected);
```

函数式设计将投影、校验和合并组合为一个计算。此处三套均使用同一个投影接口，落库和审计仍由各自的事务流程发起。

## 三、谁发起读取和保存

结构化和 DDD 版在应用代码中显式保存全局角色。前者使用 DAO 包的存储接口，后者使用自身领域层的仓储接口。FullPower 的目录服务创建或找到角色，调用实例方法保存。

[StructuredAuthorizationService.java 第 182 行](../backend/src/main/java/com/melonhub/rbac/service/structured/authorization/StructuredAuthorizationService.java#L182)

```java
        dao.save(role, id == null);
```

[DddAuthorizationService.java 第 182 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/authorization/DddAuthorizationService.java#L182)

```java
        dao.save(role, id == null);
```

[AuthorizationCatalogService.java 第 153 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/authorization/AuthorizationCatalogService.java#L153)

```java
        GlobalRole role = id == null ? GlobalRole.create(dao) : requireRole(graph, id);
```

[AuthorizationCatalogService.java 第 166 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/authorization/AuthorizationCatalogService.java#L166)

```java
        role.save();
```

[GlobalRole.java 第 26 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/model/GlobalRole.java#L26)

```java
    public void save() { repository.save(this, id == null); }
```

函数式设计可将读取放在外层，以新状态和待提交的动作作为计算结果。要让多个写入保持一致，仍需事务执行器。

## 四、事务在哪里开始

以下是同一 saveRole 入口。三个外层方法保留 Spring 事务边界。结构化和 DDD 服务进入带管理员参数的重载，FullPower 入口委托目录服务。在更新关联和签名时，约束失败必须阻止整笔写入。

[StructuredAuthorizationService.java 第 155 行](../backend/src/main/java/com/melonhub/rbac/service/structured/authorization/StructuredAuthorizationService.java#L155)

```java
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor) {
        return saveRole(id, input, actor, null);
    }
```

[DddAuthorizationService.java 第 155 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/authorization/DddAuthorizationService.java#L155)

```java
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor) {
        return saveRole(id, input, actor, null);
    }
```

[FullPowerAuthorizationService.java 第 67 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/authorization/FullPowerAuthorizationService.java#L67)

```java
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor) {
        return catalog.saveRole(id, input, actor);
    }
```

事务边界在外层还能避免依赖同对象内部调用触发代理。响应式的登录与会话写入另外使用 R2DBC 事务管理器，不能把 JDBC 线程绑定的事务直接带到 Reactor 中。函数式方案也要在执行副作用时显式决定事务范围。

## 五、怎样测试

下面从 HTTP 契约同时验证“单独授予失败”和“整组授予成功”。同一测试类随启动配置跑三遍，能发现请求解析、权限、事务与持久化的差异。

[GlobalAuthorizationIntegrationTest.java 第 743 行](../backend/src/test/java/com/melonhub/rbac/requirements/b_rbac_domain/GlobalAuthorizationIntegrationTest.java#L743)

```java
    void simultaneousCompanionsAndRemovalUseFinalSet() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        long rule = constraint("USER_ROLE", "CO_OCCURRENCE", Map.of("requiredRoleId", a, "companionRoleId", b));
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSTRAINT_CO_OCCURRENCE"))
                .andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(AUTHORIZATION + "/users/" + user + "/roles"), Map.of("roleIds", List.of(a, b)))
                .andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isConflict());
```

结构化代码可以直接测试各个校验器。DDD 可以把规则快照交给聚合，不必连接数据库。FullPower 可以构造替身仓储并断言调用次数。纯函数则可验证交换提交顺序、重复应用同一规则等性质，数据库锁与回滚仍需集成测试。

[ConstraintDependencies.java 第 7 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/collaboration/ConstraintDependencies.java#L7)

```java
public record ConstraintDependencies(ConstraintRepository repository, List<ConstraintChecker> checkers) {}
```

## 六、换存储会影响哪里

三种写法的差别可以从同名类型的导入路径看出。改变存储时先看接口返回什么，再看谁依赖它。

[StructuredAuthorizationService.java 第 12 行](../backend/src/main/java/com/melonhub/rbac/service/structured/authorization/StructuredAuthorizationService.java#L12)

```java
import com.melonhub.rbac.dao.AuthorizationStore;
```

[DddAuthorizationService.java 第 12 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/authorization/DddAuthorizationService.java#L12)

```java
import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore;
```

[AuthorizationCatalogService.java 第 12 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/authorization/AuthorizationCatalogService.java#L12)

```java
import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;
```

结构化脚本对 DAO 的查询语义敏感。DDD 和 FullPower 可以分别替换仓储适配器，FullPower 还要留意循环中隐式发起的查询。三套仍共享 JPA 映射等基础设施。MySQL 的行锁、排序、到期时间和签名规范必须单独验证。纯函数没有查询依赖，外部解释器仍需证明能提供等价的输入。

## 七、代码量与定位成本

下表统计 service 下各策略目录的生产 Java 源码，按物理行计入注释和空行，不含共享目录、测试和生成文件。FullPower 数字包含独有的响应式设施，不能把差值全部归于建模方式。

| 策略 | 文件 | 物理行 | 查找变更的起点 |
|---|---:|---:|---|
| structured | 22 | 5389 | 事务脚本和过程 |
| ddd | 79 | 10078 | 应用服务、聚合和适配器 |
| fullpower | 101 | 11808 | 入口、目录、领域对象和仓储 |

以保存角色为例，FullPower 多出独立的转发入口和持有仓储的构造过程。结构化和 DDD 在应用服务内安排保存。没有实现第四套后端，无法给函数式设计提供可比行数。

[FullPowerAuthorizationService.java 第 75 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/authorization/FullPowerAuthorizationService.java#L75)

```java
        return catalog.saveRole(id, input, actor, admin);
```

[GlobalRole.java 第 22 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/model/GlobalRole.java#L22)

```java
    public static GlobalRole create(AuthorizationStore repository) {
        return new GlobalRole(null, null, null, "", false, new HashSet<>(), new HashSet<>(), repository);
    }
```

## 八、团队如何理解业务规则

阅读共现校验时先找 required 和 companion 对应的 ID。只要 A 不存在，或 B 已存在，结果应为空。A 与 B 的方向不可互换。以下为结构化的 CoOccurrenceChecker.validate，另两套在各自的 constraint 目录有独立实现。

[CoOccurrenceChecker.java 第 28 行](../backend/src/main/java/com/melonhub/rbac/service/structured/constraint/CoOccurrenceChecker.java#L28)

```java
        Set<Long> ids = rule.scope() == ConstraintScope.USER_ROLE ? context.roleIds() : context.permissionIds();
        return ids.contains(id(rule, "required")) && !ids.contains(id(rule, "companion"))
                ? Optional.of(new ConstraintViolation(rule.id(), "CONSTRAINT_CO_OCCURRENCE", "缺少必须同时持有的关联项"))
                : Optional.empty();
```

[CoOccurrenceChecker.java 第 28 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/constraint/CoOccurrenceChecker.java#L28)

```java
        Set<Long> ids = rule.scope() == ConstraintScope.USER_ROLE ? context.roleIds() : context.permissionIds();
        return ids.contains(id(rule, "required")) && !ids.contains(id(rule, "companion"))
                ? Optional.of(new ConstraintViolation(rule.id(), "CONSTRAINT_CO_OCCURRENCE", "缺少必须同时持有的关联项"))
                : Optional.empty();
```

[CoOccurrenceChecker.java 第 28 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/application/constraint/CoOccurrenceChecker.java#L28)

```java
        Set<Long> ids = rule.scope() == ConstraintScope.USER_ROLE ? context.roleIds() : context.permissionIds();
        return ids.contains(id(rule, "required")) && !ids.contains(id(rule, "companion"))
                ? Optional.of(new ConstraintViolation(rule.id(), "CONSTRAINT_CO_OCCURRENCE", "缺少必须同时持有的关联项"))
                : Optional.empty();
```

结构化流程适合按调用顺序阅读。DDD 需要先弄清聚合边界。FullPower 还要掌握仓储注入和查询成本。函数组合适合表达集合条件，但团队需要理解闭包是否读取可变状态，以及惰性计算发生在哪个线程。

## 九、与课程参考仓库的对应

对照 [CourseProjectMgt 的 service 目录](https://gitee.com/mingqcn/course-project-mgt/tree/master/backend/src/main/java/cn/edu/xmu/projectmgt/service) 的 64ef8e8 版本。参考中的 TermCatalogService、Term、TermRepository 分别对应本项目的 AuthorizationCatalogService、GlobalRole、AuthorizationStore。结构化实现保留过程式事务脚本，DDD 通过应用服务调用领域聚合，两者与 FullPower 共享面向调用者的用例契约。

[ConstraintUseCase.java 第 6 行](../backend/src/main/java/com/melonhub/rbac/service/port/constraint/ConstraintUseCase.java#L6)

```java
    record ConstraintCommand(ConstraintScope scope, ConstraintType type, Map<String, Object> params, boolean enabled) {}
    record ConstraintResult(List<ConstraintDefinition> rules, List<ConstraintViolation> violations) {}
```

[UserAggregate.java 第 8 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/domain/model/UserAggregate.java#L8)

```java
public record UserAggregate(List<ConstraintDefinition> rules,
        Function<ConstraintDefinition, ConstraintContext> projected) {
```

[GlobalRole.java 第 20 行](../backend/src/main/java/com/melonhub/rbac/service/fullpower/domain/model/GlobalRole.java#L20)

```java
    private final AuthorizationStore repository;
```

约束依赖由配置组装成 record。历史用例保留部分共享 DTO、Map 返回值、范围类型及 exception 包中的错误协议。新增用例优先使用类型明确的参数和结果。这里的三种策略呈现了服务层和领域层的职责差异，存储底层仍有共用实现。

## 函数式设计在现有代码中的用法

- **不可变数据**。ConstraintUseCase 的两个 record 固定字段引用。集合还需防御性复制才能做到深层不可变。StructuredAuthorizationService.importGrants 通过 Map.of 返回不可增删的汇总。
- **纯函数**。CoOccurrenceChecker.validate 对同一有效规则和同一集合给出同样的结果，无须读库。GlobalRole.create 只构造新对象，随后调用的 save 会写数据库，两个动作的可观察效果不同。
- **组合**。DddConstraintService.evaluate 通过 filter 和 toList 筛出规则。FullPower 的 User.checkConstraints 也使用流，但流之前的仓储访问是外部读取。
- **代数效应**。可以把读取、保存和记审计描述为操作，由处理器决定使用真实数据库还是内存模型。仓储接口能隔离部分效果。当前 Java 实现通过普通调用与 Spring 管理事务，没有代数效应运行时，也没有 functional 配置项。

[StructuredAuthorizationService.java 第 380 行](../backend/src/main/java/com/melonhub/rbac/service/structured/authorization/StructuredAuthorizationService.java#L380)

```java
        return Map.of("created", created, "updated", updated, "unchanged", unchanged, "total", input.grants().size());
```

[DddConstraintService.java 第 103 行](../backend/src/main/java/com/melonhub/rbac/service/ddd/application/constraint/DddConstraintService.java#L103)

```java
        List<ConstraintDefinition> rules = repository.all().stream().filter(applies).toList();
```

## 选型建议

规则简单、以报表和增删改查为主时，结构化服务的路径最短。规则经常变化且涉及多个对象时，DDD 便于在聚合内维护不变量。关联读取由对象自身决定、团队愿意同时维护仓储契约和查询预算时，可以采用 FullPower。集合校验、输入规范化和转换适合在三套中采用纯函数。

本项目保留三套实现供同一组 HTTP 契约横向验证。正式入口选用 FullPower，以便将登录和高频身份读取分流到 WebFlux 与 R2DBC。控制台、治理和批量管理继续使用 MVC 与 JPA。压测口径及故障边界见[验证记录](验证记录.md)。
