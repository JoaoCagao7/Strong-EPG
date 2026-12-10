package net.streamnova.tv;

final class SportsFilterTest {
    public static void main(String[] args){
        for(String title:new String[]{"WNBA: Sun vs Liberty","NCAA: Duke vs Boston","NBA G League: A vs B","College Basketball","FIBA: Spain vs Serbia","Michigan vs Purdue","NBA Summer League","Women’s basketball"})
            if(SportsFilter.nba(title,"NBA TV"))throw new AssertionError(title);
        if(!SportsFilter.nba("Celtics vs Knicks","NBA TV")||!SportsFilter.nba("NBA: Toronto vs Miami","TSN"))
            throw new AssertionError("Lost pro game");
        if(!SportsFilter.fight("UFC 315")||!SportsFilter.unverified("PPV 12/07 Smith vs Wood")||
            !SportsFilter.unverified("Team vs Team 12/07")||SportsFilter.unverified("NHL | Toronto vs Boston | US"))
            throw new AssertionError("Undated sports filtering failed");
        System.out.println("NBA-only filtering, UFC exclusion and stale PPV fallback checks passed.");
    }
}
