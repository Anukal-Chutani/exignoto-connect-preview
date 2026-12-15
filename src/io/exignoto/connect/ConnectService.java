package io.exignoto.connect;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import android.os.SystemClock;

/** Only serves one immutable, explicitly activated URL, for at most 60 seconds. */
public final class ConnectService extends HostApduService {
    private static final class Session {
        final Type4Tag tag;
        final long until;
        Session(String url) { tag=new Type4Tag(url); until=SystemClock.elapsedRealtime()+60000L; }
    }
    private static volatile Session session;
    static void activate(String url) { session=new Session(LinkPolicy.validate(url)); }
    static void stop() { session=null; }
    static boolean isSharing() {
        Session s=session;
        return s!=null && SystemClock.elapsedRealtime()<s.until;
    }
    @Override public byte[] processCommandApdu(byte[] command, Bundle extras) {
        Session s=session;
        if(s==null || SystemClock.elapsedRealtime()>=s.until) return Type4Tag.hex("6985");
        return s.tag.process(command);
    }
    @Override public void onDeactivated(int reason) {
        Session s=session;
        if(s!=null) s.tag.reset();
    }
    @Override public void onDestroy(){stop();super.onDestroy();}
}
