package com.sucerry.friends;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Optional reading position only; no draft or automatic chat opening. */
final class ChatMemory {
    private final MainActivity a;
    private final SharedPreferences p;
    private final Handler h=new Handler(Looper.getMainLooper());
    private WebView web;
    private String source;
    private int generation;
    private boolean installed,installing,closed;
    ChatMemory(MainActivity a,SharedPreferences p){this.a=a;this.p=p;}
    boolean enabled(){return p.getBoolean("readingPositionV2",true);}
    private boolean local(){return !closed&&web!=null&&web.getUrl()!=null&&a.isCurrentOrigin(web.getUrl());}
    private String script(){if(source!=null)return source;try(InputStream in=a.getAssets().open("chat-memory.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);source=new String(out.toByteArray(),StandardCharsets.UTF_8);return source;}catch(Exception e){return null;}}
    void detach(){generation++;h.removeCallbacksAndMessages(null);web=null;installed=installing=false;}
    void attach(WebView w){detach();web=w;resume();}
    private void install(int token,int n){if(token!=generation)return;if(!local()||!enabled()||!a.available()){installing=false;return;}String js=script();if(js==null){installing=false;return;}web.evaluateJavascript(js,r->{if(token!=generation||!local())return;if("true".equals(r)){installed=true;installing=false;sync();}else if(n<12&&enabled()&&a.available())h.postDelayed(()->install(token,n+1),600);else installing=false;});}
    private void sync(){if(local()&&installed)web.evaluateJavascript("window.__sucerryReading?.configure("+(enabled()&&a.available())+")",null);}
    void resume(){if(!local()||!enabled()||!a.available())return;if(installed)sync();else if(!installing){installing=true;install(generation,0);}}
    void pause(){if(local()&&installed)web.evaluateJavascript("window.__sucerryReading?.flush()",null);}
    void setEnabled(boolean value){p.edit().putBoolean("readingPositionV2",value).apply();if(value)resume();else{h.removeCallbacksAndMessages(null);generation++;installing=false;sync();}}
    void clear(){if(local())web.evaluateJavascript("(()=>{try{if(window.__sucerryReading)return window.__sucerryReading.clear();for(let i=localStorage.length-1;i>=0;i--){let k=localStorage.key(i);if(k?.startsWith('sucerry.reading.v2:'))localStorage.removeItem(k)}return true}catch{return false}})()",r->{if(a.available())Toast.makeText(a,"true".equals(r)?"읽던 위치를 지웠어.":"위치를 지우지 못했어.",Toast.LENGTH_SHORT).show();});}
    void close(){closed=true;detach();}
}
