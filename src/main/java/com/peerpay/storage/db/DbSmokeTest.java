package com.peerpay.storage.db;

import com.peerpay.model.User;
import jakarta.persistence.EntityManager;

public final class DbSmokeTest {
    private DbSmokeTest() {}

    public static void run() {
        EntityManager em = Jpa.em();
        try {
            em.getTransaction().begin();

            User u = new User();
            u.setUsername("demo_user");
            u.setTag4("9999");
            u.setName("Demo Name");
            u.setPhone("+40720000000");
            u.setBank("DemoBank");
            u.setIbanMasked("RO12****123456");

            em.persist(u);

            em.getTransaction().commit();
            System.out.println("Inserted user id=" + u.getId());
        } finally {
            em.close();
        }
    }
}
