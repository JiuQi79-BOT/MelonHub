package com.melonhub.rbac.service.fullpower.infrastructure;

import com.melonhub.rbac.service.fullpower.domain.collaboration.ConstraintDependencies;
import com.melonhub.rbac.service.port.constraint.ConstraintChecker;
import com.melonhub.rbac.service.port.constraint.ConstraintRepository;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 在基础设施层注册依赖集合，领域对象无须引用 Spring。 */
@Configuration(proxyBeanMethods = false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ConstraintConfiguration {
    @Bean
    ConstraintDependencies constraintDependencies(ConstraintRepository repository, List<ConstraintChecker> checkers) {
        return new ConstraintDependencies(repository, List.copyOf(checkers));
    }
}
