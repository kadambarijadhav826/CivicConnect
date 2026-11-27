package com.example.civicconnect.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.example.civicconnect.R;

/** Compact distribution chart rendered only from received Firestore feedback documents. */
public final class FeedbackDistributionView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] values=new int[6];
    private boolean hasData;
    public FeedbackDistributionView(Context context,AttributeSet attrs){super(context,attrs);}
    public void setDistribution(int[] source){for(int i=1;i<=5;i++)values[i]=source!=null&&source.length>i?source[i]:0;hasData=false;for(int i=1;i<=5;i++)hasData|=values[i]>0;invalidate();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float density=getResources().getDisplayMetrics().density;float left=24*density,right=getWidth()-20*density;
        if(!hasData){paint.setColor(ContextCompat.getColor(getContext(),R.color.command_muted));paint.setTextSize(14*density);canvas.drawText("No ratings for this selection yet",left,32*density,paint);return;}
        int max=1;for(int i=1;i<=5;i++)max=Math.max(max,values[i]);float row=34*density,top=12*density,barStart=left+34*density,barEnd=right-36*density,barWidth=barEnd-barStart;
        for(int stars=5;stars>=1;stars--){float y=top+(5-stars)*row;paint.setColor(ContextCompat.getColor(getContext(),R.color.command_muted));paint.setTextSize(13*density);canvas.drawText(stars+" ★",left,y+14*density,paint);paint.setColor(ContextCompat.getColor(getContext(),R.color.command_line));canvas.drawRoundRect(barStart,y,barEnd,y+12*density,6*density,6*density,paint);if(values[stars]>0){paint.setColor(ContextCompat.getColor(getContext(),R.color.report_sky));float width=barWidth*values[stars]/max;canvas.drawRoundRect(barStart,y,barStart+width,y+12*density,6*density,6*density,paint);}paint.setColor(ContextCompat.getColor(getContext(),R.color.white));paint.setTextSize(12*density);canvas.drawText(String.valueOf(values[stars]),barEnd+8*density,y+11*density,paint);}
    }
}
