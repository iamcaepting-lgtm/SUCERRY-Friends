package com.sucerry.friends;
import android.graphics.*;
import android.os.*;
import android.content.*;
import android.provider.MediaStore;
import android.view.*;
import android.webkit.WebView;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;

@android.annotation.TargetApi(31)
final class ChatCapture implements ScrollCaptureCallback {
    private final WebView v;
    private final BooleanSupplier allowed;
    private Rect bounds;
    private float scale;
    private int top,end,seq;
    private boolean active,manual;
    private Bitmap image;
    private Consumer<String> notify;
    private static final String PROBE="(()=>{const b=document.querySelector('#chat');if(!b||!b.querySelector('.mes')||document.querySelector('#suSelect,dialog[open]'))return null;const r=b.getBoundingClientRect();return [r.left+b.clientLeft,r.top+b.clientTop,b.clientWidth,b.clientHeight,innerWidth,b.scrollTop,b.scrollHeight]})()";
    ChatCapture(WebView view,BooleanSupplier check){
        v=view;allowed=check;v.setScrollCaptureHint(View.SCROLL_CAPTURE_HINT_INCLUDE);v.setScrollCaptureCallback(this);
    }
    private void measure(Consumer<Rect> send){
        if(active||!allowed.getAsBoolean()){send.accept(null);return;}
        v.evaluateJavascript(PROBE,r->{
            Rect result=null;
            try{
                JSONArray a=new JSONArray(r);
                if(!active&&allowed.getAsBoolean()&&a.getDouble(4)>0){
                    scale=v.getWidth()/(float)a.getDouble(4);
                    int x=px(a,0),y=px(a,1);
                    bounds=new Rect(x,y,x+px(a,2),y+px(a,3));
                    top=px(a,5);end=px(a,6)-top;
                    if(bounds.width()>0&&bounds.height()>0&&x>=-1&&y>=-1&&bounds.right<=v.getWidth()+1&&bounds.bottom<=v.getHeight()+1)
                        result=new Rect(bounds);
                }
            }catch(Exception ignored){}
            send.accept(result);
        });
    }
    private int px(JSONArray a,int i)throws Exception{return Math.round((float)a.getDouble(i)*scale);}
    public void onScrollCaptureSearch(CancellationSignal signal,Consumer<Rect> send){
        measure(r->{if(!signal.isCanceled())send.accept(r!=null&&end+top>r.height()?r:null);});
    }
    private void begin(Runnable ready){
        active=true;int token=++seq;
        v.evaluateJavascript("(()=>{const b=document.querySelector('#chat');if(!b)return false;const c=window.SillyTavern?.getContext?.();window.__suShot={b,y:b.scrollTop,h:b.scrollHeight,w:b.clientWidth,d:b.clientHeight,id:c?.getCurrentChatId?.(),last:b.querySelector('.mes:last-of-type')};return true})()",r->{
            if(seq!=token)return;
            if(!"true".equals(r))active=false;
            ready.run();
        });
    }
    public void onScrollCaptureStart(ScrollCaptureSession s,CancellationSignal cancel,Runnable ready){
        if(active||bounds==null||!allowed.getAsBoolean()||cancel.isCanceled()){ready.run();return;}
        begin(ready);
    }
    private interface Frame{void accept(Rect part,int offset);}
    private void move(Rect request,Frame send){
        Rect part=new Rect(request);
        if(!active||!allowed.getAsBoolean()||!part.intersect(0,-top,bounds.width(),end)){send.accept(null,0);return;}
        int token=seq;
        String js="(()=>{const s=window.__suShot,b=s?.b;if(!b?.isConnected||s.id!==window.SillyTavern?.getContext?.()?.getCurrentChatId?.()||s.last!==b.querySelector('.mes:last-of-type')||b.scrollHeight!==s.h||b.clientWidth!==s.w||b.clientHeight!==s.d)return null;b.scrollTo({top:s.y+("+part.top+"/"+scale+"),behavior:'instant'});return b.scrollTop-s.y})()";
        v.evaluateJavascript(js,r->{
            if(token!=seq)return;
            int dy;
            try{dy=Math.round(Float.parseFloat(r)*scale);}catch(Exception ex){send.accept(null,0);return;}
            if(Math.abs(dy-part.top)<=1)dy=part.top;
            final int offset=dy;
            if(!part.intersect(0,dy,bounds.width(),dy+bounds.height())){send.accept(null,0);return;}
            v.postVisualStateCallback(token,new WebView.VisualStateCallback(){
                public void onComplete(long n){if(n==seq)send.accept(allowed.getAsBoolean()?part:null,offset);}
            });
        });
    }
    public void onScrollCaptureImageRequest(ScrollCaptureSession s,CancellationSignal cancel,Rect area,Consumer<Rect> send){
        if(manual||cancel.isCanceled()){send.accept(new Rect());return;}
        move(area,(p,dy)->{
            if(cancel.isCanceled())return;
            boolean ok=false;
            if(p!=null)try{
                Surface surface=s.getSurface();Canvas canvas=surface.lockHardwareCanvas();
                try{
                    canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
                    canvas.clipRect(0,0,p.width(),p.height());
                    canvas.translate(-bounds.left-p.left,-bounds.top-p.top+dy);
                    v.draw(canvas);
                }finally{surface.unlockCanvasAndPost(canvas);}
                ok=true;
            }catch(RuntimeException ignored){}
            send.accept(ok?p:new Rect());
        });
    }
    private void restore(Runnable done){
        seq++;active=false;manual=false;
        v.evaluateJavascript("(()=>{const s=window.__suShot;delete window.__suShot;if(s?.b.isConnected&&s.id===window.SillyTavern?.getContext?.()?.getCurrentChatId?.())s.b.scrollTo({top:s.y,behavior:'instant'})})()",r->done.run());
    }
    public void onScrollCaptureEnd(Runnable done){if(manual)done.run();else restore(done);}
    void cancelManual(){if(manual)abort();}
    private void abort(){
        if(image!=null)image.recycle();image=null;
        restore(()->{});notify.accept("캡처 중단 · 채팅을 열고 화면을 고정한 뒤 다시 시도해 줘.");
    }
    void save(int screens,Consumer<String> message){
        measure(r->{
            if(r==null){message.accept("채팅을 열고 키보드와 팝업을 닫아 줘.");return;}
            notify=message;manual=true;
            int height=Math.min(Math.min(screens*r.height(),end+top),Math.min(16000,10000000/r.width()));
            int start=Math.max(-top,end-height);
            try{image=Bitmap.createBitmap(r.width(),height,Bitmap.Config.ARGB_8888);}
            catch(OutOfMemoryError|IllegalArgumentException e){abort();return;}
            begin(()->tile(start,0));
            int token=seq;
            v.postDelayed(()->{if(seq==token&&manual)abort();},15000);
        });
    }
    private void tile(int start,int written){
        int y=start+written;
        move(new Rect(0,y,bounds.width(),Math.min(end,y+bounds.height())),(p,dy)->{
            if(p==null||p.top!=y){abort();return;}
            try{
                Canvas canvas=new Canvas(image);
                canvas.clipRect(0,written,p.width(),written+p.height());
                canvas.translate(-bounds.left,written-bounds.top-y+dy);
                v.draw(canvas);
            }catch(RuntimeException|OutOfMemoryError e){abort();return;}
            int next=written+p.height();
            if(next<image.getHeight()){tile(start,next);return;}
            Bitmap output=image;image=null;Consumer<String> cb=notify;
            ContentResolver resolver=v.getContext().getContentResolver();
            restore(()->{});
            new Thread(()->{
                android.net.Uri uri=null;
                try{
                    ContentValues row=new ContentValues();
                    row.put("_display_name","SUCERRY-"+System.currentTimeMillis()+".png");
                    row.put("mime_type","image/png");row.put("relative_path","Pictures/SUCERRY");row.put("is_pending",1);
                    uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,row);
                    if(uri==null)throw new java.io.IOException();
                    try(java.io.OutputStream stream=resolver.openOutputStream(uri)){
                        if(stream==null||!output.compress(Bitmap.CompressFormat.PNG,100,stream))throw new java.io.IOException();
                    }
                    row.clear();row.put("is_pending",0);
                    if(resolver.update(uri,row,null,null)<1)throw new java.io.IOException();
                    v.post(()->cb.accept("갤러리 · SUCERRY에 저장했어."));
                }catch(Exception ex){
                    if(uri!=null)try{resolver.delete(uri,null,null);}catch(Exception ignored){}
                    v.post(()->cb.accept("저장 실패 · 남은 저장 공간을 확인해 줘."));
                }finally{output.recycle();}
            }).start();
        });
    }
}
