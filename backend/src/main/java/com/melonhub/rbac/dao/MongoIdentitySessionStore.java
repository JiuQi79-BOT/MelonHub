package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** MongoDB 统一身份会话和凭据。凭据变更与会话创建通过同一用户文档串行化。 */
public class MongoIdentitySessionStore implements IdentitySessionStore {
    private static final String USERS = "users";
    private static final String CREDENTIALS = "identityCredentials";
    private static final String SESSIONS = "identitySessions";

    private final MongoTemplate mongo;

    public MongoIdentitySessionStore(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** 在处理身份请求前创建登录名和会话查询索引。 */
    public void initialize() {
        mongo.indexOps(CREDENTIALS).createIndex(new Index().on("username", Sort.Direction.ASC).unique());
        mongo.indexOps(SESSIONS).createIndex(new Index().on("userId", Sort.Direction.ASC).on("revokedAt", Sort.Direction.ASC));
        mongo.indexOps(SESSIONS).createIndex(new Index().on("expiresAt", Sort.Direction.ASC).expire(Duration.ZERO));
    }

    @Override
    public Optional<CredentialRow> credential(String username) {
        Document credential = mongo.findOne(query(where("username").is(username).and("enabled").is(true)),
                Document.class, CREDENTIALS);
        if (credential == null || userById(id(credential)).isEmpty()) return Optional.empty();
        Number step = credential.get("mfaLastStep", Number.class);
        return Optional.of(new CredentialRow(id(credential), credential.getString("username"),
                credential.getString("passwordHash"), credential.getString("mfaSecret"),
                credential.getString("mfaPendingSecret"), step == null ? 0 : step.longValue()));
    }

    @Override
    public Optional<UserRow> userByExternalId(String externalId) {
        return enabledUser(where("externalId").is(externalId));
    }

    @Override
    public Optional<UserRow> userById(long id) {
        return enabledUser(where("_id").is(id));
    }

    @Override
    public void upsertCredential(long userId, String username, String passwordHash) {
        if (!lockUser(userId, false)) throw ApiException.missing("用户不存在");
        mongo.upsert(query(where("_id").is(userId)), new Update().set("username", username)
                .set("passwordHash", passwordHash).set("enabled", true).setOnInsert("mfaLastStep", 0L), CREDENTIALS);
    }

    @Override
    public void renameCredential(long userId, String username) {
        if (lockUser(userId, false)) {
            mongo.updateFirst(query(where("_id").is(userId)), new Update().set("username", username), CREDENTIALS);
        }
    }

    @Override
    public void revokeUserSessions(long userId) {
        if (lockUser(userId, false)) revokeUserSessionsAt(userId, Instant.now());
    }

    @Override
    public boolean createSession(String tokenHash, CredentialRow verified, String audience, Instant expiresAt) {
        if (!lockUser(verified.userId(), true)) return false;
        Optional<UserRow> user = userById(verified.userId());
        if (user.isEmpty() || !user.get().externalId().equals(verified.username())) return false;
        Optional<CredentialRow> current = credential(verified.username());
        if (current.isEmpty() || current.get().userId() != verified.userId()
                || !current.get().passwordHash().equals(verified.passwordHash())
                || !Objects.equals(current.get().mfaSecret(), verified.mfaSecret())) return false;
        mongo.insert(new Document("_id", tokenHash).append("audience", audience).append("userId", verified.userId())
                .append("expiresAt", Date.from(expiresAt)), SESSIONS);
        return true;
    }

    @Override
    public Optional<UserRow> sessionUser(String tokenHash, String audience, Instant now) {
        return sessionUser(activeToken(tokenHash, now).and("audience").is(audience));
    }

    @Override
    public boolean activeSession(String tokenHash, Instant now) {
        return sessionUser(activeToken(tokenHash, now)).isPresent();
    }

    @Override
    public void revokeSession(String tokenHash, Instant revokedAt) {
        requireTransaction();
        mongo.updateFirst(query(where("_id").is(tokenHash).and("revokedAt").is(null)),
                new Update().set("revokedAt", Date.from(revokedAt)), SESSIONS);
    }

    @Override
    public boolean replaceCredentialPassword(long userId, String expectedHash, String newHash, Instant revokedAt) {
        return updateCredential(userId, where("passwordHash").is(expectedHash), new Update().set("passwordHash", newHash), revokedAt);
    }

    @Override
    public boolean setIdentityMfaPending(long userId, String secret) {
        return updateCredential(userId, where("mfaSecret").is(null), new Update().set("mfaPendingSecret", secret), null);
    }

    @Override
    public boolean confirmIdentityMfa(long userId, String pendingSecret, long step, Instant revokedAt) {
        return updateCredential(userId, where("mfaSecret").is(null).and("mfaPendingSecret").is(pendingSecret),
                new Update().set("mfaSecret", pendingSecret).unset("mfaPendingSecret").set("mfaLastStep", step), revokedAt);
    }

    @Override
    public boolean consumeIdentityMfaStep(long userId, String expectedHash, String secret, long step) {
        return updateCredential(userId, unusedMfaStep(expectedHash, secret, step), new Update().set("mfaLastStep", step), null);
    }

    @Override
    public boolean disableIdentityMfa(long userId, String expectedHash, String secret, long step, Instant revokedAt) {
        return updateCredential(userId, unusedMfaStep(expectedHash, secret, step),
                new Update().unset("mfaSecret").unset("mfaPendingSecret").set("mfaLastStep", step), revokedAt);
    }

    private Optional<UserRow> enabledUser(Criteria criteria) {
        Query query = query(criteria.and("enabled").is(true));
        query.fields().include("externalId", "name");
        return Optional.ofNullable(mongo.findOne(query, Document.class, USERS))
                .map(user -> new UserRow(id(user), user.getString("externalId"), user.getString("name")));
    }

    private Optional<UserRow> sessionUser(Criteria criteria) {
        Query query = query(criteria);
        query.fields().include("userId");
        Document session = mongo.findOne(query, Document.class, SESSIONS);
        return session == null ? Optional.empty() : userById(session.get("userId", Number.class).longValue());
    }

    private boolean lockUser(long userId, boolean enabled) {
        requireTransaction();
        Criteria user = where("_id").is(userId);
        if (enabled) user.and("enabled").is(true);
        return mongo.updateFirst(query(user), new Update().inc("identityRevision", 1), USERS).getMatchedCount() == 1;
    }

    private boolean updateCredential(long userId, Criteria expected, Update update, Instant revokedAt) {
        if (!lockUser(userId, true)) return false;
        Query credential = query(where("_id").is(userId).and("enabled").is(true).andOperator(expected));
        if (mongo.updateFirst(credential, update, CREDENTIALS).getMatchedCount() != 1) return false;
        if (revokedAt != null) revokeUserSessionsAt(userId, revokedAt);
        return true;
    }

    private void revokeUserSessionsAt(long userId, Instant revokedAt) {
        mongo.updateMulti(query(where("userId").is(userId).and("revokedAt").is(null)),
                new Update().set("revokedAt", Date.from(revokedAt)), SESSIONS);
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.hasResource(mongo.getMongoDatabaseFactory())) {
            throw new IllegalStateException("MongoDB credential and session writes require a MongoDB transaction");
        }
    }

    private static Criteria activeToken(String tokenHash, Instant now) {
        return where("_id").is(tokenHash).and("revokedAt").is(null).and("expiresAt").gt(Date.from(now));
    }

    private static Criteria unusedMfaStep(String expectedHash, String secret, long step) {
        return where("passwordHash").is(expectedHash).and("mfaSecret").is(secret).and("mfaLastStep").lt(step);
    }

    private static long id(Document document) { return document.get("_id", Number.class).longValue(); }
}
