package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import java.util.stream.Stream;

/** 对应需求：R30（见 doc/requirements.md）。 */
abstract class R30_CloudTestDatabaseGuardUnitFixture {
    protected static final String CLOUD_HOST = "db.example", CLOUD_PORT = "3306";
    protected static final String CLOUD_URL = "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED";
    protected static final String TEST_USERNAME = "fixture", TEST_PASSWORD = "test-only";
    protected static final String R2DBC_URL = "melonhub.fullpower.r2dbc-url";
    protected static final String R2DBC_USERNAME = "melonhub.fullpower.r2dbc-username";
    protected static final String R2DBC_PASSWORD = "melonhub.fullpower.r2dbc-password";
    protected static final Map<String, String> LOCAL_FIXTURE = Map.of(
            "TEST_DB_TARGET", "local", "LOCAL_DB_HOST", "127.0.0.1", "LOCAL_DB_PORT", "23371",
            "TEST_DB_USERNAME", TEST_USERNAME, "TEST_DB_PASSWORD", TEST_PASSWORD,
            "spring.datasource.url", "jdbc:mysql://127.0.0.1:23371/melonhub_rbac_test?sslMode=REQUIRED",
            R2DBC_URL, "r2dbc:mysql://example.invalid/other", R2DBC_USERNAME, "other", R2DBC_PASSWORD, "other");

    protected static Stream<String> unsafeCloudUrls() {
        return Stream.of(
                "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test_extra?sslMode=REQUIRED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3307/melonhub_rbac_test?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=DISABLED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sessionVariables=x",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sslMode=DISABLED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test");
    }

}
