package com.melonhub.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * melonhub.client.* 配置项。base-url 默认 http://127.0.0.1:8080；application 为必填启用开关。
 */
@ConfigurationProperties("melonhub.client")
public class MelonHubClientProperties {

    /** 平台基址，如 http://127.0.0.1:8080 */
    private String baseUrl = "http://127.0.0.1:8080";

    /** 业务软件的 API Key（mh_...），仅角色申请需要 */
    private String apiKey;

    private String application;

    private long connectTimeoutMillis = 3000;
    private long requestTimeoutMillis = 5000;

    /** 429/503 的最大重试次数 */
    private int maxRetries = 2;

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getApplication() { return application; }
    public void setApplication(String application) { this.application = application; }
    public long getConnectTimeoutMillis() { return connectTimeoutMillis; }
    public void setConnectTimeoutMillis(long connectTimeoutMillis) { this.connectTimeoutMillis = connectTimeoutMillis; }
    public long getRequestTimeoutMillis() { return requestTimeoutMillis; }
    public void setRequestTimeoutMillis(long requestTimeoutMillis) { this.requestTimeoutMillis = requestTimeoutMillis; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
}
