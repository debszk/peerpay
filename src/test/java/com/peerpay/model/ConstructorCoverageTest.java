package com.peerpay.model;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class ConstructorCoverageTest {

    @Test
    void allPublicConstructorsCanBeCalled() {

        Class<?>[] models = {
                User.class,
                AccountEntity.class,
                Obligation.class,
                FriendRequest.class,
                Notification.class
        };

        for (Class<?> cls : models) {
            for (Constructor<?> c : cls.getConstructors()) {
                assertDoesNotThrow(() -> call(c),
                        "Constructor failed: " + cls.getName() + " :: " + c);
            }
        }
    }

    private static Object call(Constructor<?> c) throws Exception {
        Class<?>[] types = c.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            args[i] = dummy(types[i]);
        }
        return c.newInstance(args);
    }

    private static Object dummy(Class<?> t) {
        if (t == String.class) return "x";
        if (t == int.class || t == Integer.class) return 1;
        if (t == long.class || t == Long.class) return 1L;
        if (t == double.class || t == Double.class) return 1.0;
        if (t == boolean.class || t == Boolean.class) return true;
        if (t == BigDecimal.class) return BigDecimal.ONE;
        if (t == LocalDate.class) return LocalDate.now();
        if (t == LocalDateTime.class) return LocalDateTime.now();
        if (t == UUID.class) return UUID.randomUUID();
        if (t.isEnum()) return t.getEnumConstants()[0];
        return null;
    }
}
