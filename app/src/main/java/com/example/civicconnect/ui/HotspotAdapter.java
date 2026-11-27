package com.example.civicconnect.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.CivicHotspot;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

final class HotspotAdapter extends RecyclerView.Adapter<HotspotAdapter.Holder> {
    interface Actions { void onEvidence(CivicHotspot hotspot); void onPublish(CivicHotspot hotspot); void onTask(CivicHotspot hotspot); void onViewEvidence(CivicHotspot hotspot); }
    private final List<CivicHotspot> all;
    private final List<CivicHotspot> visible=new ArrayList<>();
    private final boolean admin;
    private final Actions actions;
    HotspotAdapter(List<CivicHotspot> data,boolean admin,Actions actions){this.all=data;this.admin=admin;this.actions=actions;visible.addAll(data);}
    void setVisible(List<CivicHotspot> items){visible.clear();visible.addAll(items);notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type){return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_hotspot,parent,false));}
    @Override public void onBindViewHolder(@NonNull Holder h,int position){CivicHotspot item=visible.get(position);h.title.setText(item.category+"  ·  "+item.riskLevel+" risk");h.title.setBackgroundResource("HIGH".equals(item.riskLevel)?R.drawable.bg_purple_pill:"MEDIUM".equals(item.riskLevel)?R.drawable.bg_gold_pill:R.drawable.bg_teal_pill);h.title.setPadding(dp(h.itemView,10),dp(h.itemView,6),dp(h.itemView,10),dp(h.itemView,6));h.area.setText(item.areaLabel);h.stats.setText(item.complaintCount+" stored reports · "+item.distinctMonths+" months · "+item.recent30DayCount+" in last 30 days");h.method.setText("Rule-based recurring signal · not machine-learning output");
        h.primary.setText(admin?(item.published?"Unpublish":"Publish to citizens"):"Submit evidence");h.secondary.setVisibility(admin?View.VISIBLE:View.GONE);h.primary.setOnClickListener(v->{if(admin)actions.onPublish(item);else actions.onEvidence(item);});
        if(admin){h.secondary.setText("Create maintenance task");h.secondary.setOnClickListener(v->actions.onTask(item));h.evidence.setVisibility(View.VISIBLE);h.evidence.setOnClickListener(v->actions.onViewEvidence(item));}else{h.evidence.setVisibility(View.GONE);}
    }
    @Override public int getItemCount(){return visible.size();}
    private static int dp(View view,int value){return (int)(value*view.getResources().getDisplayMetrics().density+0.5f);}
    static final class Holder extends RecyclerView.ViewHolder {final TextView title,area,stats,method;final MaterialButton primary,secondary,evidence;Holder(View v){super(v);title=v.findViewById(R.id.hotspotTitle);area=v.findViewById(R.id.hotspotArea);stats=v.findViewById(R.id.hotspotStats);method=v.findViewById(R.id.hotspotMethod);primary=v.findViewById(R.id.hotspotPrimary);secondary=v.findViewById(R.id.hotspotSecondary);evidence=v.findViewById(R.id.hotspotEvidence);}}
}
