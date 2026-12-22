package com.melonhub.rbac.requirements.j_cache_reactive;

import java.net.http.HttpRequest.Builder;
import org.hibernate.stat.Statistics;
import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.melonhub.rbac.requirements.nfr_reliability.R31_ApiContractIntegrationFixture.shape;
import com.melonhub.rbac.service.fullpower.infrastructure.R2dbcIdentityRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.*;
import java.net.URI;
import java.net.http.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.system.*;
import org.springframework.test.context.transaction.TestTransaction;
import org.junit.jupiter.api.extension.ExtendWith;
import reactor.netty.DisposableServer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"melonhub.cache.enabled=true",
                "melonhub.cache.prefix=melonhub-test:rx:"})
@ExtendWith(OutputCaptureExtension.class)
class R39_ReactiveHttpIntegrationTest extends SecurityIntegrationSupport {
    private static final String AUTHORIZATION = "/api/admin/authorization";
    private static final int OK = 200, BAD = 400, UNAUTHORIZED = 401, FORBIDDEN = 403;
    private static final int TIMEOUT_SECONDS = 15;
    private static final String LOGIN = "/auth/login", ME = "/auth/me", LOGOUT = "/auth/logout";
    private static final String USER_PREFIX = "reactive-", PERSON = "统一身份", APP_PREFIX = "s1-", OTHER = "s2-";
    private static final String LOGIN_CODE = "login", PAGE_CODE = "orders", ROLE = "岗位", ROLE_PREFIX = "role-";
    private static final String NO_ACCESS = "no-access-", WRONG_PASSWORD = "Wrong-Passw0rd";
    private static final String INVALID_BEARER = "Bearer invalid", ACTOR = "test", REQUEST_ID = "reactive-check";
    private static final List<String> READS = List.of(ME, "/auth/permissions/" + PAGE_CODE,
            "/auth/api-permissions", "/auth/api-permissions/OA");
    private static final List<String> INVALID_INPUT = List.of("{}", "{", "{\"systems\":[]}", "[]");
    private static final Path CONTRACT = Path.of("src/test/resources/contract/api-shapes.json");

    @Autowired IdentityUseCase identity;
    @Autowired jakarta.persistence.EntityManagerFactory entities;
    @Autowired com.melonhub.rbac.service.port.authorization.AuthorizationUseCase authorization;
    @Autowired(required = false) DisposableServer server;
    @Autowired(required = false) R2dbcIdentityRepository repository;
    @LocalServerPort int mvcPort;
    private String operator;
    private long user;
    private final HttpClient client = HttpClient.newHttpClient();

    private JsonNode call(int port, String path, String header, String body, int status) throws Exception {
        return call(port, path, header, body, status, null);
    }

    private JsonNode call(int port, String path, String header, String body, int status, String target) throws Exception {
        Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(java.time.Duration.ofSeconds(TIMEOUT_SECONDS)).header("X-Request-Id", REQUEST_ID);
        if (target != null) request.header("X-MelonHub-Application", target);
        if (header != null) request.header("Authorization",header);
        if (body != null) request.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> reply = client.send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertThat(reply.statusCode()).as(path + " " + (reply.statusCode() >= 400 ? reply.body() : "")).isEqualTo(status);
        assertThat(reply.headers().firstValue("X-Request-Id")).contains(REQUEST_ID);
        assertThat(reply.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(reply.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        return mapper.readTree(reply.body());
    }

    @Test void bothHttpStacksRespectSnapshotRevocationAndCachedRead(CapturedOutput logs) throws Exception {
        String admin = account(AdminPrincipal.SUPER_ADMIN, null);
        operator = login(admin);
        String name = USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(PERSON,name,"", List.of(d1)),PASSWORD,ACTOR);
        long root = permission(a1,null,LOGIN_CODE,PermissionKind.LOGIN);
        long page = permission(a1,root,PAGE_CODE,PermissionKind.PAGE);
        long otherLogin = permission(a2, null, LOGIN_CODE, PermissionKind.LOGIN);
        identity.provisionUser(new Requests.User(PERSON, NO_ACCESS + suffix, "", List.of(d1)), PASSWORD, ACTOR);
        long role = role(Set.of(page, otherLogin),Set.of());
        send(put(grantPath(role)),Map.of()).andExpect(status().isOk());
        db.update("UPDATE admin_accounts SET enabled=FALSE WHERE username=?", admin);
        TestTransaction.flagForCommit();
        TestTransaction.end();

        Statistics statistics = entities.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean saved = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            assertThat(authorization.effectivePermissions(user,a1).loginAllowed()).isTrue();
            long count = statistics.getPrepareStatementCount();
            assertThat(authorization.effectivePermissions(user,a1).loginAllowed()).isTrue();
            assertThat(statistics.getPrepareStatementCount()).as("R38 Redis hit").isEqualTo(count);
        } finally {
            statistics.setStatisticsEnabled(saved);
        }
        JsonNode contracts = mapper.readTree(Files.readString(CONTRACT)).get("identityContracts");
        String input = mapper.writeValueAsString(new Requests.IdentityLogin(name,PASSWORD,List.of(APP_PREFIX + suffix)));
        JsonNode basic = call(mvcPort,LOGIN,null,input,OK);
        assertThat(shape(basic)).isEqualTo(contracts.get("POST /auth/login"));
        int port = server == null ? mvcPort : server.port();
        JsonNode session = call(port,LOGIN,null,input,OK);
        assertThat(shape(session)).isEqualTo(contracts.get("POST /auth/login"));
        String auth = "Bearer " + session.get("accessToken").asText();
        for (String path : READS) {
            JsonNode mvc = call(mvcPort,path,auth,null,OK);
            assertThat(shape(mvc)).isEqualTo(contracts.get("GET "+path));
            JsonNode actual = call(port,path,auth,null,OK);
            assertThat(actual).isEqualTo(mvc);
        }
        var one = List.of(APP_PREFIX + suffix);
        var both = List.of(APP_PREFIX + suffix, OTHER + suffix);
        String noAccess = mapper.writeValueAsString(new Requests.IdentityLogin(NO_ACCESS + suffix, PASSWORD, one));
        String wrong = mapper.writeValueAsString(new Requests.IdentityLogin(name, WRONG_PASSWORD, one));
        String multiInput = mapper.writeValueAsString(new Requests.IdentityLogin(name, PASSWORD, both));
        for (int endpoint : new java.util.LinkedHashSet<>(List.of(mvcPort, port))) {
            for (String invalid : INVALID_INPUT) call(endpoint, LOGIN, null, invalid, BAD);
            call(endpoint, LOGIN, null, wrong, UNAUTHORIZED);
            call(endpoint, LOGIN, null, noAccess, FORBIDDEN);
            String multi = "Bearer " + call(endpoint, LOGIN, null, multiInput, OK).required("accessToken").asText();
            for (String path : READS) {
                call(endpoint, path, multi, null, BAD);
                for (String app : both) {
                    assertThat(call(endpoint, path, multi, null, OK, app))
                            .as(path + " " + app).isEqualTo(call(mvcPort, path, multi, null, OK, app));
                }
            }
            mvc.perform(post(LOGOUT).header("Authorization", multi)).andExpect(status().isNoContent());
            call(endpoint, ME, multi, null, UNAUTHORIZED, APP_PREFIX + suffix);
            for (String path : READS) {
                call(endpoint, path, null, null, UNAUTHORIZED);
                call(endpoint, path, INVALID_BEARER, null, UNAUTHORIZED);
                call(endpoint, path, auth, null, UNAUTHORIZED, OTHER + suffix);
                assertThat(call(endpoint, path, auth, null, OK, APP_PREFIX + suffix))
                        .as(path).isEqualTo(call(mvcPort, path, auth, null, OK));
            }
        }
        if (server != null) {
            long cold = repository.queryCount();
            assertThat(cold).isPositive();
            call(port, ME, auth, null, OK);
            assertThat(repository.queryCount()).isEqualTo(cold);
            assertThat(logs.getOut()).containsPattern("thread=reactor-(tcp|http)");
            if (System.getenv("K6_EXE") != null) {
                benchmark(mvcPort,auth,"mvc");
                benchmark(port,auth,"webflux");
            }
        }
        mvc.perform(post(LOGOUT).header("Authorization",auth)).andExpect(status().isNoContent());
        for (String path : READS) {
            call(port, path, auth, null, UNAUTHORIZED);
            if (port != mvcPort) call(mvcPort, path, auth, null, UNAUTHORIZED);
        }
        String independent = "Bearer " + basic.required("accessToken").asText();
        call(port, ME, independent, null, OK);
        mvc.perform(post(LOGOUT).header("Authorization", independent)).andExpect(status().isNoContent());
    }

    private void benchmark(int port, String token, String stack) throws Exception {
        ProcessBuilder process = new ProcessBuilder(System.getenv("K6_EXE"),"run","--quiet",
                "--summary-export=target/k6-"+stack+".json","../scripts/identity-load.js");
        process.environment().put("BASE","http://127.0.0.1:"+port);
        process.environment().put("BEARER",token);
        assertThat(process.inheritIO().start().waitFor()).isZero();
    }

    private long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        MockHttpServletResponse response = send(post(permissionPath(app)), input(parent, code, kind, true)).andExpect(status().isCreated())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private long role(Set<Long> permissions, Set<Long> parents) throws Exception {
        RoleInput body = new RoleInput(ROLE_PREFIX + java.util.UUID.randomUUID(), ROLE, "", true, parents, permissions);
        MockHttpServletResponse response = send(post(AUTHORIZATION + "/roles"), body).andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", operator);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return mvc.perform(request);
    }

    private PermissionInput input(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    private String permissionPath(long app) { return AUTHORIZATION + "/applications/" + app + "/permissions"; }

    private String grantPath(long role) { return AUTHORIZATION + "/users/" + user + "/roles/" + role; }

}
