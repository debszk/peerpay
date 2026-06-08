package com.peerpay.storage.db;

import com.peerpay.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;

import java.util.List;

public class UserRepository {

    public void save(User u) {
        EntityManager em = Jpa.em();
        em.getTransaction().begin();
        em.persist(u);
        em.getTransaction().commit();
        em.close();
    }

    public User findById(String id) {
        EntityManager em = Jpa.em();
        User u = em.find(User.class, id);
        em.close();
        return u;
    }

    public User findByPhone(String phone) {
        if (phone == null) return null;

        EntityManager em = Jpa.em();
        try {
            TypedQuery<User> q = em.createQuery(
                    "select u from User u where u.phone = :p", User.class
            );
            q.setParameter("p", phone.trim());
            q.setMaxResults(1);
            return q.getSingleResult();
        } catch (NoResultException ex) {
            return null;
        } finally {
            em.close();
        }
    }

    public List<User> findAll() {
        EntityManager em = Jpa.em();
        List<User> list = em.createQuery("select u from User u", User.class)
                .getResultList();
        em.close();
        return list;
    }

    public User update(User u) {
        EntityManager em = Jpa.em();
        var tx = em.getTransaction();
        try {
            tx.begin();
            User merged = em.merge(u);
            tx.commit();
            return merged;
        } catch (RuntimeException ex) {
            if (tx.isActive()) tx.rollback();
            throw ex;
        } finally {
            em.close();
        }
    }


}
