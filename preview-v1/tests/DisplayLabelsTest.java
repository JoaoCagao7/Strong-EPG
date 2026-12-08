package net.streamnova.tv;

public final class DisplayLabelsTest {
    private static void expect(String value,String wanted){
        if(!value.equals(wanted))throw new AssertionError(value+" != "+wanted);
    }
    public static void main(String[] args){
        expect(ChannelLabels.display("CA EN: CTV2 LONDON HD(R)"),"CTV2 LONDON HD(R)");
        expect(ChannelLabels.display("PT | RTP 2"),"RTP 2");
        expect(ChannelLabels.display("US: AMC HD"),"AMC HD");
        expect(ChannelLabels.display("US Open"),"US Open");
        expect(ChannelLabels.display("NHL | Boston vs Toronto"),"NHL | Boston vs Toronto");
        expect(ChannelLabels.country("CA FR: Sports"),"Canada");
        expect(ChannelLabels.country("4K | UHD"),"Other");
        expect(VideoQuality.label(0,0),"");
        expect(VideoQuality.label(720,480),"720×480 · SD");
        expect(VideoQuality.label(1280,720),"1280×720 · HD");
        expect(VideoQuality.label(1920,1080),"1920×1080 · Full HD");
        expect(VideoQuality.label(3840,1600),"3840×1600 · 4K UHD");
    }
}
