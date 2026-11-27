package com.example.civicconnect.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.ComplaintStats;
import com.example.civicconnect.data.CivicNotification;
import com.example.civicconnect.data.NotificationRepository;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.RoleSession;
import com.example.civicconnect.data.SyncState;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.auth.FirebaseAuth;
import java.util.ArrayList;
import java.util.List;

/** Citizen dashboard; MainActivity authenticates and authorizes the citizen before this fragment opens. */
public class HomeFragment extends Fragment {
    private ComplaintAdapter adapter;
    private TextView total,pending,resolved,empty,greeting,localSyncSummary;
    private TextView unreadNotificationBadge;
    private ListenerRegistration notificationListener;

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
                                                @Nullable ViewGroup container,
                                                @Nullable Bundle state){
        View view=inflater.inflate(R.layout.fragment_home,container,false);
        total=view.findViewById(R.id.totalCount);
        pending=view.findViewById(R.id.pendingCount);
        resolved=view.findViewById(R.id.resolvedCount);
        empty=view.findViewById(R.id.emptyState);
        greeting=view.findViewById(R.id.greeting);
        localSyncSummary=view.findViewById(R.id.localSyncSummary);
        unreadNotificationBadge=view.findViewById(R.id.unreadNotificationBadge);
        personalizeGreeting();
        view.findViewById(R.id.dashboardLoading).setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        adapter=new ComplaintAdapter(new ArrayList<>());
        adapter.setClickListener(complaint->{
            Intent details=new Intent(requireContext(),ComplaintDetailsActivity.class);
            details.putExtra(ComplaintDetailsActivity.EXTRA_COMPLAINT_ID,complaint.id);
            startActivity(details);
        });
        RecyclerView list=view.findViewById(R.id.recentList);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        list.setAdapter(adapter);
        view.findViewById(R.id.reportButton).setOnClickListener(v->openScreen(ReportActivity.class));
        view.findViewById(R.id.notificationBellButton).setOnClickListener(v->openScreen(NotificationsActivity.class));
        view.findViewById(R.id.citizenPredictorButton).setOnClickListener(v->openScreen(CitizenFuturePredictorActivity.class));
        bindQuickReport(view,R.id.quickRoads,"Roads");
        bindQuickReport(view,R.id.quickGarbage,"Garbage");
        bindQuickReport(view,R.id.quickWater,"Water");
        bindQuickReport(view,R.id.quickLights,"Streetlight");
        return view;
    }

    private void bindQuickReport(View root,int id,String category){
        View shortcut=root.findViewById(id);
        if(shortcut!=null)shortcut.setOnClickListener(v->{
            if(!isAdded()||getContext()==null)return;
            Intent intent=new Intent(requireContext(),ReportActivity.class);
            intent.putExtra(ReportActivity.EXTRA_PREFILL_CATEGORY,category);
            startActivity(intent);
        });
    }

    private void personalizeGreeting(){
        if(greeting==null)return;
        String name=null;
        try{
            com.google.firebase.auth.FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
            if(user!=null)name=user.getDisplayName();
        }catch(IllegalStateException ignored){ }
        if(name==null||name.trim().isEmpty()){
            greeting.setText("Good day, neighbor");
            return;
        }
        int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String salutation=hour<12?"Good morning":hour<17?"Good afternoon":"Good evening";
        greeting.setText(salutation+", "+name.trim());
    }

    private void openScreen(Class<?> destination){
        if(!isAdded()||getContext()==null)return;
        try{startActivity(new Intent(requireContext(),destination));}
        catch(RuntimeException error){android.util.Log.e("CivicConnectHome","Could not open "+destination.getSimpleName(),error);android.widget.Toast.makeText(requireContext(),"This CivicConnect screen could not be opened. Please try again.",android.widget.Toast.LENGTH_LONG).show();}
    }

    @Override public void onResume(){
        super.onResume();
        if(getContext()==null||adapter==null||getView()==null)return;
        View root=getView();
        View loading=root.findViewById(R.id.dashboardLoading);
        String uid=uid();
        if(uid==null){
            loading.setVisibility(View.GONE);adapter.set(new ArrayList<>());
            setMetric(total,"—","My reports");setMetric(pending,"—","In progress");setMetric(resolved,"—","Resolved");
            localSyncSummary.setVisibility(View.GONE);
            empty.setText("Your sign-in session is unavailable. Return to sign in and try again.");empty.setVisibility(View.VISIBLE);return;
        }
        loading.setVisibility(View.VISIBLE);
        try{new ComplaintRepository(requireContext()).load(uid,items->{
            if(!isAdded()||getView()==null)return;
            loading.setVisibility(View.GONE);
            List<com.example.civicconnect.data.Complaint> safeItems=items==null?new ArrayList<>():items;
            ComplaintPriorityEngine.sortByPriority(safeItems);
            adapter.set(safeItems.subList(0,Math.min(3,safeItems.size())));
            ComplaintStats stats=ComplaintStats.from(safeItems);
            setMetric(total,String.valueOf(stats.total),"My reports");
            setMetric(pending,String.valueOf(stats.inProgress),"In progress");
            setMetric(resolved,String.valueOf(stats.resolved),"Resolved");
            int awaitingUpload=0,failedUploads=0;
            for(com.example.civicconnect.data.Complaint item:safeItems){
                if(!SyncState.SYNCED.equals(item.syncState))awaitingUpload++;
                if(SyncState.FAILED.equals(item.syncState))failedUploads++;
            }
            if(failedUploads>0)localSyncSummary.setText(failedUploads+" report"+(failedUploads==1?" needs":"s need")+" sync attention. Open My Reports to retry. City operations counts cloud-received reports only.");
            else if(awaitingUpload>0)localSyncSummary.setText(awaitingUpload+" report"+(awaitingUpload==1?" is":"s are")+" saved on this device and awaiting cloud upload. City operations counts cloud-received reports only.");
            else localSyncSummary.setText("All your reports are synced. City operations totals cover reports received in the cloud.");
            localSyncSummary.setVisibility(View.VISIBLE);
            empty.setText("Your reports will appear here. Start by sharing an issue in your neighborhood.");
            empty.setVisibility(safeItems.isEmpty()?View.VISIBLE:View.GONE);
        });}catch(RuntimeException error){
            android.util.Log.e("CivicConnectHome","Could not load citizen dashboard reports",error);
            loading.setVisibility(View.GONE);empty.setText("Reports could not be loaded right now. Check your connection and try again.");empty.setVisibility(View.VISIBLE);
        }
    }

    @Override public void onStart(){
        super.onStart();
        String currentUid=uid();
        if(currentUid==null||!RoleSession.hasRole(requireContext(),currentUid,ComplaintWorkflow.CITIZEN)||getView()==null)return;
        try{
            notificationListener=new NotificationRepository().observe(currentUid,(notifications,error)->{
                if(!isAdded()||unreadNotificationBadge==null)return;
                if(error!=null){android.util.Log.w("CivicConnectHome","Unread notification count unavailable",error);unreadNotificationBadge.setVisibility(View.GONE);return;}
                int count=0;for(CivicNotification notification:notifications)if(!notification.read)count++;
                unreadNotificationBadge.setText(count>9?"9+":String.valueOf(count));
                unreadNotificationBadge.setVisibility(count==0?View.GONE:View.VISIBLE);
            });
        }catch(RuntimeException error){android.util.Log.w("CivicConnectHome","Could not observe notifications",error);}
    }

    @Override public void onStop(){
        if(notificationListener!=null){notificationListener.remove();notificationListener=null;}
        super.onStop();
    }

    private void setMetric(TextView view,String value,String label){
        SpannableStringBuilder text=new SpannableStringBuilder(value+"\n"+label);
        text.setSpan(new AbsoluteSizeSpan(28,true),0,value.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(Typeface.BOLD),0,value.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new AbsoluteSizeSpan(12,true),value.length()+1,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(text);view.setContentDescription(value+" "+label);
    }

    static String uid(){
        try{
            if(FirebaseAuth.getInstance().getCurrentUser()!=null)
                return FirebaseAuth.getInstance().getCurrentUser().getUid();
        }catch(IllegalStateException ignored){ }
        return null;
    }
}
