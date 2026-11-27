package com.example.civicconnect.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.CivicNotification;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

final class NotificationAdapter extends RecyclerView.Adapter<NotificationAdapter.Holder> {
    interface Click { void onClick(CivicNotification notification); }
    private final List<CivicNotification> items=new ArrayList<>();
    private final Click click;
    NotificationAdapter(Click click){this.click=click;}
    void setItems(List<CivicNotification> values){items.clear();if(values!=null)items.addAll(values);notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type){
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_notification,parent,false));
    }
    @Override public void onBindViewHolder(@NonNull Holder h,int position){
        CivicNotification item=items.get(position);h.title.setText(item.title);h.message.setText(item.message);
        h.date.setText(item.createdAt>0?android.text.format.DateFormat.getMediumDateFormat(h.itemView.getContext()).format(new Date(item.createdAt))+
                " · "+android.text.format.DateFormat.getTimeFormat(h.itemView.getContext()).format(new Date(item.createdAt)):"Date unavailable");
        h.unread.setVisibility(item.read?View.INVISIBLE:View.VISIBLE);
        h.icon.setImageResource("department".equals(item.type)?R.drawable.ic_report_location:R.drawable.ic_nav_reports);
        h.itemView.setOnClickListener(v->click.onClick(item));
    }
    @Override public int getItemCount(){return items.size();}
    static final class Holder extends RecyclerView.ViewHolder{
        final TextView title,message,date;final View unread;final ImageView icon;
        Holder(View item){super(item);title=item.findViewById(R.id.notificationTitle);message=item.findViewById(R.id.notificationMessage);date=item.findViewById(R.id.notificationDate);unread=item.findViewById(R.id.notificationUnreadDot);icon=item.findViewById(R.id.notificationTypeIcon);}
    }
}
