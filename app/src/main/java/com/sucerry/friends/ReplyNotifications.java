package com.sucerry.friends;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.webkit.WebView;
import android.widget.*;
import java.util.*;
import org.json.*;

final class ReplyNotifications {
    private final MainActivity a;private final SharedPreferences p;private final Handler h=new Handler(Looper.getMainLooper());
    private WebView web;private boolean background,closed,inFlight,holding,installing,installed;private int generation;private AlertDialog dialog;private int seq=1000;
    private static final String REPLY_TAG="sucerry_reply";
    private static final String HOOK="""
      (()=>{if(window.__sucerryReplies)return true;const c=window.SillyTavern?.getContext?.(),e=c?.eventSource,t=c?.event_types;if(!e||!t)return false;
      const q=[],s={q,enabled:false,bg:false,g:null};window.__sucerryReplies=s;
      const add=(kind,name)=>{if(s.enabled&&s.bg){if(q.length>=10)q.shift();q.push({kind,name:String(name||'').slice(0,100)});}};
      e.on(t.GENERATION_STARTED,(type,opts,dry)=>{if(dry||['quiet','impersonate'].includes(type)){s.g=null;return;}s.g={started:Date.now(),name:window.SillyTavern.getContext().name2||'',got:false,rendered:false,ended:false,stopped:false};});
      e.on(t.CHAT_CHANGED,()=>{s.g=null;});
      e.on(t.GENERATION_STOPPED,()=>{if(s.g)s.g.stopped=true;});
      e.on(t.MESSAGE_RECEIVED,(id,type)=>{if(!s.g||type==='first_message')return;const m=window.SillyTavern.getContext().chat?.[id];if(m&&!m.is_user&&!m.is_system&&m.gen_finished&&typeof m.mes==='string'&&m.mes.trim()&&m.mes!=='...'){s.g.got=true;s.g.name=m.name||s.g.name;}});
      const complete=g=>{if(s.g!==g||g.sent||g.stopped||!g.got||!g.rendered||!g.ended)return;g.sent=true;add(g.translated?'translated':'reply',g.name);};
      e.on(t.CHARACTER_MESSAGE_RENDERED,(id,type)=>{const g=s.g;if(!g||type==='first_message'||!g.got)return;const m=window.SillyTavern.getContext().chat?.[id];g.rendered=true;g.translated=!!m?.extra?.display_text;complete(g);});
      e.on(t.GENERATION_ENDED,()=>{const g=s.g;if(!g)return;g.ended=true;g.endAt=Date.now();complete(g);setTimeout(()=>{if(s.g===g&&!g.sent&&!g.stopped&&!g.got){g.sent=true;add('check',g.name);}},8000);});return true})()
      """;
    ReplyNotifications(MainActivity a,SharedPreferences p){this.a=a;this.p=p;}
    private boolean enabled(){return p.getBoolean("notifyEnabled",false);}
    private boolean allowed(){return Build.VERSION.SDK_INT<33||a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    private boolean local(){return web!=null&&web.getUrl()!=null&&a.isCurrentOrigin(web.getUrl());}
    void detach(){generation++;h.removeCallbacksAndMessages(null);web=null;inFlight=installing=installed=false;stopHold();}
    void attach(WebView w){detach();web=w;if(watching())install(0);}
    private boolean keep(){return p.getBoolean("keepGeneration",true)&&enabled();}
    private boolean watching(){return enabled();}
    private void install(int n){if(closed||!local()||!watching())return;if(installed){sync();schedule();return;}if(installing)return;installing=true;attemptInstall(generation,n);}
    private void attemptInstall(int token,int n){if(token!=generation||closed)return;if(!local()||!watching()){installing=false;return;}web.evaluateJavascript(HOOK,r->{if(closed||token!=generation)return;if("true".equals(r)){installed=true;installing=false;sync();schedule();}else if(n<12&&watching())h.postDelayed(()->attemptInstall(token,n+1),1000);else installing=false;});}
    private void sync(){if(!local()||!installed)return;web.evaluateJavascript("(()=>{const s=window.__sucerryReplies;if(!s)return;s.enabled="+enabled()+";s.bg="+background+";if(!s.bg||!s.enabled)s.q.length=0;})()",null);}
    void foreground(boolean f){background=!f;if(dialog!=null&&!f)dialog.dismiss();sync();schedule();if(f&&watching())install(0);}
    private void schedule(){h.removeCallbacks(poll);if(!closed&&installed&&local()&&watching()&&(background||keep()))h.postDelayed(poll,background?1200:700);}
    private void startHold(){if(holding||background||!keep()||!allowed())return;try{a.startForegroundService(new Intent(a,GenerationService.class));holding=true;}catch(RuntimeException ignored){holding=false;}}
    private void stopHold(){if(holding){holding=false;a.stopService(new Intent(a,GenerationService.class));}}
    private final Runnable poll=new Runnable(){public void run(){if(closed||!watching()||!installed||!local()){stopHold();return;}if(!inFlight){inFlight=true;int token=generation;web.evaluateJavascript("(()=>{const s=window.__sucerryReplies,g=s?.g;return {q:s?.q.splice(0,10)||[],active:!!(g&&!g.stopped&&!g.sent&&Date.now()-g.started<900000&&(!g.ended||Date.now()-g.endAt<10000))}})()",r->{if(closed||token!=generation)return;inFlight=false;try{JSONObject result=new JSONObject(r);boolean active=result.optBoolean("active");if(!active||!keep())stopHold();else if(!background)startHold();JSONArray arr=result.optJSONArray("q");if(background&&arr!=null)for(int i=0;i<arr.length();i++){JSONObject x=arr.getJSONObject(i);String k=x.optString("kind");if(k.equals("reply")||k.equals("translated")||k.equals("check"))notifyEvent(k,x.optString("name"),false);}}catch(Exception ignored){}});}if(background||keep())h.postDelayed(this,background?1800:900);}};
    void close(){closed=true;detach();}
    void clearReadNotifications(){for(android.service.notification.StatusBarNotification n:manager().getActiveNotifications()){if(REPLY_TAG.equals(n.getTag())||(n.getTag()==null&&n.getId()>=1000&&n.getId()<100000))manager().cancel(n.getTag(),n.getId());}}
    void permissionResult(){if(allowed())Toast.makeText(a,"알림 권한 허용됨",Toast.LENGTH_SHORT).show();}
    private void show(AlertDialog d){if(!a.available())return;dialog=d;d.setOnDismissListener(x->{if(dialog==d)dialog=null;});d.show();a.decorateDialog(d);}
    private void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    private String key(String name){return "notifyPhrase:"+name.trim().toLowerCase(Locale.ROOT);}
    private String phrases(String name){return p.getString(key(name),"새 답장이 도착했어요. ♡");}
    private String phrase(String name){String[] raw=phrases(name).split("\\R");ArrayList<String> lines=new ArrayList<>();for(String x:raw)if(!x.trim().isEmpty())lines.add(x.trim());if(lines.isEmpty())return "답장이 왔어. ♡";return lines.get(new java.util.Random().nextInt(lines.size()));}
    private String channel(String name){return "reply_"+Integer.toHexString(name.toLowerCase(Locale.ROOT).hashCode());}
    private NotificationManager manager(){return (NotificationManager)a.getSystemService(Context.NOTIFICATION_SERVICE);}
    private String ensureChannel(String name){String oldId=channel(name);boolean banner=p.getBoolean("notifyBanner",true);String id=banner?oldId+"_banner_v1":oldId;NotificationManager nm=manager();if(nm.getNotificationChannel(id)!=null)return id;NotificationChannel c=new NotificationChannel(id,name.isEmpty()?"SUCERRY 답장":name+" 알림",banner?NotificationManager.IMPORTANCE_HIGH:NotificationManager.IMPORTANCE_DEFAULT);NotificationChannel old=nm.getNotificationChannel(oldId);if(banner&&old!=null){c.setSound(old.getSound(),old.getAudioAttributes());c.enableVibration(old.shouldVibrate());if(old.getVibrationPattern()!=null)c.setVibrationPattern(old.getVibrationPattern());}c.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);c.setShowBadge(true);nm.createNotificationChannel(c);return id;}
    private void notifyEvent(String kind,String name,boolean test){if(!allowed()||(!test&&!enabled()))return;if(!test){if(kind.equals("check")&&!p.getBoolean("notifyCheck",true))return;if(kind.equals("reply")&&!p.getBoolean("notifyReply",true))return;if(kind.equals("translated")&&!p.getBoolean("notifyReply",true)&&!p.getBoolean("notifyTranslate",true))return;}name=name.replaceAll("[\\r\\n]"," ").trim();if(name.length()>100)name=name.substring(0,100);String title=p.getBoolean("notifyHideName",true)||name.isEmpty()?"SUCERRY":name;String body=kind.equals("check")?"☠ 응답 상태를 확인해 줘.":kind.equals("translated")&&!p.getBoolean("notifyReply",true)?"번역이 완료되었어. ♡":phrase(name);String id=ensureChannel(name);Intent intent=new Intent(a,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);PendingIntent pi=PendingIntent.getActivity(a,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);Notification publicVersion=new Notification.Builder(a,id).setSmallIcon(R.drawable.ic_sucerry_notification).setContentTitle("SUCERRY").setContentText("새 알림").build();Notification n=new Notification.Builder(a,id).setSmallIcon(R.drawable.ic_sucerry_notification).setContentTitle(title).setContentText(body).setContentIntent(pi).setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion).build();try{manager().notify(REPLY_TAG,seq++,n);}catch(SecurityException ignored){}}
    void settings(){String[] labels={"백그라운드 알림 · "+(enabled()?"ON":"OFF"),"생성 중 백그라운드 유지 (시험) · "+state("keepGeneration",true),"상단 배너 알림 · "+state("notifyBanner",true),"답장 완료 · "+state("notifyReply",true),"자동 번역 완료 (감지 가능한 경우) · "+state("notifyTranslate",true),"응답 상태 확인 · "+state("notifyCheck",true),"캐릭터 이름 숨기기 · "+state("notifyHideName",false),"캐릭터별 문구 / 알림음 / 테스트","알림 권한 및 팝업 설정"};a.paperMenu("캐릭터 알림",labels,i->{if(i<=6){String k=new String[]{"notifyEnabled","keepGeneration","notifyBanner","notifyReply","notifyTranslate","notifyCheck","notifyHideName"}[i];boolean def=i!=0;p.edit().putBoolean(k,!p.getBoolean(k,def)).apply();if(enabled()){install(0);if(!allowed()&&Build.VERSION.SDK_INT>=33)a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},77);}else{sync();h.removeCallbacksAndMessages(null);generation++;installing=inFlight=false;}if(!keep())stopHold();schedule();if(a.available())settings();}else if(i==7)chooseName();else if(Build.VERSION.SDK_INT>=33&&!allowed())a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},77);else a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()));},a::settings);}
    private String state(String k,boolean def){return p.getBoolean(k,def)?"ON":"OFF";}
    private void chooseName(){EditText t=new EditText(a);t.setSingleLine(true);t.setText(p.getString("lastNotifyName",""));if(local())web.evaluateJavascript("window.SillyTavern?.getContext?.()?.name2||null",r->{try{Object x=new JSONTokener(r).nextValue();if(x instanceof String&&!((String)x).trim().isEmpty()&&t.getText().toString().equals(p.getString("lastNotifyName","")))t.setText((String)x);}catch(Exception ignored){}});show(new AlertDialog.Builder(a,a.dialogStyle()).setTitle("캐릭터 이름").setMessage("실리테번에 표시되는 이름과 같게 입력해 줘.").setView(t).setPositiveButton("설정",(d,w)->{String name=t.getText().toString().trim();if(!name.isEmpty()&&name.length()<=100){p.edit().putString("lastNotifyName",name).apply();edit(name);}}).setNegativeButton("취소",null).create());}
    private void edit(String name){EditText t=new EditText(a);t.setMinLines(3);t.setText(phrases(name));show(new AlertDialog.Builder(a,a.dialogStyle()).setTitle(name).setMessage("한 줄이면 고정 문구, 여러 줄이면 랜덤. 저장 후 테스트할 수 있어.").setView(t).setPositiveButton("저장",(d,w)->{String value=t.getText().toString();if(value.length()>2000){toast("문구는 2,000자 이하로 입력해 줘.");return;}p.edit().putString(key(name),value).apply();characterActions(name);}).setNegativeButton("취소",null).create());}
    private void characterActions(String name){a.paperMenu(name,new String[]{"테스트 알림","알림음 (갤럭시 시스템 설정)","문구 수정"},i->{if(i==0){if(!allowed()){toast("알림 권한을 먼저 허용해 줘.");return;}notifyEvent("reply",name,true);}else if(i==1)a.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,ensureChannel(name)));else edit(name);},this::settings);}
}
