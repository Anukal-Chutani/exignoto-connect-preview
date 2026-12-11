package io.exignoto.connect;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import android.util.Log;

public final class ConnectService extends HostApduService {
    static volatile boolean sharing = false;
    private final Type4Tag tag = new Type4Tag();
    @Override public byte[] processCommandApdu(byte[] command, Bundle extras) {
        if (!sharing) { tag.reset(); return Type4Tag.hex("6985"); }
        byte[] reply = tag.process(command);
        Log.d("ExignotoNfc", "APDU received; response bytes=" + reply.length);
        return reply;
    }
    @Override public void onDeactivated(int reason) { tag.reset(); }
}
