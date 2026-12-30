package com.sucerry.friends;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.webkit.CookieManager;
import android.widget.*;
import java.net.*;
import java.security.*;
import java.util.concurrent.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import android.util.Base64;

public class MainActivity extends Activity {
    private static final String URL = ServerAddress.LOCAL;
    private static final String DEFAULT_COMMAND="cd ~/SillyTavern && SILLYTAVERN_BROWSERLAUNCH_ENABLED=false bash start.sh";
    private String serverUrl=URL;
    private Button termuxLaunch;
    private boolean autoBioAttempted;
    private JellyPinView pinPanel;
    private static final String TERMUX_SERVICE="com.termux.app.RunCommandService";
    private static final String TERMUX_PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String HOME = "/data/data/com.termux/files/home";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private FrameLayout root, content, curtain;
    private long connectAt, webInitMs, probeMs, visibleMs=-1, finishMs=-1;
    private int consoleErrors, consoleWarnings;
    private final java.util.LinkedHashMap<String, LogEntry> consoleLog=new java.util.LinkedHashMap<>();
    private static final class LogEntry { String first,last; int count=1; LogEntry(String t){first=last=t;} }
    private void recordLog(ConsoleMessage msg){
        String key=msg.messageLevel()+" "+redact(msg.sourceId())+":"+msg.lineNumber()+"\n"+redact(msg.message());
        String now=consoleClock.format(new java.util.Date()); LogEntry e=consoleLog.remove(key);
        if(e==null)e=new LogEntry(now);else{e.count++;e.last=now;}
        consoleLog.put(key,e);if(consoleLog.size()>120)consoleLog.remove(consoleLog.keySet().iterator().next());
    }
    private String groupedLogs(){StringBuilder b=new StringBuilder();for(java.util.Map.Entry<String,LogEntry> item:consoleLog.entrySet()){LogEntry e=item.getValue();if(b.length()>0)b.append("\n\n");b.append(e.first);if(e.count>1)b.append(" – ").append(e.last).append(" · × ").append(e.count).append("회");b.append(" ").append(item.getKey());}return b.length()==0?"기록 없음":b.toString();}
    private String speechSupport="확인 전";
    private void checkSpeechSupport(){final WebView target=web;if(target==null)return;target.evaluateJavascript("typeof SpeechSynthesisUtterance === 'function' && typeof speechSynthesis !== 'undefined'",r->{if(target==web&&!destroyed)speechSupport="true".equals(r)?"지원 감지":"시스템 TTS API 미지원 · 다른 TTS 제공자 사용 가능 여부 확인";});}
    private void refreshPage(){if(!available())return;if(web==null||!loaded||!isCurrentOrigin(web.getUrl())){Toast.makeText(this,"실리테번 연결 후 새로고침해 줘.",Toast.LENGTH_SHORT).show();return;}track(new AlertDialog.Builder(this,dialogStyle()).setTitle("화면 새로고침").setMessage("작성 중인 입력이나 생성 중인 답변이 있다면 먼저 완료해 줘. 서버는 재시작하지 않아.").setPositiveButton("새로고침",(d,w)->{if(available()&&web!=null&&loaded&&isCurrentOrigin(web.getUrl())){speechSupport="확인 전";reloadWithReadingPosition();}}).setNegativeButton("취소",null).create());}

    private void reloadWithReadingPosition(){
        final WebView target=web;final long nav=navigationAt;final boolean[] done={false};
        Runnable reload=()->{if(done[0])return;done[0]=true;if(available()&&target==web&&loaded&&nav==navigationAt&&isCurrentOrigin(target.getUrl()))target.reload();};
        ui.postDelayed(reload,800);
        target.evaluateJavascript("window.__sucerryReading?.flush()",result->{ui.removeCallbacks(reload);reload.run();});
    }

    private final java.text.SimpleDateFormat consoleClock=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT);
    private long navigationAt=-1;
    private FrameLayout menu;

    // Cherry Phone 0.2.7. Only the top-level local page can supply a request.
    // No JavascriptInterface, file URLs, network requests or microphone input.
    private android.speech.tts.TextToSpeech cpEngine;
    private java.io.File cpFile;
    private String cpNonce;
    private int cpPage,cpMenuSeq;
    private final java.util.LinkedHashMap<String,byte[]> cpAudio=new java.util.LinkedHashMap<>();
    private byte[] cpExport;
    private boolean cpValid(WebView target,int page){
        return page==cpPage&&web==target&&target!=null&&!destroyed&&loaded&&!pageFailed&&isCurrentOrigin(target.getUrl());
    }
    private void cpMenu(WebView target){
        int page=cpPage,seq=++cpMenuSeq;
        if(!cpValid(target,page))return;
        target.evaluateJavascript("!!document.querySelector('#cp-root:not([hidden]),#cp-live27.expanded')",answer->{
            if(seq==cpMenuSeq&&cpValid(target,page))menu.setVisibility("true".equals(answer)?View.INVISIBLE:View.VISIBLE);
        });
    }
    private void cpStop(){
        cpNonce=null;
        if(cpEngine!=null){cpEngine.stop();cpEngine.shutdown();cpEngine=null;}
        if(cpFile!=null){cpFile.delete();cpFile=null;}
    }
    private void cpReset(){
        if(chooser!=null){ValueCallback<Uri[]> old=chooser;chooser=null;pickView=null;pendingPick=null;waitingPick=false;try{old.onReceiveValue(null);}catch(RuntimeException ignored){}}
        cpPage++;cpMenuSeq++;cpStop();cpAudio.clear();cpExport=null;
        if(menu!=null)menu.setVisibility(View.VISIBLE);
    }
    private void cpReturn(WebView target,int page,String token,byte[] wav,String base64){
        if(!token.equals(cpNonce)||!cpValid(target,page))return;
        cpStop();
        if(wav==null&&available())note("음성 합성 실패 · 기기의 TTS 엔진과 언어팩을 확인해 줘.");
        if(wav!=null){
            if(cpAudio.size()>=8)cpAudio.remove(cpAudio.keySet().iterator().next());
            cpAudio.put(token,wav);
        }
        target.evaluateJavascript("window.__cp27Voice?.done('"+token+"','"+base64+"')",null);
    }
    private void cpSpeak(WebView target,int page,String token,String words,String lang){
        if(token.equals(cpNonce))return;
        cpStop();cpNonce=token;
        Runnable fail=()->cpReturn(target,page,token,null,"");
        ui.postDelayed(fail,28000);
        try{
            cpEngine=new android.speech.tts.TextToSpeech(getApplicationContext(),status->ui.post(()->{
                if(!token.equals(cpNonce)||!cpValid(target,page))return;
                try{
                    if(status!=android.speech.tts.TextToSpeech.SUCCESS||cpEngine==null||
                        cpEngine.setLanguage(java.util.Locale.forLanguageTag(lang))<0){fail.run();return;}
                    final java.io.File file=java.io.File.createTempFile("cp27_",".wav",getCacheDir());
                    cpFile=file;
                    cpEngine.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
                        @Override public void onStart(String id){}
                        @Override public void onError(String id){ui.post(fail);}
                        @Override public void onDone(String id){
                            try(java.io.FileInputStream input=new java.io.FileInputStream(file)){
                                long length=file.length();
                                if(length<46||length>4600000){ui.post(fail);return;}
                                byte[] wav=new byte[(int)length];
                                new java.io.DataInputStream(input).readFully(wav);
                                String b64=Base64.encodeToString(wav,Base64.NO_WRAP);
                                ui.post(()->cpReturn(target,page,token,wav,b64));
                            }catch(Exception ex){ui.post(fail);}
                        }
                    });
                    if(cpEngine.synthesizeToFile(words,new Bundle(),file,token)!=android.speech.tts.TextToSpeech.SUCCESS)fail.run();
                }catch(Exception ex){fail.run();}
            }));
        }catch(Exception ex){fail.run();}
    }
    private boolean cpMessage(WebView target,String m){
        if(!"SUCERRY_CP27_VISIBILITY".equals(m)&&!"SUCERRY_CP27_READ".equals(m)&&!"SUCERRY_CP27_SAVE".equals(m))return false;
        final int page=cpPage;
        if(!cpValid(target,page))return true;
        if("SUCERRY_CP27_VISIBILITY".equals(m)){cpMenu(target);return true;}
        if(!available())return true;
        if("SUCERRY_CP27_SAVE".equals(m)){
            target.evaluateJavascript("window.__cp27Export||''",raw->{
                if(!cpValid(target,page)||!available()||cpExport!=null)return;
                try{
                    String id=new org.json.JSONTokener(raw).nextValue().toString();
                    cpExport=cpAudio.get(id);if(cpExport==null){Toast.makeText(this,"다시 재생 후 저장해 주세요.",Toast.LENGTH_SHORT).show();return;}
                    Intent pick=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/wav");
                    pick.putExtra(Intent.EXTRA_TITLE,"CherryPhone-"+System.currentTimeMillis()+".wav");
                    startActivityForResult(pick,427);
                }catch(Exception ex){cpExport=null;Toast.makeText(this,"저장 창을 열 수 없어요.",Toast.LENGTH_SHORT).show();}
            });
        }else target.evaluateJavascript("window.__cp27Voice||null",raw->{
            if(!cpValid(target,page)||!available())return;
            try{
                org.json.JSONObject q=new org.json.JSONObject(raw);
                String id=q.getString("id"),t=q.getString("text"),lang=q.getString("lang");
                if(id.matches("[a-zA-Z0-9-]{8,64}")&&t.length()>0&&t.length()<=2000&&lang.matches("ko-KR|en-US|ja-JP|zh-CN"))
                    cpSpeak(target,page,id,t,lang);
            }catch(Exception ignored){}
        });
        return true;
    }
    private void cpSaveAudio(int result,Intent data){
        byte[] copy=cpExport;cpExport=null;
        if(copy==null||result!=RESULT_OK||data==null||data.getData()==null||!"content".equals(data.getData().getScheme()))return;
        Uri dest=data.getData();
        io.execute(()->{
            try(java.io.OutputStream out=getContentResolver().openOutputStream(dest)){
                if(out==null)throw new java.io.IOException();out.write(copy);
            }catch(Exception ex){ui.post(()->{if(!destroyed)Toast.makeText(this,"저장하지 못했어요.",Toast.LENGTH_SHORT).show();});}
        });
    }


    private View updateDot;
    private UpdateManager updater;
    private ReplyNotifications replies;
    
    static final String VERSION=BuildConfig.VERSION_NAME;
    private ChatCapture capture;
    private long backgroundAt=-1;
    private android.os.CancellationSignal bioCancel;
    private static final int[] LOCK_MIN={0,1,5,10,30};
    private static final String[] VIEW_NAMES={"작게","기본","조금 크게","크게"};
    private static final int[] VIEW_SIZES={90,100,110,120};
    private final ExecutorService cookieIo = Executors.newSingleThreadExecutor();
    private AlertDialog settingsDialog;
    private ChatMemory chatMemory;
    private WebView web;
    private TextView status;
    private Button retry;
    private LinearLayout loading;
    private JumpPoster jumpPoster;
    private boolean waitingForServer;
    private void syncPoster(){if(jumpPoster!=null)jumpPoster.play(waitingForServer&&foreground&&!locked&&!destroyed);}
    private boolean locked, started, destroyed, foreground, requestedStart, loaded, pageFailed;
    private volatile int connectionAttempt;
    private ValueCallback<Uri[]> chooser;
    private static final int BG=0xfff7eff2, INK=0xff75536a;
    private int themeIndex=0; private ImageView menuHeart; private android.graphics.drawable.GradientDrawable badgeShape;
    private int tone(int color){return FriendsTheme.color(themeIndex,color);}
    int dialogStyle(){return FriendsTheme.dialog(themeIndex);}
    private void applyNativeTheme(){
        if(root!=null)root.setBackgroundColor(tone(BG)); if(loading!=null)loading.setBackgroundColor(tone(BG)); if(status!=null)status.setTextColor(tone(INK));
        if(menuHeart!=null)menuHeart.setImageResource(FriendsTheme.icon(themeIndex));
        if(badgeShape!=null){badgeShape.setColor(tone(0xffd85e91));badgeShape.setStroke(dp(1),tone(0xfffff4fa));}
        getWindow().setStatusBarColor(tone(BG));getWindow().setNavigationBarColor(tone(BG));
    }
    private void firstServer(){prefs.edit().putBoolean("themeChosen",true).apply();showStatus("서버 선택에서 내 실리테번을 연결해 줘.",false);serverSettings();}
    private void themeSettings(){themeSettings(false);}
    private void themeSettings(boolean first){
        paperPanel("테마",list->{LinearLayout section=paperSection(list,"원하는 테마를 선택해 줘.");
            for(int i=0;i<3;i++){final int n=i; LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(72));row.setPadding(dp(8),dp(5),dp(8),dp(5));
                ImageView preview=new ImageView(this);preview.setImageResource(headerArt(i));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);row.addView(preview,new LinearLayout.LayoutParams(dp(90),dp(52)));
                TextView label=paperText(FriendsTheme.NAMES[i]+(themeIndex==i?"  ✓":""),16,tone(0xff654c60));label.setPadding(dp(12),0,0,0);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));section.addView(row,new LinearLayout.LayoutParams(-1,-2));
                row.setContentDescription(FriendsTheme.NAMES[i]+(themeIndex==i?" 선택됨":""));row.setOnClickListener(v->{themeIndex=n;prefs.edit().putInt("friendsTheme",n).putBoolean("themeChosen",true).apply();applyNativeTheme();afterSettings(first?this::firstServer:this::settings);});}
            section.addView(paperText("앱 설정과 잠금 화면에 적용돼. 실리테번 자체 테마는 바뀌지 않아.",12,tone(0xff986b86)));},first?this::firstServer:this::settings);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("sucerry_friends", MODE_PRIVATE);
        themeIndex=FriendsTheme.valid(prefs.getInt("friendsTheme",0));
        prefs.edit().remove("serverGate").remove("labChat").remove("labPanels").remove("labInput").putInt("mode",PinFormat.migrateMode(prefs.getInt("mode",0))).apply();
        String saved=prefs.getString("serverUrl",URL);String normalized=ServerAddress.normalize(saved);
        serverUrl=normalized==null?URL:normalized;
        if(!URL.equals(serverUrl)&&!hasProfile(serverUrl))serverUrl=URL;
        if(!prefs.contains("viewerSize")){int old=prefs.getInt("viewerZoom",100);prefs.edit().putInt("viewerSize",old<95?0:old<105?1:old<115?2:3).apply();}
        if(Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(false);
        if(Build.VERSION.SDK_INT<33 || prefs.getBoolean("secureScreen",false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root=new FrameLayout(this); root.setBackgroundColor(tone(BG));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());if(v.getPaddingLeft()!=i.left||v.getPaddingTop()!=i.top||v.getPaddingRight()!=i.right||v.getPaddingBottom()!=i.bottom)v.setPadding(i.left,i.top,i.right,i.bottom);}
            return insets;
        });
        content=new FrameLayout(this);root.addView(content,new FrameLayout.LayoutParams(-1,-1));
        menu=new FrameLayout(this);menu.setContentDescription("SUCERRY 앱 설정 (드래그하여 이동)");
        menuHeart=new ImageView(this);menuHeart.setImageResource(FriendsTheme.icon(themeIndex));menuHeart.setScaleType(ImageView.ScaleType.FIT_CENTER);menu.addView(menuHeart,new FrameLayout.LayoutParams(-1,-1));
        updateDot=new View(this);android.graphics.drawable.GradientDrawable dot=new android.graphics.drawable.GradientDrawable();dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);dot.setColor(tone(0xffd85e91));dot.setStroke(dp(1),tone(0xfffff4fa));badgeShape=dot;updateDot.setBackground(dot);FrameLayout.LayoutParams dotParams=new FrameLayout.LayoutParams(dp(9),dp(9),Gravity.TOP|Gravity.RIGHT);dotParams.topMargin=dp(2);dotParams.rightMargin=dp(2);menu.addView(updateDot,dotParams);updateDot.setVisibility(View.GONE);
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.TOP|Gravity.RIGHT);mp.topMargin=dp(prefs.getInt("menuY",85));mp.rightMargin=dp(3);root.addView(menu,mp);
        menu.setOnClickListener(v->settings()); menu.setOnTouchListener(new View.OnTouchListener(){float y;boolean moving;int initial;
            public boolean onTouch(View v,android.view.MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){y=e.getRawY();moving=false;initial=((FrameLayout.LayoutParams)v.getLayoutParams()).topMargin;return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){if(Math.abs(e.getRawY()-y)>dp(8))moving=true;if(moving){FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();lp.topMargin=Math.max(0,Math.min(root.getHeight()-root.getPaddingTop()-root.getPaddingBottom()-dp(40),initial+(int)(e.getRawY()-y)));v.setLayoutParams(lp);}return true;}
            if(e.getAction()==MotionEvent.ACTION_UP){if(moving)prefs.edit().putInt("menuY",Math.round(((FrameLayout.LayoutParams)v.getLayoutParams()).topMargin/getResources().getDisplayMetrics().density)).apply();else v.performClick();return true;}return true;}});
        setContentView(root);root.requestApplyInsets();
        updater=new UpdateManager(this,prefs);replies=new ReplyNotifications(this,prefs);chatMemory=new ChatMemory(this,prefs);
        warmViewerAssets();createLoading();applyNativeTheme();
        locked=prefs.contains("pinHash"); if(locked) showLock(false); else showLock(true);
    }
    private static final String KEYBOARD_PREF="keyboardGuardV2";
    private static boolean isKeyboardExtension(String path){
        String lower=path.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith("/scripts/extensions/third-party/st-keyboard-guard/index.js")
            || lower.endsWith("/scripts/extensions/third-party/st-keyboard-guard-main/index.js");
    }
    private WebResourceResponse keyboardConflict(WebResourceRequest request){
        Uri address=request.getUrl();
        String path=address.getPath();
        if(request.isForMainFrame()||path==null||!path.endsWith("/index.js")||
                !isKeyboardExtension(path)||
                !local(address)||!prefs.getBoolean(KEYBOARD_PREF,true))return null;
        // Only the known duplicate script is skipped inside this viewer.
        return new WebResourceResponse("application/javascript","UTF-8",200,"OK",
                java.util.Collections.singletonMap("Cache-Control","no-store"),
                new java.io.ByteArrayInputStream(new byte[0]));
    }
    private void suspendKeyboard(){
        if(web!=null && loaded && !destroyed && prefs.getBoolean(KEYBOARD_PREF,true) && isCurrentOrigin(web.getUrl()))
            web.evaluateJavascript("window.__sucerryKeyboardGuard?.suspend()",null);
    }
    private volatile String selectionSource,guardSource;
    private String readViewerAsset(String file) {
        try(java.io.InputStream in=getAssets().open(file);
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];
            for(int n;(n=in.read(buffer))!=-1;)bytes.write(buffer,0,n);
            return bytes.toString("UTF-8");
        }catch(java.io.IOException ignored){return null;}
    }
    private void warmViewerAssets(){
        cookieIo.execute(()->{
            if(guardSource==null)guardSource=readViewerAsset("keyboard-guard.js");
            if(selectionSource==null)selectionSource=readViewerAsset("sucerry-select.js");
        });
    }
    private void finishViewer(WebView target){
        final int page=cpPage;
        target.evaluateJavascript("""
            (()=>{
                window.__cp27AndroidAudio=true;
                if(window.__suBoot126)return;
                const boot=window.__suBoot126={hook:Math.round(performance.now())};
                let delay=80,timer=0;
                const stop=()=>{clearTimeout(timer);window.removeEventListener('pagehide',stop)};
                const scan=()=>{
                    const now=Math.round(performance.now());
                    const c=window.SillyTavern?.getContext?.();
                    if(!boot.characters&&c?.characters?.length)boot.characters=now;
                    const box=document.getElementById('chat');
                    const row=box?.querySelector('.mes[mesid]');
                    if(!boot.first&&row)boot.first=now;
                    if(!boot.chat&&row&&c?.chat?.length&&(c.chatId||c.getCurrentChatId?.())&&
                        (c.groupId!=null||c.characterId!=null)&&!box.querySelector('.welcomeRecent')){
                        boot.chat=now;
                        requestAnimationFrame(()=>requestAnimationFrame(()=>{boot.frame=Math.round(performance.now())}));
                    }
                    if((boot.chat&&boot.characters)||now-boot.hook>=30000){stop();return}
                    timer=setTimeout(scan,delay);delay=Math.min(500,delay+50);
                };
                window.addEventListener('pagehide',stop);
                scan();
            })()
            """,null);
        // Preserve early chat events; postpone optional UI work to later frames.
        chatMemory.attach(target);
        target.postOnAnimation(()->{
            if(!cpValid(target,page))return;
            replies.attach(target);
            cpMenu(target);
        });
        ui.postDelayed(()->{
            if(!cpValid(target,page))return;
            String source=selectionSource;
            if(source!=null)target.evaluateJavascript(source,null);
            else cookieIo.execute(()->{
                selectionSource=readViewerAsset("sucerry-select.js");
                ui.post(()->{if(cpValid(target,page)&&selectionSource!=null)target.evaluateJavascript(selectionSource,null);});
            });
        },160);
        ui.postDelayed(()->{if(cpValid(target,page))checkSpeechSupport();},450);
    }

    private void applyKeyboardGuard(WebView target){
        if(target==null||target!=web||!loaded||pageFailed||destroyed||!isCurrentOrigin(target.getUrl()))return;
        if(!prefs.getBoolean(KEYBOARD_PREF,true)){
            target.evaluateJavascript("window.__sucerryKeyboardGuard?.dispose()",null);
            return;
        }
        if(guardSource==null){
            final int page=cpPage;
            cookieIo.execute(()->{
                if(guardSource==null)guardSource=readViewerAsset("keyboard-guard.js");
                ui.post(()->{if(cpValid(target,page)&&guardSource!=null)applyKeyboardGuard(target);});
            });
            return;
        }
        target.evaluateJavascript(guardSource+";window.__sucerryKeyboardGuard.closeOnSend="+prefs.getBoolean("closeOnSend",true)+";",null);
    }
    private void createWeb(){
        long init=SystemClock.elapsedRealtime();
        web=new WebView(this); content.addView(web,0,new FrameLayout.LayoutParams(-1,-1));
        if(Build.VERSION.SDK_INT>=33){
            WebView target=web;
            capture=new ChatCapture(target,()->!locked&&cpValid(target,cpPage)&&!prefs.getBoolean("secureScreen",false)
                &&(getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0&&settingsDialog==null);
        }
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings s=web.getSettings(); s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);s.setUseWideViewPort(false);s.setSupportZoom(false);s.setBuiltInZoomControls(false);s.setDisplayZoomControls(false);s.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                Uri u=r.getUrl();
                if("http".equalsIgnoreCase(u.getScheme())&&!local(u))return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
                return keyboardConflict(r);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&!local(r.getUrl());}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){if(destroyed||v!=web)return;cpReset();replies.detach();chatMemory.detach();if(!local(Uri.parse(url))){v.stopLoading();pageFailed=true;loaded=false;showStatus("등록된 서버 외부로 이동하는 연결을 차단했어.",true);return;}pageFailed=false;loaded=false;navigationAt=SystemClock.elapsedRealtime();visibleMs=-1;finishMs=-1;consoleErrors=0;consoleWarnings=0;consoleLog.clear();}
            @Override public void onPageCommitVisible(WebView v,String url){if(!destroyed&&v==web&&!pageFailed&&local(Uri.parse(url))){if(visibleMs<0&&navigationAt>=0)visibleMs=SystemClock.elapsedRealtime()-navigationAt;}}
            @Override public void onPageFinished(WebView v,String url){if(destroyed||v!=web||pageFailed||loaded||!local(Uri.parse(url)))return; loaded=true;if(navigationAt>=0)finishMs=SystemClock.elapsedRealtime()-navigationAt;waitingForServer=false;syncPoster();loading.setVisibility(View.GONE);applyPerformance();applyKeyboardGuard(v);finishViewer(v);if(!destroyed)cookieIo.execute(()->{try{CookieManager.getInstance().flush();}catch(Exception ignored){}});}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(!destroyed&&v==web&&r.isForMainFrame()){pageFailed=true;loaded=false;replies.detach();chatMemory.detach();showStatus("☠️ 연결이 끊겼어. 서버를 확인해 줘.",true);}}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                if(v==web){connectionAttempt++;loaded=false;pageFailed=true;replies.detach();chatMemory.detach();web=null;
                    if(chooser!=null){try{chooser.onReceiveValue(null);}catch(RuntimeException ignored){}chooser=null;}
                    content.removeView(v);v.destroy();if(!destroyed)showStatus("☠️ 화면 연결이 종료됐어. 다시 연결해 줘.",true);
                }else{if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);v.destroy();}
                return true;
            }
            @Override public void onReceivedHttpAuthRequest(WebView v,HttpAuthHandler h,String host,String realm){
                String expected=Uri.parse(serverUrl).getHost();if(v!=web||host==null||!host.equalsIgnoreCase(expected)||locked||!foreground||(v.getUrl()!=null&&!isCurrentOrigin(v.getUrl()))){h.cancel();return;}
                LinearLayout fields=new LinearLayout(MainActivity.this);fields.setOrientation(1);fields.setPadding(dp(20),0,dp(20),0);EditText user=new EditText(MainActivity.this),pass=new EditText(MainActivity.this);user.setHint("서버 아이디");pass.setHint("서버 비밀번호");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);fields.addView(user);fields.addView(pass);
                track(new AlertDialog.Builder(MainActivity.this,dialogStyle()).setTitle("실리테번 로그인").setMessage("등록한 서버: "+expected+"\n이 서버의 로그인 요청인지 확인해 줘.").setView(fields).setPositiveButton("로그인",(d,w)->h.proceed(user.getText().toString(),pass.getText().toString())).setNegativeButton("취소",(d,w)->h.cancel()).setOnCancelListener(d->h.cancel()).create());
            }
        });
        final WebView sourceWeb=web;
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onConsoleMessage(ConsoleMessage msg){if(cpMessage(sourceWeb,msg.message()))return true;if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR||msg.messageLevel()==ConsoleMessage.MessageLevel.WARNING){if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR)consoleErrors++;else consoleWarnings++;
                if(sourceWeb==web&&!destroyed)recordLog(msg);}return true;}
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> callback,FileChooserParams p){return pickFiles(v,callback,p);}
        });
        webInitMs=SystemClock.elapsedRealtime()-init;
    }
    private int pickId=500;
    private boolean many, waitingPick;
    private Uri[] pendingPick;
    private WebView pickView;
    private int pickPage;
    private boolean pickFiles(WebView v,ValueCallback<Uri[]> cb,WebChromeClient.FileChooserParams p){
        if(!available()||!cpValid(v,cpPage)||chooser!=null)return false;
        String types=String.join(",",p.getAcceptTypes()==null?new String[0]:p.getAcceptTypes()).toLowerCase(java.util.Locale.ROOT);
        boolean photos=!types.trim().isEmpty();
        for(String kind:types.split(",")){
            String mime=kind.trim();
            if(!mime.startsWith("image/")&&!mime.matches("[.](png|jpe?g|webp|gif|heic)"))photos=false;
        }
        many=p.getMode()==WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        pickPage=cpPage;pickView=v;chooser=cb;waitingPick=false;pendingPick=null;
        pickId=pickId>=65000?500:pickId+1;
        for(String act:new String[]{Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT}){
            Intent i=new Intent(act).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(photos?"image/*":"*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,many)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(i,pickId);return true;}catch(ActivityNotFoundException|SecurityException ignored){}
        }
        chooser=null;pickView=null;note("파일 선택기를 열 수 없어.");return false;
    }
    private void receivePick(int result,Intent data){
        java.util.LinkedHashSet<Uri> values=new java.util.LinkedHashSet<>();
        if(result==RESULT_OK&&data!=null){
            if(data.getData()!=null)values.add(data.getData());
            ClipData clip=data.getClipData();
            if(clip!=null)for(int i=0;i<clip.getItemCount();i++)values.add(clip.getItemAt(i).getUri());
            values.removeIf(u->u==null||!"content".equals(u.getScheme())||u.getAuthority()==null||u.getAuthority().startsWith(getPackageName()+"."));
        }
        pendingPick=values.isEmpty()?null:many?values.toArray(new Uri[0]):new Uri[]{values.iterator().next()};
        waitingPick=true;deliverPick();
    }
    private void deliverPick(){
        if(!waitingPick||!available()||chooser==null)return;
        ValueCallback<Uri[]> cb=chooser;chooser=null;waitingPick=false;
        Uri[] selected=cpValid(pickView,pickPage)?pendingPick:null;
        pendingPick=null;pickView=null;cb.onReceiveValue(selected);
    }
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private boolean local(Uri u){return u!=null&&isCurrentOrigin(u.toString());}
    boolean isCurrentOrigin(String value){return ServerAddress.sameOrigin(serverUrl,value);}
    private boolean termuxSelected(){return URL.equals(serverUrl);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(INK);t.setGravity(Gravity.CENTER);return t;}
    private Button button(String title,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setOnClickListener(v->action.run());return b;}
    private void createLoading(){
        loading=new LinearLayout(this);loading.setOrientation(1);loading.setGravity(Gravity.CENTER);loading.setBackgroundColor(BG);loading.setPadding(dp(14),dp(10),dp(14),dp(10));
        jumpPoster=new JumpPoster(this);loading.addView(jumpPoster,new LinearLayout.LayoutParams(-1,0,1));
        status=text("실리테번 연결 준비 중...",14);loading.addView(status,new LinearLayout.LayoutParams(-1,-2));
        retry=button("다시 연결",()->connect());retry.setVisibility(View.GONE);loading.addView(retry);
        termuxLaunch=button("명령어 복사 + Termux 열기",this::copyAndOpenTermux);loading.addView(termuxLaunch);
        loading.addView(button("서버 선택",this::serverSettings));content.addView(loading,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showStatus(String message,boolean canRetry){cpReset();loading.setVisibility(View.VISIBLE);waitingForServer=!canRetry;syncPoster();status.setText(message);retry.setVisibility(canRetry?View.VISIBLE:View.GONE);if(termuxLaunch!=null)termuxLaunch.setVisibility(termuxSelected()?View.VISIBLE:View.GONE);}
    private boolean probe(String address){HttpURLConnection c=null;try{c=(HttpURLConnection)new java.net.URL(address).openConnection();int timeout=URL.equals(address)?1100:4000;c.setConnectTimeout(timeout);c.setReadTimeout(timeout);c.setInstanceFollowRedirects(false);int code=c.getResponseCode();return code>=200&&code<500;}catch(Exception e){return false;}finally{if(c!=null)c.disconnect();}}
    private void connect(){if(locked||destroyed)return;prefs.edit().putBoolean("serverChosen",true).apply();started=true;int attempt=++connectionAttempt;requestedStart=false;loaded=false;connectAt=SystemClock.elapsedRealtime();visibleMs=-1;finishMs=-1;showStatus("연결 확인 중...",false);String address=serverUrl;io.execute(()->{long begin=SystemClock.elapsedRealtime();boolean ok=probe(address);long elapsed=SystemClock.elapsedRealtime()-begin;ui.post(()->{if(destroyed||attempt!=connectionAttempt||locked)return;probeMs=elapsed;if(ok){openWeb();}else if(termuxSelected()){startTermux(attempt);}else{showStatus("서버 응답이 없어. 주소, HTTPS 인증서 및 VPN 연결을 확인해 줘.",true);}});});if(web==null)createWeb();}
    private void openWeb(){if(locked||destroyed)return;showStatus("거의 다 왔어. 🍒",false);web.loadUrl(serverUrl);}
    private boolean termuxCommandSupported(){
        try{android.content.pm.ServiceInfo info=getPackageManager().getServiceInfo(new ComponentName("com.termux",TERMUX_SERVICE),0);
            return info.enabled&&info.exported&&TERMUX_PERMISSION.equals(info.permission);
        }catch(Exception e){return false;}
    }
    private String startCommand(){return prefs.getString("termuxCommand",DEFAULT_COMMAND);}
    private void startTermux(int attempt){
        if(!termuxSelected()||locked||destroyed||attempt!=connectionAttempt)return;
        if(!termuxCommandSupported()){showStatus("이 Termux는 외부 명령 실행을 지원하지 않아. 명령어를 복사해 붙여넣거나 위젯으로 시작해 줘.",true);return;}
        if(!prefs.getBoolean("termuxAuto",false)){showStatus("Termux를 실행한 뒤 다시 연결해 줘.",true);return;}
        if(checkSelfPermission(TERMUX_PERMISSION)!=PackageManager.PERMISSION_GRANTED){showStatus("Termux 명령 실행 권한이 없어. 서버 설정에서 허용하거나 수동 실행해 줘.",true);return;}
        if(requestedStart)return;requestedStart=true;
        String cmd="if (echo >/dev/tcp/127.0.0.1/8000) 2>/dev/null; then exit 0; fi; "+startCommand();
        Intent i=new Intent("com.termux.RUN_COMMAND");i.setClassName("com.termux",TERMUX_SERVICE);i.putExtra("com.termux.RUN_COMMAND_PATH","/data/data/com.termux/files/usr/bin/bash");i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",new String[]{"-c",cmd});i.putExtra("com.termux.RUN_COMMAND_WORKDIR",HOME);i.putExtra("com.termux.RUN_COMMAND_BACKGROUND",true);
        try{startService(i);}catch(Exception e){showStatus("Termux 자동 실행 실패. 명령어를 복사해 수동으로 시작해 줘.",true);return;}
        showStatus("고양이가 서버를 깨우는 중...",false);
        io.execute(()->{for(int n=0;n<35;n++){if(Thread.currentThread().isInterrupted()||attempt!=connectionAttempt)return;if(probe(URL)){ui.post(()->{if(!destroyed&&attempt==connectionAttempt&&!locked)openWeb();});return;}try{Thread.sleep(850);}catch(InterruptedException e){return;}}ui.post(()->{if(!destroyed&&attempt==connectionAttempt)showStatus("서버 응답이 없어. Termux 로그를 확인해 줘.",true);});});
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] results){super.onRequestPermissionsResult(r,p,results);if(r==77&&replies!=null)replies.permissionResult();if(r==12&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)Toast.makeText(this,"Termux 명령 실행 권한이 허용됐어. 필요할 때 다시 연결해 줘.",Toast.LENGTH_SHORT).show();}
    private void openTermux(){Intent i=getPackageManager().getLaunchIntentForPackage("com.termux");if(i!=null)startActivity(i);else Toast.makeText(this,"Termux 앱을 찾을 수 없어.",Toast.LENGTH_SHORT).show();}
    private void copyAndOpenTermux(){if(!available())return;android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=ClipData.newPlainText("SUCERRY Termux",startCommand());if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}cb.setPrimaryClip(clip);Toast.makeText(this,"Termux에서 붙여넣고 Enter를 눌러 줘.",Toast.LENGTH_LONG).show();openTermux();}
    private org.json.JSONArray profiles(){try{return new org.json.JSONArray(prefs.getString("serverProfiles","[]"));}catch(Exception e){return new org.json.JSONArray();}}
    private boolean hasProfile(String address){org.json.JSONArray a=profiles();for(int n=0;n<a.length();n++){org.json.JSONObject x=a.optJSONObject(n);if(x!=null&&address.equals(x.optString("url")))return true;}return false;}
    private void switchServer(String address){
        if(!available()||(!URL.equals(address)&&(!address.equals(ServerAddress.normalize(address))||!hasProfile(address))))return;
        if(!address.equals(serverUrl)){
            connectionAttempt++;if(chatMemory!=null){chatMemory.pause();chatMemory.detach();}if(replies!=null)replies.detach();
            if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}
            if(web!=null){WebView old=web;web=null;old.stopLoading();content.removeView(old);old.destroy();}
            serverUrl=address;prefs.edit().putString("serverUrl",address).apply();loaded=false;
        }
        connect();
    }
    private void serverSettings(){
        if(!available())return;org.json.JSONArray a=profiles();java.util.ArrayList<String> labels=new java.util.ArrayList<>();java.util.ArrayList<String> urls=new java.util.ArrayList<>();
        labels.add("내 핸드폰 · Termux"+(termuxSelected()?(loaded?" · 연결됨":" · 선택됨"):""));urls.add(URL);
        for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x==null)continue;String url=x.optString("url");if(!url.equals(ServerAddress.normalize(url)))continue;labels.add(x.optString("name","서버")+" · "+x.optString("type","PC")+(url.equals(serverUrl)?(loaded?" · 연결됨":" · 선택됨"):""));urls.add(url);}
        int count=urls.size();labels.add("＋ PC / Oracle 서버 추가");labels.add("Termux 실행 설정");labels.add("등록 서버 수정 / 삭제");labels.add("서버 다시 연결");
        paperMenu("서버 연결",labels.toArray(new String[0]),i->{if(i<count)switchServer(urls.get(i));else if(i==count)editServer(null);else if(i==count+1)termuxSettings();else if(i==count+2)manageServers();else connect();},this::settings);
    }
    private void termuxSettings(){
        boolean supported=termuxCommandSupported();String[] labels={"시작 명령어 수정", "명령어 복사 + Termux 열기", "Termux만 열기",supported?"자동 실행 · "+(prefs.getBoolean("termuxAuto",false)?"ON":"OFF"):"외부 실행 미지원 · 위젯 또는 수동 실행",supported?"명령 실행 권한 확인":"위젯 / 수동 실행 안내"};
        paperMenu("Termux 실행",labels,i->{if(i==0)editCommand();else if(i==1)copyAndOpenTermux();else if(i==2)openTermux();else if(i==3&&supported){prefs.edit().putBoolean("termuxAuto",!prefs.getBoolean("termuxAuto",false)).apply();termuxSettings();}else if(i==4&&supported){if(checkSelfPermission(TERMUX_PERMISSION)==PackageManager.PERMISSION_GRANTED)Toast.makeText(this,"명령 실행 권한이 허용되어 있어.",Toast.LENGTH_SHORT).show();else requestPermissions(new String[]{TERMUX_PERMISSION},12);}else track(new AlertDialog.Builder(this,dialogStyle()).setTitle("Termux 실행 안내").setMessage("플레이스토어 등 외부 명령 실행 미지원 버전은 명령어를 복사한 뒤 Termux에서 붙여넣고 Enter를 눌러 줘. 기존 홈 화면 SUCERRY-START 위젯도 사용할 수 있어. 자동 입력은 하지 않아.\n\n기존 SUCERRY-START를 만든 경우 시작 명령어를 bash ~/.shortcuts/SUCERRY-START 로 저장하면 삼성 인터넷 대신 SUCERRY로 돌아올 수 있어. 홈 화면 1×1 Shortcut에서 SUCERRY-START를 선택해도 돼.").setPositiveButton("확인",(d,w)->termuxSettings()).create());},this::serverSettings);
    }
    private void editCommand(){
        EditText input=new EditText(this);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);input.setText(startCommand());input.setHint(DEFAULT_COMMAND);input.setMinLines(2);
        AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("실리테번 시작 명령어").setMessage("본인이 신뢰하는 시작 명령만 입력해 줘. 비밀번호나 API 키는 넣지 마.").setView(input).setPositiveButton("저장",null).setNegativeButton("취소",(x,w)->termuxSettings()).setNeutralButton("기본값",null).create();track(d);d.getButton(-3).setOnClickListener(v->input.setText(DEFAULT_COMMAND));d.getButton(-1).setOnClickListener(v->{String cmd=input.getText().toString().trim();if(cmd.isEmpty()||cmd.length()>2048||cmd.indexOf(0)>=0){input.setError("1~2048자 명령어를 입력해 줘.");return;}prefs.edit().putString("termuxCommand",cmd).apply();d.dismiss();termuxSettings();});
    }
    private void manageServers(){org.json.JSONArray a=profiles();java.util.ArrayList<String> labels=new java.util.ArrayList<>(),urls=new java.util.ArrayList<>();for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x!=null){labels.add(x.optString("name"));urls.add(x.optString("url"));}}if(labels.isEmpty()){Toast.makeText(this,"등록한 원격 서버가 없어.",Toast.LENGTH_SHORT).show();serverSettings();return;}paperMenu("등록 서버 관리",labels.toArray(new String[0]),i->editServer(urls.get(i)),this::serverSettings);}
    private void editServer(String oldUrl){
        org.json.JSONArray a=profiles();org.json.JSONObject old=null;for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x!=null&&x.optString("url").equals(oldUrl)){old=x;break;}}
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(dp(20),0,dp(20),0);EditText name=new EditText(this),address=new EditText(this);name.setSingleLine(true);name.setHint("서버 이름 (집 / 작업실 등)");address.setSingleLine(true);address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);address.setHint("https://서버주소");address.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);Spinner type=new Spinner(this);type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"PC / Tailscale","Oracle Cloud"}));if(old!=null){name.setText(old.optString("name"));address.setText(old.optString("url"));type.setSelection("Oracle Cloud".equals(old.optString("type"))?1:0);}fields.addView(name);fields.addView(type);fields.addView(address);fields.addView(paperText("원격 서버는 신뢰할 수 있는 HTTPS 인증서가 필요해. 기존 실리테번 로그인과 VPN은 유지해 줘. 서버 전원 제어는 지원하지 않아.",12,0xff986b86));
        AlertDialog.Builder builder=new AlertDialog.Builder(this,dialogStyle()).setTitle(oldUrl==null?"서버 추가":"서버 수정").setView(fields).setPositiveButton("저장",null).setNegativeButton("취소",(d,w)->serverSettings());if(oldUrl!=null)builder.setNeutralButton("삭제",null);AlertDialog d=builder.create();track(d);
        if(oldUrl!=null)d.getButton(-3).setOnClickListener(v->{d.dismiss();track(new AlertDialog.Builder(this,dialogStyle()).setTitle("연결 설정 삭제").setMessage("앱에 저장한 연결 설정만 삭제해. 서버와 실제 채팅 데이터는 삭제하지 않아.").setPositiveButton("삭제",(x,w)->{removeProfile(oldUrl);if(oldUrl.equals(serverUrl))switchServer(URL);else serverSettings();}).setNegativeButton("취소",(x,w)->serverSettings()).create());});
        d.getButton(-1).setOnClickListener(v->{String n=name.getText().toString().trim(),url=ServerAddress.normalize(address.getText().toString());if(n.isEmpty()||n.length()>60){name.setError("이름을 1~60자로 입력해 줘.");return;}if(url==null){address.setError("HTTPS 서버 주소만 입력해 줘. 경로, 토큰, 계정 정보는 제외해 줘.");return;}if(!url.equals(oldUrl)&&hasProfile(url)){address.setError("이미 등록된 서버야.");return;}if(oldUrl==null&&profiles().length()>=20){address.setError("최대 20개까지 등록할 수 있어.");return;}
            try{org.json.JSONArray next=new org.json.JSONArray();org.json.JSONArray current=profiles();for(int i=0;i<current.length();i++){org.json.JSONObject x=current.optJSONObject(i);if(x!=null&&!x.optString("url").equals(oldUrl))next.put(x);}next.put(new org.json.JSONObject().put("name",n).put("url",url).put("type",type.getSelectedItem().toString()));prefs.edit().putString("serverProfiles",next.toString()).apply();d.dismiss();if(oldUrl==null||(oldUrl.equals(serverUrl)&&!url.equals(oldUrl)))switchServer(url);else serverSettings();}catch(Exception e){address.setError("저장하지 못했어.");}
        });
    }
    private void removeProfile(String url){org.json.JSONArray a=profiles(),next=new org.json.JSONArray();for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x!=null&&!url.equals(x.optString("url")))next.put(x);}prefs.edit().putString("serverProfiles",next.toString()).apply();}
    private byte[] hash(char[] pin,byte[] salt)throws Exception {PBEKeySpec spec=new PBEKeySpec(pin,salt,150000,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}}
    private void setPasswordKeyboard(EditText field, boolean numeric){
        int start=field.getSelectionStart(), end=field.getSelectionEnd();
        field.setInputType(numeric ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD) : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        field.setSingleLine(true);
        field.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        if(start>=0 && end>=0) field.setSelection(Math.min(start,field.length()),Math.min(end,field.length()));
    }
    private boolean blocked(){return System.currentTimeMillis()<prefs.getLong("blockedUntil",0);}
    private boolean verifyPin(String value)throws Exception{boolean ok=MessageDigest.isEqual(Base64.decode(prefs.getString("pinHash",""),2),hash(value.toCharArray(),Base64.decode(prefs.getString("pinSalt",""),2)));if(ok&&!prefs.contains("pinLength"))recordPinFormat(prefs.edit(),value).apply();return ok;}
    private SharedPreferences.Editor recordPinFormat(SharedPreferences.Editor e,String value){int n=PinFormat.numericLength(value);return e.putInt("pinLength",n).putBoolean("pinIsText",n==0);}
    private int storedPinLength(){return PinFormat.validLength(prefs.getInt("pinLength",0));}
    private void storePin(String value)throws Exception{byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);recordPinFormat(prefs.edit().putString("pinSalt",Base64.encodeToString(salt,2)).putString("pinHash",Base64.encodeToString(hash(value.toCharArray(),salt),2)),value).remove("fails").remove("blockedUntil").apply();}
    private void failPin(){int failures=prefs.getInt("fails",0)+1;prefs.edit().putInt("fails",failures).putLong("blockedUntil",failures>=5?System.currentTimeMillis()+30000:0).apply();}
    private void cancelBio(){if(bioCancel!=null){android.os.CancellationSignal old=bioCancel;bioCancel=null;old.cancel();}}
    private boolean biometricReady(){if(Build.VERSION.SDK_INT<30)return false;android.hardware.biometrics.BiometricManager m=getSystemService(android.hardware.biometrics.BiometricManager.class);return m!=null&&m.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)==android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;}
    private void biometric(Runnable success,TextView error){
        if(bioCancel!=null)return;autoBioAttempted=true;
        if(!biometricReady()){error.setText("갤럭시 설정에서 강력한 생체 인증을 먼저 등록해 줘.");return;}
        cancelBio();android.os.CancellationSignal signal=new android.os.CancellationSignal();bioCancel=signal;
        android.hardware.biometrics.BiometricPrompt prompt=new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("SUCERRY · 지문으로 열기").setSubtitle("등록된 강력한 생체 인증 사용").setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButton("비밀번호 사용",getMainExecutor(),(d,w)->{}).build();
        try{prompt.authenticate(signal,getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
            @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){if(bioCancel!=signal||destroyed)return;bioCancel=null;if(foreground)success.run();}
            @Override public void onAuthenticationError(int code,CharSequence message){if(bioCancel!=signal)return;bioCancel=null;error.setText("비밀번호로 열거나 지문을 다시 시도해 줘.");}
        });}catch(Exception e){bioCancel=null;error.setText("지문 인증을 시작할 수 없어.");}
    }
    private void finishUnlock(){if(destroyed||!locked||!foreground)return;cancelBio();root.removeView(curtain);curtain=null;pinPanel=null;locked=false;syncPoster();ui.post(this::deliverPick);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);menu.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);if(Build.VERSION.SDK_INT>=33&&!prefs.getBoolean("secureScreen",false))getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);backgroundAt=-1;if(!prefs.getBoolean("themeChosen",false)){themeSettings(true);}else if(!prefs.getBoolean("serverChosen",false)){firstServer();}else if(!started||!loaded){started=true;connect();}if(updater!=null)updater.onUnlocked();if(chatMemory!=null)chatMemory.resume();}
    private void primaryAccepted(){prefs.edit().remove("fails").remove("blockedUntil").apply();finishUnlock();}
    private void showLock(boolean setup){
        cancelBio();autoBioAttempted=false;if(chatMemory!=null)chatMemory.pause();locked=true;syncPoster();if(settingsDialog!=null)settingsDialog.dismiss();if(curtain!=null)root.removeView(curtain);
        View focused=getCurrentFocus();if(focused!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focused.getWindowToken(),0);
        curtain=new FrameLayout(this);curtain.setBackgroundColor(0xffa99aa6);curtain.setClickable(true);curtain.setFocusableInTouchMode(true);root.addView(curtain,new FrameLayout.LayoutParams(-1,-1));curtain.requestFocus();content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);menu.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);sp.setMargins(dp(12),dp(12),dp(12),dp(12));curtain.addView(scroll,sp);
        JellyPinView panel=new JellyPinView(this,themeIndex,setup,prefs.getBoolean("biometricEnabled",false)&&biometricReady()&&!setup,storedPinLength(),!setup&&prefs.getBoolean("pinIsText",false),new JellyPinView.Actions(){
            public void submit(String value,String confirmation,TextView error){if(blocked()){error.setText("30초 후 다시 시도해 줘.");return;}try{if(setup){if(value.length()<6||!value.equals(confirmation)){error.setText("6자 이상, 두 입력을 같게 해 줘.");return;}storePin(value);}else if(!verifyPin(value)){failPin();error.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);error.setText("비밀번호가 달라.");return;}primaryAccepted();}catch(Exception e){error.setText("잠금 처리 오류");}}
            public void biometric(TextView error){if(blocked()){error.setText("30초 후 다시 시도해 줘.");return;}MainActivity.this.biometric(()->{if(locked)primaryAccepted();},error);}
            public void cancel(){finish();}
        });scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));pinPanel=panel;
        if(!setup)ui.post(this::maybeAutoBio);
    }
    private boolean fingerFirst(){return prefs.getBoolean("biometricEnabled",false)&&prefs.getBoolean("fingerFirst",true);}
    private void maybeAutoBio(){if(destroyed||!foreground||!hasWindowFocus()||!locked||pinPanel==null||autoBioAttempted||!prefs.contains("pinHash")||!fingerFirst()||blocked()||!biometricReady())return;autoBioAttempted=true;pinPanel.requestBiometric();}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&prefs!=null)ui.post(this::maybeAutoBio);
    }
    private EditText passwordField(String hint){EditText t=new EditText(this);t.setHint(hint);t.setSingleLine(true);t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);setPasswordKeyboard(t,false);return t;}
    private void confirmCurrentPin(Runnable action){EditText t=passwordField("현재 앱 비밀번호");AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("비밀번호 확인").setView(t).setPositiveButton("확인",null).setNegativeButton("취소",null).create();track(d);d.getButton(-1).setOnClickListener(v->{try{if(blocked()){t.setError("30초 후 다시 시도");return;}if(!verifyPin(t.getText().toString())){failPin();t.setText("");t.setError("비밀번호가 달라.");return;}prefs.edit().remove("fails").remove("blockedUntil").apply();t.setText("");d.dismiss();action.run();}catch(Exception e){t.setError("확인 오류");}});}
    private void changePin(){confirmCurrentPin(()->{LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(dp(20),0,dp(20),0);EditText next=passwordField("새 비밀번호 (6자 이상)"),again=passwordField("새 비밀번호 확인");fields.addView(next);fields.addView(again);AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("비밀번호 변경").setView(fields).setPositiveButton("변경",null).setNegativeButton("취소",null).create();track(d);d.getButton(-1).setOnClickListener(v->{String x=next.getText().toString();if(x.length()<6||!x.equals(again.getText().toString())){again.setError("6자 이상, 두 입력을 같게 해 줘.");return;}try{storePin(x);next.setText("");again.setText("");d.dismiss();Toast.makeText(this,"비밀번호를 변경했어.",Toast.LENGTH_SHORT).show();}catch(Exception e){again.setError("저장 오류");}});});}
    private int lockIndex(){return Math.max(0,Math.min(4,prefs.getInt("lockIndex",0)));}
    private String lockLabel(){return lockIndex()==0?"즉시":LOCK_MIN[lockIndex()]+"분";}
    private void securitySettings(){
        paperPanel("잠금 및 보안",list->{
            LinearLayout card=paperSection(list,"");
            link(card,"우선 인증",fingerFirst()?"지문":"비밀번호",this::authSettings);
            link(card,"자동 잠금",lockLabel(),()->paperChoice("자동 잠금",new String[]{"즉시","1분","5분","10분","30분"},lockIndex(),w->prefs.edit().putInt("lockIndex",w).apply(),this::securitySettings));
            link(card,"비밀번호 변경","",this::changePin);
            if(Build.VERSION.SDK_INT>=33){
                toggle(card,"스크린샷 차단",prefs.getBoolean("secureScreen",false),on->{
                    prefs.edit().putBoolean("secureScreen",on).apply();
                    if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                });
            }
            paperRow(card,Build.VERSION.SDK_INT>=33?"최근 앱 숨김":"최근 앱 숨김 · 캡처 차단","항상 켜짐",()->note("최근 앱에서 대화가 보이지 않아."));
        },this::settings);
    }
    private void authSettings(){paperPanel("우선 인증 방식",list->{LinearLayout section=paperSection(list,"♡");String[] names={"지문 인증","비밀번호 입력"};TextView[] rows=new TextView[2];
        rows[0]=paperRow(section,names[0],"",()->{if(!biometricReady()){Toast.makeText(this,"갤럭시 설정에서 지문을 먼저 등록해 줘.",Toast.LENGTH_LONG).show();return;}if(!prefs.getBoolean("biometricEnabled",false)){afterSettings(()->confirmCurrentPin(()->{prefs.edit().putBoolean("biometricEnabled",true).putBoolean("fingerFirst",true).apply();authSettings();}));return;}prefs.edit().putBoolean("fingerFirst",true).apply();for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==0);});
        rows[1]=paperRow(section,names[1],"",()->{prefs.edit().putBoolean("fingerFirst",false).apply();for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==1);});
        for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==(fingerFirst()?0:1));
        section.addView(paperText("처음 지문을 켤 때 비밀번호를 확인해.",12,0xff986b86));paperRow(section,"완료","",()->afterSettings(this::securitySettings));},this::securitySettings);}
    private void markChoice(TextView row,String label,String detail,boolean selected){
        row.setText(label+detail+(selected?"   ✓":""));
        row.setTypeface(null,selected?1:0);
        row.setTextColor(tone(selected?0xffae3e73:0xff56394a));
        ((View)row.getParent()).setSelected(selected);
    }
    private android.graphics.drawable.GradientDrawable paper(int color,int stroke,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(tone(color));d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),tone(stroke));return d;}
    private TextView paperText(CharSequence value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(tone(color));t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private LinearLayout paperSection(LinearLayout parent,String title){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12),dp(2),dp(12),dp(2));
        card.setBackground(paper(0xffffffff,0xffefcddd,18));
        card.setDividerDrawable(new android.graphics.drawable.ColorDrawable(tone(0xfff7e2eb)){
            @Override public int getIntrinsicHeight(){return dp(1);}
        });
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=parent.getChildCount()==0?0:dp(10);
        parent.addView(card,lp);
        return card;
    }
    private void link(LinearLayout card,String label,String value,Runnable action){
        paperRow(card,label,value+"  ›",()->afterSettings(action));
    }
    private void toggle(LinearLayout card,String label,boolean initial,java.util.function.Consumer<Boolean> change){
        Switch sw=new Switch(this);
        sw.setShowText(false);
        sw.setChecked(initial);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        sw.setTrackTintList(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_checked},{}},new int[]{tone(0xffed70a7),tone(0xffd5cbd1)}));
        sw.setClickable(false);sw.setFocusable(false);
        sw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView name=paperRow(card,label,"",()->{sw.toggle();change.accept(sw.isChecked());});
        LinearLayout row=(LinearLayout)name.getParent();
        row.addView(sw);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(v,info);
                info.setClassName(Switch.class.getName());info.setCheckable(true);info.setChecked(sw.isChecked());
            }
        });
    }
    private View rowIcon(String label){
        return new View(this){
            final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c){
                c.scale(getWidth()/24f,getHeight()/24f);
                pen.setStyle(android.graphics.Paint.Style.STROKE);
                pen.setStrokeWidth(1.65f);pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                pen.setColor(tone(0xffa24a79));
                switch(label){
                    case "테마":
                        c.drawCircle(12,12,9,pen);
                        for(int x:new int[]{7,12,17})c.drawCircle(x,x==12?7:11,1,pen);
                        c.drawCircle(12,16,1,pen);break;
                    case "글자 크기":
                        pen.setTextSize(17);pen.setStyle(android.graphics.Paint.Style.FILL);c.drawText("Aa",2,18,pen);break;
                    case "초경량 모드":
                        c.rotate(38,12,12);c.drawRoundRect(6,2,18,17,6,6,pen);
                        c.drawLine(12,10,12,23,pen);c.drawLine(12,13,17,9,pen);break;
                    case "들어가 키보드":
                        c.drawRoundRect(1,5,23,19,3,3,pen);
                        for(int x=5;x<=19;x+=3){c.drawPoint(x,9,pen);c.drawPoint(x,12,pen);}
                        c.drawLine(8,15,16,15,pen);break;
                    case "읽던 위치 기억":
                        c.drawLines(new float[]{5,21,5,3,5,3,19,3,19,3,19,21,19,21,12,16,12,16,5,21},pen);break;
                    case "캐릭터 알림":
                        c.drawArc(5,4,19,18,180,180,false,pen);
                        c.drawLines(new float[]{5,11,3,17,3,17,21,17,21,17,19,11,10,20,14,20,12,3,12,4},pen);break;
                    case "잠금 및 보안":case "비밀번호 변경":case "우선 인증":
                        c.drawRoundRect(4,10,20,21,3,3,pen);c.drawArc(7,3,17,16,180,180,false,pen);
                        c.drawLine(12,14,12,17,pen);break;
                    case "서버 연결":
                        for(int y:new int[]{4,13}){c.drawRoundRect(3,y,21,y+7,2,2,pen);c.drawPoint(7,y+3.5f,pen);}break;
                    case "업데이트":
                        c.drawLines(new float[]{12,3,12,15,7,10,12,15,17,10,12,15,3,15,3,20,3,20,21,20,21,20,21,15},pen);break;
                    default:
                        c.drawCircle(12,12,5,pen);pen.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(12,12,1.7f,pen);
                }
            }
        };
    }
    private TextView paperRow(LinearLayout section,CharSequence label,String trailing,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(5),dp(8),dp(5),dp(8));row.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams iconSize=new LinearLayout.LayoutParams(dp(21),dp(21));
        iconSize.rightMargin=dp(10);
        if(!"완료".contentEquals(label))row.addView(rowIcon(label.toString()),iconSize);
        TextView t=new TextView(this);t.setText(label);t.setTextSize(15);t.setTextColor(tone(0xff503445));t.setGravity(Gravity.CENTER_VERTICAL);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        if(!trailing.isEmpty()){TextView r=paperText(trailing,12,tone(0xff986b86));r.setPadding(dp(8),0,0,0);row.addView(r);}
        row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(tone(0x20bd7898)),null,paper(tone(0xffffffff),0,10)));
        row.setOnClickListener(v->action.run());row.setFocusable(true);section.addView(row,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private android.graphics.drawable.GradientDrawable jellyAction(boolean positive){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,positive?new int[]{tone(0xfffff4fa),tone(0xffefd0e0),tone(0xffe8b9d0)}:new int[]{tone(0xffffffff),tone(0xfff8e9f1),tone(0xffeedce7)});d.setCornerRadius(dp(16));d.setStroke(dp(1),tone(0xffe7c7d9));return d;}
    void decorateDialog(AlertDialog d){
        Window w=d.getWindow();if(w!=null){android.graphics.drawable.InsetDrawable bg=new android.graphics.drawable.InsetDrawable(paper(tone(0xfffff7fa),tone(0xffe9d4e0),22),dp(9));w.setBackgroundDrawable(bg);}
        for(int which:new int[]{-1,-2,-3}){Button b=d.getButton(which);if(b!=null){b.setAllCaps(false);b.setTextColor(tone(0xff85516f));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(tone(0x22bd7898)),jellyAction(which==-1),null));}}
        int titleId=getResources().getIdentifier("alertTitle","id","android");View title=titleId==0?null:d.findViewById(titleId);if(title instanceof TextView){((TextView)title).setTextColor(tone(0xff956583));}
        ListView list=d.getListView();if(list!=null){list.setDivider(new android.graphics.drawable.ColorDrawable(tone(0xffeee0e8)));list.setDividerHeight(dp(1));}
    }
    private void paperPanel(String title,java.util.function.Consumer<LinearLayout> body,Runnable back){
        if(!available())return;
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(16),dp(14),dp(16),dp(12));page.setBackground(paper(tone(0xfffaf0f4),0,22));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        TextView arrow=paperText("‹",30,0xff865174);arrow.setGravity(Gravity.CENTER);arrow.setContentDescription("뒤로");
        if(back!=null)head.addView(arrow,new LinearLayout.LayoutParams(dp(44),dp(48)));
        TextView caption=paperText(title,back==null?24:18,0xff503445);
        caption.setTypeface(null,1);caption.setPadding(dp(4),0,0,0);
        head.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        int width=getResources().getDisplayMetrics().widthPixels;
        int artWidth=Math.min(dp(back==null?148:98),width/(back==null?2:4));
        ImageView art=new ImageView(this);
        art.setImageResource(headerArt(themeIndex));art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        head.addView(art,new LinearLayout.LayoutParams(artWidth,artWidth*53/100));
        TextView close=paperText("×",25,0xff73415e);close.setGravity(Gravity.CENTER);
        close.setBackground(paper(0xffffffff,0xffefcddd,24));close.setContentDescription("닫기");
        head.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));
        page.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=new LinearLayout(this);list.setOrientation(1);list.setPadding(0,0,0,dp(3));scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,-2));body.accept(list);
        AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setView(page).create();arrow.setOnClickListener(v->{d.dismiss();if(back!=null&&available())back.run();});close.setOnClickListener(v->d.dismiss());d.setOnKeyListener((x,k,e)->{if(k==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP){d.dismiss();if(back!=null&&available())back.run();return true;}return false;});track(d);Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(24),dp(440)),-2);}
    }
    void paperMenu(String title,String[] labels,java.util.function.IntConsumer action,Runnable back){
        paperPanel(title,list->{
            LinearLayout card=paperSection(list,"");
            for(int i=0;i<labels.length;i++){
                final int n=i;
                String name=labels[i];
                Runnable tap=()->action.accept(n);
                if(name.endsWith(" · ON")||name.endsWith(" · OFF")){
                    toggle(card,name.substring(0,name.lastIndexOf(" · ")),name.endsWith(" ON"),on->afterSettings(tap));
                }else link(card,name,"",tap);
            }
        },back);
    }
    private void paperChoice(String title,String[] labels,int current,java.util.function.IntConsumer select,Runnable back){paperPanel(title,list->{LinearLayout section=paperSection(list,"♡");TextView[] rows=new TextView[labels.length];for(int i=0;i<labels.length;i++){final int n=i;rows[i]=paperRow(section,labels[i],"",()->{select.accept(n);for(int j=0;j<rows.length;j++)markChoice(rows[j],labels[j],"",j==n);});markChoice(rows[i],labels[i],"",i==current);}TextView done=paperRow(section,"완료","",()->{if(settingsDialog!=null)settingsDialog.dismiss();back.run();});((View)done.getParent()).setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(tone(0x22bd7898)),jellyAction(true),null));done.setGravity(Gravity.CENTER);},back);}
    private void readingSettings(){paperMenu("읽던 위치",new String[]{"위치 기억 · "+(chatMemory.enabled()?"ON":"OFF"),"저장한 위치 지우기"},i->{if(i==0){chatMemory.setEnabled(!chatMemory.enabled());readingSettings();}else track(new AlertDialog.Builder(this,dialogStyle()).setTitle("읽던 위치 기록 삭제").setMessage("저장된 스크롤 위치만 지워. 실제 채팅은 그대로야.").setPositiveButton("삭제",(d,w)->{chatMemory.clear();readingSettings();}).setNegativeButton("취소",(d,w)->readingSettings()).create());},this::settings);}
    private void afterSettings(Runnable action){if(settingsDialog!=null)settingsDialog.dismiss();if(available())action.run();}
    private int headerArt(int i){
        return new int[]{R.drawable.header_cherry,R.drawable.header_clover,R.drawable.header_heart}[FriendsTheme.valid(i)];
    }
    private void actionButton(LinearLayout parent,String label,Runnable action){
        TextView b=paperText(label,14,0xff673752);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setBackground(jellyAction(true));
        b.setOnClickListener(v->afterSettings(action));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(dp(3),dp(10),dp(3),0);parent.addView(b,lp);
    }
    void settings(){
        suspendKeyboard();
        paperPanel("설정",list->{
            LinearLayout display=paperSection(list,"");
            link(display,"테마",FriendsTheme.NAMES[themeIndex],this::themeSettings);
            link(display,"글자 크기",VIEW_NAMES[viewerIndex()],this::viewerSettings);
            toggle(display,"초경량 모드",prefs.getInt("mode",0)!=0,on->{
                prefs.edit().putInt("mode",on?2:0).apply();applyPerformance();
            });
            LinearLayout chat=paperSection(list,"");
            toggle(chat,"들어가 키보드",prefs.getBoolean(KEYBOARD_PREF,true)&&prefs.getBoolean("closeOnSend",true),on->{
                prefs.edit().putBoolean("closeOnSend",on).apply();
                if(on)prefs.edit().putBoolean(KEYBOARD_PREF,true).apply();
                applyKeyboardGuard(web);
            });
            toggle(chat,"읽던 위치 기억",chatMemory.enabled(),on->chatMemory.setEnabled(on));
            link(chat,"캐릭터 알림","",()->replies.settings());
            LinearLayout system=paperSection(list,"");
            link(system,"잠금 및 보안","",this::securitySettings);
            link(system,"서버 연결",termuxSelected()?"Termux":"원격",this::serverSettings);
            link(system,"업데이트",updater.hasUpdate()?"NEW":"",()->updater.settings());
            LinearLayout actions=new LinearLayout(this);list.addView(actions,new LinearLayout.LayoutParams(-1,-2));
            actionButton(actions,"↻  새로고침",this::refreshPage);
            actionButton(actions,"지금 잠그기",()->showLock(false));
            TextView footer=paperText("SUCERRY Friends  v"+VERSION+"   ›",12,0xff875370);
            footer.setGravity(Gravity.CENTER);footer.setMinHeight(dp(48));
            footer.setContentDescription("앱 정보 및 오류 기록");
            footer.setOnClickListener(v->afterSettings(this::appInfo));list.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        },null);
    }
    private void appInfo(){
        paperPanel("앱 정보",list->{
            LinearLayout card=paperSection(list,"");
            link(card,"오류 기록","",this::diagnostics);
            link(card,"읽던 위치 관리","",this::readingSettings);
            toggle(card,"키보드 보호",prefs.getBoolean(KEYBOARD_PREF,true),on->{
                prefs.edit().putBoolean(KEYBOARD_PREF,on).apply();
                if(!on)prefs.edit().putBoolean("closeOnSend",false).apply();
                applyKeyboardGuard(web);
            });
            link(card,"임시 글 복구","",()->{
                if(web==null||!loaded||!isCurrentOrigin(web.getUrl())){note("채팅을 먼저 열어 줘.");return;}
                web.evaluateJavascript("window.__sucerryKeyboardGuard?.recover()",value->{if(!"true".equals(value))note("빈 입력칸에서 남아 있는 글만 복구할 수 있어.");});
            });
        },this::settings);
    }
    private int viewerIndex(){return Math.max(0,Math.min(3,prefs.getInt("viewerSize",1)));}
    private void viewerSettings(){if(locked)return;paperChoice("글자 크기",VIEW_NAMES,viewerIndex(),w->{prefs.edit().putInt("viewerSize",w).apply();applyPerformance();},this::settings);}
    private void applyPerformance(){
        if(web==null||!loaded||!local(Uri.parse(web.getUrl()==null?"":web.getUrl())))return;
        int mode=prefs.getInt("mode",0), zoom=VIEW_SIZES[viewerIndex()];
        if(web.getSettings().getTextZoom()!=100)web.getSettings().setTextZoom(100);
        String css=mode==0?"":"#chat, .mes, .drawer-content, #send_form, #top-settings-holder {backdrop-filter:none!important; -webkit-backdrop-filter:none!important; box-shadow:none!important;} #chat .mes, #chat .mes * {text-shadow:none!important;}";
        if(mode!=0)css+=" #chat .mes, .drawer-content {animation:none!important; transition:none!important;} #chat .mes *, .drawer-content * {transition-duration:0.001s!important;}";
        // Keep the native viewport and all avatar dimensions unchanged. Only scale text locally.
        if(zoom!=100)css+=" #chat .mes .mesAvatarWrapper, #chat .mes .avatar {flex-shrink:0!important;} #chat .mes .mes_block {min-width:0;} #chat .mes_text, #send_textarea {font-size:"+zoom+"%!important; overflow-wrap:anywhere;} #chat .mes_text img {max-width:100%;height:auto;} .welcomeRecent .recentChat .chatNameContainer {font-size:calc(var(--mainFontSize, 1rem) * "+(zoom/100.0)+")!important;} .welcomeRecent .recentChat .chatMessageContainer {font-size:calc(var(--mainFontSize, 1rem) * "+(zoom*0.0085)+")!important;} .welcomeRecent .recentChat .recentChatInfo {min-width:0;} .welcomeRecent .recentChat .avatar {flex:0 0 auto!important;} .welcomeRecent .recentChat .chatName {min-width:0;} ";
        web.evaluateJavascript("(()=>{let s=document.getElementById('sucerry-app-performance');if(!s){s=document.createElement('style');s.id='sucerry-app-performance';document.head.append(s);}const css="+org.json.JSONObject.quote(css)+";if(s.textContent!==css)s.textContent=css;})()",null);
    }
    private boolean canDiagnose(){return !locked&&web!=null&&loaded&&local(Uri.parse(web.getUrl()==null?"":web.getUrl()));}
    private String redact(String raw){return SafeLog.redact(raw);}
    private void copy(String label,String value){android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=ClipData.newPlainText(label,value);if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}cb.setPrimaryClip(clip);}
    void track(AlertDialog d){if(!available())return;if(settingsDialog!=null&&settingsDialog!=d)settingsDialog.dismiss();settingsDialog=d;d.setOnDismissListener(x->{if(settingsDialog==d)settingsDialog=null;});d.show();decorateDialog(d);}
    private void logs(){String log=groupedLogs();track(new AlertDialog.Builder(this,dialogStyle()).setTitle("JS 로그 (최근 120종)").setMessage("동일 오류는 횟수로 묶어 표시해.\n시스템 TTS: "+speechSupport+"\n\n자동 가림은 완전하지 않아. 채팅·토큰이 남아 있는지 공유 전 확인해 줘.\n\n"+log).setPositiveButton("닫기",null).setNeutralButton("복사",(d,w)->copy("SUCERRY 로그",log)).setNegativeButton("초기화",(d,w)->{consoleLog.clear();consoleErrors=consoleWarnings=0;}).create());}
    boolean available(){return !destroyed&&!locked&&foreground;}
    void updateBadge(boolean on){if(updateDot!=null)updateDot.setVisibility(on?View.VISIBLE:View.GONE);}
    private void diagnostics(){if(locked)return;paperMenu("성능 진단",new String[]{"30초 새 측정","측정 종료 및 결과","중간 결과 보기","JS 오류·경고 로그"},w->{if(w==0)startMeasure();else if(w==1){if(canDiagnose())web.evaluateJavascript("window.__sucerryMeasure?.stop?.()",v->showMetrics());}else if(w==2)showMetrics();else logs();},this::settings);}
    private void startMeasure(){
        if(!canDiagnose()){Toast.makeText(this,"실리테번 연결 후 측정해 줘.",Toast.LENGTH_SHORT).show();return;}
        String js="""
            (()=>{const old=window.__sucerryMeasure;if(old&&old.stop)old.stop();
            const m={start:performance.now(),end:0,menu:{n:0,sum:0,max:0},character:{n:0,sum:0,max:0},profile:{n:0,sum:0,max:0},tap:{n:0,sum:0,max:0},input:{n:0,sum:0,max:0},long:{n:0,sum:0,max:0},active:true,observer:false};window.__sucerryMeasure=m;
            const add=(k,v)=>{if(!m.active||!Number.isFinite(v))return;const x=m[k];x.n++;x.sum+=v;x.max=Math.max(x.max,v)};
            const pending={};
            const measure=k=>{if(!m.active||document.hidden||pending[k])return;pending[k]=true;const t=performance.now();requestAnimationFrame(()=>requestAnimationFrame(()=>{pending[k]=false;if(!document.hidden)add(k,performance.now()-t)}))};
            const tap=e=>{measure('tap');const t=e.target;if(t?.closest?.('#ai-config-button,#ai-config-button .drawer-toggle'))measure('menu');if(t?.closest?.('#rightNavHolder .drawer-toggle,#rm_button_characters,#rightNavDrawerIcon,#rightNavDrawer'))measure('character');if(t?.closest?.('#api_button,#connection_profiles,#connection_profile,.connection_profile,.connection-profile'))measure('profile')},input=()=>measure('input');
            document.addEventListener('pointerup',tap,true);document.addEventListener('input',input,true);
            let obs;try{if(!PerformanceObserver.supportedEntryTypes.includes('longtask'))throw Error('unsupported');obs=new PerformanceObserver(list=>list.getEntries().forEach(e=>add('long',e.duration)));obs.observe({entryTypes:['longtask']});m.observer=true}catch(e){}
            const sources=new Map(), observers=[];
            let frames=0,layout=0,worst=0,changes=0,batches=0,canTrace=false;
            function source(script){
              if(!script.sourceURL)return '출처 미표시';
              try{
                const url=new URL(script.sourceURL,location.href);
                if(url.origin!==location.origin||!['http:','https:'].includes(url.protocol))return '외부 또는 삽입 코드';
                const parts=url.pathname.split('/'),i=parts.indexOf('third-party');
                const file=parts.pop();
                const name=i>=0&&parts[i+1]?parts[i+1]+'/'+file:file;
                return name.replace(/[^a-zA-Z0-9._/-]/g,'_').slice(0,80)||'인라인';
              }catch{return '출처 미표시'}
            }
            function record(entries){
              for(const frame of entries){
                frames++;
                const ms=frame.styleAndLayoutStart>0?Math.max(0,frame.startTime+frame.duration-frame.styleAndLayoutStart):0;
                layout+=ms;worst=Math.max(worst,ms);
                for(const script of frame.scripts||[]){
                  let name=source(script);
                  if(sources.size>=80&&!sources.has(name))name='기타';
                  let row=sources.get(name);
                  if(!row){row={name,n:0,sum:0,max:0,reflow:0};sources.set(name,row)}
                  row.n++;row.sum+=script.duration;row.max=Math.max(row.max,script.duration);
                  row.reflow+=script.forcedStyleAndLayoutDuration||0;
                }
              }
            }
            if(PerformanceObserver.supportedEntryTypes?.includes('long-animation-frame')){
              try{
                const trace=new PerformanceObserver(list=>record(list.getEntries()));
                trace.observe({type:'long-animation-frame'});
                observers.push(trace);canTrace=true;
              }catch{}
            }
            const chat=document.getElementById('chat');
            if(chat){
              const dom=new MutationObserver(records=>{batches++;changes+=records.length});
              dom.observe(chat,{subtree:true,childList:true,characterData:true,attributes:true,attributeFilter:['style','class']});
              observers.push(dom);
            }
            m.details=()=>{
              const lines=['채팅 화면 변경 '+changes+'건 · '+batches+'묶음'];
              if(!canTrace)lines.push('긴 프레임 상세 분석 미지원');
              else{
                lines.push('긴 프레임 '+frames+'회 · 레이아웃 시작 이후 합계 '+Math.round(layout)+' ms / 최대 '+Math.round(worst)+' ms');
                if(!sources.size)lines.push('기록된 스크립트 없음');
                else lines.push('긴 프레임 내 스크립트 상위 5개');
                for(const row of [...sources.values()].sort((a,b)=>b.sum-a.sum).slice(0,5))
                  lines.push(row.name+' · '+row.n+'회 / 합계 '+Math.round(row.sum)+' ms / 최대 '+Math.round(row.max)+' ms / 강제 레이아웃 '+Math.round(row.reflow)+' ms');
              }
              return lines.join(String.fromCharCode(10));
            };
            let timer;const stop=()=>{if(!m.active)return;m.active=false;m.end=performance.now();clearTimeout(timer);document.removeEventListener('pointerup',tap,true);document.removeEventListener('input',input,true);for(const o of observers)o.disconnect();if(obs)obs.disconnect()};m.stop=stop;timer=setTimeout(stop,30000);return true})()
            """;
        consoleLog.clear();consoleErrors=consoleWarnings=0;web.evaluateJavascript(js,result->{if(!destroyed&&!locked)Toast.makeText(this,"true".equals(result)?"30초 측정 시작! 메뉴와 입력창을 사용해 봐.":"측정을 시작하지 못했어.",Toast.LENGTH_SHORT).show();});
    }
    private void showMetrics(){
        if(!canDiagnose()){Toast.makeText(this,"연결된 화면이 없어.",Toast.LENGTH_SHORT).show();return;}
        String js="""
            (()=>{const n=performance.getEntriesByType('navigation')[0],m=window.__sucerryMeasure;const r=x=>x?{count:x.n,avg:x.n?Math.round(x.sum/x.n):0,max:Math.round(x.max)}:null;const b=window.__suBoot126||{},ms=v=>Number.isFinite(v)?v+' ms':'미확인';
            const boot='문서 시작 기준 (근사) · 앱 연결 '+ms(b.hook)+' · 캐릭터 데이터 '+ms(b.characters)+' · 첫 메시지 요소 '+ms(b.first)+' · 대화 확인 '+ms(b.chat)+' · 대화 표시 프레임 '+ms(b.frame);
            return {boot,response:n?Math.round(n.responseStart):null,interactive:n?Math.round(n.domInteractive):null,load:n?Math.round(n.loadEventEnd):null,messages:document.querySelectorAll('#chat .mes').length,tap:r(m&&m.tap),input:r(m&&m.input),long:r(m&&m.long),details:m?.details?.()||"",observer:!!(m&&m.observer),active:!!(m&&m.active),duration:m&&Number.isFinite(m.start)?Math.max(0,Math.round((m.active?performance.now():m.end)-m.start)):null,menu:r(m&&m.menu),character:r(m&&m.character),profile:r(m&&m.profile)}})()
            """;
        web.evaluateJavascript(js,result->{if(destroyed||locked||!foreground)return;try{
            org.json.JSONObject j=new org.json.JSONObject(result);
            String report="SUCERRY Friends v"+VERSION+" · 모드 "+(prefs.getInt("mode",0)==0?"일반":"초경량")+" · 뷰어 "+VIEW_NAMES[viewerIndex()]+"\n"
                +"WebView 초기화: "+webInitMs+" ms\n서버 첫 확인: "+probeMs+" ms\n첫 화면 커밋: "+(visibleMs<0?"측정 없음":visibleMs+" ms")+"\n페이지 완료: "+(finishMs<0?"측정 없음":finishMs+" ms")
                +"\n문서 응답 시작: "+j.optString("response","-")+" ms\nDOM 준비: "+j.optString("interactive","-")+" ms\n문서 load: "+j.optString("load","-")+" ms\n표시 메시지: "+j.optInt("messages")
                +"\n"+j.optString("boot","")+"\n측정 지속 시간: "+(j.isNull("duration")?"미실행":j.optLong("duration")+" ms")+"\nJS 콘솔 오류/경고: "+consoleErrors+" / "+consoleWarnings+" (고유 로그 "+consoleLog.size()+"종)\n시스템 TTS: "+speechSupport+"\n\n"+metric("터치→프레임 근사",j.optJSONObject("tap"))+"\n"+metric("입력→프레임 근사",j.optJSONObject("input"))+"\n"+metric("프리셋 버튼→프레임 근사",j.optJSONObject("menu"))+"\n"+metric("캐릭터 버튼→프레임 근사",j.optJSONObject("character"))+"\n"+metric("연결 프로필 버튼→프레임 근사",j.optJSONObject("profile"))+"\n"+(j.optBoolean("observer")?metric("긴 작업",j.optJSONObject("long")):"긴 작업: 측정 없음/미지원")+"\n"+j.optString("details","")+"\n"+(j.optBoolean("active")?"측정 중 (중간 결과)":"측정 종료 또는 미실행");
            AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("성능 측정 결과").setMessage(report).setPositiveButton("닫기",null).setNeutralButton("복사",(x,w)->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("SUCERRY 성능",report));}).create();track(d);
        }catch(Exception e){Toast.makeText(this,"측정 결과를 읽을 수 없어.",Toast.LENGTH_SHORT).show();}});
    }
    private String metric(String label,org.json.JSONObject x){return label+": "+(x==null||x.optInt("count")==0?"표본 없음":x.optInt("count")+"회 / 평균 "+x.optInt("avg")+" ms / 최대 "+x.optInt("max")+" ms");}
    @Override protected void onResume(){super.onResume();foreground=true;if(web!=null)cpMenu(web);if(!locked&&backgroundAt>=0&&SystemClock.elapsedRealtime()-backgroundAt>=LOCK_MIN[lockIndex()]*60000L)showLock(false);backgroundAt=-1;if(locked)ui.post(this::maybeAutoBio);else deliverPick();syncPoster();if(updater!=null)updater.onResume();if(replies!=null){replies.clearReadNotifications();replies.foreground(true);}if(chatMemory!=null)chatMemory.resume();}
    @Override protected void onPause(){suspendKeyboard();if(Build.VERSION.SDK_INT>=33&&capture!=null)capture.cancelManual();if(chatMemory!=null)chatMemory.pause();foreground=false;syncPoster();if(updater!=null)updater.pause();if(replies!=null)replies.foreground(false);if(settingsDialog!=null)settingsDialog.dismiss();if(prefs.contains("pinHash")&&!locked){backgroundAt=SystemClock.elapsedRealtime();if(lockIndex()==0)showLock(false);}super.onPause();}
    @Override protected void onStop(){boolean wasPrompt=bioCancel!=null;cancelBio();if(locked&&!wasPrompt)autoBioAttempted=false;super.onStop();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==427){cpSaveAudio(result,data);return;}if(request==pickId&&chooser!=null)receivePick(result,data);}
    @Override public void onBackPressed(){if(!locked&&web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){destroyed=true;syncPoster();cpReset();connectionAttempt++;cancelBio();if(chatMemory!=null)chatMemory.close();if(updater!=null)updater.close();if(replies!=null)replies.close();ui.removeCallbacksAndMessages(null);io.shutdownNow();cookieIo.shutdown();if(chooser!=null)chooser.onReceiveValue(null);if(web!=null){WebView old=web;web=null;content.removeView(old);old.stopLoading();old.destroy();}super.onDestroy();}
}
