# MelonHub Java SDK 2.0.0

Java 17，Maven 坐标 `com.melonhub:melonhub-client:2.0.0`。如需在本机被其他 Maven 项目引用，从仓库根目录执行 `mvn -f sdk/java/pom.xml clean install`。

## 从 1.x 迁移

2.0 是不兼容升级。移除了部门切换、权限上下文签发与缓存、旧式批量校验。业务系统先通过统一身份完成登录，向 SDK 传入访问令牌和服务端配置的应用编码。用户调岗不需要重建授权。若要筛选某部门的数据，在相应目录或业务请求中独立传入范围。

```java
import com.melonhub.client.MelonHubAuthorizer;
import com.melonhub.client.MelonHubClient;

MelonHubClient client = new MelonHubClient(baseUrl, null);
MelonHubAuthorizer authorizer = new MelonHubAuthorizer(client, "course-project-management");
var currentUser = client.currentUser(accessToken, "course-project-management");
boolean allowed = authorizer.hasPermission(accessToken, "CV");
```

传入的 `accessToken` 不含 Bearer 前缀。界面权限和 API 操作码含义不同。每次受保护操作都要核对当前权限、资源归属及业务条件。校验异常不得按允许处理。GET 收到 429 或 503 时按重试配置退避。

## Spring Boot 接入

```properties
melonhub.client.base-url=http://127.0.0.1:8080
melonhub.client.application=course-project-management
melonhub.client.max-retries=2
```

配置 `melonhub.client.application` 触发自动装配。Spring MVC 可用 `@RequirePermission("CV")`，由拦截器读取 `Authorization: Bearer <令牌>`，缺失时返回 401，未授权时返回 403。连接超时和请求超时可分别配置 `connect-timeout-millis` 和 `request-timeout-millis`。

## 业务申请与事件

受信服务端如需申请角色，单独注入应用密钥 `melonhub.client.api-key` 或构造 `new MelonHubClient(baseUrl, apiKey)`，调用 `submitGlobalRequest(externalId, roleId, reason, durationDays)`。后端自行核准申请者身份。请求提交不等于获权，审批覆盖角色关联的所有应用。写请求不会自动重试。

`WebhookSignatureVerifier` 验证签名和时间窗，按投递编号去重。强制下线事件使用 `user.sessions.revoked`。请参考[服务端接口](../../doc/API.md)。

独立运行测试用 `mvn -f sdk/java/pom.xml test`。SDK 模块独立于后端聚合构建。
