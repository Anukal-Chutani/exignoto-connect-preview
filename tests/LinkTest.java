package io.exignoto.connect;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.QRCodeReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class LinkTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    static void reject(String s){
        try{LinkPolicy.validate(s);}catch(IllegalArgumentException expected){return;}
        throw new AssertionError("Invalid URL accepted: "+s);
    }
    public static void main(String[] args)throws Exception{
        check(LinkPolicy.validate("Example.org").equals("https://example.org/"),"normalization");
        for(String bad:new String[]{"http://example.org","javascript:alert(1)","file:///tmp/test",
          "https://user@example.org","https://127.0.0.1","https://localhost",
          "https://example.local","https://example.org:443","https://example.org/?token=secret",
          "https://example.org/#fragment","https://example.org/%0a","https://xn--test.org","https://example.org\\bad",
          "https://example.org/\u202eabc","https://example.org/"+new String(new char[250]).replace('\0','a')})reject(bad);
        for(String url:new String[]{"https://example.org/","https://example.com/profile","https://example.net/a%20b"}){
            Type4Tag tag=new Type4Tag(url);
            check(Arrays.equals(tag.process(Type4Tag.hex("00A4040007D276000085010100")),Type4Tag.hex("9000")),"select");
            check(Arrays.equals(tag.process(Type4Tag.hex("00A4000C02E104")),Type4Tag.hex("9000")),"file");
            byte[] len=tag.process(Type4Tag.hex("00B0000002"));
            int n=((len[0]&255)<<8)|(len[1]&255);
            byte[] rec=tag.process(new byte[]{0,(byte)0xB0,0,2,(byte)n});
            check(rec[4]==4 && ("https://"+new String(rec,5,n-5,StandardCharsets.UTF_8)).equals(url),"NFC URL");
            check(Arrays.equals(tag.process(Type4Tag.hex("00D600000100")),Type4Tag.hex("6982")),"read-only");
            tag.reset();
            BitMatrix m=LinkQr.encode(url);
            int side=m.getWidth(), scale=8, size=side*scale;
            int[] pixels=new int[size*size];
            for(int y=0;y<size;y++)for(int x=0;x<size;x++)
                pixels[y*size+x]=m.get(x/scale,y/scale)?0xff000000:0xffffffff;
            BinaryBitmap b=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(size,size,pixels)));
            check(new QRCodeReader().decode(b).getText().equals(url),"QR round trip");
        }
        System.out.println("PASS: URL policy, dynamic NFC and QR round trips");
    }
}
