package dev.medialink.app;

import java.net.URI;
import java.util.*;
import java.util.regex.*;

final class MediaRules {
    static final class Candidate {
        final int quality;
        final URI uri;
        Candidate(int quality, URI uri) { this.quality = quality; this.uri = uri; }
    }

    static boolean domain(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
    static URI direct(String text) {
        URI uri = URI.create(text.trim());
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null ||
                uri.getFragment() != null) throw new IllegalArgumentException("Use a direct HTTPS media URL.");
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length()-1);
        for (String denied : new String[]{"spotify.com","spotifycdn.com","scdn.co","pscdn.co","spotifycdn.net",
                "youtube.com","youtu.be","googlevideo.com","ytimg.com","youtube-nocookie.com","spotify.link"}) {
            if (domain(host, denied)) throw new IllegalArgumentException("Streaming service links cannot be downloaded.");
        }
        return uri;
    }
    static URI spotify(String text) {
        if(text==null) return null;
        Matcher m=Pattern.compile("(?<![A-Za-z0-9_/@.])https://(?:open\\.spotify\\.com|spotify\\.link)/[^\\s<>]+",Pattern.CASE_INSENSITIVE).matcher(text);
        while(m.find()){
            try {
                URI u=URI.create(m.group().replaceAll("[),.]+$",""));
                String host=u.getHost();
                if(host==null || u.getUserInfo()!=null || u.getPort()!=-1) continue;
                if(host.equalsIgnoreCase("spotify.link") && u.getPath().matches("/[A-Za-z0-9_-]+/?"))
                    return URI.create("https://spotify.link"+u.getPath());
                if(!host.equalsIgnoreCase("open.spotify.com"))continue;
                Matcher path=Pattern.compile("/(?:intl-[a-zA-Z-]+/)?(track|album|playlist|artist|episode|show)/([A-Za-z0-9]{1,64})/?").matcher(u.getPath());
                if(path.matches())return URI.create("https://open.spotify.com/"+path.group(1)+"/"+path.group(2));
            }catch(IllegalArgumentException ignored){}
        }
        return null;
    }
    static URI spotifyOnly(String text){
        if(text==null)return null;
        Matcher urls=Pattern.compile("https?://",Pattern.CASE_INSENSITIVE).matcher(text);
        int count=0;
        while(urls.find())count++;
        return count==1?spotify(text):null;
    }
    static String spotifyKind(URI link) {
        if(link==null)return "";
        if("spotify.link".equals(link.getHost()))return "Spotify link";
        String type=link.getPath().split("/")[1];
        return "Spotify "+type;
    }
    static List<Candidate> candidates(String text, int preferred) {
        List<Candidate> result = new ArrayList<>();
        for (String line: text.split("\\R")) {
            line=line.trim();
            if(line.isEmpty()) continue;
            String[] split=line.split("\\s+",2);
            int q=0; String url=line;
            if(split.length==2) { q=Integer.parseInt(split[0]); url=split[1]; }
            if(q<0 || q>100000) throw new IllegalArgumentException("Quality must be 0 to 100000.");
            result.add(new Candidate(q,direct(url)));
        }
        if(result.isEmpty()) throw new IllegalArgumentException("Enter at least one direct media URL.");
        if(result.size()>20) throw new IllegalArgumentException("Enter at most 20 sources.");
        result.sort((a,b) -> {
            if(preferred>0 && (a.quality==preferred)!=(b.quality==preferred)) return a.quality==preferred ? -1:1;
            return Integer.compare(b.quality,a.quality);
        });
        return result;
    }
    static String extension(String mime) {
        switch(mime.toLowerCase(Locale.ROOT).split(";",2)[0].trim()) {
            case "audio/mpeg": return ".mp3";
            case "audio/mp4": case "audio/x-m4a": return ".m4a";
            case "audio/aac": return ".aac";
            case "audio/flac": case "audio/x-flac": return ".flac";
            case "audio/wav": case "audio/x-wav": case "audio/wave": return ".wav";
            case "audio/ogg": return ".ogg";
            case "audio/opus": return ".opus";
            case "video/mp4": return ".mp4";
            case "video/webm": return ".webm";
            default: throw new IllegalArgumentException("Source did not return a supported audio or video file.");
        }
    }
    static String filename(String title, String ext) {
        String safe=title.replaceAll("[^\\p{L}\\p{N} ._-]","_").replaceAll("^\\.+","").trim();
        if(safe.isEmpty()) safe="Media";
        if(safe.length()>80) safe=safe.substring(0,80);
        if(safe.toLowerCase(Locale.ROOT).endsWith(ext)) return safe;
        return safe+ext;
    }
}
