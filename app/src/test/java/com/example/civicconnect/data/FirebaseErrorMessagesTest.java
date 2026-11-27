package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class FirebaseErrorMessagesTest {
    @Test public void mapsNetworkAndVerificationFailuresToActions(){
        assertTrue(FirebaseErrorMessages.authentication("ERROR_NETWORK_REQUEST_FAILED","","sign in").contains("internet"));
        String dns=FirebaseErrorMessages.authentication("FirebaseNetworkException","Unable to resolve host firebaseappcheck.googleapis.com","register");
        assertTrue(dns.contains("DNS"));
        assertTrue(dns.contains("VPN or proxy"));
        assertTrue(FirebaseErrorMessages.authentication("ERROR_INTERNAL_ERROR","reCAPTCHA verification failed","sign in").contains("security verification"));
    }
    @Test public void mapsFirebaseProviderAndCredentialErrors(){
        assertTrue(FirebaseErrorMessages.authentication("ERROR_OPERATION_NOT_ALLOWED","","register").contains("Email/password"));
        assertTrue(FirebaseErrorMessages.authentication("ERROR_INVALID_CREDENTIAL","","sign in").contains("Email or password"));
        assertTrue(FirebaseErrorMessages.authentication("ERROR_EMAIL_ALREADY_IN_USE","","register").contains("Sign in instead"));
    }
    @Test public void doesNotExposeRawFirebaseResponseInFallback(){
        String message=FirebaseErrorMessages.authentication("ERROR_INTERNAL_ERROR","private backend detail","sign in");
        assertFalse(message.contains("private backend detail"));
        assertTrue(message.contains("App Check"));
    }
}
