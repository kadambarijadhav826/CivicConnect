package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.civicconnect.R;
import com.example.civicconnect.data.AccountProfileValidator;
import com.example.civicconnect.data.AdminClaimPolicy;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.FirebaseErrorMessages;
import com.example.civicconnect.data.RoleRouter;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.HashMap;
import java.util.Map;

/** Citizen registration/login and the shared credential workflow for the admin-only login screen. */
public class AuthActivity extends AppCompatActivity {
    private static final String TAG = "CivicConnectAuth";
    private static final long OPERATION_TIMEOUT_MS = 45_000L;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private EditText email, password;
    private FirebaseAuth auth;
    private ProgressBar progress;
    private TextView progressMessage, errorMessage;
    private View loginButton, registerButton, adminButton, forgotButton;
    private View sendVerificationButton, checkVerificationButton;
    private long operationId;
    private boolean busy;
    private Runnable timeoutRunnable;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_auth);
        email=findViewById(R.id.email);
        password=findViewById(R.id.password);
        progress=findViewById(R.id.authProgress);
        progressMessage=findViewById(R.id.authProgressMessage);
        errorMessage=findViewById(R.id.authErrorMessage);
        loginButton=findViewById(R.id.login);
        registerButton=findViewById(R.id.register);
        adminButton=findViewById(R.id.adminLogin);
        forgotButton=findViewById(R.id.forgot);
        sendVerificationButton=findViewById(R.id.sendVerificationEmail);
        checkVerificationButton=findViewById(R.id.checkVerification);

        if(adminLoginOnly()){
            ((TextView)findViewById(R.id.authHeading)).setText("Administrator sign in");
            ((TextView)findViewById(R.id.authSubtitle)).setText("Authorized city administrators only.");
            registerButton.setVisibility(View.GONE);
            adminButton.setVisibility(View.GONE);
            sendVerificationButton.setVisibility(View.VISIBLE);
            checkVerificationButton.setVisibility(View.VISIBLE);
            loginButton.setContentDescription("Sign in to the administrator panel");
            sendVerificationButton.setOnClickListener(v->beginAdminEmailVerification(false));
            checkVerificationButton.setOnClickListener(v->beginAdminEmailVerification(true));
        }else{
            adminButton.setOnClickListener(v->startActivity(new Intent(this,AdminLoginActivity.class)));
        }
        loginButton.setOnClickListener(v->authenticate(false));
        registerButton.setOnClickListener(v->authenticate(true));
        forgotButton.setOnClickListener(v->resetPassword());

        if(FirebaseApp.getApps(this).isEmpty()){
            Log.e(TAG,"Firebase default app is missing; Google Services config was not loaded.");
            toast("Firebase is not configured for this app. Check app/google-services.json and rebuild.");
            return;
        }
        try{auth=FirebaseAuth.getInstance();}
        catch(IllegalStateException error){
            Log.e(TAG,"Firebase Auth initialization failed: "+error.getClass().getSimpleName());
            toast("Firebase Authentication could not initialize. Check the Firebase app configuration.");
            return;
        }
        FirebaseUser existing=auth.getCurrentUser();
        if(existing!=null){long id=beginLoading("Verifying your account…");validateProfile(existing,id);}
    }

    private void authenticate(boolean create){
        if(busy)return;
        if(create&&adminLoginOnly()){
            toast("Administrator accounts must be provisioned by an authorized project administrator.");return;
        }
        String address=email.getText().toString().trim(), secret=password.getText().toString();
        if(!Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError("Enter a valid email address");return;}
        if(secret.length()<6){password.setError("Use at least 6 characters");return;}
        if(auth==null){toast("Firebase Authentication is unavailable. Check Firebase configuration and retry.");return;}

        long id=beginLoading(create?"Creating your citizen account…":adminLoginOnly()?"Signing in to the administrator panel…":"Signing in…");
        try{
            if(create){
                auth.createUserWithEmailAndPassword(address,secret)
                        .addOnSuccessListener(result->{
                            if(!isCurrent(id)){discardLateRegistrationUser(result.getUser());return;}
                            createCitizenProfile(result.getUser(),id);
                        })
                        .addOnFailureListener(error->{if(isCurrent(id))failOperation(id,authError(error,"register"));});
            }else{
                auth.signInWithEmailAndPassword(address,secret)
                        .addOnSuccessListener(result->{
                            if(!isCurrent(id)){discardLateUser(result.getUser());return;}
                            validateProfile(result.getUser(),id);
                        })
                        .addOnFailureListener(error->{if(isCurrent(id))failOperation(id,authError(error,"sign in"));});
            }
        }catch(RuntimeException error){
            Log.e(TAG,"Could not start Firebase auth request: "+error.getClass().getSimpleName());
            failOperation(id,"Could not start Firebase Authentication. Check the app configuration and try again.");
        }
    }

    private void createCitizenProfile(FirebaseUser user,long id){
        if(user==null){failOperation(id,"Firebase did not return the newly created account.");return;}
        Map<String,Object> profile=new HashMap<>();
        profile.put("uid",user.getUid());
        profile.put("email",user.getEmail());
        profile.put("role",ComplaintWorkflow.CITIZEN);
        profile.put("createdAt",FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).set(profile)
                .addOnSuccessListener(unused->{if(isCurrent(id))validateProfile(user,id);else discardLateUser(user);})
                .addOnFailureListener(error->{
                    if(!isCurrent(id)){discardLateUser(user);return;}
                    Log.e(TAG,"Citizen profile write failed: "+firestoreCode(error));
                    rollbackIncompleteAccount(user,id,firestoreError(error,"create the citizen profile"));
                });
    }

    /** Firestore's user profile is the role authority; registration always writes citizen. */
    private void validateProfile(FirebaseUser user,long id){
        if(user==null){failOperation(id,"Firebase sign-in completed without an account session.");return;}
        if(adminLoginOnly()){
            user.reload().addOnSuccessListener(unused->{
                if(!isCurrent(id))return;
                if(!user.isEmailVerified()){
                    RoleSession.clear(this);
                    finishOperation(id);
                    showError("Verify this email before administrator sign-in. Use the verification actions below, then check again.");
                    return;
                }
                validateProfileDocument(user,id);
            }).addOnFailureListener(error->{if(isCurrent(id))failOperation(id,"Could not refresh the Firebase email verification status. Check your connection and try again.");});
            return;
        }
        validateProfileDocument(user,id);
    }

    private void validateProfileDocument(FirebaseUser user,long id){
        FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).get()
                .addOnSuccessListener(doc->{
                    if(!isCurrent(id)){discardLateUser(user);return;}
                    FirebaseUser current=auth.getCurrentUser();
                    if(current==null||!user.getUid().equals(current.getUid())){
                        RoleSession.clear(this);failOperation(id,"The sign-in session changed before the profile was verified. Please sign in again.");return;
                    }
                    String role=doc.getString("role"),profileEmail=doc.getString("email");
                    if(!doc.exists()||!AccountProfileValidator.isValid(role,profileEmail,user.getEmail())){
                        auth.signOut();RoleSession.clear(this);
                        failOperation(id,"This account has no valid CivicConnect role profile. Access was denied; contact the system administrator.");return;
                    }
                    if(ComplaintWorkflow.ADMIN.equals(role)){
                        user.getIdToken(true).addOnSuccessListener(token->{
                            if(!isCurrent(id)){discardLateUser(user);return;}
                            if(!AdminClaimPolicy.isAdminAuthorized(role,user.isEmailVerified(),token.getClaims())){
                                denyRole(id,"This account is not authorized for the Admin Panel. A trusted administrator must provision its Firebase admin claim.");return;
                            }
                            completeAuthorizedLogin(user,role,id);
                        }).addOnFailureListener(error->{
                            if(isCurrent(id))denyRole(id,"Could not verify administrator authorization with Firebase. Check your connection and try again.");
                        });
                    }else completeAuthorizedLogin(user,role,id);
                })
                .addOnFailureListener(error->{
                    if(!isCurrent(id)){discardLateUser(user);return;}
                    Log.e(TAG,"User role profile read failed: "+firestoreCode(error));
                    auth.signOut();RoleSession.clear(this);
                    failOperation(id,firestoreError(error,"verify your account role"));
                });
    }

    private void completeAuthorizedLogin(FirebaseUser user,String role,long id){
        if(!isCurrent(id))return;
        if(!RoleRouter.allowedAtLoginEntry(role,adminLoginOnly())){
            denyRole(id,adminLoginOnly()
                    ?"This administrator account has not been authorized for the Admin Panel. Citizen registration cannot grant admin access."
                    :"Administrator accounts must use the separate Administrator Sign In screen.");
            return;
        }
        RoleSession.save(this,user.getUid(),role);
        RoleRouter.Panel panel=RoleRouter.panelFor(role);
        if(panel==RoleRouter.Panel.CITIZEN){finishOperation(id);openPanel(MainActivity.class);}
        else if(panel==RoleRouter.Panel.ADMIN||panel==RoleRouter.Panel.FIELD_OPERATIONS){finishOperation(id);openPanel(AdminActivity.class);}
        else denyRole(id,"This account role is not allowed to open CivicConnect.");
    }

    private void denyRole(long id,String message){
        if(auth!=null)auth.signOut();
        RoleSession.clear(this);
        failOperation(id,message);
    }

    private void rollbackIncompleteAccount(FirebaseUser user,long id,String reason){
        user.delete().addOnCompleteListener(task->{
            if(!isCurrent(id))return;
            auth.signOut();RoleSession.clear(this);
            String result=task.isSuccessful()
                    ? "The citizen profile could not be created, so the incomplete Auth account was removed. "+reason
                    : "The citizen profile could not be created and account cleanup was not confirmed. Sign-in is blocked; contact support. "+reason;
            failOperation(id,result);
        });
    }

    private void resetPassword(){
        if(busy)return;
        String address=email.getText().toString().trim();
        if(!Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError("Enter a valid email address first");return;}
        if(auth==null){toast("Firebase Authentication is unavailable. Check Firebase configuration and retry.");return;}
        long id=beginLoading("Requesting a password reset email…");
        auth.sendPasswordResetEmail(address)
                .addOnSuccessListener(unused->{if(isCurrent(id)){finishOperation(id);toast("Password reset email sent. Check your inbox.");}})
                .addOnFailureListener(error->{if(isCurrent(id))failOperation(id,authError(error,"send the password reset email"));});
    }

    private void beginAdminEmailVerification(boolean checkStatus){
        if(!adminLoginOnly()){showError("Email verification is available from Administrator Sign In.");return;}
        if(busy)return;
        String address=email.getText().toString().trim(),secret=password.getText().toString();
        if(!Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError("Enter your Firebase account email");return;}
        if(secret.length()<6){password.setError("Enter your Firebase account password");return;}
        if(auth==null){showError("Firebase Authentication is unavailable. Check Firebase configuration and retry.");return;}
        long id=beginLoading(checkStatus?"Refreshing your email verification status…":"Signing in to send a verification email…");
        FirebaseUser existing=auth.getCurrentUser();
        if(existing!=null&&address.equalsIgnoreCase(existing.getEmail())){
            refreshVerificationUser(existing,id,checkStatus);
            return;
        }
        auth.signInWithEmailAndPassword(address,secret)
                .addOnSuccessListener(result->{
                    if(!isCurrent(id)){discardLateUser(result.getUser());return;}
                    FirebaseUser verifiedUser=result.getUser();
                    if(verifiedUser==null||!address.equalsIgnoreCase(verifiedUser.getEmail())){
                        denyRole(id,"Firebase signed in a different account. Check the email and try again.");return;
                    }
                    refreshVerificationUser(verifiedUser,id,checkStatus);
                })
                .addOnFailureListener(error->{if(isCurrent(id))failOperation(id,authError(error,"sign in for email verification"));});
    }

    private void refreshVerificationUser(FirebaseUser user,long id,boolean checkStatus){
        user.reload().addOnSuccessListener(unused->{
            if(!isCurrent(id))return;
            if(checkStatus){
                if(!user.isEmailVerified()){
                    failOperation(id,"Firebase still reports this email as unverified. Open the latest verification email link, then check again.");
                    return;
                }
                user.getIdToken(true).addOnSuccessListener(token->{
                    if(!isCurrent(id))return;
                    finishOperation(id);
                    showError("Email verified and Firebase user/token refreshed. Admin Dashboard remains locked until a trusted server assigns the admin claim.");
                }).addOnFailureListener(error->{if(isCurrent(id))failOperation(id,"Email is verified, but Firebase could not refresh the sign-in token. Sign out and sign in again.");});
            }else if(user.isEmailVerified()){
                finishOperation(id);
                showError("This Firebase email is already verified. Admin Dashboard still requires a trusted admin claim.");
            }else{
                user.sendEmailVerification().addOnSuccessListener(unusedSend->{
                    if(!isCurrent(id))return;
                    finishOperation(id);
                    showError("Verification email sent. Open the latest message for this address, complete verification, return here, and tap ‘I verified my email — check again’.");
                }).addOnFailureListener(error->{if(isCurrent(id))failOperation(id,authError(error,"send the verification email"));});
            }
        }).addOnFailureListener(error->{if(isCurrent(id))failOperation(id,"Could not refresh this Firebase user. Check your connection and try again.");});
    }

    private long beginLoading(String message){
        busy=true;long id=++operationId;
        setLoading(true,message);
        timeoutRunnable=()->{
            if(!isCurrent(id))return;
            busy=false;operationId++;
            if(auth!=null&&auth.getCurrentUser()!=null)auth.signOut();
            RoleSession.clear(this);setLoading(false,null);
            toast("Firebase did not respond in time. Check emulator internet, Firebase App Check configuration, and retry.");
        };
        mainHandler.postDelayed(timeoutRunnable,OPERATION_TIMEOUT_MS);
        return id;
    }

    private boolean isCurrent(long id){return busy&&operationId==id&&!isFinishing()&&!isDestroyed();}
    private void finishOperation(long id){
        if(operationId!=id)return;
        busy=false;
        if(timeoutRunnable!=null)mainHandler.removeCallbacks(timeoutRunnable);
        timeoutRunnable=null;setLoading(false,null);
    }
    private void failOperation(long id,String message){if(operationId!=id)return;finishOperation(id);showError(message);}

    private void showError(String message){
        String safe=message==null||message.trim().isEmpty()?"Request failed. Please try again.":message;
        errorMessage.setText(safe);
        errorMessage.setVisibility(View.VISIBLE);
        Toast.makeText(this,safe,Toast.LENGTH_LONG).show();
    }

    private void setLoading(boolean loading,String message){
        progress.setVisibility(loading?View.VISIBLE:View.GONE);
        progressMessage.setVisibility(loading?View.VISIBLE:View.GONE);
        if(loading)errorMessage.setVisibility(View.GONE);
        if(loading)progressMessage.setText(message);
        loginButton.setEnabled(!loading);registerButton.setEnabled(!loading);
        adminButton.setEnabled(!loading);forgotButton.setEnabled(!loading);
        sendVerificationButton.setEnabled(!loading);checkVerificationButton.setEnabled(!loading);
    }

    private String authError(Exception error,String operation){
        String code=error instanceof FirebaseAuthException?((FirebaseAuthException)error).getErrorCode():"";
        String normalized=code==null?"":code.toLowerCase().replace("error_","").replace('_','-');
        Log.w(TAG,"Firebase "+operation+" failed; code="+(normalized.isEmpty()?error.getClass().getSimpleName():normalized));
        return FirebaseErrorMessages.authentication(normalized,error.getMessage(),operation);
    }

    private String firestoreError(Exception error,String action){
        if(error instanceof FirebaseFirestoreException){
            FirebaseFirestoreException.Code code=((FirebaseFirestoreException)error).getCode();
            if(code==FirebaseFirestoreException.Code.PERMISSION_DENIED)return "Firestore denied the request to "+action+". Deploy the secure firestore.rules and verify the Users/{uid} profile.";
            if(code==FirebaseFirestoreException.Code.UNAVAILABLE||code==FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)return "Could not reach Firestore to "+action+". Check emulator internet and retry.";
        }
        return "Could not "+action+". Check Firebase configuration, Firestore access, and internet, then retry.";
    }
    private String firestoreCode(Exception error){return error instanceof FirebaseFirestoreException?((FirebaseFirestoreException)error).getCode().name():error.getClass().getSimpleName();}

    private void discardLateUser(FirebaseUser user){
        if(user==null||auth==null)return;
        FirebaseUser current=auth.getCurrentUser();
        if(current!=null&&user.getUid().equals(current.getUid())){auth.signOut();RoleSession.clear(this);}
    }

    /** A timed-out registration may still complete at Firebase; remove that unprofiled account. */
    private void discardLateRegistrationUser(FirebaseUser user){
        if(user==null||auth==null)return;
        FirebaseUser current=auth.getCurrentUser();
        if(current==null||!user.getUid().equals(current.getUid()))return;
        auth.signOut();
        RoleSession.clear(this);
        user.delete().addOnFailureListener(error->Log.w(TAG,
                "Timed-out registration account cleanup failed; profile verification will still block access."));
    }

    private void openPanel(Class<?> panel){
        startActivity(new Intent(this,panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
    protected boolean adminLoginOnly(){return false;}
    private void toast(String message){Toast.makeText(this,message==null?"Request failed.":message,Toast.LENGTH_LONG).show();}

    @Override protected void onDestroy(){
        operationId++;busy=false;
        if(timeoutRunnable!=null)mainHandler.removeCallbacks(timeoutRunnable);
        super.onDestroy();
    }
}
