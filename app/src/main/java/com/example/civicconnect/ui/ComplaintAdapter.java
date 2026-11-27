package com.example.civicconnect.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.SyncState;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.example.civicconnect.data.ComplaintEscalationPolicy;
import com.google.android.material.button.MaterialButton;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

public class ComplaintAdapter extends RecyclerView.Adapter<ComplaintAdapter.Holder> {
    private List<Complaint> items;
    private Consumer<Complaint> clickListener,retryListener,manageListener;
    private boolean adminMode;
    private int highSlaHours=24,mediumSlaHours=48,lowSlaHours=72,approachingHours=6;
    ComplaintAdapter(List<Complaint> initial){items=initial;}
    void set(List<Complaint> next){items=new ArrayList<>(next);notifyDataSetChanged();}
    void setClickListener(Consumer<Complaint> listener){clickListener=listener;}
    void setRetryListener(Consumer<Complaint> listener){retryListener=listener;}
    void setManageListener(Consumer<Complaint> listener){manageListener=listener;}
    void setAdminMode(boolean enabled){adminMode=enabled;}
    void setEscalationPolicy(int high,int medium,int low,int approaching){highSlaHours=high;mediumSlaHours=medium;lowSlaHours=low;approachingHours=approaching;notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type){
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_complaint,parent,false));
    }
    @Override public void onBindViewHolder(@NonNull Holder holder,int position){
        Complaint c=items.get(position);
        holder.title.setText(c.title);
        holder.description.setText(c.description==null||c.description.trim().isEmpty()?"No description provided":c.description.trim());
        String location=c.address==null?"":c.address.trim();
        if(location.isEmpty()&&(c.latitude!=0||c.longitude!=0))location=String.format(java.util.Locale.ROOT,"%.5f, %.5f",c.latitude,c.longitude);
        holder.location.setText(location.isEmpty()?"Location not provided":"Location  ·  "+location);
        holder.category.setText(c.category.toUpperCase(java.util.Locale.ROOT));
        String priority=ComplaintPriorityEngine.HIGH.equals(c.priority)||ComplaintPriorityEngine.MEDIUM.equals(c.priority)||ComplaintPriorityEngine.LOW.equals(c.priority)
                ?c.priority:ComplaintPriorityEngine.assess(c).priority;
        holder.priority.setText(priority+" PRIORITY");
        holder.priority.setBackgroundResource(ComplaintPriorityEngine.HIGH.equals(priority)?R.drawable.bg_gold_pill:
                ComplaintPriorityEngine.MEDIUM.equals(priority)?R.drawable.bg_report_step_active:R.drawable.bg_report_card);
        holder.priority.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),adminMode?R.color.report_navy:R.color.report_navy));
        if(adminMode){
            long deadline=c.resolutionDeadlineAt>0?c.resolutionDeadlineAt:ComplaintEscalationPolicy.deadline(c.createdAt,priority,highSlaHours,mediumSlaHours,lowSlaHours);
            String escalation=ComplaintEscalationPolicy.state(c.status,priority,c.escalationStatus,deadline,System.currentTimeMillis(),approachingHours);
            holder.escalation.setVisibility(View.VISIBLE);
            holder.escalation.setText((c.escalationLevel>0?"LEVEL "+c.escalationLevel+" · ":"")+escalation.toUpperCase(java.util.Locale.ROOT)+" · "+ComplaintEscalationPolicy.remaining(deadline,escalation,System.currentTimeMillis()));
            holder.escalation.setBackgroundResource(ComplaintEscalationPolicy.OVERDUE.equals(escalation)||ComplaintEscalationPolicy.ESCALATED.equals(escalation)?R.drawable.bg_purple_pill:ComplaintEscalationPolicy.APPROACHING.equals(escalation)?R.drawable.bg_gold_pill:R.drawable.bg_report_card);
        }else holder.escalation.setVisibility(View.GONE);
        holder.status.setText(com.example.civicconnect.data.ComplaintWorkflow.displayStatus(c.status).toUpperCase(java.util.Locale.ROOT));
        holder.status.setBackgroundResource(com.example.civicconnect.data.ComplaintWorkflow.RESOLVED.equals(c.status)?R.drawable.bg_teal_pill:com.example.civicconnect.data.ComplaintWorkflow.REJECTED.equals(c.status)?R.drawable.bg_purple_pill:R.drawable.bg_gold_pill);
        holder.meta.setText("Reported  ·  "+DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(c.createdAt)));
        // Admin rows are constructed from a Firestore server query. Do not label that
        // query as an outbox sync transition: upload state belongs to the citizen device.
        holder.syncStatus.setText(adminMode?"Cloud record · received":syncLabel(c.syncState,c.syncError));
        if(holder.itemView instanceof com.google.android.material.card.MaterialCardView){
            com.google.android.material.card.MaterialCardView card=(com.google.android.material.card.MaterialCardView)holder.itemView;
            if(adminMode){card.setCardBackgroundColor(ContextCompat.getColor(card.getContext(),R.color.command_surface));card.setStrokeColor(ContextCompat.getColor(card.getContext(),R.color.command_line));holder.title.setTextColor(ContextCompat.getColor(card.getContext(),R.color.white));holder.description.setTextColor(ContextCompat.getColor(card.getContext(),R.color.command_muted));holder.location.setTextColor(ContextCompat.getColor(card.getContext(),R.color.command_muted));holder.meta.setTextColor(ContextCompat.getColor(card.getContext(),R.color.command_muted));holder.category.setTextColor(ContextCompat.getColor(card.getContext(),R.color.champagne_gold));holder.status.setTextColor(ContextCompat.getColor(card.getContext(),R.color.ink));holder.syncStatus.setTextColor(ContextCompat.getColor(card.getContext(),R.color.command_muted));}
            else{card.setCardBackgroundColor(ContextCompat.getColor(card.getContext(),R.color.surface));card.setStrokeColor(ContextCompat.getColor(card.getContext(),R.color.line));holder.title.setTextColor(ContextCompat.getColor(card.getContext(),R.color.ink));holder.description.setTextColor(ContextCompat.getColor(card.getContext(),R.color.muted));holder.location.setTextColor(ContextCompat.getColor(card.getContext(),R.color.muted));holder.meta.setTextColor(ContextCompat.getColor(card.getContext(),R.color.muted));holder.category.setTextColor(ContextCompat.getColor(card.getContext(),R.color.emerald));holder.syncStatus.setTextColor(ContextCompat.getColor(card.getContext(),R.color.emerald));}
        }
        boolean retryable=SyncState.PENDING.equals(c.syncState)||(SyncState.FAILED.equals(c.syncState)&&c.syncRetryable);
        holder.retry.setVisibility(retryable&&retryListener!=null?View.VISIBLE:View.GONE);
        holder.retry.setOnClickListener(v->{if(retryListener!=null)retryListener.accept(c);});
        holder.manage.setVisibility(adminMode&&manageListener!=null?View.VISIBLE:View.GONE);
        holder.manage.setOnClickListener(v->{if(manageListener!=null)manageListener.accept(c);});
        boolean feedbackAvailable=!adminMode&&com.example.civicconnect.data.ComplaintWorkflow.RESOLVED.equals(c.status)&&clickListener!=null;
        holder.feedback.setVisibility(feedbackAvailable?View.VISIBLE:View.GONE);
        holder.feedback.setOnClickListener(v->{if(clickListener!=null)clickListener.accept(c);});
        holder.itemView.setOnClickListener(v->{if(clickListener!=null)clickListener.accept(c);});
    }
    private String syncLabel(String state,String error){
        if(SyncState.SYNCED.equals(state))return "Sync: Synced";
        if(SyncState.UPLOADING.equals(state))return "Sync: Uploading";
        if(SyncState.FAILED.equals(state))return error==null||error.isEmpty()?"Sync: Failed":"Sync: Failed · "+error;
        return error==null||error.isEmpty()?"Sync: Waiting to upload":"Sync: Waiting to upload · "+error;
    }
    @Override public int getItemCount(){return items.size();}
    static class Holder extends RecyclerView.ViewHolder{
        TextView title,description,location,meta,syncStatus,category,status,priority,escalation;MaterialButton retry,manage,feedback;
        Holder(View view){super(view);title=view.findViewById(R.id.title);description=view.findViewById(R.id.complaintDescription);location=view.findViewById(R.id.complaintLocation);meta=view.findViewById(R.id.meta);syncStatus=view.findViewById(R.id.syncStatus);category=view.findViewById(R.id.categoryBadge);status=view.findViewById(R.id.statusBadge);priority=view.findViewById(R.id.priorityBadge);escalation=view.findViewById(R.id.escalationBadge);retry=view.findViewById(R.id.retrySync);manage=view.findViewById(R.id.manageComplaint);feedback=view.findViewById(R.id.rateComplaint);}
    }
}
