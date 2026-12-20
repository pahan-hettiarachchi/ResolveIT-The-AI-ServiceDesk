package com.resolveit;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SecurityConfigTest {
    @Test
    void rejectsShortKey() {
        assertThrows(IllegalArgumentException.class,
            () -> new SecurityConfig().key("short"));
    }

    @Test
    void passwordIsHashed() {
        var encoder = new SecurityConfig().passwords();
        String hash = encoder.encode("ExamplePassword123!");
        assertNotEquals("ExamplePassword123!", hash);
        assertTrue(encoder.matches("ExamplePassword123!", hash));
        assertFalse(encoder.matches("wrong", hash));
    }
}
