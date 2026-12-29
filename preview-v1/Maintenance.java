package net.streamnova.tv;

/** Network failures may contain an entire provider URL. Only display known values. */
final class Maintenance {
    static String message(Exception failure,String fallback){
        if(failure instanceof java.net.SocketTimeoutException)return "Provider connection timed out. Please retry.";
        if(failure instanceof java.net.UnknownHostException)return "Provider address unavailable. Check your connection.";
        String detail=failure.getMessage();
        if(detail==null)return fallback;
        switch(detail){
            case "Invalid IPTV server address":
            case "Provider channel list is too large":
            case "Provider returned an invalid channel list":
            case "Server did not return Xtream login data":
            case "Login rejected. Check username, password and server address.":
            case "Provider returned no Live TV channels":
            case "Subscription status: Expired":
            case "Subscription status: Disabled":
            case "Subscription status: Banned":
                return detail;
            default:
                return detail.matches("(The provider|Provider) returned HTTP [1-5][0-9]{2}")?detail:fallback;
        }
    }

    // One reconnect per tune. Rearm only after sustained uninterrupted playback.
    static final class Recovery {
        static final long STALL_MS=30000, STABLE_MS=90000;
        private boolean used;
        void reset(){used=false;}
        boolean claim(boolean active,boolean live,boolean started,boolean buffering,boolean wantsPlay,boolean seeking){
            if(used||!active||!live||!started||!buffering||!wantsPlay||seeking)return false;
            used=true;
            return true;
        }
    }
}
