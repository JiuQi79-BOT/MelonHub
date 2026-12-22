package com.melonhub.client;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubAutoConfigurationTest {
    private static final String APPLICATION_SETTING = "melonhub.client.application=orders";
    private static final String BLANK_APPLICATION = "melonhub.client.application=";
    private static final String[] CUSTOM_SETTINGS = {
            APPLICATION_SETTING, "melonhub.client.connect-timeout-millis=200", "melonhub.client.request-timeout-millis=300",
            "melonhub.client.max-retries=0"
    };
    private static final String[] EXCLUDED_WEB_PACKAGES = { "org.springframework.web", "jakarta.servlet" };
    private static final String INTERCEPTOR_BEAN = "melonHubPermissionInterceptor";
    private static final String MVC_CONFIGURER_BEAN = "melonHubWebMvcConfigurer";

    private final ApplicationContextRunner unconfigured = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MelonHubAutoConfiguration.class));
    private final ApplicationContextRunner runner = unconfigured.withPropertyValues(APPLICATION_SETTING);

    @Test
    void nonWebApplicationNeedsNeitherMvcNorServlet() {
        runner.withClassLoader(new FilteredClassLoader(EXCLUDED_WEB_PACKAGES)).run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(MelonHubClient.class).hasSingleBean(MelonHubAuthorizer.class);
            assertThat(context).doesNotHaveBean(INTERCEPTOR_BEAN).doesNotHaveBean(MVC_CONFIGURER_BEAN);
        });
    }

    @Test
    void mvcApplicationStillGetsTheInterceptorAndBindsProperties() {
        unconfigured.withPropertyValues(CUSTOM_SETTINGS).run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(MelonHubPermissionInterceptor.class)
                    .hasSingleBean(MelonHubWebMvcConfigurer.class);
            var properties = context.getBean(MelonHubClientProperties.class);
            assertThat(properties.getApplication()).isEqualTo("orders");
            assertThat(properties.getConnectTimeoutMillis()).isEqualTo(200);
            assertThat(properties.getRequestTimeoutMillis()).isEqualTo(300);
            assertThat(properties.getMaxRetries()).isZero();
        });
    }

    @Test
    void absentServletDoesNotLoadTheMvcConfiguration() {
        runner.withClassLoader(new FilteredClassLoader("jakarta.servlet")).run(context ->
                assertThat(context).hasNotFailed().hasSingleBean(MelonHubClient.class).doesNotHaveBean(INTERCEPTOR_BEAN));
    }

    @Test
    void missingApplicationDisablesClientAndBlankApplicationFailsStartup() {
        unconfigured.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(MelonHubClient.class)
                .doesNotHaveBean(MelonHubAuthorizer.class).doesNotHaveBean(INTERCEPTOR_BEAN));
        unconfigured.withPropertyValues(BLANK_APPLICATION).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    void userSuppliedClientTakesPrecedence() throws Exception {
        try (var stub = new StubServer()) {
            var custom = new MelonHubClient(stub.baseUrl(), null);
            runner.withBean(MelonHubClient.class, () -> custom).run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(MelonHubClient.class).hasSingleBean(MelonHubAuthorizer.class);
                assertThat(context.getBean(MelonHubClient.class)).isSameAs(custom);
            });
        }
    }
}
