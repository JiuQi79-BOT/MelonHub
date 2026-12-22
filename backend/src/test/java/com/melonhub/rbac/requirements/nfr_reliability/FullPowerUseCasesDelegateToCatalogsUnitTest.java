package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class FullPowerUseCasesDelegateToCatalogsUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("R40 满血模型的各个用例入口只向同包目录服务转发")
    void fullPowerUseCasesDelegateToCatalogs() throws IOException {
        for (Path file : javaFilesUnder("service/fullpower/application")) {
            String name = file.getFileName().toString();
            if (!name.startsWith("FullPower") || !name.endsWith("Service.java")) continue;
            String feature = name.substring("FullPower".length(), name.length() - "Service.java".length());
            String catalogName = feature.endsWith("Catalog") ? feature : feature + "Catalog";
            Path catalog = file.resolveSibling(catalogName + "Service.java");
            assertThat(catalog).exists();
            assertThat(Files.readString(file)).as(name).contains("catalog.").doesNotContain("Repository;", ".save(this");
        }
    }
}
