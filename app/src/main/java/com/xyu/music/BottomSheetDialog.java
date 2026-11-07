package com.xyu.music;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** App-owned dialogs share a bottom sheet, while preserving each caller's callbacks. */
final class BottomSheetDialog extends Dialog {
    private final Map<Integer,Button> buttons=new HashMap<>();
    private final int[] colors;
    private final int WHITE,MUTED;
    private int dp(int value){return Math.round(value*getContext().getResources().getDisplayMetrics().density);}
    private TextView text(CharSequence value,int size,int color){TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setGravity(Gravity.CENTER_VERTICAL);return view;}
    private LinearLayout column(){LinearLayout view=new LinearLayout(getContext());view.setOrientation(LinearLayout.VERTICAL);return view;}
    private BottomSheetDialog(Builder builder){
        super(builder.context);requestWindowFeature(Window.FEATURE_NO_TITLE);colors=MainActivity.themeColors(builder.context);WHITE=MainActivity.primaryText(builder.context);MUTED=MainActivity.secondaryText(builder.context);
        LinearLayout root=new LinearLayout(getContext()){
            @Override protected void onMeasure(int width,int height){int cap=(int)(getResources().getDisplayMetrics().heightPixels*.75f);if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)cap=Math.min(cap,MeasureSpec.getSize(height));super.onMeasure(width,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));}
        };
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(12),dp(12),dp(12));CardStyle.applyBalanced(root,colors[0],colors[3],colors[1],24);
        LinearLayout header=new LinearLayout(getContext());header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),0,0,dp(8));
        TextView title=text(builder.title,20,WHITE);title.setTypeface(null,Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("×",26,WHITE);close.setGravity(Gravity.CENTER);close.setContentDescription(I18n.t("关闭"));close.setOnClickListener(v->cancel());header.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(header);
        LinearLayout content=column();
        if(builder.message!=null){TextView message=text(builder.message,14,MUTED);message.setPadding(dp(8),dp(6),dp(8),dp(16));content.addView(message);}
        if(builder.custom!=null){
            if(builder.custom instanceof EditText){EditText input=(EditText)builder.custom;input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setBackgroundTintList(ColorStateList.valueOf(colors[1]));input.setPadding(dp(12),dp(10),dp(12),dp(10));input.setMinHeight(dp(52));}
            LinearLayout.LayoutParams customParams=new LinearLayout.LayoutParams(-1,-2);customParams.setMargins(dp(8),dp(4),dp(8),dp(12));content.addView(builder.custom,customParams);
        }
        if(builder.items!=null){
            ArrayList<RadioButton> radios=new ArrayList<>();
            for(int i=0;i<builder.items.length;i++){
                final int index=i;TextView item;
                if(builder.checked!=null){CheckBox check=new CheckBox(getContext());check.setButtonTintList(tints());check.setChecked(builder.checked[i]);check.setOnCheckedChangeListener((v,on)->{builder.checked[index]=on;if(builder.multi!=null)builder.multi.onClick(this,index,on);});item=check;}
                else if(builder.single){RadioButton radio=new RadioButton(getContext());radio.setButtonTintList(tints());radio.setChecked(i==builder.selected);radios.add(radio);radio.setOnClickListener(v->{for(int j=0;j<radios.size();j++)radios.get(j).setChecked(j==index);if(builder.itemClick!=null)builder.itemClick.onClick(this,index);});item=radio;}
                else{item=text(builder.items[i],15,WHITE);item.setOnClickListener(v->{dismiss();if(builder.itemClick!=null)builder.itemClick.onClick(this,index);});}
                if(builder.itemIcons!=null&&i<builder.itemIcons.length){
                    android.graphics.drawable.Drawable glyph=getContext().getDrawable(builder.itemIcons[i]).mutate();
                    glyph.setTint(MUTED);glyph.setBounds(0,0,dp(22),dp(22));
                    item.setCompoundDrawablesRelative(glyph,null,null,null);item.setCompoundDrawablePadding(dp(16));
                }
                item.setText(builder.items[i]);item.setTextSize(15);item.setTextColor(WHITE);item.setMinHeight(dp(52));item.setPadding(dp(12),dp(10),dp(12),dp(10));item.setGravity(Gravity.CENTER_VERTICAL);item.setBackground(ripple());content.addView(item,new LinearLayout.LayoutParams(-1,-2));
            }
        }
        ScrollView scroll=new ScrollView(getContext());scroll.setVerticalScrollBarEnabled(false);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        if(builder.items!=null&&builder.context instanceof MainActivity)
            ((MainActivity)builder.context).restoreDialogScroll(scroll,"choices:"+builder.title+":"+java.util.Arrays.toString(builder.items),0);
        if(!builder.buttonLabels.isEmpty()){
            LinearLayout footer=new LinearLayout(getContext());footer.setGravity(Gravity.CENTER_VERTICAL);footer.setPadding(0,dp(12),0,0);
            for(int which:new int[]{DialogInterface.BUTTON_NEUTRAL,DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_POSITIVE}){
                if(!builder.buttonLabels.containsKey(which))continue;
                Button button=new Button(getContext());button.setAllCaps(false);button.setText(builder.buttonLabels.get(which));button.setTextSize(14);button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(dp(8),dp(8),dp(8),dp(8));
                boolean destructive=which==DialogInterface.BUTTON_POSITIVE&&I18n.t("删除").contentEquals(builder.buttonLabels.get(which));button.setTextColor(destructive?(MainActivity.lightTheme(getContext())?0xFFB42335:0xFFFF969B):which==DialogInterface.BUTTON_POSITIVE?colors[1]:WHITE);button.setBackground(ripple());button.setMinHeight(dp(48));
                button.setOnClickListener(v->{DialogInterface.OnClickListener action=builder.buttonActions.get(which);if(action!=null)action.onClick(this,which);dismiss();});buttons.put(which,button);footer.addView(button,new LinearLayout.LayoutParams(0,-2,1));
            }
            root.addView(footer);
        }
        setContentView(root);setCanceledOnTouchOutside(true);
    }
    private ColorStateList tints(){return new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{colors[1],MUTED});}
    private RippleDrawable ripple(){GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(dp(12));return new RippleDrawable(ColorStateList.valueOf((colors[1]&0x00FFFFFF)|0x22000000),null,mask);}
    Button getButton(int which){return buttons.get(which);}
    static void configureWindow(Dialog dialog){
        Window window=dialog.getWindow();if(window==null)return;
        float density=dialog.getContext().getResources().getDisplayMetrics().density;
        window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.55f;params.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;params.y=Math.round(12*density);window.setAttributes(params);
    }
    static void sizeWindow(Dialog dialog){Window window=dialog.getWindow();if(window==null)return;android.util.DisplayMetrics metrics=dialog.getContext().getResources().getDisplayMetrics();window.setLayout(Math.min(metrics.widthPixels-Math.round(24*metrics.density),Math.round(520*metrics.density)),WindowManager.LayoutParams.WRAP_CONTENT);}
    @Override public void show(){configureWindow(this);super.show();sizeWindow(this);}
    static final class Builder {
        final Context context;CharSequence title="",message;View custom;CharSequence[] items;boolean[] checked;boolean single;int selected=-1;
        int[] itemIcons;
        DialogInterface.OnClickListener itemClick;DialogInterface.OnMultiChoiceClickListener multi;
        final Map<Integer,CharSequence> buttonLabels=new HashMap<>();final Map<Integer,DialogInterface.OnClickListener> buttonActions=new HashMap<>();
        Builder(Context context){this.context=context;}
        Builder setTitle(CharSequence value){title=value;return this;}
        Builder setMessage(CharSequence value){message=value;return this;}
        Builder setView(View value){custom=value;return this;}
        Builder setItems(CharSequence[] values,DialogInterface.OnClickListener callback){items=values;itemClick=callback;return this;}
        Builder setItemIcons(int[] icons){itemIcons=icons;return this;}
        Builder setSingleChoiceItems(CharSequence[] values,int index,DialogInterface.OnClickListener callback){items=values;selected=index;single=true;itemClick=callback;return this;}
        Builder setMultiChoiceItems(CharSequence[] values,boolean[] states,DialogInterface.OnMultiChoiceClickListener callback){items=values;checked=states;multi=callback;return this;}
        private Builder button(int which,CharSequence label,DialogInterface.OnClickListener callback){buttonLabels.put(which,label);buttonActions.put(which,callback);return this;}
        Builder setPositiveButton(CharSequence label,DialogInterface.OnClickListener callback){return button(DialogInterface.BUTTON_POSITIVE,label,callback);}
        Builder setNegativeButton(CharSequence label,DialogInterface.OnClickListener callback){return button(DialogInterface.BUTTON_NEGATIVE,label,callback);}
        Builder setNeutralButton(CharSequence label,DialogInterface.OnClickListener callback){return button(DialogInterface.BUTTON_NEUTRAL,label,callback);}
        BottomSheetDialog create(){return new BottomSheetDialog(this);}
        BottomSheetDialog show(){BottomSheetDialog dialog=create();dialog.show();return dialog;}
    }
}
