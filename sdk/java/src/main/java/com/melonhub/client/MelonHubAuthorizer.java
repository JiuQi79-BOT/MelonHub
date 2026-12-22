package com.melonhub.client;

/** 应用由业务服务指定。每次使用访问令牌向 MelonHub 查询当前操作的有效权限。 */
public class MelonHubAuthorizer {
    private final MelonHubClient client;
    private final String application;

    public MelonHubAuthorizer(MelonHubClient client, String application) {
        if (application == null || application.isBlank()) throw new IllegalArgumentException("请配置应用编码");
        this.client = java.util.Objects.requireNonNull(client);
        this.application = application;
    }

    public boolean hasPermission(String accessToken, String operationId) {
        return client.hasApiPermission(accessToken, application, operationId);
    }
}
