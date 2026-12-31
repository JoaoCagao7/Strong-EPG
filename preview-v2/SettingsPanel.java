package net.streamnova.tv;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Shared TV rows and focused choices. Screen and profile navigation stay with the host. */
final class SettingsPanel extends TvDesign {
    final MainActivity host;
    final LinearLayout page,options,menu;
    final TextView[] links=new TextView[13];
    static final String[] labels={"Categories","Guide & refresh","App & updates","Profiles & TV sync","Movies & series","Help","Appearance","Live TV","Audio & subtitles","Multiview","Storage & cache","Diagnostics","Performance"};
    SettingsPanel(MainActivity a,int tab,IntConsumer select){
        super(a);host=a;page=column();page.setPadding(dp(22),dp(7),dp(24),dp(16));
        LinearLayout brand=new LinearLayout(a);brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(0,0,dp(100),0);brand.addView(wordmark(16),new LinearLayout.LayoutParams(0,-1,1));
        a.profileBadge(brand);page.addView(brand,-1,dp(37));
        page.addView(label("Settings",34,WHITE,true),-1,dp(58));
        LinearLayout body=new LinearLayout(a);page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        ScrollView side=new ScrollView(a);side.setVerticalScrollBarEnabled(false);
        side.setBackground(Glass.surface(a,0x902c282f,0x80110e14,0x38ffffff,23));
        menu=column();menu.setPadding(dp(9),dp(5),dp(9),dp(12));side.addView(menu);body.addView(side,dp(230),-1);
        body.addView(new Space(a),dp(16),-1);
        ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(Glass.surface(a,0x85343038,0xa4101016,0x38ffffff,23));
        options=column();options.setPadding(dp(20),dp(14),dp(20),dp(18));scroll.addView(options);
        body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        for(int k:new int[]{3,6,0,1,7,4,8,9,12,10,2,11,5}){
            String group=k==3?"PERSONAL":k==0?"LIBRARY":k==7?"PLAYBACK":k==12?"THIS TV":"";
            if(!group.isEmpty()){
                TextView head=label(group,11,0xffd4bfc7,true);head.setLetterSpacing(.13f);head.setPadding(dp(14),dp(5),0,0);
                menu.addView(head,-1,dp(32));
            }
            TextView link=links[k]=action(labels[k],()->select.accept(k));
            link.setGravity(Gravity.CENTER_VERTICAL);link.setSingleLine();link.setPadding(dp(14),0,dp(8),0);
            android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_focused},Glass.surface(a,WHITE,0xffe5e5eb,WHITE,14));
            bg.addState(new int[]{},k==tab?Glass.surface(a,0xffc31a3b,0xff800a22,Glass.RED,14):new android.graphics.drawable.ColorDrawable(0));
            link.setBackground(bg);
            link.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{INK,k==tab?WHITE:MIST}));
            menu.addView(link,-1,dp(39));
        }
        options.addView(label(labels[tab],25,WHITE,true),-1,dp(40));
    }
    void account(HouseMenu house){
        try{
            TvHouse tv=house.home;String current=tv.selected();
            LinearLayout card=new LinearLayout(host);card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Glass.surface(host,0xb14e212e,0xad1b171f,0x47ffb5c3,17));
            card.setPadding(dp(14),0,dp(14),0);
            ImageView face=new ImageView(host);face.setImageDrawable(new Avatar(host,tv.avatars().optInt(current,0),58));
            card.addView(face,dp(58),dp(58));
            LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(dp(14),0,0,0);
            TextView name=label(tv.profiles().getString(current),21,WHITE,true);name.setSingleLine();
            copy.addView(name);int count=tv.profiles().length();
            copy.addView(label((tv.mirror()?"Secondary TV":tv.role().equals("primary")?"Primary TV":"Single TV")+"    •    "+count+(count==1?" profile":" profiles"),14,MIST,false));
            card.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(72));lp.bottomMargin=dp(6);options.addView(card,lp);
            add("Switch profile",()->house.picker(house::dismiss));
            if(!tv.mirror()){
                add("Edit my profile",()->house.edit(current,false,false,house::dismiss));
                if(count<TvHouse.MAX)add("Add profile",()->house.edit(null,false,false,house::dismiss));
            }
            add("Manage TV sync",house::show);
        }catch(Exception unavailable){add("Profiles and TV sync",house::show);}
    }
    private void add(String s,Runnable run){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(40));lp.bottomMargin=dp(4);
        options.addView(action(s,run),lp);
    }
    boolean back(){
        if(!options.hasFocus())return false;
        for(TextView link:links)if(link.isSelected())return link.requestFocus();
        return false;
    }
    static void choose(Activity a,String title,String[] names,int checked,IntConsumer pick){
        TvDesign ui=new TvDesign(a);
        Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout pane=ui.column();pane.setPadding(ui.dp(19),ui.dp(12),ui.dp(19),ui.dp(18));
        pane.setBackground(Glass.surface(a,0xff30272f,0xff100e14,0x66ffffff,22));
        pane.addView(ui.label(title,23,WHITE,true),-1,ui.dp(54));
        View initial=null;
        for(int n=0;n<names.length;n++){
            int value=n;
            TextView b=ui.action(names[n],()->{dialog.dismiss();pick.accept(value);});
            b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(ui.dp(16),0,ui.dp(12),0);
            if(n==0)initial=b;
            if(n==checked){b.setText("✓    "+names[n]);initial=b;}
            Glass.pill(b,n==checked);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,ui.dp(43));p.topMargin=ui.dp(5);pane.addView(b,p);
        }
        ScrollView frame=new ScrollView(a);frame.addView(pane);
        dialog.setContentView(frame);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();dialog.getWindow().setLayout(ui.dp(415),-2);
        if(initial!=null){initial.setFocusableInTouchMode(true);initial.requestFocus();}
        Glass.entrance(pane);
    }
}
