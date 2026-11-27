package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class AccountProfileValidatorTest {
    @Test public void requiresMatchingIdentityEmailAndSupportedRole() {
        assertTrue(AccountProfileValidator.isValid("citizen","person@example.com","PERSON@example.com"));
        assertFalse(AccountProfileValidator.isValid(null,"person@example.com","person@example.com"));
        assertFalse(AccountProfileValidator.isValid("root","person@example.com","person@example.com"));
        assertFalse(AccountProfileValidator.isValid("admin","someone@example.com","person@example.com"));
    }
}
