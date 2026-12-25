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
    private final java.util.ArrayDeque<String> consoleLog=new java.util.ArrayDeque<>();
    private final java.text.SimpleDateFormat consoleClock=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT);
    private long navigationAt=-1;
    private FrameLayout menu;
    private View updateDot;
    private UpdateManager updater;
    private ReplyNotifications replies;
    
    static final String VERSION="1.2.4";
    private JumpPoster jumpPoster;
    private boolean waitingForServer;
    private void syncPoster(){if(jumpPoster!=null)jumpPoster.play(waitingForServer&&foreground&&!locked&&!destroyed);}
    private ChatCapture capture;
    private int pageEpoch;
    private boolean pageValid(WebView target,int page){
        return page==pageEpoch&&web==target&&target!=null&&!destroyed&&loaded&&!pageFailed&&isCurrentOrigin(target.getUrl());
    }
    private String speechSupport="확인 전";
    private void vertexOnce(WebView target,int page){
        if(!prefs.getBoolean("vertexOnce",false)||!pageValid(target,page))return;
        ui.postDelayed(()->{
            if(!available()||!pageValid(target,page)||!prefs.getBoolean("vertexOnce",false))return;
            target.evaluateJavascript("""
                (()=>{
                  const c=window.SillyTavern?.getContext?.(), b=document.querySelector('#api_button_openai');
                  if(window.__suVertexChecked||document.hidden||c?.mainApi!=='openai'||
                     c.chatCompletionSettings?.chat_completion_source!=='vertexai'||
                     c.onlineStatus!=='no_connection'||c.isGenerating?.()||
                     !b||b.matches(':disabled,.disabled,[aria-disabled="true"]')||
                     document.querySelector('dialog[open],input[type=password]:focus,textarea:focus'))return false;
                  window.__suVertexChecked=true;
                  b.click();return true;
                })()
                """,null);
        },6500);
    }
    private void checkSpeechSupport(){final WebView target=web;if(target==null)return;target.evaluateJavascript("typeof SpeechSynthesisUtterance === 'function' && typeof speechSynthesis !== 'undefined'",r->{if(target==web&&!destroyed)speechSupport="true".equals(r)?"지원 감지":"시스템 TTS API 미지원 · 다른 TTS 제공자 사용 가능 여부 확인";});}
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
    private boolean locked, started, destroyed, foreground, requestedStart, loaded, pageFailed;
    private volatile int connectionAttempt;
    private ValueCallback<Uri[]> chooser;
    private static final int BG=0xfff7eff2, INK=0xff75536a;
    private int themeIndex=0; private ImageView menuHeart; private android.graphics.drawable.GradientDrawable badgeShape;
    private int tone(int color){return FriendsTheme.color(themeIndex,color);}
    int dialogStyle(){return FriendsTheme.dialog(themeIndex);}
    private void applyNativeTheme(){
        root.setBackgroundColor(tone(BG)); if(loading!=null)loading.setBackgroundColor(tone(BG)); if(status!=null)status.setTextColor(tone(INK));
        if(menuHeart!=null)menuHeart.setImageResource(FriendsTheme.icon(themeIndex));
        if(badgeShape!=null){badgeShape.setColor(tone(0xffd85e91));badgeShape.setStroke(dp(1),tone(0xfffff4fa));}
        getWindow().setStatusBarColor(tone(BG));getWindow().setNavigationBarColor(tone(BG));
    }
    private void themeSettings(boolean first){
        paperPanel("젤리 테마",list->{LinearLayout section=paperSection(list,"원하는 테마를 선택해 줘.");
            for(int i=0;i<3;i++){final int n=i; LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(72));row.setPadding(dp(8),dp(5),dp(8),dp(5));
                ImageView preview=new ImageView(this);preview.setImageResource(FriendsTheme.icon(i));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);row.addView(preview,new LinearLayout.LayoutParams(dp(55),dp(55)));
                TextView label=paperText(FriendsTheme.NAMES[i]+(themeIndex==i?"  ✓":""),16,tone(0xff654c60));label.setPadding(dp(12),0,0,0);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));section.addView(row,new LinearLayout.LayoutParams(-1,-2));
                row.setContentDescription(FriendsTheme.NAMES[i]+(themeIndex==i?" 선택됨":""));row.setOnClickListener(v->{themeIndex=n;prefs.edit().putInt("friendsTheme",n).putBoolean("themeChosen",true).apply();applyNativeTheme();afterSettings(first?this::firstServer:this::settings);});}
            section.addView(paperText("앱 설정과 잠금 화면에 적용돼. 실리테번 자체 테마는 바뀌지 않아.",12,tone(0xff986b86)));},first?this::firstServer:this::settings);
    }
    private void firstServer(){prefs.edit().putBoolean("themeChosen",true).apply();showStatus("서버 선택에서 내 실리테번을 연결해 줘.",false);serverSettings();}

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
        createLoading();applyNativeTheme();
        locked=prefs.contains("pinHash"); if(locked) showLock(false); else showLock(true);
    }
    private static final String KEYBOARD_PREF="keyboardGuardV2";
    private WebResourceResponse keyboardConflict(WebResourceRequest request){
        Uri address=request.getUrl();
        String path=address.getPath();
        if(request.isForMainFrame()||path==null||!path.endsWith("/index.js")||
                !path.toLowerCase(java.util.Locale.ROOT).matches(".*/scripts/extensions/third-party/st-keyboard-guard(?:-main)?/index[.]js")||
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
    private String guardSource;
    private void applyKeyboardGuard(WebView target){
        if(target==null||target!=web||!loaded||pageFailed||destroyed||!isCurrentOrigin(target.getUrl()))return;
        if(!prefs.getBoolean(KEYBOARD_PREF,true)){
            target.evaluateJavascript("window.__sucerryKeyboardGuard?.dispose()",null);
            return;
        }
        if(guardSource==null){
            try(java.io.InputStream stream=getAssets().open("keyboard-guard.js");
                java.util.Scanner reader=new java.util.Scanner(stream,"UTF-8").useDelimiter("\\A")){
                guardSource=reader.next();
            }catch(Exception ex){note("키보드 설정을 적용하지 못했어.");return;}
        }
        target.evaluateJavascript(guardSource,null);
    }
    private void keyboardRow(LinearLayout section){
        TextView[] row=new TextView[1];
        String title="입력칸 터치 시에만 키보드 열기 · ";
        row[0]=paperRow(section,title+(prefs.getBoolean(KEYBOARD_PREF,true)?"ON":"OFF"),"",()->{
            boolean on=!prefs.getBoolean(KEYBOARD_PREF,true);
            prefs.edit().putBoolean(KEYBOARD_PREF,on).apply();
            row[0].setText(title+(on?"ON":"OFF"));
            applyKeyboardGuard(web);
            note("기존 키보드 확장을 사용 중이면 작성한 내용을 저장하고 새로고침해 줘.");
        });
    }
    private void createWeb(){
        long init=SystemClock.elapsedRealtime();
        web=new WebView(this); content.addView(web,0,new FrameLayout.LayoutParams(-1,-1));
        if(Build.VERSION.SDK_INT>=33){
            WebView target=web;
            capture=new ChatCapture(target,()->!locked&&pageValid(target,pageEpoch)&&!prefs.getBoolean("secureScreen",false)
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
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){if(destroyed||v!=web)return;pageEpoch++;cancelChoice();replies.detach();chatMemory.detach();if(!local(Uri.parse(url))){v.stopLoading();pageFailed=true;loaded=false;showStatus("등록된 서버 외부로 이동하는 연결을 차단했어.",true);return;}pageFailed=false;loaded=false;navigationAt=SystemClock.elapsedRealtime();visibleMs=-1;finishMs=-1;consoleErrors=0;consoleWarnings=0;consoleLog.clear();}
            @Override public void onPageCommitVisible(WebView v,String url){if(!destroyed&&v==web&&!pageFailed&&local(Uri.parse(url))){if(visibleMs<0&&navigationAt>=0)visibleMs=SystemClock.elapsedRealtime()-navigationAt;}}
            @Override public void onPageFinished(WebView v,String url){if(destroyed||v!=web||pageFailed||loaded||!local(Uri.parse(url)))return; loaded=true;if(navigationAt>=0)finishMs=SystemClock.elapsedRealtime()-navigationAt;waitingForServer=false;syncPoster();loading.setVisibility(View.GONE);applyPerformance();applyKeyboardGuard(v);checkSpeechSupport();vertexOnce(v,pageEpoch);replies.attach(web);chatMemory.attach(web);if(!destroyed)cookieIo.execute(()->{try{CookieManager.getInstance().flush();}catch(Exception ignored){}});}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(!destroyed&&v==web&&r.isForMainFrame()){pageFailed=true;loaded=false;replies.detach();chatMemory.detach();showStatus("☠️ 연결이 끊겼어. 서버를 확인해 줘.",true);}}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                if(v==web){connectionAttempt++;loaded=false;pageFailed=true;replies.detach();chatMemory.detach();web=null;
                    cancelChoice();
                    content.removeView(v);v.destroy();if(!destroyed)showStatus("☠️ 화면 연결이 종료됐어. 다시 연결해 줘.",true);
                }else{if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);v.destroy();}
                return true;
            }
            @Override public void onReceivedHttpAuthRequest(WebView v,HttpAuthHandler h,String host,String realm){
                String expected=Uri.parse(serverUrl).getHost();if(v!=web||host==null||!host.equalsIgnoreCase(expected)||locked||!foreground||(v.getUrl()!=null&&!isCurrentOrigin(v.getUrl()))){h.cancel();return;}
                LinearLayout fields=new LinearLayout(MainActivity.this);fields.setOrientation(1);fields.setPadding(dp(20),0,dp(20),0);EditText user=new EditText(MainActivity.this),pass=new EditText(MainActivity.this);user.setHint("서버 아이디");pass.setHint("서버 비밀번호");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);pass.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);user.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);fields.addView(user);fields.addView(pass);
                track(new AlertDialog.Builder(MainActivity.this,dialogStyle()).setTitle("실리테번 로그인").setMessage("등록한 서버: "+expected+"\n이 서버의 로그인 요청인지 확인해 줘.").setView(fields).setPositiveButton("로그인",(d,w)->h.proceed(user.getText().toString(),pass.getText().toString())).setNegativeButton("취소",(d,w)->h.cancel()).setOnCancelListener(d->h.cancel()).create());
            }
        });
        final WebView sourceWeb=web;
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onConsoleMessage(ConsoleMessage msg){if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR||msg.messageLevel()==ConsoleMessage.MessageLevel.WARNING){if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR)consoleErrors++;else consoleWarnings++;
                if(consoleLog.size()>=120)consoleLog.removeFirst();consoleLog.addLast(consoleClock.format(new java.util.Date())+" "+msg.messageLevel()+" "+redact(msg.sourceId())+":"+msg.lineNumber()+"\n"+redact(msg.message()));}return true;}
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
        if(!available()||!pageValid(v,pageEpoch)||chooser!=null)return false;
        String types=String.join(",",p.getAcceptTypes()==null?new String[0]:p.getAcceptTypes()).toLowerCase(java.util.Locale.ROOT);
        boolean photos=!types.trim().isEmpty();
        for(String kind:types.split(",")){
            String mime=kind.trim();
            if(!mime.startsWith("image/")&&!mime.matches("[.](png|jpe?g|webp|gif|heic)"))photos=false;
        }
        many=p.getMode()==WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        pickPage=pageEpoch;pickView=v;chooser=cb;waitingPick=false;pendingPick=null;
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
        Uri[] selected=pageValid(pickView,pickPage)?pendingPick:null;
        pendingPick=null;pickView=null;cb.onReceiveValue(selected);
    }
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void selectMessages(){
        if(!pageValid(web,pageEpoch)){note("채팅을 먼저 열어 줘.");return;}
        try(java.io.InputStream in=getAssets().open("sucerry-select.js")){
            java.util.Scanner sc=new java.util.Scanner(in,"UTF-8").useDelimiter("\\A");
            web.evaluateJavascript(sc.next(),r->{try{Object msg=new org.json.JSONTokener(r).nextValue();if(msg instanceof String&&!msg.equals(""))note((String)msg);}catch(Exception ignored){}});
        }catch(Exception e){note("선택 메뉴를 열 수 없어.");}
    }

    private void longShot(){
        if(Build.VERSION.SDK_INT<33||capture==null||prefs.getBoolean("secureScreen",false)){
            note("Android 13 이상에서 스크린샷 차단을 꺼야 해.");return;
        }
        track(new AlertDialog.Builder(this,dialogStyle()).setTitle("채팅 긴 캡처")
          .setMessage("로드된 마지막 대화부터 최대 4화면을 갤러리에 저장해. 다른 사람에게 보일 수 있으니 민감한 내용은 확인해 줘.")
          .setNegativeButton("취소",null).setPositiveButton("PNG 저장",(d,w)->{
              WebView target=web;int page=pageEpoch;
              ui.postDelayed(()->{if(available()&&pageValid(target,page))capture.save(4,this::note);},300);
          }).create());
    }
    private void cancelChoice(){
        ValueCallback<Uri[]> old=chooser;
        chooser=null;pickView=null;pendingPick=null;waitingPick=false;
        if(old!=null)try{old.onReceiveValue(null);}catch(RuntimeException ignored){}
    }
    private boolean local(Uri u){return u!=null&&isCurrentOrigin(u.toString());}
    boolean isCurrentOrigin(String value){return ServerAddress.sameOrigin(serverUrl,value);}
    private boolean termuxSelected(){return URL.equals(serverUrl);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(tone(INK));t.setGravity(Gravity.CENTER);return t;}
    private Button button(String title,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setOnClickListener(v->action.run());return b;}
    private void createLoading(){
        loading=new LinearLayout(this);loading.setOrientation(1);loading.setGravity(Gravity.CENTER);loading.setBackgroundColor(tone(BG));loading.setPadding(dp(14),dp(10),dp(14),dp(10));
        jumpPoster=new JumpPoster(this);loading.addView(jumpPoster,new LinearLayout.LayoutParams(-1,0,1));
        status=text("실리테번 연결 준비 중...",14);loading.addView(status,new LinearLayout.LayoutParams(-1,-2));
        retry=button("다시 연결",()->connect());retry.setVisibility(View.GONE);loading.addView(retry);
        termuxLaunch=button("명령어 복사 + Termux 열기",this::copyAndOpenTermux);loading.addView(termuxLaunch);
        loading.addView(button("서버 선택",this::serverSettings));content.addView(loading,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showStatus(String message,boolean canRetry){loading.setVisibility(View.VISIBLE);waitingForServer=!canRetry;syncPoster();status.setText(message);retry.setVisibility(canRetry?View.VISIBLE:View.GONE);if(termuxLaunch!=null)termuxLaunch.setVisibility(termuxSelected()?View.VISIBLE:View.GONE);}
    private boolean probe(String address){HttpURLConnection c=null;try{c=(HttpURLConnection)new java.net.URL(address).openConnection();int timeout=URL.equals(address)?1100:4000;c.setConnectTimeout(timeout);c.setReadTimeout(timeout);c.setInstanceFollowRedirects(false);int code=c.getResponseCode();return code>=200&&code<500;}catch(Exception e){return false;}finally{if(c!=null)c.disconnect();}}
    private void connect(){if(locked||destroyed)return;prefs.edit().putBoolean("serverChosen",true).apply();started=true;int attempt=++connectionAttempt;requestedStart=false;loaded=false;connectAt=SystemClock.elapsedRealtime();visibleMs=-1;finishMs=-1;showStatus("연결 확인 중...",false);if(web==null)createWeb();String address=serverUrl;io.execute(()->{long begin=SystemClock.elapsedRealtime();boolean ok=probe(address);long elapsed=SystemClock.elapsedRealtime()-begin;ui.post(()->{if(destroyed||attempt!=connectionAttempt||locked)return;probeMs=elapsed;if(ok){openWeb();}else if(termuxSelected()){startTermux(attempt);}else{showStatus("서버 응답이 없어. 서버 주소와 VPN 연결을 확인해 줘. HTTPS라면 인증서도 확인해 줘.",true);}});});}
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
            cancelChoice();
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
        paperMenu("My little server ♡",labels.toArray(new String[0]),i->{if(i<count)switchServer(urls.get(i));else if(i==count)editServer(null);else if(i==count+1)termuxSettings();else if(i==count+2)manageServers();else connect();},this::settings);
    }
    private void termuxSettings(){
        boolean supported=termuxCommandSupported();String[] labels={"시작 명령어 수정", "명령어 복사 + Termux 열기", "Termux만 열기",supported?"자동 실행 · "+(prefs.getBoolean("termuxAuto",false)?"ON":"OFF"):"외부 실행 미지원 · 위젯 또는 수동 실행",supported?"명령 실행 권한 확인":"위젯 / 수동 실행 안내"};
        paperMenu("Termux 실행",labels,i->{if(i==0)editCommand();else if(i==1)copyAndOpenTermux();else if(i==2)openTermux();else if(i==3&&supported){prefs.edit().putBoolean("termuxAuto",!prefs.getBoolean("termuxAuto",false)).apply();termuxSettings();}else if(i==4&&supported){if(checkSelfPermission(TERMUX_PERMISSION)==PackageManager.PERMISSION_GRANTED)Toast.makeText(this,"명령 실행 권한이 허용되어 있어.",Toast.LENGTH_SHORT).show();else requestPermissions(new String[]{TERMUX_PERMISSION},12);}else track(new AlertDialog.Builder(this,dialogStyle()).setTitle("Termux 실행 안내").setMessage("플레이스토어 등 외부 명령 실행 미지원 버전은 명령어를 복사한 뒤 Termux에서 붙여넣고 Enter를 눌러 줘. 홈 화면 위젯도 사용할 수 있어. 자동 입력은 하지 않아.\n\n배포 저장소 README의 SUCERRY-FRIENDS-START 스크립트를 만들어 홈 화면 1×1 Shortcut에 등록하면 서버 시작 후 이 앱을 여는 방식도 시도할 수 있어.").setPositiveButton("확인",(d,w)->termuxSettings()).create());},this::serverSettings);
    }
    private void editCommand(){
        EditText input=new EditText(this);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);input.setText(startCommand());input.setHint(DEFAULT_COMMAND);input.setMinLines(2);
        AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("실리테번 시작 명령어").setMessage("본인이 신뢰하는 시작 명령만 입력해 줘. 비밀번호나 API 키는 넣지 마.").setView(input).setPositiveButton("저장",null).setNegativeButton("취소",(x,w)->termuxSettings()).setNeutralButton("기본값",null).create();track(d);d.getButton(-3).setOnClickListener(v->input.setText(DEFAULT_COMMAND));d.getButton(-1).setOnClickListener(v->{String cmd=input.getText().toString().trim();if(cmd.isEmpty()||cmd.length()>2048||cmd.indexOf(0)>=0){input.setError("1~2048자 명령어를 입력해 줘.");return;}prefs.edit().putString("termuxCommand",cmd).apply();d.dismiss();termuxSettings();});
    }
    private void manageServers(){org.json.JSONArray a=profiles();java.util.ArrayList<String> labels=new java.util.ArrayList<>(),urls=new java.util.ArrayList<>();for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x!=null){labels.add(x.optString("name"));urls.add(x.optString("url"));}}if(labels.isEmpty()){Toast.makeText(this,"등록한 원격 서버가 없어.",Toast.LENGTH_SHORT).show();serverSettings();return;}paperMenu("등록 서버 관리",labels.toArray(new String[0]),i->editServer(urls.get(i)),this::serverSettings);}
    private void editServer(String oldUrl){
        org.json.JSONArray a=profiles();org.json.JSONObject old=null;for(int i=0;i<a.length();i++){org.json.JSONObject x=a.optJSONObject(i);if(x!=null&&x.optString("url").equals(oldUrl)){old=x;break;}}
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(dp(20),0,dp(20),0);EditText name=new EditText(this),address=new EditText(this);name.setSingleLine(true);name.setHint("서버 이름 (집 / 작업실 등)");address.setSingleLine(true);address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);address.setHint("https:// 또는 http://100.x.x.x:8000");address.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);Spinner type=new Spinner(this);type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"PC / Tailscale","Oracle Cloud"}));if(old!=null){name.setText(old.optString("name"));address.setText(old.optString("url"));type.setSelection("Oracle Cloud".equals(old.optString("type"))?1:0);}fields.addView(name);fields.addView(type);fields.addView(address);fields.addView(paperText("HTTPS 또는 Tailscale IPv4 HTTP 주소를 등록할 수 있어. HTTP 사용 시 Tailscale VPN을 먼저 연결하고 기존 서버 인증을 유지해 줘.",12,tone(0xff986b86)));
        AlertDialog.Builder builder=new AlertDialog.Builder(this,dialogStyle()).setTitle(oldUrl==null?"서버 추가":"서버 수정").setView(fields).setPositiveButton("저장",null).setNegativeButton("취소",(d,w)->serverSettings());if(oldUrl!=null)builder.setNeutralButton("삭제",null);AlertDialog d=builder.create();track(d);
        if(oldUrl!=null)d.getButton(-3).setOnClickListener(v->{d.dismiss();track(new AlertDialog.Builder(this,dialogStyle()).setTitle("연결 설정 삭제").setMessage("앱에 저장한 연결 설정만 삭제해. 서버와 실제 채팅 데이터는 삭제하지 않아.").setPositiveButton("삭제",(x,w)->{removeProfile(oldUrl);if(oldUrl.equals(serverUrl))switchServer(URL);else serverSettings();}).setNegativeButton("취소",(x,w)->serverSettings()).create());});
        d.getButton(-1).setOnClickListener(v->{String n=name.getText().toString().trim(),url=ServerAddress.normalize(address.getText().toString());if(n.isEmpty()||n.length()>60){name.setError("이름을 1~60자로 입력해 줘.");return;}if(url==null){address.setError("HTTPS 또는 Tailscale HTTP 주소를 입력해 줘. 경로, 토큰, 계정 정보는 제외해 줘.");return;}if(!url.equals(oldUrl)&&hasProfile(url)){address.setError("이미 등록된 서버야.");return;}if(oldUrl==null&&profiles().length()>=20){address.setError("최대 20개까지 등록할 수 있어.");return;}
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
        curtain=new FrameLayout(this);curtain.setBackgroundColor(tone(0xffa99aa6));curtain.setClickable(true);curtain.setFocusableInTouchMode(true);root.addView(curtain,new FrameLayout.LayoutParams(-1,-1));curtain.requestFocus();content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);menu.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
    private void securitySettings(){if(locked)return;String[] options={"우선 인증 · "+(fingerFirst()?"지문":"비밀번호"),"자동 잠금 · "+lockLabel(),"앱 비밀번호 변경","최근 앱 화면 숨기기 · 항상 ON"};paperMenu("보안 설정",options,i->{if(i==0)authSettings();else if(i==1)paperChoice("백그라운드 자동 잠금",new String[]{"즉시","1분","5분","10분","30분"},lockIndex(),w->prefs.edit().putInt("lockIndex",w).apply(),this::securitySettings);else if(i==2)changePin();else track(new AlertDialog.Builder(this,dialogStyle()).setTitle("최근 앱 화면 숨기기").setMessage("최근 앱 미리보기에서 채팅 화면을 숨겨. Android 12 이하에서는 스크린샷도 차단돼.").setPositiveButton("확인",(d,w)->securitySettings()).create());},this::settings);}
    private void authSettings(){paperPanel("우선 인증 방식",list->{LinearLayout section=paperSection(list,"♡");String[] names={"지문 인증","비밀번호 입력"};TextView[] rows=new TextView[2];
        rows[0]=paperRow(section,names[0],"",()->{if(!biometricReady()){Toast.makeText(this,"갤럭시 설정에서 지문을 먼저 등록해 줘.",Toast.LENGTH_LONG).show();return;}if(!prefs.getBoolean("biometricEnabled",false)){afterSettings(()->confirmCurrentPin(()->{prefs.edit().putBoolean("biometricEnabled",true).putBoolean("fingerFirst",true).apply();authSettings();}));return;}prefs.edit().putBoolean("fingerFirst",true).apply();for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==0);});
        rows[1]=paperRow(section,names[1],"",()->{prefs.edit().putBoolean("fingerFirst",false).apply();for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==1);});
        for(int j=0;j<2;j++)markChoice(rows[j],names[j],"",j==(fingerFirst()?0:1));
        section.addView(paperText("지문 우선은 자동 인증창, 비밀번호 우선은 하트 키패드가 먼저 열려. 기존에 지문을 사용하지 않았다면 처음 활성화할 때 PIN을 확인해.",12,tone(0xff986b86)));paperRow(section,"완료 ♡","",()->afterSettings(this::securitySettings));},this::securitySettings);}
    // Keep native text rendering independent of the decorative tape.
    private final class TapeTextView extends TextView {
        private int tapeLength;
        private final android.graphics.Paint tapePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path tapePath = new android.graphics.Path();
        TapeTextView(){ super(MainActivity.this); tapePaint.setColor(tone(0xffe9b8cb)); }
        void choice(String label,String detail,boolean active){
            tapeLength=active?label.length():0;
            setText(label+detail);
            setPadding(0,0,0,dp(5));
            setSelected(active);
            if(getParent() instanceof View)((View)getParent()).setSelected(active);
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas){
            android.text.Layout layout=getLayout();
            if(tapeLength>0 && layout!=null){
                int end=Math.min(tapeLength,getText().length());
                int save=canvas.save();
                canvas.translate(getCompoundPaddingLeft(),getTotalPaddingTop());
                for(int line=0;line<layout.getLineCount() && layout.getLineStart(line)<end;line++){
                    int start=layout.getLineStart(line), stop=Math.min(end,layout.getLineVisibleEnd(line));
                    if(stop<=start)continue;
                    float left=layout.getPrimaryHorizontal(start);
                    float right=stop==layout.getLineEnd(line)?layout.getLineRight(line):layout.getPrimaryHorizontal(stop);
                    float x0=Math.min(left,right), x1=Math.max(left,right);
                    if(x1-x0<dp(3))continue;
                    float y0=layout.getLineBaseline(line)+dp(1), y1=y0+dp(4);
                    tapePath.reset();
                    tapePath.moveTo(x0,y0+dp(1));tapePath.lineTo(x1,y0);
                    tapePath.lineTo(x1-dp(2),y1);tapePath.lineTo(x0+dp(1),y1-dp(1));tapePath.close();
                    canvas.drawPath(tapePath,tapePaint);
                }
                canvas.restoreToCount(save);
            }
            super.onDraw(canvas);
        }
    }
    private void markChoice(TextView row,String label,String detail,boolean selected){
        ((TapeTextView)row).choice(label,detail,selected);
    }
    private android.graphics.drawable.GradientDrawable paper(int color,int stroke,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    private TextView paperText(CharSequence value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private LinearLayout paperSection(LinearLayout parent,String title){
        TextView h=paperText(title,12,tone(0xff986b86));h.setTypeface(null,android.graphics.Typeface.BOLD);h.setPadding(dp(9),dp(13),0,dp(6));parent.addView(h);
        LinearLayout section=new LinearLayout(this);section.setOrientation(1);section.setPadding(dp(10),dp(3),dp(10),dp(3));section.setBackground(paper(tone(0xfffffcfa),tone(0xffeedce7),16));parent.addView(section,new LinearLayout.LayoutParams(-1,-2));return section;
    }
    private TextView paperRow(LinearLayout section,CharSequence label,String trailing,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(5),dp(8),dp(5),dp(8));row.setMinimumHeight(dp(46));
        TapeTextView t=new TapeTextView();t.setText(label);t.setTextSize(14);t.setTextColor(tone(0xff654c60));t.setGravity(Gravity.CENTER_VERTICAL);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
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
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);TextView arrow=paperText("‹",30,tone(0xff9c6b89));arrow.setGravity(Gravity.CENTER);arrow.setContentDescription("뒤로");head.addView(arrow,new LinearLayout.LayoutParams(dp(44),dp(44)));TextView t=paperText(title,19,tone(0xff956583));t.setTypeface(null,android.graphics.Typeface.BOLD);head.addView(t,new LinearLayout.LayoutParams(0,-2,1));TextView close=paperText("×",26,tone(0xff9c6b89));close.setGravity(Gravity.CENTER);close.setContentDescription("닫기");head.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));page.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=new LinearLayout(this);list.setOrientation(1);list.setPadding(0,dp(8),0,dp(6));scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,-2));body.accept(list);
        AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setView(page).create();arrow.setOnClickListener(v->{d.dismiss();if(available())back.run();});close.setOnClickListener(v->d.dismiss());d.setOnKeyListener((x,k,e)->{if(k==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP){d.dismiss();if(available())back.run();return true;}return false;});track(d);Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(24),dp(440)),-2);}
    }
    void paperMenu(String title,String[] labels,java.util.function.IntConsumer action,Runnable back){paperPanel(title,list->{LinearLayout section=paperSection(list,"♡");for(int i=0;i<labels.length;i++){final int n=i;paperRow(section,labels[i],"",()->{if(settingsDialog!=null)settingsDialog.dismiss();if(available())action.accept(n);});}},back);}
    private void paperChoice(String title,String[] labels,int current,java.util.function.IntConsumer select,Runnable back){paperPanel(title,list->{LinearLayout section=paperSection(list,"♡");TextView[] rows=new TextView[labels.length];for(int i=0;i<labels.length;i++){final int n=i;rows[i]=paperRow(section,labels[i],"",()->{select.accept(n);for(int j=0;j<rows.length;j++)markChoice(rows[j],labels[j],"",j==n);});markChoice(rows[i],labels[i],"",i==current);}TextView done=paperRow(section,"완료 ♡","",()->{if(settingsDialog!=null)settingsDialog.dismiss();back.run();});((View)done.getParent()).setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(tone(0x22bd7898)),jellyAction(true),null));done.setGravity(Gravity.CENTER);},back);}
    private void readingSettings(){paperMenu("마지막 읽던 위치",new String[]{"위치 기억 · "+(chatMemory.enabled()?"ON":"OFF"),"저장한 위치 지우기"},i->{if(i==0){chatMemory.setEnabled(!chatMemory.enabled());readingSettings();}else track(new AlertDialog.Builder(this,dialogStyle()).setTitle("읽던 위치 기록 삭제").setMessage("저장된 스크롤 위치만 지워. 실제 채팅은 그대로야.").setPositiveButton("삭제",(d,w)->{chatMemory.clear();readingSettings();}).setNegativeButton("취소",(d,w)->readingSettings()).create());},this::settings);}
    private void afterSettings(Runnable action){if(settingsDialog!=null)settingsDialog.dismiss();if(available())action.run();}
    void settings(){suspendKeyboard();
        if(!available())return;
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(18),dp(12),dp(18),dp(10));page.setBackground(paper(tone(0xfffaf0f4),0,22));
        LinearLayout title=new LinearLayout(this);title.setGravity(Gravity.CENTER_VERTICAL);ImageView heart=new ImageView(this);heart.setImageResource(FriendsTheme.icon(themeIndex));title.addView(heart,new LinearLayout.LayoutParams(dp(39),dp(39)));LinearLayout wording=new LinearLayout(this);wording.setOrientation(1);wording.setPadding(dp(8),0,0,0);TextView name=paperText("SUCERRY Friends",21,tone(0xff956583));name.setTypeface(null,android.graphics.Typeface.BOLD);wording.addView(name);wording.addView(paperText("MY LITTLE DIARY  ·  v"+VERSION,10,tone(0xff9b8193)));title.addView(wording,new LinearLayout.LayoutParams(0,-2,1));TextView close=paperText("×",28,tone(0xff9c6b89));close.setGravity(Gravity.CENTER);close.setContentDescription("설정 닫기");close.setOnClickListener(v->{if(settingsDialog!=null)settingsDialog.dismiss();});title.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));page.addView(title);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout display=paperSection(list,"01  화면 & 성능");String[] labels={"일반 모드","초경량 모드"};String[] descriptions={"  원래 디자인","  블러·그림자·화면 전환 제한"};int[] modesValues={0,2};TextView[] modes=new TextView[2];for(int i=0;i<2;i++){final int selected=i;modes[i]=paperRow(display,labels[i]+descriptions[i],"",()->{prefs.edit().putInt("mode",modesValues[selected]).apply();applyPerformance();for(int j=0;j<2;j++)markChoice(modes[j],labels[j],descriptions[j],j==selected);});markChoice(modes[i],labels[i],descriptions[i],prefs.getInt("mode",0)==modesValues[i]);}
        paperRow(display,"화면 새로고침","↻",()->afterSettings(this::refreshPage));
        paperRow(display,"젤리 테마",FriendsTheme.NAMES[themeIndex]+"  ›",()->afterSettings(()->themeSettings(false)));
        paperRow(display,"뷰어 크기",VIEW_NAMES[viewerIndex()]+"  ›",()->afterSettings(this::viewerSettings));
        LinearLayout reading=paperSection(list,"02  나의 채팅");paperRow(reading,"마지막 읽던 위치",chatMemory.enabled()?"ON  ›":"OFF  ›",()->afterSettings(this::readingSettings));paperRow(reading,"메시지 선택 삭제","›",()->afterSettings(this::selectMessages));paperRow(reading,"채팅 긴 캡처","›",()->afterSettings(this::longShot));
        keyboardRow(reading);
        TextView[] vertex=new TextView[1];
        String label="Vertex 연결 1회 재시도 · ";
        vertex[0]=paperRow(reading,label+(prefs.getBoolean("vertexOnce",false)?"ON":"OFF"),"",()->{
            boolean value=!prefs.getBoolean("vertexOnce",false);
            prefs.edit().putBoolean("vertexOnce",value).apply();
            vertex[0].setText(label+(value?"ON":"OFF"));
            if(value)note("다음 페이지 로드부터 연결이 끊긴 Vertex에 한 번만 재시도해.");
        });
        LinearLayout alarm=paperSection(list,"03  알림");paperRow(alarm,"캐릭터 알림","›",()->afterSettings(()->replies.settings()));
        LinearLayout security=paperSection(list,"04  나의 비밀");paperRow(security,"보안 설정","›",()->afterSettings(this::securitySettings));TextView[] secure=new TextView[1];secure[0]=paperRow(security,"스크린샷 차단 · "+(prefs.getBoolean("secureScreen",false)?"ON":"OFF"),"",()->{boolean on=!prefs.getBoolean("secureScreen",false);prefs.edit().putBoolean("secureScreen",on).apply();if(on||Build.VERSION.SDK_INT<33)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);secure[0].setText("스크린샷 차단 · "+(on?"ON":"OFF"));});paperRow(security,"앱 잠그기","›",()->afterSettings(()->showLock(false)));
        LinearLayout server=paperSection(list,"05  서버 & 업데이트");paperRow(server,"서버 연결",termuxSelected()?"Termux  ›":"원격  ›",()->afterSettings(this::serverSettings));paperRow(server,"앱 업데이트",updater.hasUpdate()?"NEW  ›":"›",()->afterSettings(()->updater.settings()));
        LinearLayout info=paperSection(list,"06  앱 정보");paperRow(info,"버전 정보","v"+VERSION,()->afterSettings(()->track(new AlertDialog.Builder(this,dialogStyle()).setTitle("SUCERRY v"+VERSION).setMessage("MY LITTLE DIARY ♡\n가볍고 빠른 실리테번 뷰어 · Friends").setPositiveButton("확인",(d,w)->settings()).create())));paperRow(info,"성능 진단 및 오류 로그","›",()->afterSettings(this::diagnostics));
        TextView footer=paperText("♡  made for your stories",11,tone(0xffac889e));footer.setGravity(Gravity.CENTER);footer.setPadding(0,dp(10),0,dp(2));list.addView(footer);
        AlertDialog dialog=new AlertDialog.Builder(this,dialogStyle()).setView(page).create();track(dialog);Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));int width=Math.min(getResources().getDisplayMetrics().widthPixels-dp(24),dp(440));int height=Math.min(Math.max(dp(240),root.getHeight()-root.getPaddingTop()-root.getPaddingBottom()-dp(28)),dp(670));w.setLayout(width,height);}
    }
    private void refreshPage(){
        if(!available())return;
        if(web==null||!loaded||!isCurrentOrigin(web.getUrl())){connect();return;}
        track(new AlertDialog.Builder(this,dialogStyle()).setTitle("화면 새로고침")
            .setMessage("작성 중인 입력이나 생성 중인 답변이 있다면 먼저 완료해 줘. 서버는 재시작하지 않아.")
            .setPositiveButton("새로고침",(d,w)->reloadWithReadingPosition()).setNegativeButton("취소",null).create());
    }
    private void reloadWithReadingPosition(){
        if(!available()||web==null||!loaded||!isCurrentOrigin(web.getUrl()))return;
        final WebView target=web;final long nav=navigationAt;final boolean[] done={false};
        Runnable reload=()->{if(done[0])return;done[0]=true;if(available()&&target==web&&loaded&&nav==navigationAt&&isCurrentOrigin(target.getUrl()))target.reload();};
        ui.postDelayed(reload,800);
        target.evaluateJavascript("window.__sucerryReading?.flush()",result->{ui.removeCallbacks(reload);reload.run();});
    }
    private int viewerIndex(){return Math.max(0,Math.min(3,prefs.getInt("viewerSize",1)));}
    private void viewerSettings(){if(locked)return;paperChoice("뷰어 크기",VIEW_NAMES,viewerIndex(),w->{prefs.edit().putInt("viewerSize",w).apply();applyPerformance();},this::settings);}
    private void applyPerformance(){
        if(web==null||!loaded||!local(Uri.parse(web.getUrl()==null?"":web.getUrl())))return;
        int mode=prefs.getInt("mode",0), zoom=VIEW_SIZES[viewerIndex()];
        if(web.getSettings().getTextZoom()!=100)web.getSettings().setTextZoom(100);
        String css=mode==0?"":"#chat, .mes, .drawer-content, #send_form, #top-settings-holder {backdrop-filter:none!important; -webkit-backdrop-filter:none!important; box-shadow:none!important;} #chat .mes, #chat .mes * {text-shadow:none!important;}";
        // Do not clamp extension animations or transitions to 1ms. Infinite typing loops can flicker.
        // Keep descendant animations and pseudo-elements intact; limit only container transitions.
        if(mode!=0)css+=" #chat .mes, .drawer-content {transition:none!important;}";
        // Keep the native viewport and all avatar dimensions unchanged. Only scale text locally.
        if(zoom!=100)css+=" #chat .mes .mesAvatarWrapper, #chat .mes .avatar {flex-shrink:0!important;} #chat .mes .mes_block {min-width:0;} #chat .mes_text, #send_textarea {font-size:"+zoom+"%!important; overflow-wrap:anywhere;} #chat .mes_text img {max-width:100%;height:auto;} .welcomeRecent .recentChat .chatNameContainer {font-size:calc(var(--mainFontSize, 1rem) * "+(zoom/100.0)+")!important;} .welcomeRecent .recentChat .chatMessageContainer {font-size:calc(var(--mainFontSize, 1rem) * "+(zoom*0.0085)+")!important;} .welcomeRecent .recentChat .recentChatInfo {min-width:0;} .welcomeRecent .recentChat .avatar {flex:0 0 auto!important;} .welcomeRecent .recentChat .chatName {min-width:0;} ";
        web.evaluateJavascript("(()=>{let s=document.getElementById('sucerry-app-performance');if(!s){s=document.createElement('style');s.id='sucerry-app-performance';document.head.append(s);}const css="+org.json.JSONObject.quote(css)+";if(s.textContent!==css)s.textContent=css;})()",null);
    }
    private boolean canDiagnose(){return !locked&&web!=null&&loaded&&local(Uri.parse(web.getUrl()==null?"":web.getUrl()));}
    private String redact(String raw){return SafeLog.redact(raw);}
    private void copy(String label,String value){android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=ClipData.newPlainText(label,value);if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}cb.setPrimaryClip(clip);}
    void track(AlertDialog d){if(!available())return;if(settingsDialog!=null&&settingsDialog!=d)settingsDialog.dismiss();settingsDialog=d;d.setOnDismissListener(x->{if(settingsDialog==d)settingsDialog=null;});d.show();decorateDialog(d);}
    private void logs(){java.util.LinkedHashMap<String,Integer> grouped=new java.util.LinkedHashMap<>();for(String entry:consoleLog){String key=entry.replaceFirst("^\\S+ ","");grouped.put(key,grouped.getOrDefault(key,0)+1);}java.util.ArrayList<String> lines=new java.util.ArrayList<>();for(java.util.Map.Entry<String,Integer> e:grouped.entrySet())lines.add(e.getKey()+(e.getValue()>1?" (×"+e.getValue()+")":""));String log=lines.isEmpty()?"기록 없음":android.text.TextUtils.join("\n\n",lines);track(new AlertDialog.Builder(this,dialogStyle()).setTitle("JS 로그 (최근 120개)").setMessage("시스템 TTS · "+speechSupport+"\n\n자동 가림은 완전하지 않아. 채팅·토큰이 남아 있는지 공유 전 확인해 줘.\n\n"+log).setPositiveButton("닫기",null).setNeutralButton("복사",(d,w)->copy("SUCERRY 로그",log)).setNegativeButton("초기화",(d,w)->{consoleLog.clear();consoleErrors=consoleWarnings=0;}).create());}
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
            let timer;const stop=()=>{if(!m.active)return;m.active=false;m.end=performance.now();clearTimeout(timer);document.removeEventListener('pointerup',tap,true);document.removeEventListener('input',input,true);if(obs)obs.disconnect()};m.stop=stop;timer=setTimeout(stop,30000);return true})()
            """;
        consoleLog.clear();consoleErrors=consoleWarnings=0;web.evaluateJavascript(js,result->{if(!destroyed&&!locked)Toast.makeText(this,"true".equals(result)?"30초 측정 시작! 메뉴와 입력창을 사용해 봐.":"측정을 시작하지 못했어.",Toast.LENGTH_SHORT).show();});
    }
    private void showMetrics(){
        if(!canDiagnose()){Toast.makeText(this,"연결된 화면이 없어.",Toast.LENGTH_SHORT).show();return;}
        String js="""
            (()=>{const n=performance.getEntriesByType('navigation')[0],m=window.__sucerryMeasure;const r=x=>x?{count:x.n,avg:x.n?Math.round(x.sum/x.n):0,max:Math.round(x.max)}:null;return {response:n?Math.round(n.responseStart):null,interactive:n?Math.round(n.domInteractive):null,load:n?Math.round(n.loadEventEnd):null,messages:document.querySelectorAll('#chat .mes').length,tap:r(m&&m.tap),input:r(m&&m.input),long:r(m&&m.long),observer:!!(m&&m.observer),active:!!(m&&m.active),duration:m&&Number.isFinite(m.start)?Math.max(0,Math.round((m.active?performance.now():m.end)-m.start)):null,menu:r(m&&m.menu),character:r(m&&m.character),profile:r(m&&m.profile)}})()
            """;
        web.evaluateJavascript(js,result->{if(destroyed||locked||!foreground)return;try{
            org.json.JSONObject j=new org.json.JSONObject(result);
            String report="SUCERRY v"+VERSION+" · 모드 "+(prefs.getInt("mode",0)==0?"일반":"초경량")+" · 뷰어 "+VIEW_NAMES[viewerIndex()]+"\n"
                +"WebView 초기화: "+webInitMs+" ms\n서버 첫 확인: "+probeMs+" ms\n첫 화면 커밋: "+(visibleMs<0?"측정 없음":visibleMs+" ms")+"\n페이지 완료: "+(finishMs<0?"측정 없음":finishMs+" ms")
                +"\n문서 응답 시작: "+j.optString("response","-")+" ms\nDOM 준비: "+j.optString("interactive","-")+" ms\n문서 load: "+j.optString("load","-")+" ms\n표시 메시지: "+j.optInt("messages")
                +"\n측정 지속 시간: "+(j.isNull("duration")?"미실행":j.optLong("duration")+" ms")+"\nJS 콘솔 오류/경고: "+consoleErrors+" / "+consoleWarnings+"\n\n"+metric("터치→프레임 근사",j.optJSONObject("tap"))+"\n"+metric("입력→프레임 근사",j.optJSONObject("input"))+"\n"+metric("프리셋 버튼→프레임 근사",j.optJSONObject("menu"))+"\n"+metric("캐릭터 버튼→프레임 근사",j.optJSONObject("character"))+"\n"+metric("연결 프로필 버튼→프레임 근사",j.optJSONObject("profile"))+"\n"+(j.optBoolean("observer")?metric("긴 작업",j.optJSONObject("long")):"긴 작업: 측정 없음/미지원")+"\n"+(j.optBoolean("active")?"측정 중 (중간 결과)":"측정 종료 또는 미실행");
            AlertDialog d=new AlertDialog.Builder(this,dialogStyle()).setTitle("성능 측정 결과").setMessage(report).setPositiveButton("닫기",null).setNeutralButton("복사",(x,w)->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("SUCERRY 성능",report));}).create();track(d);
        }catch(Exception e){Toast.makeText(this,"측정 결과를 읽을 수 없어.",Toast.LENGTH_SHORT).show();}});
    }
    private String metric(String label,org.json.JSONObject x){return label+": "+(x==null||x.optInt("count")==0?"표본 없음":x.optInt("count")+"회 / 평균 "+x.optInt("avg")+" ms / 최대 "+x.optInt("max")+" ms");}
    @Override protected void onResume(){super.onResume();foreground=true;if(!locked&&backgroundAt>=0&&SystemClock.elapsedRealtime()-backgroundAt>=LOCK_MIN[lockIndex()]*60000L)showLock(false);backgroundAt=-1;if(locked)ui.post(this::maybeAutoBio);else deliverPick();syncPoster();if(updater!=null)updater.onResume();if(replies!=null){replies.clearReadNotifications();replies.foreground(true);}if(chatMemory!=null)chatMemory.resume();}
    @Override protected void onPause(){suspendKeyboard();if(Build.VERSION.SDK_INT>=33&&capture!=null)capture.cancelManual();if(chatMemory!=null)chatMemory.pause();foreground=false;syncPoster();if(updater!=null)updater.pause();if(replies!=null)replies.foreground(false);if(settingsDialog!=null)settingsDialog.dismiss();if(prefs.contains("pinHash")&&!locked){backgroundAt=SystemClock.elapsedRealtime();if(lockIndex()==0)showLock(false);}super.onPause();}
    @Override protected void onStop(){boolean wasPrompt=bioCancel!=null;cancelBio();if(locked&&!wasPrompt)autoBioAttempted=false;super.onStop();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==pickId&&chooser!=null)receivePick(result,data);}
    @Override public void onBackPressed(){if(!locked&&web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){destroyed=true;syncPoster();cancelChoice();connectionAttempt++;cancelBio();if(chatMemory!=null)chatMemory.close();if(updater!=null)updater.close();if(replies!=null)replies.close();ui.removeCallbacksAndMessages(null);io.shutdownNow();cookieIo.shutdown();if(web!=null){WebView old=web;web=null;content.removeView(old);old.stopLoading();old.destroy();}super.onDestroy();}
}
