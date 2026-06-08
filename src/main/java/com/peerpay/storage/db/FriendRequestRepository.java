package com.peerpay.storage.db;

import com.peerpay.model.FriendRequest;
import com.peerpay.model.enums.FriendRequestStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import java.util.List;

public class FriendRequestRepository {

    private final EntityManager em;

    public FriendRequestRepository(EntityManager em) {
        this.em = em;
    }

    public void save(FriendRequest fr) {
        em.getTransaction().begin();
        em.persist(fr);
        em.getTransaction().commit();
    }

    public FriendRequest findBetween(String a, String b) {
        TypedQuery<FriendRequest> q = em.createQuery(
                "SELECT fr FROM FriendRequest fr " +
                        "WHERE (fr.fromUserId = :a AND fr.toUserId = :b) " +
                        "   OR (fr.fromUserId = :b AND fr.toUserId = :a)",
                FriendRequest.class
        );
        q.setParameter("a", a);
        q.setParameter("b", b);
        List<FriendRequest> list = q.getResultList();
        return list.isEmpty() ? null : list.get(0);
    }

    public List<FriendRequest> findIncomingPending(String toUserId) {
        return em.createQuery(
                        "SELECT fr FROM FriendRequest fr " +
                                "WHERE fr.toUserId = :to AND fr.status = :st " +
                                "ORDER BY fr.createdAt DESC",
                        FriendRequest.class
                )
                .setParameter("to", toUserId)
                .setParameter("st", FriendRequestStatus.PENDING)
                .getResultList();
    }

    public List<FriendRequest> pendingFor(String toUserId) {
        return findIncomingPending(toUserId);
    }

    public void accept(String requestId) {
        em.getTransaction().begin();
        FriendRequest fr = em.find(FriendRequest.class, requestId);
        if (fr != null) fr.setStatus(FriendRequestStatus.ACCEPTED);
        em.getTransaction().commit();
    }

    public void decline(String requestId) {
        em.getTransaction().begin();
        FriendRequest fr = em.find(FriendRequest.class, requestId);
        if (fr != null) fr.setStatus(FriendRequestStatus.DECLINED);
        em.getTransaction().commit();
    }

}
