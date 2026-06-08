package com.peerpay.model;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class SanityTest {

    @Test
    void modelsCanBeConstructed() {
        assertDoesNotThrow(() -> instantiate(User.class));
        assertDoesNotThrow(() -> instantiate(Notification.class));
    }

    private static <T> T instantiate(Class<T> cls) throws Exception {
        Constructor<?>[] ctors = cls.getConstructors(); // doar public
        if (ctors.length == 0) {

            Constructor<T> c = cls.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        }

        Constructor<?> c = ctors[0];
        Object[] args = new Object[c.getParameterCount()];
        Class<?>[] types = c.getParameterTypes();

        for (int i = 0; i < types.length; i++) {
            args[i] = dummy(types[i]);
        }

        @SuppressWarnings("unchecked")
        T obj = (T) c.newInstance(args);
        return obj;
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
