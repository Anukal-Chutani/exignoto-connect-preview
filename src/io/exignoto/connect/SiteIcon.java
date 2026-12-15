package io.exignoto.connect;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Best-effort direct HTTPS favicon lookup. No third-party icon proxy; bounded HTTPS redirects within the same host or www alias. */
final class SiteIcon {
    static final int MAX_BYTES=262144;
    private static final Pattern LINK=Pattern.compile("(?is)<link\\b[^>]{0,2048}>");
    private static final Pattern ATTR=Pattern.compile("(?i)\\b([a-z][a-z0-9_-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    static String origin(String url) throws Exception {
        return "https://"+new URI(LinkPolicy.validate(url)).getHost();
    }
    private static boolean sameSite(String a,String b){
        if(a==null||b==null)return false;
        a=a.toLowerCase(Locale.ROOT);b=b.toLowerCase(Locale.ROOT);
        return a.equals(b)||a.equals("www."+b)||b.equals("www."+a);
    }
    static URI sameOrigin(String base,String href) throws Exception {
        URI root=new URI(origin(base));
        URI candidate=new URI(base).resolve(href.replace("&amp;","&"));
        if(!"https".equals(candidate.getScheme())||!sameSite(root.getHost(),candidate.getHost())
            ||candidate.getPort()!=-1||candidate.getRawUserInfo()!=null||candidate.getRawFragment()!=null
            ||candidate.toASCIIString().length()>1024)throw new IllegalArgumentException("Unsupported icon URL");
        return candidate;
    }
    private static void publicHost(String host)throws Exception {
        for(InetAddress a:InetAddress.getAllByName(host)){
            byte[] b=a.getAddress();
            int x=b[0]&255,y=b[1]&255;
            if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()
                ||a.isSiteLocalAddress()||a.isMulticastAddress()
                ||(b.length==4&&(x==0||x==127||x>=224||(x==100&&y>=64&&y<=127)||(x==169&&y==254)))
                ||(b.length==16&&((x&254)==252||x==0)))throw new java.io.IOException("Nonpublic address");
        }
    }
    private static byte[] get(URI target,int max,boolean html)throws Exception {
        return get(target,max,html,0);
    }
    private static byte[] get(URI target,int max,boolean html,int hops)throws Exception {
        if(hops>3||Thread.currentThread().isInterrupted())return null;
        publicHost(target.getHost());
        HttpURLConnection c=(HttpURLConnection)target.toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(3500);
        c.setUseCaches(false);c.setRequestProperty("Accept",html?"text/html":"image/png,image/jpeg,image/webp,image/x-icon,image/*");
        c.setRequestProperty("User-Agent","EXIGNOTO-Connect/0.4.5");
        try{
            int status=c.getResponseCode();
            if(status==301||status==302||status==303||status==307||status==308){
                String location=c.getHeaderField("Location");
                if(location==null||hops>=3)return null;
                URI next=target.resolve(location);
                if(!"https".equalsIgnoreCase(next.getScheme())||!sameSite(target.getHost(),next.getHost())
                    ||next.getPort()!=-1||next.getRawUserInfo()!=null||next.getRawFragment()!=null
                    ||next.toASCIIString().length()>1024)return null;
                c.disconnect();
                return get(next,max,html,hops+1);
            }
            if(status!=200)return null;
            String type=c.getContentType();
            if(html&&(type==null||!type.toLowerCase(Locale.ROOT).contains("text/html")))return null;
            if(!html&&c.getContentLength()>max)return null;
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;long end=android.os.SystemClock.elapsedRealtime()+4500;
                while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||android.os.SystemClock.elapsedRealtime()>end)return null;
                    if(out.size()+n>max){
                        if(!html)return null;
                        out.write(buf,0,max-out.size());break;
                    }
                    out.write(buf,0,n);
                }
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    private static Bitmap decode(byte[] b){
        if(b==null||b.length<8)return null;
        // Android may not decode ICO containers; try embedded PNG images.
        if(b[0]==0&&b[1]==0&&b[2]==1&&b[3]==0&&b.length>=22){
            int count=Math.min(16,(b[4]&255)|((b[5]&255)<<8));
            for(int i=0;i<count&&6+16*(i+1)<=b.length;i++){
                int at=6+16*i;
                long length=u32(b,at+8),offset=u32(b,at+12);
                if(length>0&&offset>=0&&offset+length<=b.length){
                    Bitmap candidate=raster(b,(int)offset,(int)length);
                    if(candidate==null)candidate=dib(b,(int)offset,(int)length);
                    if(candidate!=null)return candidate;
                }
            }
            return null;
        }
        return raster(b,0,b.length);
    }
    // Decode common uncompressed 24/32-bit Windows ICO entries, including the AND mask.
    private static Bitmap dib(byte[] b,int off,int len){
        if(len<40||off<0||off>b.length-len)return null;
        long header=u32(b,off),width=u32(b,off+4),fullHeight=u32(b,off+8);
        int bits=(b[off+14]&255)|((b[off+15]&255)<<8);
        if(header<40||header>len||width<1||width>256||fullHeight<2||fullHeight>512
            ||(fullHeight&1)!=0||(bits!=24&&bits!=32)||u32(b,off+16)!=0)return null;
        int w=(int)width,h=(int)fullHeight/2,stride=((w*bits+31)/32)*4;
        int maskStride=((w+31)/32)*4;
        long pixelBytes=(long)stride*h;
        if(header+pixelBytes>len)return null;
        int start=off+(int)header,mask=start+(int)pixelBytes;
        boolean hasMask=header+pixelBytes+(long)maskStride*h<=len;
        boolean hasAlpha=false;
        if(bits==32)for(int y=0;y<h;y++)for(int x=0;x<w;x++)
            if((b[start+y*stride+x*4+3]&255)!=0)hasAlpha=true;
        int[] colors=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int row=h-1-y,p=start+row*stride+x*(bits/8);
            int alpha=bits==32&&hasAlpha?(b[p+3]&255):255;
            if(hasMask&&(b[mask+row*maskStride+x/8]&(128>>(x%8)))!=0)alpha=0;
            colors[y*w+x]=(alpha<<24)|((b[p+2]&255)<<16)|((b[p+1]&255)<<8)|(b[p]&255);
        }
        Bitmap icon=Bitmap.createBitmap(colors,w,h,Bitmap.Config.ARGB_8888);
        if(Math.max(w,h)<=128)return icon;
        float factor=128f/Math.max(w,h);
        Bitmap scaled=Bitmap.createScaledBitmap(icon,Math.max(1,Math.round(w*factor)),Math.max(1,Math.round(h*factor)),true);
        if(scaled!=icon)icon.recycle();return scaled;
    }
    private static long u32(byte[] b,int i){
        return (b[i]&255L)|((b[i+1]&255L)<<8)|((b[i+2]&255L)<<16)|((b[i+3]&255L)<<24);
    }
    private static Bitmap raster(byte[] data,int off,int len){
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,off,len,opt);
        int w=opt.outWidth,h=opt.outHeight;
        if(w<1||h<1||w>2048||h>2048)return null;
        opt.inJustDecodeBounds=false;opt.inSampleSize=1;
        while(Math.max(w,h)/opt.inSampleSize>256)opt.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeByteArray(data,off,len,opt);
        if(b==null)return null;
        float factor=Math.min(1f,128f/Math.max(b.getWidth(),b.getHeight()));
        Bitmap result=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*factor)),
            Math.max(1,Math.round(b.getHeight()*factor)),true);
        if(result!=b)b.recycle();
        return result;
    }
    static Bitmap find(String url){
        try{
            String base=origin(url)+"/";
            LinkedHashSet<URI> icons=new LinkedHashSet<>();
            try{
                byte[] html=get(new URI(base),98304,true);
                if(html!=null){
                    Matcher m=LINK.matcher(new String(html,StandardCharsets.UTF_8));
                    while(m.find()&&icons.size()<3){
                        String rel="",href="";Matcher a=ATTR.matcher(m.group());
                        while(a.find()){
                            String val=a.group(2)!=null?a.group(2):a.group(3)!=null?a.group(3):a.group(4);
                            if(a.group(1).equalsIgnoreCase("rel"))rel=val.toLowerCase(Locale.ROOT);
                            if(a.group(1).equalsIgnoreCase("href"))href=val;
                        }
                        if(!href.isEmpty()&&(rel.matches(".*\\bicon\\b.*")||rel.contains("apple-touch-icon"))){
                            try{icons.add(sameOrigin(base,href));}catch(Exception ignored){}
                        }
                    }
                }
            }catch(Exception ignored){}
            icons.add(new URI(base+"favicon.ico"));
            icons.add(new URI(base+"favicon.png"));
            URI home=new URI(base);
            String host=home.getHost();
            if(!host.startsWith("www.")){
                icons.add(new URI("https://www."+host+"/favicon.ico"));
                icons.add(new URI("https://www."+host+"/favicon.png"));
            }
            for(URI candidate:icons){
                if(Thread.currentThread().isInterrupted())return null;
                try{Bitmap icon=decode(get(candidate,MAX_BYTES,false));if(icon!=null)return icon;}catch(Exception ignored){}
            }
        }catch(Exception ignored){}
        return null;
    }
}
