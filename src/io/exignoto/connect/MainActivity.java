package io.exignoto.connect;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.nfc.cardemulation.CardEmulation;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** V3.1: minimal native UI with a state-driven radar; the Type 4 tag and HCE service are unchanged. */
public final class MainActivity extends Activity {
    private static final int BG=0xff0b0b10, SURFACE=0xff17171e, BORDER=0xff33313d,
        INK=0xfff4f2f8, MUTED=0xffaaa7b5, ACCENT=0xffb8a0ff, ACTIVE=0xff89e4ef;
    private NfcAdapter adapter;
    private CardEmulation emulation;
    private boolean preferred, qrPage, standardQr;
    private TextView status, detail;
    private Button toggle;
    private OrbitView orbit;
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        adapter=NfcAdapter.getDefaultAdapter(this);
        if(adapter!=null&&getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)){
            try{emulation=CardEmulation.getInstance(adapter);}catch(RuntimeException ignored){}
        }
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(state!=null&&state.getBoolean("qr")){standardQr=state.getBoolean("standard");showQr();}else showHome();
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("qr",qrPage);out.putBoolean("standard",standardQr);super.onSaveInstanceState(out);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout page(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout outer=column();outer.setGravity(Gravity.CENTER_HORIZONTAL);outer.setPadding(dp(22),dp(22),dp(22),dp(22));
        LinearLayout root=new LinearLayout(this){
            @Override protected void onMeasure(int w,int h){super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w),dp(480)),MeasureSpec.EXACTLY),h);}
        };
        root.setOrientation(LinearLayout.VERTICAL);outer.addView(root,new LinearLayout.LayoutParams(-1,-2));scroll.addView(outer);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
        setContentView(scroll);scroll.requestApplyInsets();return root;
    }
    private TextView label(String value,int size,int color,boolean bold,int gravity){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setGravity(gravity);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return t;
    }
    private TextView text(LinearLayout parent,String value,int size,int color,boolean bold,int gravity,int top){
        TextView t=label(value,size,color,bold,gravity);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(t,p);return t;
    }
    private void space(LinearLayout p,int amount){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(amount)));}
    private Button control(String value,boolean primary,View.OnClickListener click){
        Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?BG:INK);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setMinHeight(dp(52));b.setMinimumHeight(dp(52));b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080),surface(primary?ACCENT:SURFACE,primary?0:BORDER,15),null));b.setOnClickListener(click);return b;
    }
    private Button button(LinearLayout p,String value,boolean primary,View.OnClickListener click){Button b=control(value,primary,click);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);p.addView(b,lp);return b;}
    private void pair(LinearLayout p,String a,View.OnClickListener ac,String b,View.OnClickListener bc){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(9);p.addView(row,rp);
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-1,1);l.rightMargin=dp(5);row.addView(control(a,false,ac),l);
        LinearLayout.LayoutParams r=new LinearLayout.LayoutParams(0,-1,1);r.leftMargin=dp(5);row.addView(control(b,false,bc),r);
    }
    private void header(LinearLayout p,String title,String subtitle){
        text(p,"EX.IGNOTO  /  CONNECT",11,ACCENT,true,Gravity.START,0).setLetterSpacing(.16f);
        text(p,title,30,INK,true,Gravity.START,12);
        text(p,subtitle,14,MUTED,false,Gravity.START,4);
    }
    private void showHome(){
        qrPage=false;LinearLayout p=page();header(p,"Tap. Scan. Share.","Engineering beyond the known.");space(p,24);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(16),dp(16),dp(16),dp(16));card.setBackground(surface(SURFACE,BORDER,22));p.addView(card,new LinearLayout.LayoutParams(-1,-2));
        ImageView mark=new ImageView(this);mark.setImageResource(getResources().getIdentifier("connect_icon","drawable",getPackageName()));mark.setScaleType(ImageView.ScaleType.FIT_CENTER);mark.setBackground(surface(BG,0,16));mark.setClipToOutline(true);card.addView(mark,new LinearLayout.LayoutParams(dp(60),dp(60)));
        LinearLayout identity=column();LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.leftMargin=dp(14);card.addView(identity,ip);
        text(identity,"EX.IGNOTO",10,ACCENT,true,Gravity.START,0).setLetterSpacing(.12f);
        text(identity,"Demo profile",21,INK,true,Gravity.START,4);
        text(identity,"Sample identity",13,MUTED,false,Gravity.START,3);
        space(p,22);status=text(p,"NFC  /  STANDBY",11,ACCENT,true,Gravity.CENTER,0);status.setLetterSpacing(.12f);
        orbit=new OrbitView();p.addView(orbit,new LinearLayout.LayoutParams(-1,dp(166)));orbit.setOnClickListener(v->toggleSharing(v));orbit.setFocusable(true);orbit.setContentDescription("Enable NFC sharing");
        detail=text(p,"Activate to share the example link with a nearby device.",13,MUTED,false,Gravity.CENTER,0);
        toggle=button(p,"Activate NFC",true,this::toggleSharing);
        space(p,20);text(p,"OTHER WAYS TO CONNECT",10,MUTED,true,Gravity.START,0).setLetterSpacing(.12f);
        pair(p,"Show QR",v->{stopSharing();showQr();},"Share link",v->shareLink());
        pair(p,"Copy link",v->copyLink(),"Open link",v->openPortfolio());
        button(p,"NFC settings",false,v->{stopSharing();try{startActivity(new Intent(Settings.ACTION_NFC_SETTINGS));}catch(RuntimeException e){startActivity(new Intent(Settings.ACTION_SETTINGS));}});
        text(p,"EX NIHILO AD INFINITUM  /  V3.1 PREVIEW",10,MUTED,true,Gravity.CENTER,24).setLetterSpacing(.10f);
        updateState();
    }
    private void showQr(){
        stopSharing();qrPage=true;status=null;detail=null;toggle=null;orbit=null;
        LinearLayout p=page();header(p,"Scan to connect","Scan the example link with a compatible QR reader.");space(p,24);
        LinearLayout card=column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(dp(18),dp(18),dp(18),dp(18));card.setBackground(surface(SURFACE,BORDER,24));p.addView(card,new LinearLayout.LayoutParams(-1,-2));
        text(card,"EX.IGNOTO  /  IDENTITY",11,ACCENT,true,Gravity.CENTER,0).setLetterSpacing(.12f);space(card,16);
        ImageView code=new ImageView(this){
            @Override protected void onMeasure(int w,int h){int side=Math.min(MeasureSpec.getSize(w),dp(320));setMeasuredDimension(side,side);}
        };code.setImageResource(getResources().getIdentifier(standardQr?"portfolio_qr":"portfolio_qr_v3","drawable",getPackageName()));code.setScaleType(ImageView.ScaleType.FIT_CENTER);code.setContentDescription("QR code for the example link");
        code.setBackground(surface(standardQr?Color.WHITE:0xffece6f8,0,14));code.setClipToOutline(true);card.addView(code,new LinearLayout.LayoutParams(-1,-2));
        text(card,Type4Tag.URL,13,MUTED,false,Gravity.CENTER,16);
        space(p,12);button(p,standardQr?"Use themed QR":"Use standard QR",false,v->{standardQr=!standardQr;showQr();});
        pair(p,"Copy link",v->copyLink(),"Share link",v->shareLink());
        button(p,"Back to Connect",true,v->showHome());
        text(p,"EX NIHILO AD INFINITUM",10,MUTED,true,Gravity.CENTER,24).setLetterSpacing(.10f);
    }
    @Override public void onBackPressed(){if(qrPage)showHome();else super.onBackPressed();}
    private void copyLink(){ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("EX.IGNOTO example link",Type4Tag.URL));Toast.makeText(this,"Link copied",Toast.LENGTH_SHORT).show();}}
    private void shareLink(){stopSharing();Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,Type4Tag.URL);startActivity(Intent.createChooser(i,"Share EX.IGNOTO"));}
    private void openPortfolio(){stopSharing();try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Type4Tag.URL)));}catch(RuntimeException e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}}
    private void toggleSharing(View v){v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);if(ConnectService.sharing)stopSharing();else startSharing();}
    private void startSharing(){
        if(emulation==null||adapter==null||!adapter.isEnabled()){if(status!=null)status.setText("NFC  /  UNAVAILABLE");if(detail!=null)detail.setText("Enable NFC in settings or use QR sharing.");return;}
        try{preferred=emulation.setPreferredService(this,new ComponentName(this,ConnectService.class));}catch(RuntimeException ex){preferred=false;}
        if(!preferred){if(status!=null)status.setText("NFC  /  UNAVAILABLE");if(detail!=null)detail.setText("Could not activate NFC. Use QR or link sharing.");return;}
        ConnectService.sharing=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);updateState();
    }
    private void stopSharing(){
        ConnectService.sharing=false;if(preferred&&emulation!=null){try{emulation.unsetPreferredService(this);}catch(RuntimeException ignored){}}
        preferred=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);updateState();
    }
    private void updateState(){boolean active=ConnectService.sharing;
        if(status!=null){status.setText(active?"NFC  /  ACTIVE":"NFC  /  STANDBY");status.setTextColor(active?ACTIVE:ACCENT);}
        if(detail!=null)detail.setText(active?"Hold a compatible unlocked NFC phone nearby.":"Activate to share the example link with a nearby device.");
        if(toggle!=null)toggle.setText(active?"Stop sharing":"Activate NFC");
        if(orbit!=null){orbit.setContentDescription(active?"Stop NFC sharing":"Enable NFC sharing");orbit.syncState();}
    }
    @Override protected void onPause(){stopSharing();super.onPause();}
    /** A readiness indicator, not a device scanner. No simulated contacts. */
    private final class OrbitView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private boolean running = false;
        private float startLevel = 0f;
        private long changedAt = SystemClock.uptimeMillis();
        private long sweepStartedAt = changedAt;
        OrbitView(){super(MainActivity.this);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);}

        private float level(long now){
            if(!ValueAnimator.areAnimatorsEnabled())return running?1f:0f;
            float t=Math.min(1f,Math.max(0f,(now-changedAt)/300f));
            t=t*t*(3f-2f*t);
            return startLevel+((running?1f:0f)-startLevel)*t;
        }
        void syncState(){
            boolean next=ConnectService.sharing;
            if(next!=running){
                long now=SystemClock.uptimeMillis();
                startLevel=level(now);changedAt=now;running=next;
                if(next)sweepStartedAt=now;
            }
            invalidate();
        }
        private int blend(int a,int b,float t){
            return Color.rgb(Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*t),
                Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*t),
                Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));
        }
        private void stroke(int color,float width){paint.setStyle(Paint.Style.STROKE);paint.setColor(color);paint.setStrokeWidth(width);paint.setStrokeCap(Paint.Cap.BUTT);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            // Match actual HCE sharing state, including lifecycle shutdown.
            if(running!=ConnectService.sharing)syncState();
            long now=SystemClock.uptimeMillis();
            boolean motion=ValueAnimator.areAnimatorsEnabled();
            float energy=level(now);
            float x=getWidth()/2f,y=getHeight()/2f;
            float r=Math.min(x,y)*.83f;
            if(r<=0)return;
            bounds.set(x-r,y-r,x+r,y+r);
            paint.setStyle(Paint.Style.FILL);paint.setColor(blend(0xff111116,0xff141d22,energy));
            c.drawCircle(x,y,r,paint);
            stroke(blend(0xff34313b,0xff365961,energy),dp(1));
            for(int i=1;i<=4;i++)c.drawCircle(x,y,r*i/4f,paint);
            c.drawLine(x-r,y,x+r,y,paint);c.drawLine(x,y-r,x,y+r,paint);
            if(energy>0f){
                float angle=motion?((now-sweepStartedAt)%3200L)*360f/3200f-90f:-90f;
                // Layer narrow filled sectors for a soft trailing sweep.
                paint.setStyle(Paint.Style.FILL);
                for(int i=0;i<36;i++){
                    paint.setColor(ACTIVE);paint.setAlpha(Math.round(energy*82f*(i+1)/36f));
                    c.drawArc(bounds,angle-90f+i*2.5f,2.6f,true,paint);
                }
                stroke(ACTIVE,dp(1.5f));paint.setAlpha(Math.round(energy*235));
                double rad=Math.toRadians(angle);
                c.drawLine(x,y,x+(float)Math.cos(rad)*r,y+(float)Math.sin(rad)*r,paint);
                if(motion){
                    for(int i=0;i<2;i++){
                        float phase=((now-sweepStartedAt+i*1500L)%3000L)/3000f;
                        stroke(ACTIVE,dp(1));paint.setAlpha(Math.round(energy*100*(1f-phase)));
                        c.drawCircle(x,y,r*(.08f+.92f*phase),paint);
                    }
                }
            }
            stroke(blend(0xff51495f,ACTIVE,energy),dp(1.5f));c.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(blend(0xff625b70,ACTIVE,energy));c.drawCircle(x,y,dp(2.5f),paint);
            // No idle animation and no redraw loop when the activity is hidden.
            if(motion&&(running||energy>0f)&&isShown()&&hasWindowFocus())postInvalidateOnAnimation();
        }
        @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
    }
}
