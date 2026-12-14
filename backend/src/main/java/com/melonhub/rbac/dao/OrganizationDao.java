package com.melonhub.rbac.dao;

import com.melonhub.rbac.entity.AuthorizationConfiguration;
import com.melonhub.rbac.entity.Department;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class OrganizationDao {
    private final EntityManager em;

    public OrganizationDao(EntityManager em) {
        this.em = em;
    }

    public void lockConfiguration() {
        em.find(AuthorizationConfiguration.class, 1, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<Department> departments() {
        return em.createQuery("select d from Department d order by d.id", Department.class).getResultList();
    }

    public Optional<Department> department(String code) {
        return em.createQuery("select d from Department d where d.code = :code", Department.class)
                .setParameter("code", code).getResultStream().findFirst();
    }

    public void save(Department department, boolean created) {
        if (created) em.persist(department);
        em.flush();
    }
}
