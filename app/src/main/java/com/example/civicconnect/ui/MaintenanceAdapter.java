package com.example.civicconnect.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.MaintenanceTask;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

final class MaintenanceAdapter extends RecyclerView.Adapter<MaintenanceAdapter.Holder> {
    interface Listener { void open(MaintenanceTask task); }
    private final List<MaintenanceTask> items=new ArrayList<>();private final Listener listener;
    MaintenanceAdapter(Listener listener){this.listener=listener;}
    void replace(List<MaintenanceTask> data){items.clear();items.addAll(data);notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type){return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_maintenance,parent,false));}
    @Override public void onBindViewHolder(@NonNull Holder h,int position){MaintenanceTask t=items.get(position);h.category.setText(t.category.toUpperCase(java.util.Locale.ROOT));h.title.setText(t.title);h.area.setText("⌖  "+t.area);h.status.setText(t.status.toUpperCase(java.util.Locale.ROOT));h.status.setBackgroundResource(MaintenanceTask.COMPLETED.equals(t.status)?R.drawable.bg_teal_pill:MaintenanceTask.IN_PROGRESS.equals(t.status)?R.drawable.bg_gold_pill:R.drawable.bg_report_step_active);h.progress.setProgress(MaintenanceTask.COMPLETED.equals(t.status)?3:MaintenanceTask.IN_PROGRESS.equals(t.status)?2:1);h.schedule.setText("Starts  ·  "+date(t.scheduledDate));h.due.setText("Target  ·  "+date(t.expectedCompletionDate));h.department.setText("Department  ·  "+t.department);h.publish.setText(t.published?"PUBLISHED FOR CITIZENS":"DRAFT · ADMIN ONLY");h.publish.setTextColor(h.itemView.getContext().getColor(t.published?R.color.report_sky_dark:R.color.report_muted));h.itemView.setOnClickListener(v->listener.open(t));h.open.setOnClickListener(v->listener.open(t));}
    private String date(long value){return value<=0?"Not scheduled":DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(value));}
    @Override public int getItemCount(){return items.size();}
    static final class Holder extends RecyclerView.ViewHolder {final TextView category,title,area,status,schedule,due,department,publish;final ProgressBar progress;final com.google.android.material.button.MaterialButton open;Holder(View v){super(v);category=v.findViewById(R.id.maintenanceCategory);title=v.findViewById(R.id.maintenanceTitle);area=v.findViewById(R.id.maintenanceArea);status=v.findViewById(R.id.maintenanceStatus);schedule=v.findViewById(R.id.maintenanceSchedule);due=v.findViewById(R.id.maintenanceDue);department=v.findViewById(R.id.maintenanceDepartment);publish=v.findViewById(R.id.maintenancePublishState);progress=v.findViewById(R.id.maintenanceProgress);open=v.findViewById(R.id.maintenanceOpen);}}
}
