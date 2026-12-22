package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import java.util.List;

/** R36 字段加密和记录签名的纯单元测试。 */
abstract class R36_FieldSecurityUnitFixture {

    protected static final int[] AES_VALID = {16, 24, 32};
    protected static final int[] AES_INVALID = {0, 15, 17, 23, 25, 31, 33};
    protected static final int HMAC_MIN = 32;
    protected static final String KEY = "k".repeat(HMAC_MIN);
    protected static final String[] FIELDS = {"", "A", "张三", "☎+86 000-1234", "姓名".repeat(50), "𠮷野"};
    protected static final String[] BAD_ENVELOPES = {"", "!", "AAAA", "A".repeat(16), "A".repeat(36)};
    protected static final String[] BAD_SIGNATURES = {null, "", " ", "x", "00", "g".repeat(64)};
    protected static final String TABLE = "users", OTHER_TABLE = "roles";
    protected static final long ID = 1L, OTHER_ID = 2L;
    protected static final int VERSION = 3;
    protected static final Map<String, Object> ROW = Map.of("id", ID, "name", "Alice", "enabled", true);
    protected static final List<Map<String,Object>> CHANGES = List.of(
            Map.of("id", OTHER_ID, "name", "Alice", "enabled", true),
            Map.of("id", ID, "name", "Bob", "enabled", true),
            Map.of("id", ID, "name", "Alice", "enabled", false),
            Map.of("id", ID, "name", "Alice"),
            Map.of("id", ID, "name", "Alice", "enabled", true, "phone", ""));

}
