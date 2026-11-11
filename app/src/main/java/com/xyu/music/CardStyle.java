package com.xyu.music;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.View;

/** Shared surfaces: flat moulded panels with a hairline edge instead of shadows. */
final class CardStyle {
    static int mix(int a,int b,float amount){return Color.rgb(Math.round(Color.red(a)*(1-amount)+Color.red(b)*amount),Math.round(Color.green(a)*(1-amount)+Color.green(b)*amount),Math.round(Color.blue(a)*(1-amount)+Color.blue(b)*amount));}
    static boolean light(int color){return Color.red(color)>200&&Color.green(color)>200&&Color.blue(color)>200;}
    static GradientDrawable background(int base,float radius){GradientDrawable flat=new GradientDrawable();flat.setColor(base);flat.setCornerRadius(radius);return flat;}
    static void apply(View view,int base,int accent,int radius){
        decorate(view,base,accent,radius,light(base)?mix(base,Color.BLACK,.11f):mix(base,Color.WHITE,.14f));
    }
    static void applyBalanced(View view,int page,int panel,int accent,int radius){
        int base=mix(page,panel,.58f);
        decorate(view,base,accent,radius,light(page)?mix(base,Color.BLACK,.08f):mix(base,Color.WHITE,.08f));
    }
    private static void decorate(View view,int base,int accent,int radius,int edge){
        float density=view.getResources().getDisplayMetrics().density;
        GradientDrawable surface=background(base,Math.min(radius,6)*density);surface.setStroke(Math.max(1,Math.round(density)),edge);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf((accent&0x00FFFFFF)|0x22000000),surface,null));
        view.setClipToOutline(true);view.setElevation(0);view.setStateListAnimator(null);
    }
}
