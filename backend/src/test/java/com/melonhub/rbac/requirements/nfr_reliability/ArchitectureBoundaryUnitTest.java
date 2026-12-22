package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 架构边界自动化守护测试：
 * 1) controller / security / DemoData 只能依赖 service.port，禁止直接依赖 structured 或 ddd 实现；
 * 2) service.structured 必须纯粹，严禁引入 service.ddd 任何类型；
 * 3) service.ddd.domain 必须零框架纯 Java（严禁 Spring/JPA/Jackson/Servlet/DAO/Entity/DTO）；
 * 4) service.ddd.application 禁止直接访问 DAO、Entity、Repository、PermissionCache 或 service.structured。
 */
class ArchitectureBoundaryUnitTest {

    private static final Path MAIN_ROOT = resolveMainJavaRoot();

    private static Path resolveMainJavaRoot() {
        Path direct = Path.of("src/main/java/com/melonhub/rbac");
        if (Files.isDirectory(direct)) return direct;
        return Path.of("backend/src/main/java/com/melonhub/rbac");
    }

    private static List<String> importsOf(Path file) throws IOException {
        ArrayList<String> imports = new ArrayList<String>();
        for (String line : Files.readAllLines(file)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("import ")) {
                String target = trimmed.substring(7).replace("static ", "").replace(";", "").strip();
                imports.add(target);
            }
        }
        return imports;
    }

    private static List<Path> javaFilesUnder(String relative) throws IOException {
        Path dir = MAIN_ROOT.resolve(relative);
        assertThat(Files.isDirectory(dir)).as("目录存在: " + dir).isTrue();
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    @Test
    @DisplayName("ARCH-01 控制器、安全过滤器与 DemoData 仅依赖 service.port，不直接耦合 structured 或 ddd 实现")
    void outerLayersDependOnlyOnServicePorts() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        ArrayList<Path> files = new ArrayList<Path>();
        files.addAll(javaFilesUnder("controller"));
        files.addAll(javaFilesUnder("security"));
        files.add(MAIN_ROOT.resolve("config/DemoData.java"));
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.structured.")
                        || imp.startsWith("com.melonhub.rbac.service.ddd.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("ARCH-02 结构化后端（service.structured）严禁混入任何 DDD 领域或应用对象")
    void structuredBackendContainsZeroDddImports() throws IOException {
        List<Path> files = javaFilesUnder("service/structured");
        assertThat(files).hasSizeGreaterThanOrEqualTo(11);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.ddd.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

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

    @Test
    @DisplayName("ARCH-04 DDD 应用层（service.ddd.application）只能经领域仓储/网关端口访问基础设施，严禁直接依赖 DAO/Entity/Cache/Structured")
    void dddApplicationLayerNeverBypassesDomainPorts() throws IOException {
        List<Path> files = javaFilesUnder("service/ddd/application");
        assertThat(files).hasSizeGreaterThanOrEqualTo(10);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                boolean forbidden = imp.startsWith("com.melonhub.rbac.dao.")
                        || imp.startsWith("com.melonhub.rbac.entity.")
                        || imp.startsWith("com.melonhub.rbac.repository.")
                        || imp.startsWith("com.melonhub.rbac.cache.")
                        || imp.startsWith("com.melonhub.rbac.service.structured.")
                        || imp.startsWith("com.melonhub.rbac.service.ddd.infrastructure.");
                if (forbidden) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("ARCH-05 FullPower 应用层与 DDD/结构化实现完全隔离")
    void fullPowerApplicationLayerIsIndependent() throws IOException {
        List<Path> files = javaFilesUnder("service/fullpower/application");
        assertThat(files).hasSizeGreaterThanOrEqualTo(10);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.ddd.")
                        || imp.startsWith("com.melonhub.rbac.service.structured.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("ARCH-06 FullPower 领域层保持框架无关")
    void fullPowerDomainLayerIsPureJavaWithoutFrameworkDependencies() throws IOException {
        List<Path> files = javaFilesUnder("service/fullpower/domain");
        assertThat(files).hasSizeGreaterThanOrEqualTo(20);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                boolean allowed = imp.startsWith("java.")
                        || imp.startsWith("javax.crypto.")
                        || imp.startsWith("com.melonhub.rbac.service.fullpower.domain.")
                        || imp.startsWith("com.melonhub.rbac.service.port.");
                if (!allowed) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("ARCH-07 三套业务实现之间不得互相依赖")
    void backendImplementationsHaveNoCrossReferences() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        for (String relative : List.of("service/structured", "service/ddd", "service/fullpower")) {
            for (Path file : javaFilesUnder(relative)) {
                for (String imp : importsOf(file)) {
                    if ((relative.startsWith("service/structured") && (imp.startsWith("com.melonhub.rbac.service.ddd.")
                            || imp.startsWith("com.melonhub.rbac.service.fullpower.")))
                            || (relative.startsWith("service/ddd") && (imp.startsWith("com.melonhub.rbac.service.structured.")
                            || imp.startsWith("com.melonhub.rbac.service.fullpower.")))
                            || (relative.startsWith("service/fullpower") && (imp.startsWith("com.melonhub.rbac.service.structured.")
                            || imp.startsWith("com.melonhub.rbac.service.ddd.")))) {
                        violations.add(file.getFileName() + " -> " + imp);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("ARCH-08 RBAC 业务包不得直接依赖 MongoDB")
    void rbacBusinessPackageDoesNotAccessMongo() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        try (Stream<Path> walk = Files.walk(MAIN_ROOT)) {
            for (Path file : walk.filter(path -> path.toString().endsWith(".java")).toList()) {
                for (String imp : importsOf(file)) {
                    if (imp.startsWith("org.springframework.data.mongodb.")
                            || imp.startsWith("com.mongodb.")) {
                        violations.add(file.getFileName() + " -> " + imp);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }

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

    @Test
    @DisplayName("公共代码与每个实现都只能看到本策略和公共契约，包括方法签名里的全限定引用")
    void noImplementationLeaksAcrossSharedBoundaries() throws IOException {
        List<String> violations = new ArrayList<>();
        Path sourcesRoot = MAIN_ROOT.getParent().getParent().getParent();
        List<Path> all;
        try (Stream<Path> files = Files.walk(sourcesRoot)) {
            all = files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
        for (Path file : all) {
            String source = Files.readString(file);
            for (String strategy : List.of("structured", "ddd", "fullpower")) {
                if (!file.startsWith(MAIN_ROOT.resolve("service").resolve(strategy))
                        && source.contains("com.melonhub.rbac.service." + strategy + ".")) {
                    violations.add(MAIN_ROOT.relativize(file) + " -> " + strategy);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
