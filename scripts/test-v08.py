from pathlib import Path
base=Path("StreamNovaTV")
p=base/"app/src/main/java/net/streamnova/tv/MainActivity.java"
s=p.read_text()

def edit(old,new):
    global s
    if s.count(old)!=1:
        raise RuntimeError("v0.8 patch anchor mismatch count="+str(s.count(old))+" "+repr(old[:110]))
    s=s.replace(old,new)

edit('    private int channelPage=0;', '''    private int channelPage=0;
    private CategorySettings categorySettings;
    private String categorySettingsIdentity="";
    private CategorySettings categories() {
        if(categorySettings==null || !cacheIdentity.equals(categorySettingsIdentity)){
            categorySettings=new CategorySettings(this,cacheIdentity);
            categorySettingsIdentity=cacheIdentity;
        }
        return categorySettings;
    }''')

edit('''        sidebar.addView(eventRefresh,margins(-1,54,0));''',
'''        Button manage=button("⚙ Manage categories",()->showManageCategories());
        sidebar.addView(manage,margins(-1,50,5));
        sidebar.addView(eventRefresh,margins(-1,54,0));''')

edit('''        setStatus(lineup.channels.size()+" live channels loaded. Event channels can be reloaded independently of the guide.");''',
'''        setStatus(guide.isFresh(getApplicationContext())?"EPG ready":"EPG loading…");''')

edit('''        addCategory("ALL","All channels");
        addCategory("FAV","★ Favourites");
        for(Models.Category category:lineup.categories)addCategory(category.id,category.name);''',
'''        addCategory("ALL","All channels");
        addCategory("FAV","★ Favourite channels");
        CategorySettings prefs=categories();
        for(Models.Category category:prefs.ordered(lineup.categories,false)){
            String name=(prefs.starred(category.id)?"★  ":"")+prefs.name(category);
            addCategory(category.id,name);
        }''')

edit('''    private Set<String> favourites() {''',
'''    private void showManageCategories() {
        if(lineup==null)return;
        CategorySettings prefs=categories();
        final List<Models.Category> all=prefs.ordered(lineup.categories,true);
        CharSequence[] options=new CharSequence[all.size()];
        for(int i=0;i<all.size();i++){
            Models.Category c=all.get(i);
            options[i]=(prefs.starred(c.id)?"★  ":"")+
                prefs.name(c)+(prefs.hidden(c.id)?"  (hidden)":"");
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Manage categories")
            .setMessage("Starred categories appear first. Changes are saved on this TV.")
            .setItems(options,(dialog,which)->manageCategory(all.get(which)))
            .setNegativeButton("Close",null).show();
    }

    private void manageCategory(Models.Category category) {
        CategorySettings prefs=categories();
        String[] actions={
            "Rename",
            prefs.starred(category.id)?"Remove from favourite categories":"★ Add to favourite categories",
            prefs.hidden(category.id)?"Show category":"Hide category",
            "Move up",
            "Move down",
            "Restore original name"
        };
        new android.app.AlertDialog.Builder(this)
            .setTitle(prefs.name(category))
            .setItems(actions,(dialog,action)->{
                if(action==0){
                    EditText input=edit("Category name",false);
                    input.setText(prefs.name(category));
                    input.selectAll();
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Rename category")
                        .setView(input)
                        .setPositiveButton("Save",(d,w)->{
                            prefs.rename(category.id,input.getText().toString());
                            changedCategories();
                        })
                        .setNegativeButton("Cancel",(d,w)->showManageCategories()).show();
                }else{
                    if(action==1)prefs.setStarred(category.id,!prefs.starred(category.id));
                    else if(action==2)prefs.setHidden(category.id,!prefs.hidden(category.id));
                    else if(action==3)prefs.move(category.id,-1,lineup.categories);
                    else if(action==4)prefs.move(category.id,1,lineup.categories);
                    else if(action==5)prefs.resetName(category.id);
                    changedCategories();
                }
            }).setNegativeButton("Back",(dialog,which)->showManageCategories()).show();
    }

    private void changedCategories(){
        if(!"ALL".equals(selectedCategory) && !"FAV".equals(selectedCategory)
            && categories().hidden(selectedCategory))selectedCategory="ALL";
        channelPage=0;
        renderCategories();
        renderChannels();
        showManageCategories();
    }

    private Set<String> favourites() {''')

edit('''        for(Models.Channel ch:lineup.channels) {
            if("ALL".equals(selectedCategory) ||''',
'''        for(Models.Channel ch:lineup.channels) {
            if(categories().hidden(ch.categoryId))continue;
            if("ALL".equals(selectedCategory) ||''')

edit('''        for(Models.Category category:lineup.categories)if(category.id.equals(selectedCategory))return category.name.toUpperCase(Locale.US);''',
'''        for(Models.Category category:lineup.categories)
            if(category.id.equals(selectedCategory))
                return categories().name(category).toUpperCase(Locale.US);''')

edit('''                            setStatus("Saved lineup ready • "+cached.channels.size()+" channels • updates every 4 hours");''',
'''                            setStatus(guide.isFresh(getApplicationContext())?"EPG ready":"EPG loading…");''')

edit('''        setStatus(guide.isFresh(getApplicationContext())?"Reading saved TV guide…":
                "Updating programme information…");''',
'''        setStatus("EPG loading 0%");''')

edit('''                guide.refresh(getApplicationContext(),snapshot,force);''',
'''                guide.refresh(getApplicationContext(),snapshot,force,percentage->
                    runOnUiThread(()->setStatus(percentage>=100?
                        "EPG ready":"EPG loading "+percentage+"%")));''')

edit('''                    setStatus("TV guide ready • saved programme schedule • refreshes every 4 hours");''',
'''                    setStatus("EPG ready");''')

edit('''                runOnUiThread(()->setStatus("Live TV ready; EPG unavailable. Use Refresh guide to retry."));''',
'''                runOnUiThread(()->setStatus("EPG unavailable • Select Refresh guide to retry"));''')

p.write_text(s)
g=base/"app/build.gradle"
v=g.read_text()
if "versionCode 7" not in v or "versionName '0.7.0-test'" not in v:
    raise RuntimeError("Expected v0.7 before category/EPG improvements")
g.write_text(v.replace("versionCode 7","versionCode 8").replace("versionName '0.7.0-test'","versionName '0.8.0-test'"))
print("v0.8 category management and measured EPG progress patched")
