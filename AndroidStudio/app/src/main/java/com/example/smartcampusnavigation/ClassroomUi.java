package com.example.smartcampusnavigation;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.*;

/** Shared styling for the classroom directory and saved class shortcuts. */
final class ClassroomUi {
    static final int PURPLE=0xff6c4ccf, INK=0xff1b1834, MUTED=0xff706b7d;
    static int dp(AppCompatActivity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    static GradientDrawable bg(AppCompatActivity a,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,radius));return d;}
    static TextView text(AppCompatActivity a,String s,int size,int color,boolean bold){TextView v=new TextView(a);v.setText(AppLanguage.t(a, s));v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);return v;}
    static LinearLayout vertical(AppCompatActivity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static void padding(AppCompatActivity a,View v,int n){int d=dp(a,n);v.setPadding(d,d,d,d);}
    static void safe(AppCompatActivity a,View root,View header){
        final int left=header.getPaddingLeft(),top=header.getPaddingTop(),right=header.getPaddingRight(),bottom=header.getPaddingBottom();
        WindowCompat.setDecorFitsSystemWindows(a.getWindow(),false);a.getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);a.getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(a.getWindow(),a.getWindow().getDecorView());bars.setAppearanceLightStatusBars(false);bars.setAppearanceLightNavigationBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,i)->{Insets s=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());Insets ime=i.getInsets(WindowInsetsCompat.Type.ime());v.setPadding(s.left,0,s.right,Math.max(s.bottom,ime.bottom));header.setPadding(left,top+s.top,right,bottom);return WindowInsetsCompat.CONSUMED;});ViewCompat.requestApplyInsets(root);
    }
    static void fitHomeInsets(AppCompatActivity a){safe(a,a.findViewById(R.id.homeRoot),a.findViewById(R.id.homeHeader));}
    static LinearLayout page(AppCompatActivity a,String title,String subtitle){
        LinearLayout root=vertical(a);root.setBackgroundColor(0xfff7f5fb);a.setContentView(root);
        LinearLayout header=vertical(a);padding(a,header,18);header.setBackgroundResource(R.drawable.header_gradient);root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        TextView back=text(a,"‹  Back",16,0xffffffff,true);back.setPadding(0,dp(a,4),0,dp(a,8));back.setOnClickListener(v->a.finish());back.setFocusable(true);header.addView(back);
        header.addView(text(a,title,27,0xffffffff,true));header.addView(text(a,subtitle,14,0xfff1eaff,false));safe(a,root,header);
        ScrollView scroll=new ScrollView(a);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=vertical(a);padding(a,content,16);scroll.addView(content);return content;
    }
    static LinearLayout card(AppCompatActivity a,LinearLayout parent){LinearLayout c=vertical(a);padding(a,c,16);c.setBackground(bg(a,0xffffffff,18));c.setElevation(dp(a,2));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(a,12);parent.addView(c,p);return c;}
    static Button button(AppCompatActivity a,String label,boolean main){Button b=new Button(a);b.setText(AppLanguage.t(a, label));b.setAllCaps(false);b.setTextColor(main?0xffffffff:PURPLE);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x226c4ccf),bg(a,main?PURPLE:0xffeee8ff,12),null));b.setMinHeight(dp(a,48));b.setMinimumHeight(dp(a,48));return b;}
    static void addButton(AppCompatActivity a,LinearLayout parent,Button b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(a,8);parent.addView(b,p);}
}
