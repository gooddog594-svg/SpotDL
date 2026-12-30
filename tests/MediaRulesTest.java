package dev.medialink.app;
public class MediaRulesTest {
    static int count=0;
    static void yes(boolean value){count++;if(!value)throw new AssertionError("Check "+count);}
    static void reject(Runnable r){count++;try{r.run();throw new AssertionError("Expected rejection "+count);}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        String a="https://example.org/low.mp3",b="https://example.org/high.mp3",c="https://example.org/mid.mp3";
        yes(MediaRules.candidates("128 "+a+"\n320 "+b+"\n192 "+c,0).get(0).quality==320);
        yes(MediaRules.candidates("128 "+a+"\n320 "+b+"\n192 "+c,192).get(0).quality==192);
        yes(MediaRules.candidates("128 "+a+"\n320 "+b,256).get(0).quality==320);
        yes(MediaRules.candidates("128 "+a+"\n320 "+b,128).get(1).quality==320);
        yes(MediaRules.candidates(a,0).size()==1);
        reject(()->MediaRules.direct("https://open.spotify.com/track/a"));
        reject(()->MediaRules.direct("https://a.googlevideo.com/a"));
        reject(()->MediaRules.direct("https://spotify.com./a"));
        reject(()->MediaRules.direct("http://example.org/a"));
        reject(()->MediaRules.direct("https://user@example.org/a"));
        reject(()->MediaRules.direct("file:///sdcard/a"));
        reject(()->MediaRules.candidates("",0));
        reject(()->MediaRules.candidates("-1 "+a,0));
        yes(MediaRules.spotify("Listen: https://open.spotify.com/track/123?si=abc")!=null);
        yes(MediaRules.spotify("https://open.spotify.com.evil.org/a")==null);
        yes(MediaRules.spotify("https://spotify.link/abc")!=null);
        yes(MediaRules.extension("audio/mpeg; charset=binary").equals(".mp3"));
        yes(MediaRules.extension("video/mp4").equals(".mp4"));
        reject(()->MediaRules.extension("text/html"));
        reject(()->MediaRules.extension("application/vnd.apple.mpegurl"));
        yes(!MediaRules.filename("../../bad/name",".mp3").contains("/"));
        yes(MediaRules.filename("track.MP3",".mp3").equals("track.MP3"));
        yes(MediaRules.spotify("https://open.spotify.com/intl-gb/track/123?si=tracking").toString().equals("https://open.spotify.com/track/123"));
        yes(MediaRules.spotify("https://open.spotify.com/album/abc#fragment").toString().equals("https://open.spotify.com/album/abc"));
        yes(MediaRules.spotify("https://open.spotify.com/playlist/abc")!=null);
        yes(MediaRules.spotify("https://open.spotify.com/unknown/abc")==null);
        yes(MediaRules.spotify("https://open.spotify.com/track/abc/extra")==null);
        yes(MediaRules.spotifyOnly("Listen: https://open.spotify.com/track/123")!=null);
        yes(MediaRules.spotifyOnly("https://example.org/a.mp3 https://open.spotify.com/track/123")==null);
        yes(MediaRules.spotifyKind(MediaRules.spotify("https://open.spotify.com/album/abc")).equals("Spotify album"));
        yes(MediaRules.spotifyKind(MediaRules.spotify("https://spotify.link/abc")).equals("Spotify link"));
        reject(()->MediaRules.candidates("https://open.spotify.com/track/123",0));
        System.out.println(count+" assertions passed");
    }
}
