package net.streamnova.tv;

final class GridPolicy {
    static final String[] NAMES={"Automatic","Performance","Balanced","High Quality","Original"};
    static int height(int mode,int count,boolean full,boolean small,boolean fast,int pressure){
        if(full||count==1||mode==4)return Integer.MAX_VALUE;
        if(mode==1)return 480;
        if(mode==2)return 720;
        if(mode==3)return 1080;
        int level=fast?2:small&&count>2?0:1;
        return new int[]{480,720,1080}[Math.max(0,level-pressure)];
    }
}
