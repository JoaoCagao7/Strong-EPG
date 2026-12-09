package net.streamnova.tv;
public final class PlaybackTest {
    static void eq(long a,long b){if(a!=b)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        SeekSession s=new SeekSession();
        s.press(1,40000,10000,0,60000);eq(s.at(1000,0,200000),60000);
        s.press(1,0,0,0,60000);eq(s.at(1000,0,200000),80000);
        s.press(1,0,0,0,60000);eq(s.at(1000,0,200000),110000);
        s.press(1,0,0,0,60000);eq(s.rate,3);eq(s.at(5000,0,60000),60000);
        s.press(-1,0,0,0,60000);eq(s.rate,1);eq(s.at(90000,20000,60000),20000);
        s.move(-1,0,5000,0,60000);eq(s.at(20000,0,60000),45000);
        s.move(1,25,5000,0,60000);eq(s.at(30000,0,60000),60000);
        s.move(-1,25,5000,20000,60000);eq(s.at(0,20000,60000),20000);
        eq(GridPolicy.height(0,4,false,true,false,0),480);
        eq(GridPolicy.height(0,4,false,false,true,0),1080);
        eq(GridPolicy.height(0,4,false,false,true,1),720);
        eq(GridPolicy.height(0,4,false,false,true,2),480);
        for(int m=0;m<5;m++)eq(GridPolicy.height(m,4,true,true,false,2),Integer.MAX_VALUE);
        eq(GridPolicy.height(4,4,false,true,false,2),Integer.MAX_VALUE);
        System.out.println("Staged seeking, live bounds and adaptive grid policy passed.");
    }
}
