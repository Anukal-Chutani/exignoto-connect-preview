package io.exignoto.connect;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Read-only NFC Forum Type 4 URL tag, short APDUs only. */
final class Type4Tag {
    static final String URL = LinkPolicy.DEFAULT_URL;
    private static final byte[] AID = hex("D2760000850101");
    private static final byte[] CC = hex("000F2000FF00FF0406E104010000FF");
    private static final byte[] OK = hex("9000");
    private final byte[] ndef = new byte[256];
    private boolean selected;
    private byte[] file;

    Type4Tag() { this(URL); }
    Type4Tag(String url) {
        byte[] uri = LinkPolicy.validate(url).substring("https://".length()).getBytes(StandardCharsets.UTF_8);
        int payload = uri.length + 1;
        int length = payload + 4;
        if (length + 2 > ndef.length) throw new IllegalArgumentException("URL too long");
        ndef[0] = (byte)(length >> 8); ndef[1] = (byte)length;
        ndef[2] = (byte)0xD1; ndef[3] = 1; ndef[4] = (byte)payload;
        ndef[5] = 0x55; ndef[6] = 4; // URI record, https:// prefix
        System.arraycopy(uri, 0, ndef, 7, uri.length);
    }
    void reset() { selected = false; file = null; }
    byte[] process(byte[] a) {
        if (a == null || a.length < 4) return hex("6700");
        int cla = a[0] & 255, ins = a[1] & 255, p1 = a[2] & 255, p2 = a[3] & 255;
        if (cla != 0) return hex("6E00");
        if (ins == 0xA4) {
            if (a.length < 5) return hex("6700");
            int lc = a[4] & 255;
            if (lc == 0 || (a.length != 5 + lc && a.length != 6 + lc)) return hex("6700");
            byte[] data = Arrays.copyOfRange(a, 5, 5 + lc);
            if (p1 == 4) {
                reset();
                if (Arrays.equals(data, AID)) { selected = true; return OK.clone(); }
                return hex("6A82");
            }
            if (!selected) return hex("6985");
            if (p1 == 0 && (p2 == 0 || p2 == 12)) {
                file = null;
                if (Arrays.equals(data, hex("E103"))) file = CC;
                else if (Arrays.equals(data, hex("E104"))) file = ndef;
                return file == null ? hex("6A82") : OK.clone();
            }
            return hex("6A86");
        }
        if (ins == 0xB0) {
            if (!selected || file == null) return hex("6986");
            if (a.length != 5) return hex("6700");
            int offset = (p1 << 8) | p2, count = a[4] & 255;
            if (count == 0) count = 256;
            if (offset >= file.length) return hex("6B00");
            if (count > file.length - offset) return hex("6C" + String.format("%02X", (file.length-offset)&255));
            byte[] reply = Arrays.copyOfRange(file, offset, offset + count + 2);
            reply[count] = (byte)0x90; reply[count + 1] = 0;
            return reply;
        }
        if (ins == 0xD6) return hex("6982"); // never writable
        return hex("6D00");
    }
    static byte[] hex(String s) {
        byte[] a = new byte[s.length()/2];
        for (int i=0;i<a.length;i++) a[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);
        return a;
    }
}
