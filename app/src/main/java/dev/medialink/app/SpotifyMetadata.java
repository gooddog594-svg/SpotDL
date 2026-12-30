package dev.medialink.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Public title metadata only. Never requests playback data or downloads audio. */
final class SpotifyMetadata {
    private SpotifyMetadata(){}
    static String fetchTitle(URI input) throws Exception {
        URI link=MediaRules.spotify(input.toString());
        if(link==null)throw new IllegalArgumentException("Invalid Spotify link");
        URL endpoint=new URL("https://open.spotify.com/oembed?url="+URLEncoder.encode(link.toString(),"UTF-8"));
        HttpURLConnection c=(HttpURLConnection)endpoint.openConnection();
        try{
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);c.setReadTimeout(6000);
            c.setRequestProperty("Accept","application/json");
            if(c.getResponseCode()!=200)throw new IOException("Title unavailable");
            String mime=c.getContentType();
            if(mime==null||!mime.toLowerCase(java.util.Locale.ROOT).startsWith("application/json"))throw new IOException("Unexpected response");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] b=new byte[4096];int n;
                while((n=in.read(b))!=-1){
                    if(out.size()+n>131072)throw new IOException("Response too large");
                    out.write(b,0,n);
                }
            }
            String title=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).optString("title","").trim();
            if(title.length()>250)title=title.substring(0,250);
            if(title.isEmpty())throw new IOException("No title");
            return title;
        }finally{c.disconnect();}
    }
}
