package net.streamnova.tv;

final class GridBudget {
    static int remaining(int maximum,int active,int local,boolean replacing){
        // Provider counters may lag our newest tune. Never assume an unknown limit is unlimited.
        if(maximum<=0||active<0||local<1)return -1;
        int used=Math.max(active,local);
        if(used>maximum)return 0;
        return maximum-used+(replacing&&local>1?1:0);
    }
    static int limit(PerformancePolicy policy){
        return policy==PerformancePolicy.LIGHT?2:policy==PerformancePolicy.PREMIUM?4:3;
    }
}
