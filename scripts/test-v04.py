from pathlib import Path

p=Path("StreamNovaTV/app/src/main/java/net/streamnova/tv/MainActivity.java")
s=p.read_text()

def change(a,b):
 global s
 if s.count(a)!=1:
  raise RuntimeError("v0.4 patch source mismatch: "+repr(a[:90])+" count="+str(s.count(a)))
 s=s.replace(a,b)

change('import java.util.HashSet;', 'import java.util.HashSet;\nimport java.util.HashMap;\nimport java.util.Map;')
change('    private int connectAttempt=0;', '''
    private int connectAttempt=0;
    private int channelPage=0;
    private static final int CHANNELS_PER_PAGE=35;
    private ScrollView channelScroll;
    private final Map<String,Button> categoryButtons=new HashMap<>();
    private final Map<String,String> categoryNames=new HashMap<>();''')
change('        ScrollView channelScroll=new ScrollView(this);',
       '        channelScroll=new ScrollView(this);')
change('''        categoryColumn.removeAllViews();
        addCategory("ALL","All channels");''',
'''        categoryColumn.removeAllViews();
        categoryButtons.clear();
        categoryNames.clear();
        addCategory("ALL","All channels");''')
change('''        Button button=button((id.equals(selectedCategory)?"●  ":"   ")+name,()->{
            selectedCategory=id;renderCategories();renderChannels();
        });
        button.setTextSize(16);button.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        categoryColumn.addView(button,margins(-1,50,4));''',
'''        Button button=button((id.equals(selectedCategory)?"●  ":"   ")+name,()->{
            String previous=selectedCategory;
            if(id.equals(previous)) return;
            selectedCategory=id;
            channelPage=0;
            updateCategoryMark(previous);
            updateCategoryMark(id);
            renderChannels();
        });
        button.setTextSize(16);button.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        categoryNames.put(id,name);
        categoryButtons.put(id,button);
        categoryColumn.addView(button,margins(-1,50,4));''')
change('''    private Set<String> favourites() {''',
'''    private void updateCategoryMark(String id) {
        Button b=categoryButtons.get(id);
        String label=categoryNames.get(id);
        if(b!=null && label!=null)
            b.setText((id.equals(selectedCategory)?"●  ":"   ")+label);
    }

    private Set<String> favourites() {''')
start=s.index('        channelHeading.setText(("ALL".equals(selectedCategory)?')
end=s.index('\n    }\n\n    private String selectedCategoryName()',start)
s=s[:start]+'''        String heading=("ALL".equals(selectedCategory)?"ALL CHANNELS":
                "FAV".equals(selectedCategory)?"FAVOURITES":selectedCategoryName());
        if(selected.isEmpty()) {
            channelPage=0;
            channelHeading.setText(heading+" (0)");
            TextView empty=text("No channels in this category. Try Reload events.",20,MUTED,false);
            empty.setPadding(dp(15),dp(25),0,0);
            channelColumn.addView(empty);
            return;
        }
        int pages=(selected.size()+CHANNELS_PER_PAGE-1)/CHANNELS_PER_PAGE;
        channelPage=Math.max(0,Math.min(channelPage,pages-1));
        int first=channelPage*CHANNELS_PER_PAGE;
        int last=Math.min(first+CHANNELS_PER_PAGE,selected.size());
        channelHeading.setText(heading+"  ("+(first+1)+"–"+last+" of "+selected.size()+")");
        if(pages>1) addPageNavigation(pages);
        for(int i=first;i<last;i++) {
            Models.Channel ch=selected.get(i);
            addChannel(ch,favourites.contains(ch.id));
        }
        if(pages>1) addPageNavigation(pages);
        if(channelScroll!=null) channelScroll.scrollTo(0,0);'''+s[end:]
marker='''    private String selectedCategoryName() {'''
if s.count(marker)!=1:raise RuntimeError("selectedCategoryName missing")
s=s.replace(marker,'''    private void addPageNavigation(int totalPages) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button previous=button("◀ Previous",()->{
            if(channelPage>0){channelPage--;renderChannels();}
        });
        previous.setEnabled(channelPage>0);
        row.addView(previous,new LinearLayout.LayoutParams(0,dp(50),1));
        TextView number=text("Page "+(channelPage+1)+" / "+totalPages,16,MUTED,true);
        number.setGravity(Gravity.CENTER);
        row.addView(number,new LinearLayout.LayoutParams(0,dp(50),1));
        Button next=button("Next ▶",()->{
            if(channelPage+1<totalPages){channelPage++;renderChannels();}
        });
        next.setEnabled(channelPage+1<totalPages);
        row.addView(next,new LinearLayout.LayoutParams(0,dp(50),1));
        channelColumn.addView(row,margins(-1,54,12));
    }

'''+marker)
# Progress must be preserved on guide refresh and on category changes.
p.write_text(s)
b=Path("StreamNovaTV/app/build.gradle")
v=b.read_text()
if "versionCode 3" not in v or "versionName '0.3.0-test'" not in v:
 raise RuntimeError("Expected v0.3 build version")
v=v.replace("versionCode 3","versionCode 4").replace("versionName '0.3.0-test'","versionName '0.4.0-test'")
b.write_text(v)
print("StreamNova TV v0.4: 35-channel paging and no category menu rebuilds")
