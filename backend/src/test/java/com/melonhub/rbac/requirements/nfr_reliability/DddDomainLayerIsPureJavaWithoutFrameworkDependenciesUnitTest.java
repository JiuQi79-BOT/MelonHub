package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class DddDomainLayerIsPureJavaWithoutFrameworkDependenciesUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-03 DDD 领域层（service.ddd.domain）100% 零框架纯 Java，严禁导入 Spring/JPA/Jackson/DAO/Entity/DTO")
    void dddDomainLayerIsPureJavaWithoutFrameworkDependencies() throws IOException {
        List<Path> files = javaFilesUnder("service/ddd/domain");
        assertThat(files).hasSizeGreaterThanOrEqualTo(20);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                boolean allowed = imp.startsWith("java.")
                        || imp.startsWith("javax.crypto.")
                        || imp.startsWith("com.melonhub.rbac.service.ddd.domain.")
                        || imp.startsWith("com.melonhub.rbac.service.port.");
                if (!allowed) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
