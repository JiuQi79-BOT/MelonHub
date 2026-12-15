package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.ApplicationKeyAuthenticator;
import java.time.Instant;
import java.util.Date;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;

/** 仅根据 MongoDB 中已启用应用的密钥摘要判断调用身份。 */
public class MongoApplicationKeyAuthenticator implements ApplicationKeyAuthenticator {
    private final MongoTemplate mongo;
    private final AuthorizationStore applications;

    public MongoApplicationKeyAuthenticator(MongoTemplate mongo, AuthorizationStore applications) {
        this.mongo = mongo;
        this.applications = applications;
    }

    public void initialize() {
        mongo.indexOps("applicationKeys").createIndex(new Index().on("keyHash", Sort.Direction.ASC).unique());
    }

    @Override
    public ApplicationCaller application(String key) {
        String hash = Credentials.hashOrNull(key);
        if (hash == null) throw ApiException.unauthorized();
        var active = new Criteria().orOperator(where("expiresAt").is(null), where("expiresAt").gt(Date.from(Instant.now())));
        var keyRow = mongo.findOne(query(where("keyHash").is(hash).and("revokedAt").is(null).andOperator(active)),
                Document.class, "applicationKeys");
        if (keyRow == null) throw ApiException.unauthorized();
        long application = keyRow.get("applicationId", Number.class).longValue();
        if (!applications.applicationEnabled(application)) throw ApiException.unauthorized();
        return new ApplicationCaller(application, keyRow.get("_id", Number.class).longValue());
    }
}
