package com.sucerry.friends;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Keep the original poster for the border, lettering and static fallback. */
final class JumpPoster extends FrameLayout {
    private final ImageView poster, kitten;
    private boolean requested, visible, waiting;
    private int generation;

    JumpPoster(Context context) {
        super(context);
        poster = new ImageView(context);
        poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        poster.setImageResource(R.drawable.loading_art);
        addView(poster, new LayoutParams(-1,-1));
        kitten = new ImageView(context);
        kitten.setScaleType(ImageView.ScaleType.FIT_XY);
        kitten.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        kitten.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view, Outline out){
                out.setRoundRect(0,0,view.getWidth(),view.getHeight(),view.getWidth()*.14f);
            }
        });
        kitten.setClipToOutline(true);
        addView(kitten, new LayoutParams(-1,-1));
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        // Map the illustration area from the 844 x 1500 original through FIT_CENTER.
        int w=r-l,h=b-t;
        float s=Math.min(w/844f,h/1500f);
        int size=Math.round(548*s);
        int x=(w-size)/2,y=Math.round(h*.5f+59*s-size*.5f);
        kitten.layout(x,y,x+size,y+size);
        kitten.invalidateOutline();
    }

    void play(boolean value){ requested=value; sync(); }
    @Override public void onVisibilityAggregated(boolean shown){
        super.onVisibilityAggregated(shown);
        visible=shown;
        sync();
    }
    @Override protected void onDetachedFromWindow(){
        visible=false; sync(); super.onDetachedFromWindow();
    }
    private boolean eligible(){
        return requested && visible && Build.VERSION.SDK_INT>=28 && ValueAnimator.areAnimatorsEnabled();
    }
    private void sync(){
        if(kitten==null)return;
        if(!eligible()){
            generation++;
            waiting=false;
            Drawable current=kitten.getDrawable();
            if(current instanceof Animatable)((Animatable)current).stop();
            if(current!=null)kitten.setImageDrawable(null);
            return;
        }
        if(waiting||kitten.getDrawable()!=null)return;
        waiting=true;
        int token=++generation;
        android.content.res.Resources resources=getResources();
        Handler main=new Handler(Looper.getMainLooper());
        AsyncTask.THREAD_POOL_EXECUTOR.execute(()->{
            Drawable animation=Decoder.read(resources);
            main.post(()->{
                if(token!=generation)return;
                waiting=false;
                if(!eligible()||!(animation instanceof Animatable))return;
                kitten.setImageDrawable(animation);
                ((Animatable)animation).start();
            });
        });
    }
    @android.annotation.TargetApi(28)
    private static final class Decoder {
        static Drawable read(android.content.res.Resources resources){
            try{
                Drawable d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources,R.raw.sucerry_jump));
                if(d instanceof AnimatedImageDrawable){
                    ((AnimatedImageDrawable)d).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                    return d;
                }
            }catch(java.io.IOException|RuntimeException ignored){}
            return null;
        }
    }
}
