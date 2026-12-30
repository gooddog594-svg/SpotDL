package dev.medialink.app;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.net.URI;

public class MainActivity extends Activity {
    SharedPreferences prefs;
    LinearLayout root;
    EditText sources,title,quality,limit,spotifyInput;
    TextView status,spotifyText;
    ProgressBar progress;
    Button start,cancel,openSpotify,lookupSpotify;
    CheckBox permission;
    String spotifyLink="",spotifyTitle="",spotifyDetail="";
    int metadataGeneration=0;
    boolean routing=false;
    final Runnable routePasted=()->routeSpotify(false);
    boolean dark;
    int bg,fg,muted,panel,accent;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable refresh=new Runnable(){public void run(){renderState();handler.postDelayed(this,350);}};
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences(DownloadService.PREFS,MODE_PRIVATE);
        if(prefs.getBoolean("running",false)&&!DownloadService.active){
            prefs.edit().putBoolean("running",false).putInt("progress",0)
                .putString("status","Previous transfer interrupted. Retry to restart safely.").commit();
        }
        URI saved=MediaRules.spotify(prefs.getString("spotify",""));
        spotifyLink=saved==null?"":saved.toString();
        spotifyTitle=prefs.getString("spotify_title","");
        spotifyDetail=spotifyLink.isEmpty()?"":"Saved on this device.";
        build();
        if(state==null) incoming(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);incoming(intent);}
    @Override protected void onResume(){super.onResume();handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    void saveDraft(){
        if(sources==null)return;
        prefs.edit().putString("draft_sources",sources.getText().toString())
            .putString("draft_title",title.getText().toString()).putString("draft_quality",quality.getText().toString())
            .putString("draft_limit",limit.getText().toString()).apply();
    }
    @Override protected void onStop(){saveDraft();super.onStop();}
    @Override protected void onDestroy(){handler.removeCallbacks(routePasted);handler.removeCallbacks(refresh);super.onDestroy();}
    void build(){
        dark=prefs.getBoolean("dark",true);
        bg=Color.parseColor(dark?"#10191C":"#F2F7F6");
        fg=Color.parseColor(dark?"#E9F5F1":"#122725");
        muted=Color.parseColor(dark?"#A8BCB8":"#435F5B");
        panel=Color.parseColor(dark?"#203236":"#FFFFFF");
        accent=Color.parseColor(dark?"#86E4CE":"#176C5D");
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }
            return insets;
        });
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(20),dp(22),dp(28));
        scroll.addView(root);setContentView(scroll);
        TextView header=text("MediaLink",32,fg);header.setTypeface(null,Typeface.BOLD);root.addView(header);
        TextView sub=text("Authorized media transfers",15,muted);root.addView(sub);
        Switch mode=new Switch(this);mode.setText("Dark mode");mode.setTextColor(fg);mode.setChecked(dark);add(mode,10);
        mode.setOnCheckedChangeListener((v,checked)->{saveDraft();prefs.edit().putBoolean("dark",checked).apply();build();});
        section("Spotify links");
        add(text("Paste or share a link. View its public title and open Spotify for playback or offline listening.",13,muted),0);
        spotifyInput=field("Paste a Spotify link",spotifyLink,false);add(spotifyInput,8);
        lookupSpotify=button("Save link / look up title",true);add(lookupSpotify,6);
        lookupSpotify.setOnClickListener(v->{
            URI link=MediaRules.spotifyOnly(spotifyInput.getText().toString());
            if(link==null){toast("Enter a valid Spotify track, album, artist, playlist, show or episode link.");return;}
            saveSpotify(link,true);
        });
        spotifyText=text("",15,fg);add(spotifyText,10);
        openSpotify=button("Open in Spotify",false);add(openSpotify,4);
        openSpotify.setOnClickListener(v->{
            try{
                URI link=MediaRules.spotify(spotifyLink);
                if(link==null)throw new IllegalArgumentException();
                Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(link.toString()));
                i.setPackage("com.spotify.music");
                try{startActivity(i);}catch(ActivityNotFoundException ex){i.setPackage(null);startActivity(i);}
            } catch(Exception e){toast("No app available to open the Spotify link.");}
        });
        showSpotify();
        section("Download authorized files");
        add(text("Use a direct HTTPS audio or video file URL. Spotify playback links belong in the section above.",13,muted),0);
        title=field("File name (optional)",prefs.getString("draft_title",prefs.getString("title","")),false);add(title,0);
        sources=field("Direct HTTPS media URL",prefs.getString("draft_sources",prefs.getString("sources","")),true);add(sources,8);
        sources.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence v,int start,int count,int after){}
            public void onTextChanged(CharSequence v,int start,int before,int count){}
            public void afterTextChanged(Editable e){
                if(!routing){handler.removeCallbacks(routePasted);handler.postDelayed(routePasted,300);}
            }
        });
        add(text("For alternate qualities, put one source per line: quality number, space, URL. Use comparable numbers for the same media.",13,muted),6);
        add(text("Preferred quality (0 = best available)",13,muted),10);
        quality=numberField("Preferred quality (0 = best)",prefs.getString("draft_quality",Integer.toString(prefs.getInt("quality",0))));add(quality,8);
        add(text("Speed limit KiB/s (0 = unlimited)",13,muted),10);
        limit=numberField("Speed limit KiB/s (0 = unlimited)",prefs.getString("draft_limit",Integer.toString(prefs.getInt("limit",0))));add(limit,8);
        permission=new CheckBox(this);permission.setTextColor(fg);permission.setText("I have permission to download these files.");add(permission,8);
        start=button("Download / retry",true);add(start,6);start.setOnClickListener(v->begin());
        section("Transfer");
        status=text("",15,fg);add(status,0);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);add(progress,8);
        cancel=button("Cancel transfer",false);add(cancel,8);
        cancel.setOnClickListener(v->{if(DownloadService.active)startService(new Intent(this,DownloadService.class).setAction("cancel"));});
        add(text("Audio → Music   •   Video → Movies",13,muted),10);
        renderState();
        routeSpotify(false);
    }
    void incoming(Intent i) {
        if(i==null||!Intent.ACTION_SEND.equals(i.getAction()))return;
        String shared=i.getStringExtra(Intent.EXTRA_TEXT);
        if(shared==null)return;
        URI link=MediaRules.spotify(shared);
        if(link!=null){
            saveSpotify(link,true);
        } else if(!prefs.getBoolean("running",false)){
            try{URI u=MediaRules.direct(shared);sources.setText(u.toString());}
            catch(Exception e){toast("Share a Spotify link or an authorized direct media URL.");}
        }
    }
    boolean routeSpotify(boolean pressed){
        if(sources==null||routing)return false;
        URI link=MediaRules.spotifyOnly(sources.getText().toString());
        if(link==null)return false;
        routing=true;
        sources.setText("");
        routing=false;
        saveSpotify(link,true);
        saveDraft();
        toast("Spotify link moved to Spotify links. Open Spotify for playback.");
        return true;
    }
    void saveSpotify(URI link,boolean lookup){
        String next=link.toString();
        if(!next.equals(spotifyLink)){spotifyTitle="";metadataGeneration++;}
        spotifyLink=next;
        spotifyInput.setText(next);
        prefs.edit().putString("spotify",next).putString("spotify_title",spotifyTitle).apply();
        spotifyDetail="Saved on this device.";
        showSpotify();
        if(!lookup)return;
        int request=++metadataGeneration;
        spotifyDetail="Looking up public title…";showSpotify();
        new Thread(()->{
            String result="";
            try{result=SpotifyMetadata.fetchTitle(link);}catch(Exception ignored){}
            final String found=result;
            handler.post(()->{
                if(isDestroyed()||request!=metadataGeneration||!next.equals(spotifyLink))return;
                if(!found.isEmpty()){
                    spotifyTitle=found;
                    prefs.edit().putString("spotify_title",found).apply();
                    spotifyDetail="Saved • open in Spotify";
                }else spotifyDetail="Title unavailable. The link can still open in Spotify.";
                showSpotify();
            });
        },"Spotify-title").start();
    }
    void showSpotify(){
        URI link=MediaRules.spotify(spotifyLink);
        if(link==null)spotifyText.setText("No Spotify link saved.");
        else spotifyText.setText(MediaRules.spotifyKind(link)+(spotifyTitle.isEmpty()?"":" • "+spotifyTitle)+"\n"+spotifyDetail);
        openSpotify.setEnabled(link!=null);
    }
    void begin(){
        try{
            if(routeSpotify(true))return;
            if(DownloadService.active||prefs.getBoolean("running",false))return;
            if(!permission.isChecked())throw new IllegalArgumentException("Confirm that you have download permission.");
            String input=sources.getText().toString();
            int q=parse(quality),r=parse(limit);
            if(q>100000||r>1000000)throw new IllegalArgumentException("Quality or speed limit is too large.");
            MediaRules.candidates(input,q);
            String name=title.getText().toString().trim();
            if(name.isEmpty())name="Media-"+System.currentTimeMillis();
            saveDraft();
            if(!prefs.edit().putString("sources",input).putString("title",name).putInt("quality",q).putInt("limit",r)
                .putBoolean("running",true).putInt("progress",0).putString("status","Preparing download…").commit())
                throw new IllegalStateException("Could not save transfer state.");
            DownloadService.active=true;
            try{startForegroundService(new Intent(this,DownloadService.class));}
            catch(Exception ex){
                DownloadService.active=false;prefs.edit().putBoolean("running",false).putString("status","Could not start transfer.").commit();throw ex;
            }
            renderState();
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
        }catch(Exception e){toast(e.getMessage()==null?"Unable to start download.":e.getMessage());}
    }
    int parse(EditText f){String s=f.getText().toString().trim();return s.isEmpty()?0:Integer.parseInt(s);}
    void renderState(){
        if(status==null)return;
        boolean running=prefs.getBoolean("running",false);
        status.setText(prefs.getString("status","Ready to download."));
        int p=prefs.getInt("progress",0);progress.setIndeterminate(running&&p<0);
        if(p>=0)progress.setProgress(p);
        start.setEnabled(!running);cancel.setEnabled(running);
    }
    GradientDrawable shape(int c){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(12));return d;}
    TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;}
    void add(View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);root.addView(v,lp);}
    void section(String name){TextView v=text(name,20,fg);v.setTypeface(null,Typeface.BOLD);add(v,24);}
    EditText field(String hint,String value,boolean multiline){
        EditText e=new EditText(this);e.setTextColor(fg);e.setHintTextColor(muted);e.setTextSize(15);e.setHint(hint);e.setText(value);
        e.setBackground(shape(panel));e.setPadding(dp(14),dp(13),dp(14),dp(13));e.setSingleLine(!multiline);
        if(multiline){e.setMinLines(3);e.setMaxLines(7);e.setGravity(Gravity.TOP);e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);}
        return e;
    }
    EditText numberField(String hint,String value){EditText v=field(hint,value,false);v.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);return v;}
    Button button(String label,boolean primary){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(primary?(dark?bg:Color.WHITE):fg);b.setBackground(shape(primary?accent:panel));b.setMinHeight(dp(48));return b;}
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
}
