package net.streamnova.tv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
            json.put("names",new JSONObject(names));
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
    boolean hidden(String id){return hidden.contains(id);}
    boolean starred(String id){return starred.contains(id);}
    void rename(String id,String value){
        String clean=value==null?"":value.trim();
        if(clean.length()>48)clean=clean.substring(0,48);
        if(clean.isEmpty())names.remove(id);else names.put(id,clean);
        save();
    }
    void setHidden(String id,boolean value){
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
        for(Models.Category c:providerCategories)
            if(showHidden || !hidden(c.id))result.add(c);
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
    void moveTogether(Set<String> selected,String before,List<Models.Category> available){
        List<String> moved=new ArrayList<>(),remaining=new ArrayList<>();
        for(Models.Category category:ordered(available,true))
            (selected.contains(category.id)?moved:remaining).add(category.id);
        int index=before==null?remaining.size():remaining.indexOf(before);
        if(moved.isEmpty()||index<0)return;
        remaining.addAll(index,moved);order.clear();order.addAll(remaining);
        sortMode=0;explicitOrder=true;save();
    }

    void place(String id,String target,List<Models.Category> available){
        sortMode=0;List<Models.Category> list=ordered(available,true);
        int from=-1,to=-1;
        for(int i=0;i<list.size();i++){
            if(list.get(i).id.equals(id))from=i;
            if(list.get(i).id.equals(target))to=i;
        }
        if(from>=0&&to>=0){list.add(to,list.remove(from));order.clear();for(Models.Category c:list)order.add(c.id);}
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
        order.clear();
        for(Models.Category c:ordered)order.add(c.id);
        save();
        return true;
    }
}
