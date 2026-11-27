package com.example.civicconnect.data;

/** Converts SDK error codes into short actionable messages without exposing raw server details. */
public final class FirebaseErrorMessages {
    private FirebaseErrorMessages() { }

    public static String authentication(String errorCode,String detail,String operation){
        String code=errorCode==null?"":errorCode.toLowerCase(java.util.Locale.ROOT)
                .replace("error_","").replace('_','-');
        String message=detail==null?"":detail.toLowerCase(java.util.Locale.ROOT);
        String verb=operation==null?"authenticate":operation;
        if(code.contains("firebase-networkexception")||code.contains("network")||message.contains("network error")
                ||message.contains("unable to resolve host")||message.contains("no address associated with hostname"))
            return "Could not reach Firebase because the device could not resolve or connect to its services. Check emulator internet, DNS, VPN or proxy settings, then retry.";
        if(code.contains("too-many-requests")||code.contains("quota"))
            return "Firebase temporarily limited authentication requests. Wait a few minutes before retrying.";
        if(code.contains("operation-not-allowed"))
            return "Email/password sign-in is disabled in Firebase Authentication. Enable that provider in your Firebase project.";
        if(code.contains("email-already-in-use"))return "An account already uses this email. Sign in instead.";
        if(code.contains("weak-password")||code.contains("password-does-not-meet-requirements"))
            return "That password does not meet the Firebase password policy.";
        if(code.contains("invalid-email"))return "Enter a valid email address.";
        if(code.contains("user-disabled"))return "This account is disabled. Contact the project administrator.";
        if(code.contains("invalid-credential")||code.contains("invalid-login-credentials")
                ||code.contains("wrong-password")||code.contains("user-not-found"))
            return "Email or password was not accepted. Check the credentials and try again.";
        if(code.contains("api-key")||code.contains("app-not-authorized")||message.contains("api key not valid"))
            return "Firebase rejected this Android app configuration. Verify the package, API key restrictions, and Firebase Android app registration.";
        if(message.contains("recaptcha")||message.contains("app check")||message.contains("appcheck"))
            return "Firebase security verification failed. Check emulator connectivity and register this debug build's App Check token if App Check is enforced.";
        if(message.contains("configuration_not_found")||message.contains("configuration not found"))
            return "Firebase Authentication configuration was not found. Verify the project, Email/Password provider, and API key.";
        if(code.contains("internal-error"))
            return "Firebase could not complete "+verb+". Check the network, App Check setup, and Firebase Auth service configuration, then retry.";
        return "Firebase could not "+verb+" ("+(code.isEmpty()?"unknown error":code)+"). Check the entered details and retry.";
    }
}
