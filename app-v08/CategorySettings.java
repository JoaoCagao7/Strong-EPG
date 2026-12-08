package net.streamnova.tv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Device-local, account-specific category customizations. Strong's categories are never modified. */
final class CategorySettings {
    private final SharedPreferences store;
    private final String key;
    private final Map<String,String> names=new HashMap<>();
    private final Set<String> hidden=new HashSet<>();
    private final Set<String> starred=new HashSet<>();
    private final List<String> order=new ArrayList<>();

    private final Map<String,String> mergedInto=new HashMap<>();
    private final Map<String,String> groupNames=new HashMap<>();
    private final Map<String,Boolean> previousVisibility=new HashMap<>();
    private int sortMode;
    private boolean explicitOrder;
    int sortMode(){return sortMode;}
    void sortMode(int next){sortMode=next;save();}

    CategorySettings(Context context,String accountKey) {
        store=context.getSharedPreferences("category_customizations",Context.MODE_PRIVATE);
        // AccountKey is the SHA-256 hash already used for the channel cache.
        key="account_"+accountKey;
        try {
            JSONObject json=new JSONObject(store.getString(key,"{}"));
            explicitOrder=json.optBoolean("explicitOrder",false);
            sortMode=json.optInt("sortMode",0);
            JSONObject renames=json.optJSONObject("names");
            if(renames!=null){
                java.util.Iterator<String> iter=renames.keys();
                while(iter.hasNext()){
                    String id=iter.next();
                    String value=renames.optString(id,"").trim();
                    if(!value.isEmpty())names.put(id,value);
                }
            }
            JSONObject groups=json.optJSONObject("mergedCategories");
            if(groups!=null)for(java.util.Iterator<String> it=groups.keys();it.hasNext();){
                String id=it.next();JSONObject group=groups.optJSONObject(id);
                if(group==null)continue;
                Set<String> members=new HashSet<>();readIds(group.optJSONArray("sources"),members);
                groupNames.put(id,group.optString("label","Merged category"));
                for(String member:members)mergedInto.put(member,id);
            }
            JSONObject undo=json.optJSONObject("visibilityUndo");
            if(undo!=null)for(java.util.Iterator<String> it=undo.keys();it.hasNext();){
                String id=it.next();previousVisibility.put(id,undo.optBoolean(id));
            }
            readIds(json.optJSONArray("hidden"),hidden);
            readIds(json.optJSONArray("starred"),starred);
            JSONArray savedOrder=json.optJSONArray("order");
            if(savedOrder!=null)for(int i=0;i<savedOrder.length();i++){
                String id=savedOrder.optString(i,"");
                if(!id.isEmpty() && !order.contains(id))order.add(id);
            }
        }catch(Exception ignored){}
    }
    private void readIds(JSONArray array,Set<String> destination) {
        if(array==null)return;
        for(int i=0;i<array.length();i++){
            String id=array.optString(i,"");
            if(!id.isEmpty())destination.add(id);
        }
    }
    private void save() {
        try {
            JSONObject json=new JSONObject();
            JSONObject groups=new JSONObject();
            for(String id:groupNames.keySet())groups.put(id,new JSONObject()
                .put("label",groupNames.get(id)).put("sources",new JSONArray(members(id))));
            json.put("mergedCategories",groups);
            json.put("names",new JSONObject(names));
            json.put("visibilityUndo",new JSONObject(previousVisibility));
            json.put("hidden",new JSONArray(new ArrayList<>(hidden)));
            json.put("starred",new JSONArray(new ArrayList<>(starred)));
            json.put("explicitOrder",explicitOrder);
            json.put("sortMode",sortMode);
            json.put("order",new JSONArray(order));
            store.edit().putString(key,json.toString()).apply();
        }catch(Exception ignored){}
    }

    String name(Models.Category category){
        String renamed=names.get(category.id);
        return renamed==null?category.name:renamed;
    }
    boolean hidden(String id){return hidden.contains(id)||hidden.contains(mergedInto.get(id));}
    boolean isMerged(String id){return groupNames.containsKey(id);}
    String groupFor(String source){String group=mergedInto.get(source);return group==null?source:group;}
    boolean contains(String group,String source){return group.equals(groupFor(source));}
    Set<String> members(String group){
        Set<String> ids=new HashSet<>();
        for(Map.Entry<String,String> e:mergedInto.entrySet())if(group.equals(e.getValue()))ids.add(e.getKey());
        return ids;
    }
    void merge(String label,Set<String> sources,List<Models.Category> available){
        String clean=label.trim();if(clean.isEmpty()||sources.size()<2)return;
        List<Models.Category> visible=ordered(available,false);
        Models.Category first=null;
        for(Models.Category c:visible)if(sources.contains(c.id)){first=c;break;}
        if(first==null)return;
        for(String source:sources)if(isMerged(source)||mergedInto.containsKey(source)||hidden(source))return;
        previousVisibility.clear();
        String id="merged:"+UUID.randomUUID();
        groupNames.put(id,clean.substring(0,Math.min(48,clean.length())));
        order.add(Math.max(0,order.indexOf(first.id)),id);
        if(starred(first.id))starred.add(id);
        for(String source:sources)mergedInto.put(source,id);
        save();
    }
    void changeMembers(String id,Set<String> next){
        if(!isMerged(id)||next.size()<2)return;
        for(String source:next)if(isMerged(source)||(mergedInto.containsKey(source)&&!id.equals(mergedInto.get(source))))return;
        previousVisibility.clear();
        mergedInto.values().removeAll(Collections.singleton(id));
        for(String source:next)mergedInto.put(source,id);
        save();
    }
    void unmerge(String id){
        if(!isMerged(id))return;
        previousVisibility.clear();
        mergedInto.values().removeAll(Collections.singleton(id));
        groupNames.remove(id);names.remove(id);hidden.remove(id);starred.remove(id);order.remove(id);save();
    }
    void sortMergedChannels(String group,List<Models.Channel> channels){
        if(!isMerged(group))return;
        Set<String> seen=new HashSet<>();
        java.util.Iterator<Models.Channel> it=channels.iterator();
        while(it.hasNext())if(!seen.add(it.next().id))it.remove();
        Collections.sort(channels,(a,b)->compareNames(a.name,b.name));
    }
    boolean starred(String id){return starred.contains(id);}
    void rename(String id,String value){
        String clean=value==null?"":value.trim();
        if(clean.length()>48)clean=clean.substring(0,48);
        if(clean.isEmpty())names.remove(id);else names.put(id,clean);
        save();
    }
    boolean canUndoVisibility(){return !previousVisibility.isEmpty();}
    void chooseVisible(List<Models.Category> groups,Set<String> visible){
        Map<String,Boolean> changes=new HashMap<>();
        for(Models.Category c:groups){
            boolean wasHidden=hidden.contains(c.id),hide=!visible.contains(c.id);
            if(hide==wasHidden)continue;
            changes.put(c.id,wasHidden);
            if(hide)hidden.add(c.id);else hidden.remove(c.id);
        }
        if(!changes.isEmpty()){previousVisibility.clear();previousVisibility.putAll(changes);save();}
    }
    void undoVisibility(){
        for(Map.Entry<String,Boolean> e:previousVisibility.entrySet()){
            if(e.getValue())hidden.add(e.getKey());else hidden.remove(e.getKey());
        }
        previousVisibility.clear();save();
    }
    void setHidden(String id,boolean value){
        previousVisibility.clear();
        if(value)hidden.add(id);else hidden.remove(id);
        save();
    }
    void setStarred(String id,boolean value){
        if(value)starred.add(id);else starred.remove(id);
        save();
    }
    void resetName(String id){names.remove(id);save();}

    /** Starred categories sort first, followed by the user's preferred order. */
    List<Models.Category> ordered(List<Models.Category> providerCategories,boolean showHidden){
        // Preserve existing custom order and append newly introduced event categories.
        for(Models.Category category:providerCategories)
            if(!order.contains(category.id))order.add(category.id);
        Map<String,Integer> positions=new HashMap<>();
        for(int i=0;i<order.size();i++)positions.put(order.get(i),i);
        List<Models.Category> result=new ArrayList<>();
        Set<String> emitted=new HashSet<>();
        for(Models.Category c:providerCategories){
            String id=groupFor(c.id);
            if(!emitted.add(id)||(!showHidden&&hidden(id)))continue;
            result.add(isMerged(id)?new Models.Category(id,groupNames.get(id)):c);
        }
        // Keep a group editable if all of its sources temporarily disappear.
        for(Map.Entry<String,String> g:groupNames.entrySet())if(showHidden&&emitted.add(g.getKey()))
            result.add(new Models.Category(g.getKey(),g.getValue()));
        if(sortMode==2)return result;
        if(sortMode==1){Collections.sort(result,(a,b)->name(a).compareToIgnoreCase(name(b)));return result;}
        Collections.sort(result,(a,b)->{
            if(!explicitOrder&&starred(a.id)!=starred(b.id))return starred(a.id)?-1:1;
            return Integer.compare(positions.get(a.id),positions.get(b.id));
        });
        return result;
    }

    List<Models.Category> customSection(String id,List<Models.Category> available){
        int previous=sortMode;sortMode=0;
        List<Models.Category> result=ordered(available,true);sortMode=previous;
        for(int i=result.size()-1;i>=0;i--)if(!explicitOrder&&starred(result.get(i).id)!=starred(id))result.remove(i);
        return result;
    }
    // Reorder visible slots without erasing the original positions of folded sources.
    private void updateOrder(List<String> displayed){
        Set<String> moving=new HashSet<>(displayed);int next=0;
        for(int i=0;i<order.size();i++)if(moving.contains(order.get(i)))order.set(i,displayed.get(next++));
        while(next<displayed.size())order.add(displayed.get(next++));
    }
    void moveTogether(Set<String> selected,String before,List<Models.Category> available){
        List<String> moved=new ArrayList<>(),remaining=new ArrayList<>();
        for(Models.Category category:ordered(available,true))
            (selected.contains(category.id)?moved:remaining).add(category.id);
        int index=before==null?remaining.size():remaining.indexOf(before);
        if(moved.isEmpty()||index<0)return;
        remaining.addAll(index,moved);updateOrder(remaining);
        sortMode=0;explicitOrder=true;save();
    }

    void place(String id,String target,List<Models.Category> available){
        sortMode=0;List<Models.Category> list=ordered(available,true);
        int from=-1,to=-1;
        for(int i=0;i<list.size();i++){
            if(list.get(i).id.equals(id))from=i;
            if(list.get(i).id.equals(target))to=i;
        }
        if(from>=0&&to>=0){list.add(to,list.remove(from));List<String> ids=new ArrayList<>();for(Models.Category c:list)ids.add(c.id);updateOrder(ids);}
        save();
    }

    /** Move inside the starred or normal section. Star/unstar to change sections. */
    boolean move(String id,int direction,List<Models.Category> available){
        sortMode=0;
        List<Models.Category> ordered=ordered(available,true);
        int current=-1;
        for(int i=0;i<ordered.size();i++)if(ordered.get(i).id.equals(id)){current=i;break;}
        if(current<0)return false;
        int target=current+direction;
        if(target<0||target>=ordered.size()||
            !explicitOrder&&starred(ordered.get(target).id)!=starred(id))return false;
        Collections.swap(ordered,current,target);
        List<String> ids=new ArrayList<>();for(Models.Category c:ordered)ids.add(c.id);updateOrder(ids);
        save();
        return true;
    }
    /** Compare numeric runs without parsing potentially unbounded provider numbers. */
    private static boolean digit(char c){return c>='0'&&c<='9';}
    static int compareNames(String a,String b){
        int i=0,j=0;
        while(i<a.length()&&j<b.length()){
            char x=a.charAt(i),y=b.charAt(j);
            if(digit(x)&&digit(y)){
                int endA=i+1,endB=j+1;
                while(endA<a.length()&&digit(a.charAt(endA)))endA++;
                while(endB<b.length()&&digit(b.charAt(endB)))endB++;
                while(i+1<endA&&a.charAt(i)=='0')i++;
                while(j+1<endB&&b.charAt(j)=='0')j++;
                int length=(endA-i)-(endB-j);if(length!=0)return length;
                while(i<endA){int cmp=a.charAt(i++)-b.charAt(j++);if(cmp!=0)return cmp;}
            }else{
                int cmp=Character.toLowerCase(x)-Character.toLowerCase(y);if(cmp!=0)return cmp;
                i++;j++;
            }
        }
        return (a.length()-i)-(b.length()-j);
    }
}
