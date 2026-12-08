package net.streamnova.tv;

final class VideoQuality {
    static String label(int width,int height){
        if(width<=0||height<=0)return "";
        int w=Math.max(width,height),h=Math.min(width,height);
        String tier=w>=7680||h>=4320?"8K":w>=3840||h>=2160?"4K UHD":
            w>=1920||h>=1080?"Full HD":w>=1280||h>=720?"HD":h<=576?"SD":"";
        return width+"×"+height+(tier.isEmpty()?"":" · "+tier);
    }
}
