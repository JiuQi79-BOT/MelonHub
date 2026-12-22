package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class FeaturePortsAndApplicationBoundariesUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    void featurePortsAndApplicationBoundaries() throws IOException {
        try (Stream<Path> files = Files.list(MAIN_ROOT.resolve("service/port"))) {
            assertThat(files.filter(p -> p.toString().endsWith(".java"))).isEmpty();
        }
        for (String strategy : List.of("ddd", "fullpower")) {
            for (String layer : List.of("domain", "application")) {
                for (Path file : javaFilesUnder("service/" + strategy + "/" + layer)) {
                    assertThat(Files.readString(file)).as(file.toString()).doesNotContain(
                            "jakarta.persistence.", "org.springframework.data.", "org.springframework.r2dbc.");
                }
            }
        }
    }
}
