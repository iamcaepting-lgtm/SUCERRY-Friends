package com.sucerry.friends;

import android.graphics.Color;

/** Only native app chrome is themed. SillyTavern CSS remains untouched. */
final class FriendsTheme {
    static final String[] NAMES={"체리","클로버","하트"};
    static int valid(int n){return Math.max(0,Math.min(2,n));}
    static int icon(int theme){return new int[]{R.drawable.heart_cherry,R.drawable.heart_clover,R.drawable.heart_star}[valid(theme)];}
    static int color(int theme,int argb){
        if(theme==0)return argb;
        float[] hsv=new float[3];Color.colorToHSV(argb,hsv);
        if(hsv[1]<.025f)return argb;
        if(hsv[0]>=275||hsv[0]<22){hsv[0]=theme==1?95f:205f; if(theme==1&&hsv[2]<.82f)hsv[2]*=.87f;}
        return Color.HSVToColor(Color.alpha(argb),hsv);
    }
    static int[] colors(int theme,int... colors){for(int i=0;i<colors.length;i++)colors[i]=color(theme,colors[i]);return colors;}
    static int dialog(int theme){return new int[]{R.style.SucerryPaperDialog,R.style.CloverPaperDialog,R.style.StarPaperDialog}[valid(theme)];}
}
