package dev.ralf.focusfirewall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ScheduleBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        FocusStateStore state = new FocusStateStore(context);
        FocusSchedule session = state.session();
        long now = System.currentTimeMillis();
        if ((session != null && !session.isExpired(now)) || state.bypassUntilMillis() > 0L) {
            Intent restore = new Intent(context, BlockingVpnService.class)
                    .setAction(BlockingVpnService.ACTION_RESTORE);
            context.startForegroundService(restore);
        } else {
            state.clearAll();
        }
    }
}
