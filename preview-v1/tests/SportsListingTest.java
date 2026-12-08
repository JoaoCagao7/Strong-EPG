package net.streamnova.tv;

public final class SportsListingTest {
    private static void check(String title,String sub,String desc,String expected){
        String actual=SportsListing.label(title,sub,desc);
        if(!expected.equals(actual))throw new AssertionError(title+" → "+actual);
    }
    public static void main(String[] args){
        check("Live: NFL Football","","The Seahawks host the Cowboys in NFL regular-season play at Lumen Field.","NFL · Seahawks vs Cowboys");
        check("Live: NBA Basketball","","The Pelicans host the Warriors in NBA regular-season play.","NBA · Pelicans vs Warriors");
        check("NBA Basketball","Toronto Raptors at Boston Celtics","From Boston.","NBA · Toronto Raptors vs Boston Celtics");
        check("Live: NHL Hockey","","From Rogers Arena in Vancouver, British Columbia, Canada.","Live: NHL Hockey");
        check("NBA Basketball - Teams TBA ᴸᶦᵛᵉ","","Professional basketball action from the NBA.","NBA Basketball - Teams TBA ᴸᶦᵛᵉ");
        check("NHL Hockey - Vegas Golden Knights at Ottawa Senators ᴸᶦᵛᵉ","","","NHL · Vegas Golden Knights vs Ottawa Senators");
        check("NBA Today","","The Pelicans host the Warriors tonight.","NBA Today");
        check("Formula 1 Racing","British Grand Prix at Silverstone","","F1 · British Grand Prix at Silverstone");
        check("UFC","Main card","","UFC · Main card");
        check("Golf","The Masters","","Golf · The Masters");
        check("Premier League","Arsenal vs Everton","","Premier League · Arsenal vs Everton");
        System.out.println("Verified sports guide details, tournament labels and original-title fallbacks.");
    }
}
