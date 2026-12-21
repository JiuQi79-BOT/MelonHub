package com.melonhub.rbac.service.port.authorization;

import com.melonhub.rbac.dto.ApiCatalogContracts.Decision;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportRow;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import java.util.List;
import java.util.Set;

public interface ApiCatalogUseCase {
    List<Operation> operations(long app);
    Operation save(long app, Long id, OperationInput input, String actor);
    Operation mapping(long app, long id, Set<Long> permissions, String actor);
    void delete(long app, long id, String actor);
    List<ImportRow> preview(long app, ImportInput input);
    List<ImportRow> apply(long app, ImportInput input, String actor);
    Decision decide(long user, long app, String operationCode);
    Decision decideAuthorityCode(long user, long app, String authorityCode);
    List<String> allowedAuthorityCodes(long user, long app);

    /** operations 的类型化入口，旧客户端沿用原签名。 */
    record ApiCatalogCommand(long app) {}
    record ApiCatalogResult(List<Operation> value) {}

    default ApiCatalogResult execute(ApiCatalogCommand command) {
        return new ApiCatalogResult(operations(command.app()));
    }
}
