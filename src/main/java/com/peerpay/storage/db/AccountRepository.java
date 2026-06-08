package com.peerpay.storage.db;

import com.peerpay.model.AccountEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;

import java.util.List;

public class AccountRepository {

    private EntityManager em() {
        return Jpa.em();
    }

    public AccountEntity save(AccountEntity a) {

        if (a != null
                && a.getUsername() != null
                && "admin".equalsIgnoreCase(a.getUsername().trim())
                && a.getRole() != null
                && !"ADMIN".equalsIgnoreCase(a.getRole().trim())) {
            throw new IllegalArgumentException("The built-in 'admin' account must keep role=ADMIN.");
        }

        EntityManager em = em();
        var tx = em.getTransaction();
        try {
            tx.begin();
            AccountEntity merged = em.merge(a);
            tx.commit();
            return merged;
        } catch (RuntimeException ex) {
            if (tx.isActive()) tx.rollback();
            throw ex;
        } finally {
            em.close();
        }
    }

    public List<AccountEntity> findAll() {
        EntityManager em = em();
        try {
            return em.createQuery("select a from AccountEntity a", AccountEntity.class)
                    .getResultList();
        } finally {
            em.close();
        }
    }

    public AccountEntity findByUserId(String userId) {
        if (userId == null) return null;
        EntityManager em = em();
        try {
            TypedQuery<AccountEntity> q = em.createQuery(
                    "select a from AccountEntity a where a.userId = :uid", AccountEntity.class);
            q.setParameter("uid", userId);
            q.setMaxResults(1);
            return q.getResultList().stream().findFirst().orElse(null);
        } finally {
            em.close();
        }
    }

    public AccountEntity findByUsernameTag(String username, String tag4) {
        if (username == null || tag4 == null) return null;
        EntityManager em = em();
        try {
            TypedQuery<AccountEntity> q = em.createQuery(
                    "select a from AccountEntity a " +
                            "where lower(a.username) = lower(:u) and a.tag4 = :t",
                    AccountEntity.class
            );
            q.setParameter("u", username.trim());
            q.setParameter("t", tag4.trim());
            q.setMaxResults(1);
            return q.getResultList().stream().findFirst().orElse(null);
        } finally {
            em.close();
        }
    }

    public AccountEntity findByUsername(String username) {
        if (username == null) return null;
        EntityManager em = em();
        try {
            TypedQuery<AccountEntity> q = em.createQuery(
                    "select a from AccountEntity a where lower(a.username) = lower(:u)",
                    AccountEntity.class
            );
            q.setParameter("u", username.trim());
            q.setMaxResults(1);
            return q.getResultList().stream().findFirst().orElse(null);
        } finally {
            em.close();
        }
    }

    public List<AccountEntity> findAllByUsername(String username) {
        if (username == null) return List.of();
        EntityManager em = em();
        try {
            return em.createQuery(
                            "select a from AccountEntity a where lower(a.username) = lower(:u)",
                            AccountEntity.class
                    )
                    .setParameter("u", username.trim())
                    .getResultList();
        } finally {
            em.close();
        }
    }

    public boolean existsUsername(String username) {
        if (username == null) return false;
        EntityManager em = em();
        try {
            Long c = em.createQuery(
                            "select count(a) from AccountEntity a where lower(a.username) = lower(:u)",
                            Long.class
                    )
                    .setParameter("u", username.trim())
                    .getSingleResult();
            return c != null && c > 0;
        } finally {
            em.close();
        }
    }
}
