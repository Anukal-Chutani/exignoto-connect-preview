package io.exignoto.connect;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import java.io.OutputStream;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.view.ViewGroup;
import com.google.zxing.common.BitMatrix;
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

/** Preview 2: local editable URL with explicit, time-limited sharing. */
public final class MainActivity extends Activity {
    private static final String[] THEMES={"Nebula","Ocean","Emerald","Sunset","Daylight"};
    // Background, surface, border, text, muted text, accent, active, primary button text.
    private static final int[][] PALETTES={
        {0xff0b0b10,0xff17171e,0xff33313d,0xfff4f2f8,0xffaaa7b5,0xffb8a0ff,0xff89e4ef,0xff0b0b10},
        {0xff08131c,0xff112532,0xff304b60,0xfff0f8ff,0xffa9c0d1,0xff83caff,0xff70e5df,0xff08131c},
        {0xff081610,0xff14271e,0xff345444,0xffeffaf2,0xffa6c3af,0xff86dfaa,0xffb5f1ca,0xff081610},
        {0xff1a1014,0xff2b1d25,0xff62404b,0xfffff2ed,0xffd1b6bf,0xffffb39b,0xffffd291,0xff1a1014},
        {0xfff4f5fa,0xffffffff,0xffc9c9d8,0xff242334,0xff5b5b70,0xff6545b5,0xff16716c,0xffffffff}
    };
    private int themeIndex=0;
    private int BG,SURFACE,BORDER,INK,MUTED,ACCENT,ACTIVE,PRIMARY_INK;
    private void applyTheme(int index){
        themeIndex=index>=0&&index<THEMES.length?index:0;
        int[] p=PALETTES[themeIndex];
        BG=p[0];SURFACE=p[1];BORDER=p[2];INK=p[3];MUTED=p[4];ACCENT=p[5];ACTIVE=p[6];PRIMARY_INK=p[7];
        getWindow().getDecorView().setSystemUiVisibility(themeIndex==4
            ?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    }
    private NfcAdapter adapter;
    private CardEmulation emulation;
    private boolean preferred, qrPage;
    private static final int SAVE_QR=7021;
    private String pendingQrUrl;
    private long sharingDeadline;
    private final Runnable countdown=new Runnable(){
        @Override public void run(){
            if(!ConnectService.isSharing()){stopSharing();return;}
            updateState();handler.postDelayed(this,1000L);
        }
    };
    private String url=LinkPolicy.DEFAULT_URL;
    private String profile="My link";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable expire=()->stopSharing();
    private TextView status, detail;
    private Button toggle;
    private OrbitView orbit;
    private SiteMark siteMark;
    private Bitmap websiteIcon;
    private android.widget.ProgressBar refreshIndicator;
    private View refreshContent;
    private boolean iconRefreshing,refreshHeld;
    private void settleContent(float target){
        if(refreshContent==null)return;
        refreshContent.animate().cancel();
        refreshContent.animate().translationY(target).setDuration(260)
            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }
    private void setIconRefreshing(boolean busy){
        iconRefreshing=busy;
        if(!busy){refreshHeld=false;settleContent(0);}
        if(refreshIndicator!=null){
            refreshIndicator.animate().cancel();refreshIndicator.setAlpha(1f);
            refreshIndicator.setScaleX(1f);refreshIndicator.setScaleY(1f);refreshIndicator.setTranslationY(0);
            refreshIndicator.setIndeterminate(true);
            refreshIndicator.setVisibility(busy&&!qrPage?View.VISIBLE:View.GONE);
        }
    }
    private void pullRefresh(){
        if(qrPage||iconRefreshing)return;
        if(!getPreferences(MODE_PRIVATE).getBoolean(ICON_ENABLED,false)){
            Toast.makeText(this,"Enable website icon fetching in Edit profile to refresh.",Toast.LENGTH_SHORT).show();return;
        }
        refreshWebsiteIcon();
        if(iconRefreshing){refreshHeld=true;settleContent(dp(58));}
    }
    private final class RefreshScroll extends ScrollView {
        private float startX,startY;
        private boolean eligible,pulling,consumeUntilUp,armed;
        RefreshScroll(){super(MainActivity.this);}
        private void showDrag(float distance){
            // Apply increasing resistance without translating the touch coordinate space.
            float positive=Math.max(0,distance);
            float offset=dp(144)*(1f-(float)Math.exp(-positive/dp(165)));
            View content=getChildAt(0);
            if(content!=null){content.animate().cancel();content.setTranslationY(offset);}
            if(refreshIndicator!=null){
                float progress=Math.min(1f,positive/dp(84));
                refreshIndicator.animate().cancel();
                refreshIndicator.setIndeterminate(true);
                refreshIndicator.setAlpha(progress);
                refreshIndicator.setScaleX(.65f+.35f*progress);
                refreshIndicator.setScaleY(.65f+.35f*progress);
                refreshIndicator.setTranslationY(Math.max(-dp(24),offset*.52f-dp(22)));
                refreshIndicator.setVisibility(progress>0?View.VISIBLE:View.GONE);
            }
            boolean ready=positive>=dp(84);
            if(ready&&!armed)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            armed=ready;
        }
        private void endDrag(boolean trigger){
            pulling=false;eligible=false;armed=false;
            if(trigger)pullRefresh();
            if(!iconRefreshing){settleContent(0);
                if(refreshIndicator!=null){refreshIndicator.setVisibility(View.GONE);refreshIndicator.setAlpha(1f);}
            }
        }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
            int action=e.getActionMasked();
            if(action==android.view.MotionEvent.ACTION_DOWN){
                startX=e.getX();startY=e.getY();pulling=false;consumeUntilUp=false;armed=false;
                eligible=!qrPage&&!iconRefreshing&&!canScrollVertically(-1);
            }else if(consumeUntilUp){
                if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL)consumeUntilUp=false;
                return true;
            }else if(action==android.view.MotionEvent.ACTION_POINTER_DOWN){
                eligible=false;if(pulling){endDrag(false);consumeUntilUp=true;return true;}
            }else if(action==android.view.MotionEvent.ACTION_MOVE&&eligible){
                float dy=e.getY()-startY,dx=Math.abs(e.getX()-startX);
                int slop=android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
                if(!pulling&&(dy < -slop||dx>Math.max(slop,dy)))eligible=false;
                if(eligible&&!pulling&&dy>slop&&dy>dx&&!canScrollVertically(-1)){
                    android.view.MotionEvent cancel=android.view.MotionEvent.obtain(e);
                    cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                    pulling=true;
                }
                if(pulling){showDrag(dy);return true;}
            }else if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
                boolean wasPulling=pulling;eligible=false;
                if(wasPulling){endDrag(action==android.view.MotionEvent.ACTION_UP&&e.getY()-startY>=dp(84));return true;}
            }
            return super.dispatchTouchEvent(e);
        }
    }
    private String iconOrigin="";
    private int iconGeneration=0;
    private final java.util.concurrent.ExecutorService iconWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> iconTask;
    private static final String ICON_ENABLED="website_icon_enabled",ICON_ORIGIN="website_icon_origin",
        ICON_DATA="website_icon_png",ICON_NOTICE="website_icon_notice_origin";
    private String currentOrigin(){
        try{return SiteIcon.origin(url);}catch(Exception ignored){return "";}
    }
    private void readWebsiteIcon(){
        websiteIcon=null;iconOrigin="";
        android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);
        if(!prefs.getBoolean(ICON_ENABLED,false)||!currentOrigin().equals(prefs.getString(ICON_ORIGIN,"")))return;
        try{
            String stored=prefs.getString(ICON_DATA,"");
            if(stored.length()>120000)return;
            byte[] b=android.util.Base64.decode(stored,android.util.Base64.DEFAULT);
            websiteIcon=android.graphics.BitmapFactory.decodeByteArray(b,0,b.length);
            if(websiteIcon!=null)iconOrigin=currentOrigin();
        }catch(Exception ignored){}
    }
    private void clearWebsiteIcon(){
        websiteIcon=null;iconOrigin="";
        getPreferences(MODE_PRIVATE).edit().remove(ICON_DATA).remove(ICON_ORIGIN).apply();
        if(siteMark!=null)siteMark.invalidate();
    }
    private void cancelIconLookup(){
        iconGeneration++;
        if(iconTask!=null){iconTask.cancel(true);iconTask=null;}
        setIconRefreshing(false);
    }
    private void refreshWebsiteIcon(){
        cancelIconLookup();
        if(!getPreferences(MODE_PRIVATE).getBoolean(ICON_ENABLED,false))return;
        final int generation=iconGeneration;final String target=url,origin=currentOrigin();
        if(origin.isEmpty())return;
        setIconRefreshing(true);
        iconTask=iconWorker.submit(()->{
            Bitmap found=SiteIcon.find(target);
            String encoded="";
            if(found!=null){
                try(java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){
                    if(found.compress(Bitmap.CompressFormat.PNG,100,bytes))
                        encoded=android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);
                }catch(Exception ignored){}
            }
            final String png=encoded;
            handler.post(()->{
                if(isFinishing()||isDestroyed()||generation!=iconGeneration||!target.equals(url)
                    ||!getPreferences(MODE_PRIVATE).getBoolean(ICON_ENABLED,false)){
                    if(found!=null)found.recycle();return;
                }
                iconTask=null;setIconRefreshing(false);
                if(found!=null&&!png.isEmpty()&&png.length()<=120000){
                    websiteIcon=found;iconOrigin=origin;
                    getPreferences(MODE_PRIVATE).edit().putString(ICON_ORIGIN,origin).putString(ICON_DATA,png).apply();
                    if(siteMark!=null)siteMark.invalidate();
                    Toast.makeText(this,"Website icon updated",Toast.LENGTH_SHORT).show();
                }else{
                    if(found!=null)found.recycle();
                    // Keep a valid cached icon if refresh failed; never substitute a different site's icon.
                    if(websiteIcon==null||!origin.equals(iconOrigin)){
                        clearWebsiteIcon();
                        if(hasWindowFocus()&&!qrPage&&!origin.equals(getPreferences(MODE_PRIVATE).getString(ICON_NOTICE,"")))
                            showIconNotice(origin);
                    }else Toast.makeText(this,"Refresh failed; showing saved icon",Toast.LENGTH_SHORT).show();
                }
            });
        });
    }
    private void showIconNotice(String origin){
        LinearLayout form=column();
        dialogHeading(form,"WEBSITE ICON","No usable website icon found","Connect will show a globe instead.");
        text(form,"The site may not publish a supported favicon, or the connection may have failed. Pull down on Home or save your profile again to retry.",13,MUTED,false,Gravity.START,12);
        text(form,"An icon does not verify a website's identity or safety.",12,MUTED,false,Gravity.START,10);
        CheckBox hide=preferenceCheck(form,"Don't show this notice again for this website",false);
        Dialog d=makeDialog(form);
        button(form,"Got it",true,v->{
            if(hide.isChecked()&&origin.equals(currentOrigin()))
                getPreferences(MODE_PRIVATE).edit().putString(ICON_NOTICE,origin).apply();
            d.dismiss();
        });
        showDialog(d);
    }
    private final class SiteMark extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        SiteMark(){super(MainActivity.this);setBackground(surface(BG,BORDER,16));setClipToOutline(true);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float cx=getWidth()/2f,cy=getHeight()/2f;
            float r=Math.min(cx,cy)*.66f;
            if(websiteIcon!=null&&currentOrigin().equals(iconOrigin)){
                float iconR=Math.min(cx,cy)*.82f;
                float scale=Math.min(2*iconR/websiteIcon.getWidth(),2*iconR/websiteIcon.getHeight());
                float w=websiteIcon.getWidth()*scale/2,h=websiteIcon.getHeight()*scale/2;
                paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
                c.drawBitmap(websiteIcon,null,new RectF(cx-w,cy-h,cx+w,cy+h),paint);return;
            }
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.8f));paint.setColor(ACCENT);
            c.drawCircle(cx,cy,r,paint);c.drawOval(new RectF(cx-r*.48f,cy-r,cx+r*.48f,cy+r),paint);
            c.drawLine(cx-r,cy,cx+r,cy,paint);
            c.drawLine(cx-r*.85f,cy-r*.5f,cx+r*.85f,cy-r*.5f,paint);
            c.drawLine(cx-r*.85f,cy+r*.5f,cx+r*.85f,cy+r*.5f,paint);
        }
    }
    @Override protected void onDestroy(){
        cancelIconLookup();iconWorker.shutdownNow();super.onDestroy();
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try {
            url=LinkPolicy.validate(getPreferences(MODE_PRIVATE).getString("url",LinkPolicy.DEFAULT_URL));
            profile=getPreferences(MODE_PRIVATE).getString("profile","My link");
        } catch(IllegalArgumentException ignored){url=LinkPolicy.DEFAULT_URL;profile="My link";}
        adapter=NfcAdapter.getDefaultAdapter(this);
        if(adapter!=null&&getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)){
            try{emulation=CardEmulation.getInstance(adapter);}catch(RuntimeException ignored){}
        }
        applyTheme(getPreferences(MODE_PRIVATE).getInt("appearance",0));
        readWebsiteIcon();
        if(state!=null)pendingQrUrl=state.getString("pendingQrUrl");
        if(state!=null&&state.getBoolean("qr"))showQr();else showHome();
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("qr",qrPage);out.putString("pendingQrUrl",pendingQrUrl);super.onSaveInstanceState(out);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout page(){
        ScrollView scroll=qrPage?new ScrollView(this):new RefreshScroll();scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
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
        android.widget.FrameLayout frame=new android.widget.FrameLayout(this);frame.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
        refreshIndicator=null;refreshContent=null;
        if(!qrPage){
            refreshContent=outer;
            refreshIndicator=new android.widget.ProgressBar(this);refreshIndicator.setMax(100);
            refreshIndicator.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));refreshIndicator.setProgressTintList(ColorStateList.valueOf(ACCENT));
            refreshIndicator.setBackground(surface(SURFACE,BORDER,22));refreshIndicator.setPadding(dp(7),dp(7),dp(7),dp(7));
            refreshIndicator.setContentDescription("Refreshing website icon");
            android.widget.FrameLayout.LayoutParams rp=new android.widget.FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.CENTER_HORIZONTAL);rp.topMargin=dp(12);
            frame.addView(refreshIndicator,rp);setIconRefreshing(iconRefreshing);
            if(iconRefreshing&&refreshHeld)outer.setTranslationY(dp(58));
            frame.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());rp.topMargin=i.top+dp(12);if(refreshIndicator!=null)refreshIndicator.setLayoutParams(rp);return insets;});
        }
        setContentView(frame);frame.requestApplyInsets();scroll.requestApplyInsets();return root;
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
        Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?PRIMARY_INK:INK);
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
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        p.addView(top,new LinearLayout.LayoutParams(-1,dp(48)));
        Button menu=control("☰",false,v->showMenu());
        menu.setMinWidth(0);menu.setMinimumWidth(0);menu.setMinHeight(0);menu.setMinimumHeight(0);
        menu.setPadding(0,0,0,0);menu.setTextSize(22);menu.setContentDescription("Open navigation menu");
        top.addView(menu,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView brand=label("EX.IGNOTO  /  CONNECT",11,ACCENT,true,Gravity.START);
        brand.setLetterSpacing(.12f);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(12);top.addView(brand,bp);
        text(p,title,30,INK,true,Gravity.START,12);
        text(p,subtitle,14,MUTED,false,Gravity.START,4);
    }
    private void showMenu(){
        stopSharing();
        final Dialog drawer=new Dialog(this);
        drawer.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(SURFACE);
        LinearLayout panel=column();panel.setPadding(dp(20),dp(24),dp(20),dp(24));
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));drawer.setContentView(scroll);
        text(panel,"EX.IGNOTO / CONNECT",11,ACCENT,true,Gravity.START,0).setLetterSpacing(.12f);
        text(panel,"Navigation",25,INK,true,Gravity.START,10);
        text(panel,profile,15,INK,true,Gravity.START,16);
        text(panel,url,12,MUTED,false,Gravity.START,3);
        space(panel,18);
        text(panel,"CONNECT",10,ACCENT,true,Gravity.START,0).setLetterSpacing(.12f);
        menuItem(panel,drawer,"Home",()->showHome());
        menuItem(panel,drawer,"Edit profile",()->editProfile());
        menuItem(panel,drawer,"Show QR code",()->showQr());
        menuItem(panel,drawer,"Copy link",()->copyLink());
        menuItem(panel,drawer,"Share link",()->shareLink());
        space(panel,16);
        text(panel,"PREFERENCES",10,ACCENT,true,Gravity.START,0).setLetterSpacing(.12f);
        menuItem(panel,drawer,"Appearance",()->showAppearance());
        menuItem(panel,drawer,"Privacy & NFC confirmation",()->showPrivacy());
        menuItem(panel,drawer,"Device compatibility",()->showDiagnostics());
        menuItem(panel,drawer,"NFC settings",()->{
            try{startActivity(new Intent(Settings.ACTION_NFC_SETTINGS));}
            catch(RuntimeException e){startActivity(new Intent(Settings.ACTION_SETTINGS));}
        });
        space(panel,16);
        text(panel,"SUPPORT",10,ACCENT,true,Gravity.START,0).setLetterSpacing(.12f);
        menuItem(panel,drawer,"Help & about",()->showAbout());
        button(panel,"Close menu",false,v->drawer.dismiss());
        text(panel,"PREVIEW 2.5.1 / BUILD. SHIP. EVOLVE.",10,MUTED,true,Gravity.START,22);
        drawer.show();
        Window window=drawer.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(SURFACE));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.62f);
            window.setGravity(Gravity.START|Gravity.TOP);
            window.setLayout(Math.min(dp(320),Math.max(dp(200),getResources().getDisplayMetrics().widthPixels-dp(48))),-1);
        }
        drawer.setCanceledOnTouchOutside(true);
    }
    private void menuItem(LinearLayout p,Dialog drawer,String title,Runnable action){
        Button item=button(p,title,false,v->{drawer.dismiss();action.run();});
        item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        item.setPadding(dp(14),dp(8),dp(10),dp(8));
    }
    private void showAppearance(){
        LinearLayout form=column();
        dialogHeading(form,"PREFERENCES","Appearance","Choose a theme for Connect.");
        Spinner choice=themePicker(form);Dialog d=makeDialog(form);
        button(form,"Apply theme",true,v->{
            int selected=choice.getSelectedItemPosition();
            getPreferences(MODE_PRIVATE).edit().putInt("appearance",selected).apply();
            applyTheme(selected);d.dismiss();if(qrPage)showQr();else showHome();
        });
        button(form,"Cancel",false,v->d.dismiss());showDialog(d);
    }
    private void showPrivacy(){
        LinearLayout form=column();
        dialogHeading(form,"PRIVACY","Sharing controls","Preferences stay on this device. Optional icon lookup contacts your chosen website.");
        text(form,"NFC is manually activated, read-only and limited to 60 seconds. Leaving Connect stops the session. Always review the displayed website; URL syntax checks do not verify website safety.",14,INK,false,Gravity.START,14);
        boolean remembered=url.equals(getPreferences(MODE_PRIVATE).getString(CONFIRMED_URL,""));
        text(form,remembered?"Confirmation is currently remembered for this website.":"Confirmation is currently required.",13,ACCENT,true,Gravity.START,12);
        Dialog d=makeDialog(form);
        button(form,"Restore NFC confirmation",true,v->{
            getPreferences(MODE_PRIVATE).edit().remove(CONFIRMED_URL).apply();d.dismiss();
            Toast.makeText(this,"NFC confirmation restored",Toast.LENGTH_SHORT).show();
        });
        button(form,"Restore website icon notices",false,v->{
            getPreferences(MODE_PRIVATE).edit().remove(ICON_NOTICE).apply();d.dismiss();
            Toast.makeText(this,"Website icon notices restored",Toast.LENGTH_SHORT).show();
        });
        button(form,"Disable icon lookup and clear cache",false,v->{
            cancelIconLookup();getPreferences(MODE_PRIVATE).edit().remove(ICON_ENABLED).apply();clearWebsiteIcon();d.dismiss();
            Toast.makeText(this,"Website icon lookup disabled",Toast.LENGTH_SHORT).show();
        });
        button(form,"Close",false,v->d.dismiss());showDialog(d);
    }
    private void showDiagnostics(){
        LinearLayout form=column();
        dialogHeading(form,"DEVICE","Compatibility","Hardware checks on this device.");
        text(form,"Android API: "+android.os.Build.VERSION.SDK_INT,14,INK,false,Gravity.START,12);
        text(form,"NFC adapter: "+(adapter!=null?"Detected":"Not available"),14,INK,false,Gravity.START,12);
        text(form,"NFC setting: "+(adapter!=null&&adapter.isEnabled()?"On":"Off / unavailable"),14,INK,false,Gravity.START,12);
        text(form,"Host card emulation: "+(emulation!=null?"Available":"Not available"),14,INK,false,Gravity.START,12);
        text(form,"These checks do not prove another phone can read the shared link. Test with a compatible device.",12,MUTED,false,Gravity.START,14);
        Dialog d=makeDialog(form);button(form,"Close",true,v->d.dismiss());showDialog(d);
    }
    private void showAbout(){
        LinearLayout form=column();
        dialogHeading(form,"EX.IGNOTO","Connect Preview 2.5.1","Engineering beyond the known.");
        text(form,"Tap the profile card to edit your website. Use Activate NFC for a timed session, or Show QR for camera-based sharing. Check the destination before opening links.",14,INK,false,Gravity.START,14);
        text(form,"Offline sharing. Optional direct website icon lookup; no accounts or analytics. QR generation uses ZXing Core 3.5.3, Apache License 2.0. License and attribution are included in APK assets.",13,MUTED,false,Gravity.START,14);
        Dialog d=makeDialog(form);button(form,"Close",true,v->d.dismiss());showDialog(d);
    }
    private void showHome(){
        qrPage=false;LinearLayout p=page();header(p,"Tap. Scan. Share.","Engineering beyond the known.");space(p,24);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(16),dp(16),dp(16),dp(16));card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33b8a0ff),surface(SURFACE,BORDER,22),null));
        card.setFocusable(true);card.setOnClickListener(v->editProfile());
        card.setContentDescription("Edit profile. "+profile+". Website: "+url);
        p.addView(card,new LinearLayout.LayoutParams(-1,-2));
        siteMark=new SiteMark();card.addView(siteMark,new LinearLayout.LayoutParams(dp(60),dp(60)));
        LinearLayout identity=column();LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.leftMargin=dp(14);card.addView(identity,ip);
        LinearLayout cardHeading=new LinearLayout(this);
        cardHeading.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(cardHeading,new LinearLayout.LayoutParams(-1,-2));
        TextView brand=label("YOUR WEBSITE",10,ACCENT,true,Gravity.START);brand.setLetterSpacing(.12f);
        cardHeading.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView edit=label("Edit",12,ACCENT,true,Gravity.END);
        cardHeading.addView(edit,new LinearLayout.LayoutParams(-2,-2));
        text(identity,profile,21,INK,true,Gravity.START,4);
        text(identity,url,13,MUTED,false,Gravity.START,3);
        space(p,22);status=text(p,"NFC  /  STANDBY",11,ACCENT,true,Gravity.CENTER,0);status.setLetterSpacing(.12f);
        orbit=new OrbitView();p.addView(orbit,new LinearLayout.LayoutParams(-1,dp(166)));orbit.setOnClickListener(v->toggleSharing(v));orbit.setFocusable(true);orbit.setContentDescription("Enable NFC sharing");
        detail=text(p,"Activate to share the displayed website for 60 seconds.",13,MUTED,false,Gravity.CENTER,0);
        toggle=button(p,"Activate NFC",true,this::toggleSharing);
        space(p,20);text(p,"OTHER WAYS TO CONNECT",10,MUTED,true,Gravity.START,0).setLetterSpacing(.12f);
        pair(p,"Show QR",v->{stopSharing();showQr();},"Share link",v->shareLink());
        pair(p,"Copy link",v->copyLink(),"Open link",v->openPortfolio());
        button(p,"NFC settings",false,v->{stopSharing();try{startActivity(new Intent(Settings.ACTION_NFC_SETTINGS));}catch(RuntimeException e){startActivity(new Intent(Settings.ACTION_SETTINGS));}});
        text(p,"BUILD. SHIP. EVOLVE.  /  PREVIEW 2.5.1",10,MUTED,true,Gravity.CENTER,24).setLetterSpacing(.10f);
        updateState();
    }
    private Dialog makeDialog(LinearLayout form){
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setBackground(surface(SURFACE,BORDER,24));
        form.setPadding(dp(22),dp(22),dp(22),dp(20));
        scroll.addView(form,new ScrollView.LayoutParams(-1,-2));
        d.setContentView(scroll);
        if(d.getWindow()!=null){
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            d.getWindow().setDimAmount(.72f);
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        return d;
    }
    private void showDialog(Dialog d){
        d.show();
        if(d.getWindow()!=null)d.getWindow().setLayout(
            Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(32)),-2);
    }
    private void dialogHeading(LinearLayout form,String tag,String title,String subtitle){
        text(form,tag,10,ACCENT,true,Gravity.START,0).setLetterSpacing(.14f);
        text(form,title,24,INK,true,Gravity.START,10);
        text(form,subtitle,13,MUTED,false,Gravity.START,5);
    }
    private EditText field(LinearLayout form,String caption,String value,boolean web){
        text(form,caption,12,MUTED,true,Gravity.START,18);
        EditText e=new EditText(this);
        e.setSingleLine(true);e.setTextSize(15);e.setTextColor(INK);
        e.setHintTextColor(MUTED);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(web?InputType.TYPE_TEXT_VARIATION_URI:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        if(!web)e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        e.setPadding(dp(13),dp(12),dp(13),dp(12));
        e.setMinHeight(dp(50));
        e.setBackground(surface(BG,BORDER,12));
        e.setOnFocusChangeListener((v,focus)->e.setBackground(surface(BG,focus?ACCENT:BORDER,12)));
        e.setText(value);
        e.setSelectAllOnFocus(false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);form.addView(e,lp);
        return e;
    }
    private void editProfile(){
        stopSharing();
        LinearLayout form=column();
        form.setFocusableInTouchMode(true);
        dialogHeading(form,"YOUR PROFILE","Customize Connect","One link. All your sharing methods.");
        EditText name=field(form,"DISPLAY NAME",profile,false);
        EditText link=field(form,"WEBSITE / HTTPS",url,true);
        text(form,"Share only links you are authorized to share. No impersonation or deceptive links. URL format is checked; website safety is not verified.",12,MUTED,false,Gravity.START,16);
        CheckBox fetchIcon=preferenceCheck(form,"Fetch website icon when saving",
            getPreferences(MODE_PRIVATE).getBoolean(ICON_ENABLED,false));
        text(form,"Optional: contacts the website directly over HTTPS to find its favicon. Cached locally; no third-party icon service.",12,MUTED,false,Gravity.START,2);
        Spinner appearance=themePicker(form);
        CheckBox confirm=preferenceCheck(form,"Always confirm NFC sharing",
            !url.equals(getPreferences(MODE_PRIVATE).getString(CONFIRMED_URL,"")));
        Dialog dialog=makeDialog(form);
        space(form,10);
        button(form,"Save profile",true,v->{
            try{
                String valid=LinkPolicy.validate(link.getText().toString());
                String display=name.getText().toString().trim();
                if(display.isEmpty())display="My link";
                for(int i=0;i<display.length();i++)if(Character.isISOControl(display.charAt(i))
                    ||Character.getType(display.charAt(i))==Character.FORMAT)
                    throw new IllegalArgumentException("Display name contains unsupported control characters.");
                String oldOrigin=currentOrigin();cancelIconLookup();
                url=valid;profile=display;saveProfile();
                if(!oldOrigin.equals(currentOrigin())){
                    clearWebsiteIcon();getPreferences(MODE_PRIVATE).edit().remove(ICON_NOTICE).apply();
                }
                getPreferences(MODE_PRIVATE).edit().putBoolean(ICON_ENABLED,fetchIcon.isChecked()).apply();
                if(!fetchIcon.isChecked())clearWebsiteIcon();
                if(confirm.isChecked())getPreferences(MODE_PRIVATE).edit().remove(CONFIRMED_URL).apply();
                int chosen=appearance.getSelectedItemPosition();
                getPreferences(MODE_PRIVATE).edit().putInt("appearance",chosen).apply();
                applyTheme(chosen);dialog.dismiss();showHome();
                if(fetchIcon.isChecked())refreshWebsiteIcon();
            }catch(IllegalArgumentException e){link.setError(e.getMessage());link.requestFocus();}
        });
        pair(form,"Cancel",v->dialog.dismiss(),"Reset demo",v->{
            cancelIconLookup();url=LinkPolicy.DEFAULT_URL;profile="My link";saveProfile();
            clearWebsiteIcon();getPreferences(MODE_PRIVATE).edit().remove(ICON_NOTICE).remove(ICON_ENABLED).apply();
            getPreferences(MODE_PRIVATE).edit().remove(CONFIRMED_URL).apply();dialog.dismiss();showHome();
        });
        form.requestFocus();showDialog(dialog);
    }
    private Spinner themePicker(LinearLayout form){
        text(form,"APPEARANCE",12,MUTED,true,Gravity.START,18);
        Spinner picker=new Spinner(this,Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> options=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,THEMES){
            @Override public View getView(int position,View recycled,ViewGroup parent){
                TextView t=label(THEMES[position]+"  ▾",15,INK,true,Gravity.CENTER_VERTICAL);
                t.setPadding(dp(14),dp(12),dp(14),dp(12));return t;
            }
            @Override public View getDropDownView(int position,View recycled,ViewGroup parent){
                LinearLayout row=new LinearLayout(MainActivity.this);row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackgroundColor(SURFACE);
                View swatch=new View(MainActivity.this);
                swatch.setBackground(surface(PALETTES[position][5],BORDER,12));
                row.addView(swatch,new LinearLayout.LayoutParams(dp(24),dp(24)));
                TextView t=label(THEMES[position],15,INK,false,Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.leftMargin=dp(12);row.addView(t,lp);
                return row;
            }
        };
        picker.setAdapter(options);picker.setSelection(themeIndex);
        picker.setBackground(surface(BG,BORDER,12));
        picker.setPopupBackgroundDrawable(surface(SURFACE,BORDER,12));
        picker.setContentDescription("Choose app theme");
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));lp.topMargin=dp(6);
        form.addView(picker,lp);return picker;
    }
    private static final String CONFIRMED_URL="nfc_skip_confirmation_url";
    private void saveProfile(){
        android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);
        android.content.SharedPreferences.Editor editor=prefs.edit().putString("url",url).putString("profile",profile);
        if(!url.equals(prefs.getString("url",LinkPolicy.DEFAULT_URL)))editor.remove(CONFIRMED_URL);
        editor.apply();
    }
    private CheckBox preferenceCheck(LinearLayout form,String label,boolean checked){
        CheckBox check=new CheckBox(this);
        check.setText(label);check.setTextSize(13);check.setTextColor(INK);
        check.setButtonTintList(new ColorStateList(new int[][]{
            new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,MUTED}));
        check.setChecked(checked);check.setMinHeight(dp(48));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(9);form.addView(check,lp);
        return check;
    }
    private void showQr(){
        stopSharing();qrPage=true;status=null;detail=null;toggle=null;orbit=null;
        LinearLayout p=page();header(p,"Scan to connect","Scan with a camera. Check the destination before opening.");space(p,20);
        LinearLayout card=column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(dp(18),dp(18),dp(18),dp(18));card.setBackground(surface(SURFACE,BORDER,24));p.addView(card,new LinearLayout.LayoutParams(-1,-2));
        text(card,profile,21,INK,true,Gravity.CENTER,0);
        text(card,"SCAN QR CODE",10,ACCENT,true,Gravity.CENTER,7).setLetterSpacing(.14f);
        space(card,16);
        boolean qrReady=false;
        try {
            final BitMatrix matrix=LinkQr.encode(url);
            View code=new View(this){
                private final Paint square=new Paint();
                @Override protected void onMeasure(int w,int h){
                    int side=Math.min(MeasureSpec.getSize(w),dp(278));
                    setMeasuredDimension(side,side);
                }
                @Override protected void onDraw(Canvas canvas){
                    super.onDraw(canvas);
                    canvas.drawColor(Color.WHITE);
                    int scale=Math.min(getWidth(),getHeight())/matrix.getWidth();
                    if(scale<1)return;
                    int x0=(getWidth()-scale*matrix.getWidth())/2;
                    int y0=(getHeight()-scale*matrix.getHeight())/2;
                    square.setColor(Color.BLACK);square.setAntiAlias(false);
                    for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++)
                        if(matrix.get(x,y))canvas.drawRect(x0+x*scale,y0+y*scale,
                            x0+(x+1)*scale,y0+(y+1)*scale,square);
                }
            };
            code.setContentDescription("QR code for "+url);
            code.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            // The encoder already supplies a four-module quiet zone. Avoid a second large white frame.
            code.setBackground(surface(Color.WHITE,0,12));code.setClipToOutline(true);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
            cp.gravity=Gravity.CENTER;card.addView(code,cp);
            qrReady=true;
        }catch(Exception e){text(card,"QR generation failed. Copy or share the link instead.",14,MUTED,false,Gravity.CENTER,8);}
        text(card,"DESTINATION",10,ACCENT,true,Gravity.CENTER,16).setLetterSpacing(.12f);
        text(card,url,13,INK,false,Gravity.CENTER,5).setTextIsSelectable(true);
        space(p,12);
        if(qrReady)button(p,"Save QR image",false,v->saveQrImage());
        pair(p,"Copy link",v->copyLink(),"Share link",v->shareLink());
        button(p,"Back to Connect",true,v->showHome());
        text(p,"BUILD. SHIP. EVOLVE.",10,MUTED,true,Gravity.CENTER,24).setLetterSpacing(.10f);
    }
    private Bitmap qrBitmap(String destination,int scale)throws Exception{
        BitMatrix matrix=LinkQr.encode(destination);
        int side=matrix.getWidth(),size=side*scale;
        int[] pixels=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++)
            pixels[y*size+x]=matrix.get(x/scale,y/scale)?Color.BLACK:Color.WHITE;
        return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888);
    }
    private void saveQrImage(){
        pendingQrUrl=url;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/png");i.putExtra(Intent.EXTRA_TITLE,"EXIGNOTO-Connect-QR.png");
        try{startActivityForResult(i,SAVE_QR);}
        catch(RuntimeException e){pendingQrUrl=null;Toast.makeText(this,"No file picker available",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=SAVE_QR)return;
        String destination=pendingQrUrl;pendingQrUrl=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||destination==null)return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"w")){
            if(out==null||!qrBitmap(destination,16).compress(Bitmap.CompressFormat.PNG,100,out))
                throw new java.io.IOException("PNG write failed");
            Toast.makeText(this,"QR image saved",Toast.LENGTH_SHORT).show();
        }catch(Exception e){Toast.makeText(this,"Unable to save QR image",Toast.LENGTH_SHORT).show();}
    }
    @Override public void onBackPressed(){if(qrPage)showHome();else super.onBackPressed();}
    private void copyLink(){ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("EX.IGNOTO website link",url));Toast.makeText(this,"Link copied",Toast.LENGTH_SHORT).show();}}
    private void shareLink(){stopSharing();Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,url);startActivity(Intent.createChooser(i,"Share EX.IGNOTO"));}
    private void openPortfolio(){stopSharing();try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(RuntimeException e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}}
    private void toggleSharing(View v){
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(ConnectService.isSharing()){stopSharing();return;}
        if(url.equals(getPreferences(MODE_PRIVATE).getString(CONFIRMED_URL,""))){startSharing();return;}
        LinearLayout form=column();
        dialogHeading(form,"NFC / READY","Share this website?","Review your destination before activating.");
        TextView destination=text(form,url,15,INK,true,Gravity.START,18);
        destination.setPadding(dp(14),dp(14),dp(14),dp(14));destination.setBackground(surface(BG,BORDER,12));
        text(form,"60-SECOND SESSION",11,ACTIVE,true,Gravity.START,16).setLetterSpacing(.10f);
        text(form,"Only share authorized links. The recipient should check the destination. NFC stops after 60 seconds or when you leave the app.",13,MUTED,false,Gravity.START,7);
        CheckBox remember=preferenceCheck(form,"Don't ask again for this website",false);
        text(form,"You can restore confirmation in your profile.",12,MUTED,false,Gravity.START,0);
        Dialog dialog=makeDialog(form);
        space(form,10);
        button(form,"Activate NFC",true,x->{
            dialog.dismiss();startSharing();
            if(remember.isChecked()&&ConnectService.isSharing())
                getPreferences(MODE_PRIVATE).edit().putString(CONFIRMED_URL,url).apply();
        });
        button(form,"Cancel",false,x->dialog.dismiss());
        showDialog(dialog);
    }
    private void startSharing(){
        if(emulation==null||adapter==null||!adapter.isEnabled()){if(status!=null)status.setText("NFC  /  UNAVAILABLE");if(detail!=null)detail.setText("Enable NFC in settings or use QR sharing.");return;}
        try{preferred=emulation.setPreferredService(this,new ComponentName(this,ConnectService.class));}catch(RuntimeException ex){preferred=false;}
        if(!preferred){if(status!=null)status.setText("NFC  /  UNAVAILABLE");if(detail!=null)detail.setText("Could not activate NFC. Use QR or link sharing.");return;}
        ConnectService.activate(url);sharingDeadline=SystemClock.elapsedRealtime()+60000L;
        handler.removeCallbacks(expire);handler.removeCallbacks(countdown);handler.postDelayed(expire,60000L);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);countdown.run();
    }
    private void stopSharing(){
        handler.removeCallbacks(expire);handler.removeCallbacks(countdown);sharingDeadline=0;ConnectService.stop();if(preferred&&emulation!=null){try{emulation.unsetPreferredService(this);}catch(RuntimeException ignored){}}
        preferred=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);updateState();
    }
    private void updateState(){boolean active=ConnectService.isSharing();
        if(status!=null){status.setText(active?"NFC  /  ACTIVE  ·  "+Math.max(0,(sharingDeadline-SystemClock.elapsedRealtime()+999)/1000)+"s":"NFC  /  STANDBY");status.setTextColor(active?ACTIVE:ACCENT);}
        if(detail!=null)detail.setText(active?"Hold a compatible unlocked NFC phone nearby.":"Activate to share the displayed website for 60 seconds.");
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
            boolean next=ConnectService.isSharing();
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
            if(running!=ConnectService.isSharing())syncState();
            long now=SystemClock.uptimeMillis();
            boolean motion=ValueAnimator.areAnimatorsEnabled();
            float energy=level(now);
            float x=getWidth()/2f,y=getHeight()/2f;
            float r=Math.min(x,y)*.83f;
            if(r<=0)return;
            bounds.set(x-r,y-r,x+r,y+r);
            paint.setStyle(Paint.Style.FILL);paint.setColor(blend(BG,blend(SURFACE,ACTIVE,.12f),energy));
            c.drawCircle(x,y,r,paint);
            stroke(blend(BORDER,blend(BORDER,ACTIVE,.55f),energy),dp(1));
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
            stroke(blend(MUTED,ACTIVE,energy),dp(1.5f));c.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(blend(MUTED,ACTIVE,energy));c.drawCircle(x,y,dp(2.5f),paint);
            // No idle animation and no redraw loop when the activity is hidden.
            if(motion&&(running||energy>0f)&&isShown()&&hasWindowFocus())postInvalidateOnAnimation();
        }
        @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
    }
}
