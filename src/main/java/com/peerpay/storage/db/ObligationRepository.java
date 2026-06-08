package com.peerpay.storage.db;

import com.peerpay.model.Obligation;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;

import java.util.List;

public class ObligationRepository {

    public void save(Obligation o) {
        EntityManager em = Jpa.em();
        EntityTransaction tx = em.getTransaction();

        try {
            tx.begin();

            Obligation existing = em.find(Obligation.class, o.getId());
            if (existing == null) {
                em.persist(o);
            } else {
                em.merge(o);
            }

            tx.commit();
        } catch (Exception e) {
            if (tx.isActive()) tx.rollback();
            throw e;
        } finally {
            em.close();
        }
    }

    public List<Obligation> findAll() {
        EntityManager em = Jpa.em();
        try {
            return em.createQuery("SELECT o FROM Obligation o", Obligation.class)
                    .getResultList();
        } finally {
            em.close();
        }
    }

    public void deleteByUserId(String userId) {
        var em = Jpa.em();
        var tx = em.getTransaction();
        try {
            tx.begin();
            em.createQuery("""
            DELETE FROM Obligation o
            WHERE o.fromUserId = :id OR o.toUserId = :id
        """)
                    .setParameter("id", userId)
                    .executeUpdate();
            tx.commit();
        } catch (Exception ex) {
            if (tx.isActive()) tx.rollback();
            throw ex;
        }
    }

}
