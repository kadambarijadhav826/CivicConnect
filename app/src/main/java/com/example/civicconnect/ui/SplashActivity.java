package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.appcompat.app.AppCompatActivity;
import com.example.civicconnect.R;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Launcher activity; routes once to the authenticated welcome/login flow. */
public final class SplashActivity extends AppCompatActivity {
    private static final String TAG="CivicConnectSplash";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable continueToWelcome=()->{
        if(isFinishing()||isDestroyed())return;
        try{
            Class<?> destination=AuthActivity.class;
            FirebaseUser user=null;
            try{user=FirebaseAuth.getInstance().getCurrentUser();}catch(IllegalStateException ignored){}
            if(user!=null&&RoleSession.hasRole(this,user.getUid(),ComplaintWorkflow.ADMIN))destination=AdminLoginActivity.class;
            startActivity(new Intent(this,destination));overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);finish();
        }
        catch(RuntimeException error){Log.e(TAG,"Could not open the sign-in screen",error);finish();}
    };
    @Override protected void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_splash);main.postDelayed(continueToWelcome,500);}
    @Override protected void onDestroy(){main.removeCallbacks(continueToWelcome);super.onDestroy();}
}
