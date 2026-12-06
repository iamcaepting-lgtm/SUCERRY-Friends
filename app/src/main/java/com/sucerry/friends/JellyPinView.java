package com.sucerry.friends;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

/** Native jelly-heart keypad. Only verified PIN lengths are used for automatic submission. */
final class JellyPinView extends LinearLayout {
    interface Actions {void submit(String pin,String confirmation,TextView error);void biometric(TextView error);void cancel();}
    private final int INK, SOFT, theme;
    private int tone(int c){return FriendsTheme.color(theme,c);}
    private final boolean setup, bio;
    private final int knownLength;
    private final Actions actions;
    private final StringBuilder digits=new StringBuilder();
    private String first=null;
    private final TextView dots,hint,manual,switcher; private TextView error;
    private final LinearLayout keypad,legacy;
    private final EditText input,confirm;
    private boolean keyboard=false;
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    JellyPinView(Context c,int theme,boolean setup,boolean bio,int knownLength,boolean textPin,Actions actions){
        super(c);this.theme=FriendsTheme.valid(theme);INK=tone(0xffa65e80);SOFT=tone(0xffb17a95);this.setup=setup;this.bio=bio;this.knownLength=knownLength;this.actions=actions;
        setOrientation(VERTICAL);setGravity(Gravity.CENTER);setPadding(dp(20),dp(12),dp(20),dp(18));
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{tone(0xffffedf5),tone(0xfffff7fa),tone(0xfffbeaf2)});bg.setCornerRadius(dp(28));bg.setStroke(dp(1),tone(0xfffffbfd));setBackground(bg);
        FrameLayout top=new FrameLayout(c);addView(top,new LayoutParams(-1,dp(58)));
        View heart=new View(c);heart.setBackground(new Jelly());FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(dp(56),dp(52),Gravity.CENTER);top.addView(heart,hp);
        TextView close=label("×",29,SOFT);close.setContentDescription("잠금 화면 닫기");close.setOnClickListener(v->actions.cancel());top.addView(close,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.RIGHT));
        TextView title=label("✦  SUCERRY  ✦",25,INK);title.setTypeface(Typeface.create("serif",Typeface.NORMAL));title.setLetterSpacing(.12f);addView(title);
        hint=label(setup?"비밀번호 만들기 · 6자리 이상":"비밀번호를 입력해 주세요",15,SOFT);hint.setPadding(0,dp(16),0,dp(5));addView(hint);
        dots=label("",18,INK);dots.setMinHeight(dp(40));addView(dots,new LayoutParams(-1,-2));
        keypad=new LinearLayout(c);keypad.setOrientation(VERTICAL);keypad.setGravity(Gravity.CENTER);addView(keypad,new LayoutParams(-1,-2));
        int available=Math.max(dp(165),getResources().getDisplayMetrics().widthPixels-dp(76));int kw=Math.min(dp(85),available/3-dp(10));
        for(int r=0;r<4;r++){
            LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER);keypad.addView(row,new LayoutParams(-1,-2));
            for(int k=0;k<3;k++){
                if(r==3&&k==0){FrameLayout cat=new FrameLayout(c);cat.setBackground(new Jelly());ImageView img=new ImageView(c);img.setImageResource(theme==0?R.drawable.cat_icon:FriendsTheme.icon(theme));img.setScaleType(ImageView.ScaleType.FIT_CENTER);FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(Math.round(kw*.61f),Math.round(kw*.61f),Gravity.CENTER);cp.bottomMargin=dp(5);cat.addView(img,cp);cat.setContentDescription(bio?"테마 버튼 · 지문으로 열기":"SUCERRY 테마");if(bio){cat.setFocusable(true);cat.setOnClickListener(v->actions.biometric(error));}row.addView(cat,keyParams(kw));continue;}
                if(r==3&&k==2){TextView del=key("⌫",28,()->{if(digits.length()>0)digits.deleteCharAt(digits.length()-1);updateDots();errorClear();});del.setContentDescription("마지막 숫자 지우기");del.setOnLongClickListener(v->{digits.setLength(0);updateDots();errorClear();return true;});row.addView(del,keyParams(kw));continue;}
                String digit=r==3?"0":Integer.toString(r*3+k+1);TextView key=key(digit,29,()->addDigit(digit));row.addView(key,keyParams(kw));
            }
        }
        legacy=new LinearLayout(c);legacy.setOrientation(VERTICAL);legacy.setPadding(dp(8),0,dp(8),0);addView(legacy,new LayoutParams(-1,-2));input=field("비밀번호");confirm=field("비밀번호 확인");legacy.addView(input);if(setup)legacy.addView(confirm);
        error=label("",13,tone(0xffa04468));error.setMinHeight(dp(25));addView(error,new LayoutParams(-1,-2));
        manual=label(setup?"다음 ♡":"기존 PIN 확인 ♡",15,INK);manual.setPadding(dp(15),dp(10),dp(15),dp(10));manual.setBackground(pill());manual.setOnClickListener(v->submit());addView(manual,new LayoutParams(dp(206),-2));
        if(bio){TextView b=label("왼쪽 아래 버튼으로 지문 인증",12,SOFT);b.setPadding(0,dp(9),0,dp(4));b.setOnClickListener(v->actions.biometric(error));addView(b);}
        switcher=label("문자 비밀번호 사용",12,SOFT);switcher.setPadding(dp(8),dp(9),dp(8),dp(6));switcher.setOnClickListener(v->{keyboard=!keyboard;digits.setLength(0);first=null;input.setText("");confirm.setText("");syncMode();errorClear();if(!keyboard)((InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);});addView(switcher);
        keyboard=textPin;syncMode();if(!setup&&knownLength>0&&!textPin)switcher.setVisibility(GONE);
    }
    private Drawable pill(){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{tone(0xfffff7fb),tone(0xffedbcd3)});d.setCornerRadius(dp(18));d.setStroke(dp(1),tone(0xffe4bfd2));return d;}
    void requestBiometric(){actions.biometric(error);}
    private int target(){return setup?(first==null?0:first.length()):knownLength;}
    private void syncMode(){keypad.setVisibility(keyboard?GONE:VISIBLE);dots.setVisibility(keyboard?GONE:VISIBLE);legacy.setVisibility(keyboard?VISIBLE:GONE);manual.setVisibility(keyboard||target()==0?VISIBLE:GONE);manual.setText(keyboard?"확인 ♡":setup?"다음 ♡":"기존 PIN 확인 ♡");hint.setText(keyboard?(setup?"비밀번호 만들기 · 6자 이상":"비밀번호를 입력해 주세요"):setup?"비밀번호 만들기 · 6자리 이상":knownLength==0?"기존 PIN 확인 · 최초 1회":"비밀번호를 입력해 주세요");switcher.setText(keyboard?"젤리 숫자 키패드 사용":"문자 비밀번호 사용");updateDots();}
    private void addDigit(String d){int max=target()>0?target():128;if(digits.length()>=max)return;digits.append(d);errorClear();updateDots();if(target()>0&&digits.length()==target())submit();}
    private LayoutParams keyParams(int w){LayoutParams p=new LayoutParams(w,Math.round(w*.88f));p.setMargins(dp(5),dp(4),dp(5),dp(4));return p;}
    private TextView label(String s,int size,int color){TextView t=new TextView(getContext());t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER);return t;}
    private EditText field(String h){EditText t=new EditText(getContext());t.setSingleLine(true);t.setHint(h);t.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);t.setTransformationMethod(PasswordTransformationMethod.getInstance());t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);t.setTextColor(INK);return t;}
    private TextView key(String s,int size,Runnable click){TextView t=label(s,size,INK);t.setPadding(0,0,0,dp(4));t.setTypeface(Typeface.create("sans-serif-medium",0));t.setBackground(new Jelly());t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->click.run());return t;}
    private void errorClear(){if(error!=null)error.setText("");}
    private void updateDots(){int n=digits.length(),count=target()>0?target():Math.max(6,n);StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(count,16);i++){if(i==8)b.append('\n');b.append(i<n?"● ":"○ ");}if(count>16)b.append("  ").append(n).append('/').append(count);dots.setText(b.toString().trim());dots.setContentDescription("입력된 비밀번호 길이: "+n+(target()>0?" / "+target():""));}
    private void submit(){
        if(keyboard){String p=input.getText().toString(),q=confirm.getText().toString();actions.submit(p,q,error);if(!setup)input.setText("");return;}
        String p=digits.toString();digits.setLength(0);updateDots();
        if(setup&&first==null){if(p.length()<6){error.setText("숫자 6자리 이상 입력해 줘.");return;}first=p;hint.setText("비밀번호를 한 번 더 입력해 주세요");manual.setVisibility(GONE);updateDots();errorClear();return;}
        if(setup&&!p.equals(first)){first=null;syncMode();error.setText("두 입력이 달라. 다시 설정해 줘.");return;}
        actions.submit(p,first==null?"":first,error);if(setup){first=null;syncMode();}
    }
    private final class Jelly extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private boolean pressed;
        private final int[] gradientColors=FriendsTheme.colors(theme,0xfffff5fa,0xfff5bed6,0xfffbdce9,0xffe9a7c3,0xffffeaf3);
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] state){boolean next=false;for(int v:state)if(v==android.R.attr.state_pressed)next=true;if(next==pressed)return false;pressed=next;invalidateSelf();return true;}
        @Override public void draw(Canvas c){Rect b=getBounds();float w=b.width(),h=b.height();c.save();c.translate(b.left,b.top);if(pressed){c.translate(w*.025f,h*.025f);c.scale(.95f,.95f);}Path path=new Path();path.moveTo(w*.5f,h*.92f);path.cubicTo(w*.18f,h*.72f,w*.015f,h*.46f,w*.06f,h*.24f);path.cubicTo(w*.13f,h*.015f,w*.37f,h*.005f,w*.5f,h*.20f);path.cubicTo(w*.63f,h*.005f,w*.87f,h*.015f,w*.94f,h*.24f);path.cubicTo(w*.985f,h*.46f,w*.82f,h*.72f,w*.5f,h*.92f);path.close();
            if(theme==1){path.reset();path.addOval(w*.05f,h*.04f,w*.95f,h*.96f,Path.Direction.CW);}
            if(theme==2){path.reset();float[] xs=new float[10],ys=new float[10];for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float radius=(i%2==0?.48f:.28f);xs[i]=w*.5f+(float)Math.cos(a)*w*radius;ys[i]=h*.50f+(float)Math.sin(a)*h*radius;}for(int i=0;i<10;i++){int prev=(i+9)%10,next=(i+1)%10;float ax=xs[i]*.78f+xs[prev]*.22f,ay=ys[i]*.78f+ys[prev]*.22f,bx=xs[i]*.78f+xs[next]*.22f,by=ys[i]*.78f+ys[next]*.22f;if(i==0)path.moveTo(ax,ay);else path.lineTo(ax,ay);path.quadTo(xs[i],ys[i],bx,by);}path.close();}
            p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(tone(0x18b65f8b));c.save();c.translate(0,h*.055f);c.drawPath(path,p);c.restore();
            p.setShader(new LinearGradient(0,0,w*.12f,h,gradientColors,new float[]{0,.19f,.48f,.80f,1},Shader.TileMode.CLAMP));c.drawPath(path,p);p.setShader(null);p.setColor(tone(0xffe4a9c3));p.setStrokeWidth(dp(1));p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);
            c.save();c.clipPath(path);p.setColor(tone(0xbfffffff));p.setStrokeWidth(dp(2));c.save();c.translate(w*.025f,h*.02f);c.scale(.95f,.95f);c.drawPath(path,p);c.restore();p.setStyle(Paint.Style.FILL);c.save();c.rotate(-29,w*.23f,h*.19f);p.setColor(tone(0xf5ffffff));c.drawOval(new RectF(w*.13f,h*.105f,w*.36f,h*.19f),p);c.restore();c.save();c.rotate(32,w*.82f,h*.2f);p.setColor(tone(0xcaffffff));c.drawOval(new RectF(w*.73f,h*.13f,w*.9f,h*.20f),p);c.restore();c.restore();c.restore();}
        @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
