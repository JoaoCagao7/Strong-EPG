package net.streamnova.tv;
import static net.streamnova.tv.PerformancePolicy.*;
public final class PerformanceTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        check(choose(0,false,970,256,4,false)==LIGHT);
        check(choose(0,true,3000,384,4,false)==LIGHT);
        check(choose(0,false,1920,256,4,false)==BALANCED);
        check(choose(0,false,2700,192,4,true)==PREMIUM);
        check(choose(0,false,3200,384,4,false)==PREMIUM);
        check(choose(1,false,3000,256,4,true)==LIGHT);
        check(choose(2,false,3000,256,4,true)==BALANCED);
        check(choose(3,false,2048,256,4,false)==PREMIUM);
        check(choose(3,true,2048,256,4,false)==LIGHT);
        check(choose(3,false,2048,128,4,false)==LIGHT);
        check(choose(99,false,2048,256,4,false)==BALANCED);
        for(PerformancePolicy p:values()){
            for(int h:new int[]{64,128,192,256,512}){
                check(p.artBytes(h*(long)MB)<=h*(long)MB/12);
                if(h<=192)check(p.compactBuffer(h));
            }
            check(GridPolicy.height(0,4,true,p==LIGHT,p==PREMIUM,2)==Integer.MAX_VALUE);
        }
        System.out.println("Automatic, overrides, small heaps, artwork limits and unrestricted full screen passed.");
    }
}
