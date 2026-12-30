package net.streamnova.tv;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import java.util.*;

final class TeamPrefs {
    static final int[] TIMES={0,5,15,30};
    final String scope;
    final SharedPreferences store;
    final Set<String> picks;
    final int minutes;
    TeamPrefs(MainActivity host){
        scope=host.watchAccount();
        store=host.getSharedPreferences("tv_settings",0);
        picks=store.getStringSet("teams/"+scope,Collections.emptySet());
        minutes=store.getInt("lead/"+scope,0);
    }
    boolean follows(SportPage.Event e){
        for(String name:e.clubs)if(picks.contains(name))return true;
        return false;
    }
    boolean league(SportPage.Event e){
        for(String l:e.leagues)if(picks.contains("#"+l))return true;
        return picks.contains("#"+e.primary().title);
    }
    String lead(){return minutes==0?"Off":minutes+" min";}
    void edit(MainActivity host,Runnable refresh){
        if(host.mirrored())return;
        List<String> rows=new ArrayList<>(Arrays.asList("Reminders   ·   "+lead(),"Competitions"));
        for(String league:VenueMap.teams.keySet())
            if(!VenueMap.teams.get(league).containsKey("shared"))rows.add(league);
        new AlertDialog.Builder(host).setTitle("My Teams").setItems(rows.toArray(new String[0]),(dialog,i)->{
            if(i==0){
                int current=0;
                for(int j=0;j<TIMES.length;j++)if(TIMES[j]==minutes)current=j;
                new AlertDialog.Builder(host).setTitle("Favourite team reminders")
                  .setSingleChoiceItems(new String[]{"Off","5 minutes before","15 minutes before","30 minutes before"},current,(d,j)->{
                      if(scope.equals(host.watchAccount())&&!host.mirrored()){
                          store.edit().putInt("lead/"+scope,TIMES[j]).apply();refresh.run();
                      }
                      d.dismiss();
                  }).show();
                return;
            }
            String group=rows.get(i),prefix=i==1?"#":"";
            SortedSet<String> names=new TreeSet<>();
            if(i==1){names.addAll(VenueMap.teams.keySet());names.add("MLB");names.add("Liga Portugal");}
            else for(VenueMap.Art a:VenueMap.teams.get(group).values())names.add(a.team);
            String[] labels=names.toArray(new String[0]);
            boolean[] checked=new boolean[labels.length];
            Set<String> copy=new HashSet<>(picks);
            for(int j=0;j<labels.length;j++)checked[j]=copy.contains(prefix+labels[j]);
            new AlertDialog.Builder(host).setTitle(group).setMultiChoiceItems(labels,checked,(d,j,on)->{
                if(on)copy.add(prefix+labels[j]);else copy.remove(prefix+labels[j]);
            }).setPositiveButton("Save",(d,j)->{
                if(scope.equals(host.watchAccount())&&!host.mirrored()){
                    store.edit().putStringSet("teams/"+scope,copy).apply();refresh.run();
                }
            }).setNegativeButton("Cancel",null).show();
        }).show();
    }
}
