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

import static com.melonhub.rbac.requirements.nfr_reliability.R31_ApiContractIntegrationTest.shape;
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
        Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(java.time.Duration.ofSeconds(15));
        if (header != null) request.header("Authorization",header);
        if (body != null) request.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> reply = client.send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertThat(reply.statusCode()).as(path + " " + (reply.statusCode() >= 400 ? reply.body() : "")).isEqualTo(status);
        return mapper.readTree(reply.body());
    }

    @Test void bothHttpStacksRespectSnapshotRevocationAndCachedRead(CapturedOutput logs) throws Exception {
        String admin = account(AdminPrincipal.SUPER_ADMIN, null);
        operator = login(admin);
        String name = "reactive-" + suffix;
        user = identity.provisionUser(new Requests.User("统一身份",name,"", List.of(d1)),PASSWORD,"test");
        long root = permission(a1,null,"login",PermissionKind.LOGIN);
        long page = permission(a1,root,"orders",PermissionKind.PAGE);
        long role = role(Set.of(page),Set.of());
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
        JsonNode contracts = mapper.readTree(Files.readString(Path.of("src/test/resources/contract/api-shapes.json"))).get("identityContracts");
        String input = mapper.writeValueAsString(new Requests.IdentityLogin(name,PASSWORD,List.of("s1-"+suffix)));
        JsonNode basic = call(mvcPort,"/auth/login",null,input,200);
        assertThat(shape(basic)).isEqualTo(contracts.get("POST /auth/login"));
        int port = server == null ? mvcPort : server.port();
        JsonNode session = call(port,"/auth/login",null,input,200);
        assertThat(shape(session)).isEqualTo(contracts.get("POST /auth/login"));
        String auth = "Bearer " + session.get("accessToken").asText();
        for (String path : List.of("/auth/me","/auth/permissions/orders","/auth/api-permissions","/auth/api-permissions/OA")) {
            JsonNode mvc = call(mvcPort,path,auth,null,200);
            assertThat(shape(mvc)).isEqualTo(contracts.get("GET "+path));
            JsonNode actual = call(port,path,auth,null,200);
            assertThat(actual).isEqualTo(mvc);
        }
        call(port,"/auth/login",null,"{}",400);
        call(port,"/auth/me","Bearer invalid",null,401);
        if (server != null) {
            long cold = repository.queryCount();
            assertThat(cold).isPositive();
            call(port,"/auth/me",auth,null,200);
            assertThat(repository.queryCount()).isEqualTo(cold);
            assertThat(logs.getOut()).containsPattern("thread=reactor-(tcp|http)");
            if (System.getenv("K6_EXE") != null) {
                benchmark(mvcPort,auth,"mvc");
                benchmark(port,auth,"webflux");
            }
        }
        mvc.perform(post("/auth/logout").header("Authorization",auth)).andExpect(status().isNoContent());
        call(port,"/auth/me",auth,null,401);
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
        RoleInput body = new RoleInput("role-" + java.util.UUID.randomUUID(), "岗位", "", true, parents, permissions);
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
