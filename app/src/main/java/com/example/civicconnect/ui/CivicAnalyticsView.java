package com.example.civicconnect.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintAnalytics;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Canvas chart backed only by the complaint rows loaded from Firestore. */
public final class CivicAnalyticsView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String,Integer> counts=new HashMap<>();
    private int total;
    public CivicAnalyticsView(Context context,@Nullable AttributeSet attrs){super(context,attrs);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}

    public void setComplaints(List<Complaint> complaints){
        counts.clear();counts.put("Roads",0);counts.put("Water",0);counts.put("Streetlights",0);counts.put("Garbage & sanitation",0);counts.put("Other",0);total=complaints==null?0:complaints.size();
        if(complaints!=null)for(Complaint complaint:complaints){String category=analyticsCategory(complaint.category);Integer count=counts.get(category);counts.put(category,(count==null?0:count)+1);}
        List<Map.Entry<String,Integer>> sorted=new ArrayList<>(counts.entrySet());sorted.sort((a,b)->Integer.compare(b.getValue(),a.getValue()));
        StringBuilder description=new StringBuilder("Complaint category counts from ").append(total).append(" live reports.");
        for(int i=0;i<Math.min(4,sorted.size());i++)description.append(' ').append(sorted.get(i).getKey()).append(' ').append(sorted.get(i).getValue()).append('.');
        if(total==0)description.append(" No report data is available.");
        setContentDescription(description.toString());invalidate();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float density=getResources().getDisplayMetrics().density;float w=getWidth(),h=getHeight();float pad=16*density;
        paint.setColor(ContextCompat.getColor(getContext(),R.color.command_surface));paint.setStyle(Paint.Style.FILL);canvas.drawRoundRect(new RectF(0,0,w,h),20*density,20*density,paint);
        paint.setColor(ContextCompat.getColor(getContext(),R.color.command_line));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(density);canvas.drawRoundRect(new RectF(.5f,.5f,w-.5f,h-.5f),20*density,20*density,paint);paint.setStyle(Paint.Style.FILL);
        List<Map.Entry<String,Integer>> sorted=new ArrayList<>(counts.entrySet());sorted.sort((a,b)->Integer.compare(b.getValue(),a.getValue()));
        if(total==0){text(canvas,"No complaints in this date range",pad,h*.55f,14*density,0xFFC8D6E4);return;}
        int rows=sorted.size();float rowHeight=(h-2*pad)/rows;int max=Math.max(1,sorted.get(0).getValue());
        int[] colors={0xFF83CFF4,0xFF4387B0,0xFFD993B5,0xFFDDF2FC,0xFFB7DFF3};
        for(int i=0;i<rows;i++){
            Map.Entry<String,Integer> item=sorted.get(i);float top=pad+i*rowHeight;float cy=top+rowHeight*.48f;
            text(canvas,item.getKey(),pad,cy,13*density,0xFFF5F1E8);
            String value=String.valueOf(item.getValue());float right=w-pad;
            paint.setTextSize(14*density);paint.setTypeface(android.graphics.Typeface.DEFAULT);paint.setColor(0xFFC8D6E4);canvas.drawText(value,right-paint.measureText(value),cy,paint);
            float barLeft=pad,barRight=right-34*density,barTop=cy+7*density,barHeight=7*density;
            paint.setColor(0xFF49443E);canvas.drawRoundRect(new RectF(barLeft,barTop,barRight,barTop+barHeight),barHeight,barHeight,paint);
            float fill=Math.max(4*density,(barRight-barLeft)*item.getValue()/(float)max);paint.setColor(colors[i%colors.length]);canvas.drawRoundRect(new RectF(barLeft,barTop,barLeft+fill,barTop+barHeight),barHeight,barHeight,paint);
        }
    }
    private void text(Canvas canvas,String value,float x,float y,float size,int color){paint.setColor(color);paint.setTextSize(size);paint.setTypeface(android.graphics.Typeface.DEFAULT);canvas.drawText(value,x,y,paint);}

    static String analyticsCategory(String category){return ComplaintAnalytics.categoryLabel(category);}
}
