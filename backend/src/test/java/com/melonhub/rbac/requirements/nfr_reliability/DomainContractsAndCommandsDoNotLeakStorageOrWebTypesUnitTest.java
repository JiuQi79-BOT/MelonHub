package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class DomainContractsAndCommandsDoNotLeakStorageOrWebTypesUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("R40 用例层不得通过全限定类名泄漏 DAO，领域层不依赖 HTTP DTO")
    void domainContractsAndCommandsDoNotLeakStorageOrWebTypes() throws IOException {
        for (String area : List.of("ddd/application", "ddd/domain", "fullpower/application", "fullpower/domain", "port")) {
            for (Path file : javaFilesUnder("service/" + area)) {
                String source = Files.readString(file);
                assertThat(source).as(file.toString()).doesNotContain("com.melonhub.rbac.dao.");
                if (area.endsWith("domain")) {
                    assertThat(source).as(file.toString()).doesNotContain("com.melonhub.rbac.dto.");
                }
            }
        }
        assertThat(javaFilesUnder("service/port/error")).isNotEmpty();
        assertThat(javaFilesUnder("service/fullpower/domain/gateway")).isNotEmpty();
    }
}
