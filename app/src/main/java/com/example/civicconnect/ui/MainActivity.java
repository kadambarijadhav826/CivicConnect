package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.example.civicconnect.R;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.PanelAccessPolicy;
import com.example.civicconnect.data.RoleSession;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Citizen-only navigation host. Cloud authorization is also enforced by Firestore rules. */
public class MainActivity extends AppCompatActivity {
 private static final String TAG="CivicConnectMain";
 private FrameLayout contentFrame;
 private BottomNavigationView nav;
 @Override protected void onCreate(Bundle b){
  super.onCreate(b);
  String denial=authorizationError();
  if(denial!=null){Toast.makeText(this,denial,Toast.LENGTH_LONG).show();startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();return;}
  setContentView(R.layout.activity_main);
  contentFrame=findViewById(R.id.contentFrame);nav=findViewById(R.id.bottomNav);
  FragmentManager fragments=getSupportFragmentManager();
  // Do not depend on the selected-tab callback to create the first screen: Material navigation
  // may already have nav_home checked, and restored activities may have no restored fragment.
  if(b==null)showSection(R.id.nav_home,false);
  else if(fragments.findFragmentById(R.id.contentFrame)==null)showSection(nav.getSelectedItemId(),false);
  nav.setOnItemSelectedListener(item->showSection(item.getItemId(),true));
  new ComplaintRepository(this).schedulePendingSync();
 }

 private boolean showSection(int itemId,boolean animate){
  Fragment target;
  if(itemId==R.id.nav_home)target=new HomeFragment();
  else if(itemId==R.id.nav_complaints)target=ComplaintListFragment.newInstance(false);
  else if(itemId==R.id.nav_profile)target=ProfileFragment.newInstance();
  else return false;
  FragmentManager fragments=getSupportFragmentManager();
  Fragment current=fragments.findFragmentById(R.id.contentFrame);
  if(current!=null&&current.getClass().equals(target.getClass())&&current.getView()!=null&&current.getView().getParent()==contentFrame)return true;
  try{
   androidx.fragment.app.FragmentTransaction transaction=fragments.beginTransaction();
   if(animate)transaction.setCustomAnimations(R.anim.fade_enter,R.anim.fade_exit);
   transaction.replace(R.id.contentFrame,target).commitNow();
   return true;
  }catch(RuntimeException error){
   Log.e(TAG,"Could not render navigation destination "+itemId,error);
   showNavigationError(itemId);
   return false;
  }
 }

 private void showNavigationError(int requestedItem){
  contentFrame.removeAllViews();
  LinearLayout state=new LinearLayout(this);state.setOrientation(LinearLayout.VERTICAL);state.setGravity(Gravity.CENTER);state.setPadding(32,32,32,32);
  TextView message=new TextView(this);message.setText("CivicConnect could not open this screen. Your account is still signed in; try again.");message.setTextColor(getColor(R.color.ink));message.setTextSize(16);message.setGravity(Gravity.CENTER);state.addView(message,new LinearLayout.LayoutParams(-1,-2));
  com.google.android.material.button.MaterialButton retry=new com.google.android.material.button.MaterialButton(this);retry.setText("Retry loading screen");retry.setOnClickListener(v->showSection(requestedItem,false));LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);params.topMargin=(int)(16*getResources().getDisplayMetrics().density);state.addView(retry,params);contentFrame.addView(state,new FrameLayout.LayoutParams(-1,-1));
 }
 private String authorizationError(){
  if(FirebaseApp.getApps(this).isEmpty())return "Firebase is unavailable. Connect to the internet and try signing in again.";
  FirebaseUser user;
  try{user=FirebaseAuth.getInstance().getCurrentUser();}catch(IllegalStateException error){user=null;}
  boolean hasCitizenRole=user!=null&&RoleSession.hasRole(this,user.getUid(),ComplaintWorkflow.CITIZEN);
  if(!PanelAccessPolicy.canOpenCitizenPanel(true,user!=null,hasCitizenRole))
   return user==null?"Connect to the internet and sign in with a Firebase citizen account to continue.":"This panel is for authorized citizen accounts only.";
  return null;
 }
}
