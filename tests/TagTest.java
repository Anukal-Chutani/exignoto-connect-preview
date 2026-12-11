package io.exignoto.connect;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
public class TagTest {
    static void eq(byte[] a, byte[] b) { if(!Arrays.equals(a,b)) throw new AssertionError(Arrays.toString(a)); }
    static byte[] h(String s) { return Type4Tag.hex(s); }
    public static void main(String[] args) {
        Type4Tag t = new Type4Tag();
        eq(t.process(h("00B0000002")),h("6986"));
        eq(t.process(h("00A4040007D276000085010100")),h("9000"));
        eq(t.process(h("00A4000C02E103")),h("9000"));
        eq(t.process(h("00B000000F")),h("000F2000FF00FF0406E104010000FF9000"));
        eq(t.process(h("00A4000C02E104")),h("9000"));
        byte[] len=t.process(h("00B0000002"));
        int n=((len[0]&255)<<8)|(len[1]&255);
        byte[] record=t.process(new byte[]{0,(byte)0xB0,0,2,(byte)n});
        if((record[0]&255)!=0xD1 || record[3]!=0x55 || record[4]!=4 || record.length!=n+2) throw new AssertionError("NDEF header");
        String url="https://"+new String(record,5,n-5,StandardCharsets.UTF_8);
        if(!url.equals(Type4Tag.URL)) throw new AssertionError(url);
        eq(t.process(h("00D600000100")),h("6982"));
        t.reset(); eq(t.process(h("00B0000002")),h("6986"));
        System.out.println("PASS: selection, CC, NDEF URL, read-only, reset");
    }
}
