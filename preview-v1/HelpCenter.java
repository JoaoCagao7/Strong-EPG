package net.streamnova.tv;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Offline Help. Build codes, not launch dates, identify releases across skipped updates. */
final class HelpCenter extends TvDesign {
    private final MainActivity owner;
    private final SharedPreferences read;
    private final IntConsumer settings;
    HelpCenter(MainActivity owner,IntConsumer settings){
        super(owner);this.owner=owner;this.settings=settings;
        read=owner.getSharedPreferences("release_history",0);
    }
    static void announce(MainActivity owner){
        if(owner.isFinishing()||owner.isDestroyed())return;
        SharedPreferences p=owner.getSharedPreferences("release_history",0);
        int code=BuildConfig.VERSION_CODE;
        if(p.getInt("notice",0)>=code||p.getBoolean("read/"+code,false))return;
        p.edit().putInt("notice",code).apply();
        Toast.makeText(owner,"StreamNova "+BuildConfig.VERSION_NAME+"   •   See What’s New in Settings > Help",Toast.LENGTH_LONG).show();
    }
    private boolean unread(String[] item){return !read.getBoolean("read/"+item[0],false);}
    private int count(){
        int n=0;
        for(String[] item:ReleaseNotes.ALL)if(unread(item))n++;
        return n;
    }
    private void badge(TextView button){
        int n=count();
        button.setText("What’s New"+(n==0?"":"   •   "+n+" unread"));
        button.setTextColor(n==0?WHITE:ICE);
    }
    private void add(LinearLayout box,View v,int height){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));
        lp.bottomMargin=dp(6);box.addView(v,lp);
    }
    void historyButton(LinearLayout options){
        TextView button=action("",()->{});
        badge(button);
        button.setOnClickListener(v->history(button));
        add(options,button,46);
    }
    private final class Sheet extends Dialog {
        final LinearLayout content=column(),tools=new LinearLayout(owner),body=column();
        final ScrollView scroll=new ScrollView(owner);
        Sheet(String title,String hint){
            super(owner,android.R.style.Theme_Material_NoActionBar);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            content.setBackgroundColor(INK);
            content.setPadding(dp(36),dp(18),dp(36),dp(14));
            add(content,label(title,24,WHITE,true),-2);
            add(content,label(hint,15,MIST,false),-2);
            scroll.addView(body);scroll.setSmoothScrollingEnabled(false);
            content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            tools.setPadding(0,dp(8),0,0);
            content.addView(tools,-1,dp(54));
            setContentView(content);
        }
        TextView tool(String name,Runnable onClick){
            TextView b=action(name,onClick);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.rightMargin=dp(6);tools.addView(b,lp);return b;
        }
        void open(){
            show();
            getWindow().setLayout(-1,-1);
            if(body.getChildCount()>0){
                View first=body.getChildAt(0);
                first.setFocusableInTouchMode(true);
                first.requestFocus();
            }
        }
    }
    private void history(TextView trigger){
        Sheet page=new Sheet("What’s New","Newest first   •   OK marks a release read or unread. Back returns to Settings.");
        page.setOnDismissListener(d->badge(trigger));
        boolean[] only={count()>0};
        TextView filter=page.tool("",()->{});
        TextView all=page.tool("Mark all read",()->{});
        page.tool("Close",page::dismiss);
        Runnable render=()->{
            page.body.removeAllViews();
            filter.setText(only[0]?"Show all releases":"Show unread");
            all.setEnabled(count()>0);all.setAlpha(all.isEnabled()?1f:.5f);
            for(String[] item:ReleaseNotes.ALL){
                if(only[0]&&!unread(item))continue;
                LinearLayout row=column();focus(row,TILE);
                row.setPadding(dp(16),dp(10),dp(16),dp(10));
                TextView title=label("",17,WHITE,true);
                row.addView(title);
                TextView summary=label(item[3],15,MIST,false);
                summary.setPadding(0,dp(4),0,0);row.addView(summary);
                Runnable update=()->{
                    boolean fresh=unread(item);
                    title.setText("v"+item[1]+"   •   "+item[2]+(fresh?"   •   Unread":""));
                    title.setTextColor(fresh?ICE:WHITE);
                    row.setContentDescription(title.getText()+". "+item[3]);
                };
                update.run();
                row.setOnClickListener(v->{
                    read.edit().putBoolean("read/"+item[0],unread(item)).apply();
                    update.run();
                    all.setEnabled(count()>0);all.setAlpha(all.isEnabled()?1f:.5f);
                });
                add(page.body,row,-2);
            }
            if(page.body.getChildCount()==0)add(page.body,label("You’re caught up. Choose Show all releases to browse the archive.",17,WHITE,false),-2);
            page.scroll.scrollTo(0,0);
        };
        filter.setOnClickListener(v->{only[0]=!only[0];render.run();page.body.getChildAt(0).requestFocus();});
        all.setOnClickListener(v->{
            SharedPreferences.Editor edit=read.edit();
            for(String[] item:ReleaseNotes.ALL)edit.putBoolean("read/"+item[0],true);
            edit.apply();only[0]=false;render.run();filter.requestFocus();
        });
        render.run();
        // Let the viewer reach the archive controls without traversing every release.
        page.content.removeView(page.tools);page.content.addView(page.tools,2);
        page.open();
    }
    private void topic(LinearLayout options,String title,int tab,String target,String... steps){
        TextView button=action(title,()->{
            Sheet sheet=new Sheet(title,"Use Up and Down to read each step. Press Back to return to Help.");
            for(String step:steps){
                int split=step.indexOf('|');
                LinearLayout row=new LinearLayout(owner);row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14),dp(12),dp(14),dp(12));focus(row,TILE);
                TextView key=label(step.substring(0,split),14,WHITE,true);
                key.setGravity(Gravity.CENTER);key.setBackground(shape(0xff25262e,0xff62646c));
                key.setPadding(dp(4),dp(7),dp(4),dp(7));
                row.addView(key,dp(128),-2);
                TextView instruction=label(step.substring(split+1),16,WHITE,false);
                instruction.setPadding(dp(18),0,0,0);
                row.addView(instruction,new LinearLayout.LayoutParams(0,-2,1));
                row.setContentDescription(key.getText()+". "+instruction.getText());
                add(sheet.body,row,-2);
            }
            if(tab>=0)sheet.tool("Open "+target,()->{sheet.dismiss();settings.accept(tab);});
            sheet.tool("Close",sheet::dismiss);
            sheet.open();
        });
        button.setGravity(Gravity.CENTER_VERTICAL);button.setPadding(dp(16),0,dp(16),0);
        add(options,button,46);
    }
    void topics(LinearLayout box){
        historyButton(box);
        topic(box,"Remote shortcuts",-1,"",
            "OK|Open player controls. In the guide, press once to preview a channel and again for full screen.",
            "Hold OK|Open more options on a channel, movie or series. On a Live TV category, hide it or move it to the top.",
            "Play / Pause|Press once to pause and again to resume. If the remote has no media key, press OK and choose Pause or Play.",
            "Up / Down|Change channels in full-screen Live TV. In a menu, move between rows.",
            "Back|From full screen, return to the channel in Live TV with the preview playing. Press Back again for the main menu.",
            "Double Back|Press Back twice quickly in full-screen Live TV to return to the previous channel.");
        topic(box,"Live TV and rewind",7,"Live TV options",
            "OK|Open controls. The red section of the programme bar is the recording available on this device.",
            "Left / Right|Scan backward or forward. Press again in the same direction to change speed between 10×, 30× and 60×.",
            "Up|While scanning, press Up for manual positioning. Tap or hold Left or Right to adjust.",
            "OK / Back|Press OK to play from the new position or Back to cancel. Choose Go Live to return to the broadcast.",
            "Rewind limit|Changing channels clears the recording. Without guide data the bar covers only recorded video. Rewind depends on the stream and available storage.");
        topic(box,"TV guide and missing listings",1,"Guide & refresh",
            "OK|Choose a channel to start its preview. Press OK again for full screen. Moving the highlight alone does not tune.",
            "Categories|Press Left on what’s playing now in any row. Choose a category with Up or Down, then press Right or OK. Back cancels.",
            "Last channel|Live TV remembers your category and channel for each account and opens at the current time.",
            "Refresh|For missing programmes, open Guide & refresh and choose Refresh TV guide. For missing channels, choose Refresh channels and events.",
            "Guide data|The guide refreshes while browsing. A saved guide may appear during a retry. Some channels have no schedule information.");
        topic(box,"Movies, series and playback",4,"Playback",
            "Left / Right|Browse categories. Press OK to choose, Down for posters or Up for the featured title. Browse all opens the category list.",
            "Resume|Open a partially watched title to resume or start over. Recently watched is saved on this device.",
            "OK|During playback, open controls for speed, picture size and languages. Choose Episodes to switch episodes when available.",
            "OK then Up|Select the timeline. Tap or hold Left or Right to move. OK confirms and Back cancels.",
            "Episode details|TVmaze fills missing season details automatically using the series name or IMDb ID. Turn off Auto-fill episodes from TVmaze in Playback to stop automatic lookups. TVmaze data is adapted under CC BY-SA (tvmaze.com/api).",
            "Artwork and ratings|Wide images appear when supplied. Otherwise the poster fills the banner. Named scores come from available metadata. A star alone shows a rating out of ten.",
            "Episodes|Use Next episode to advance. Skip recap appears when timing information is available. Set automatic playback in Playback.");
        topic(box,"Audio and subtitles",8,"Audio & subtitles",
            "Defaults|Movies and series prefer English when available. Select Preferred audio to change it. Stream default follows the source.",
            "OK|During playback select Audio & subtitles, then Audio track or Subtitles. Choose an available track.",
            "Remember|Turn on Remember audio per movie or episode to keep a manual language choice for that title. Use preferred audio clears the override.",
            "Off|Default subtitles starts at Off. Selecting Off in a movie or episode also resets this default. Text embedded in the picture cannot be hidden.",
            "Timing|In the player, select Subtitle timing to move captions earlier or later. Adjust subtitle size and appearance in Settings.");
        topic(box,"Search and voice input",-1,"",
            "Search|Open Search from the sidebar. Enter a title with the on-screen keyboard or select Voice.",
            "Voice|If prompted, allow the microphone. Wait for Listening, then say the title. If recognition fails, try system voice or return to the keyboard.",
            "Microphone|Check that the remote is paired and voice works on the TV. Check StreamNova’s microphone permission in the device’s app settings if available.",
            "Up|From the first row of results, press Up to return to the selected filter. Left or Right switches between All, Live TV, Series and Movies.",
            "Recent|Choose a recent search to repeat it, or Clear all to remove saved queries.");
        topic(box,"Favourites and categories",0,"Manage categories",
            "Favourites|Select the star on a live channel to put it on Home. Hold OK on a title for more options.",
            "Choose|In Manage categories, pick a library and Choose what I see. Filter by country or search, review and save. Undo visibility restores the previous selection.",
            "Select multiple|Mark several categories, then press Right for actions. Merge selected creates a named A–Z list. Edit or unmerge it later.",
            "Sort|Choose a custom, alphabetical or playlist order. Select a category to rename it or move it to a position.",
            "Restore|Open Hidden categories to restore one or several categories.");
        topic(box,"Sports and Multiview",9,"Multiview",
            "Sports|Choose a sport and look for an event by airtime. If an event is missing, browse the channels directly.",
            "OK|During Live TV, open Multiview. Choose Add channel, a category and then a channel.",
            "D-pad|Highlight a tile to hear its audio. Press OK to enlarge it and Back to return to the grid.",
            "Quality|Each feed uses a provider connection. Try Automatic or fewer feeds if video stutters. Full screen removes the grid quality limit.");
        topic(box,"Device performance",12,"Performance",
            "Automatic|Open Performance to see which profile the app selected. Automatic adjusts artwork, guide caching and Multiview to your device.",
            "Lightweight|Try this on an older Fire TV or Onn stick if menus lag. Test the same channel and guide again.",
            "Balanced|Use moderate resources. Premium makes room for more artwork and guide data on capable devices. Low memory can limit the chosen profile.",
            "Full screen|Performance profiles do not cap the resolution of a single full-screen stream.");
        topic(box,"VPN and buffering",11,"Diagnostics",
            "VPN|Connect or disconnect in your VPN app. StreamNova detects the network and chooses a server route. It does not start a VPN.",
            "Retry|Reopen the channel, then compare another channel on the same connection. If only one stalls, note the channel and time.",
            "Compare|If you use a VPN, try another endpoint and reopen the same channel. A change in playback alone cannot identify the cause.",
            "Diagnostics|Check the device, app version and recent playback errors. Share the time and error with support. Keep passwords and account details private.");
        topic(box,"Artwork and storage",10,"Storage & cache",
            "Artwork|If posters are missing or stale, clear artwork and reopen the library. Images will download again.",
            "Catalogues|For outdated movie or series lists, clear the movie and series cache. The next visit may load more slowly.",
            "Saved data|Use these in-app controls to keep your login and favourites. Clearing app data in the TV settings can erase them.");
        topic(box,"Updates and version history",2,"App & updates",
            "Check|The public app checks for updates on launch. To check manually, open App & updates and choose Check for updates.",
            "Install|Choose Download & install and approve the TV installer. Reopen the app and check its version.",
            "What’s New|Find all release notes in Help or App & updates. Each version stays unread until you mark it read on this TV.",
            "Archive|Press OK on a release to toggle its status. Use Mark all read to catch up. Show all releases includes older versions, even if you skipped them.");
    }
}
