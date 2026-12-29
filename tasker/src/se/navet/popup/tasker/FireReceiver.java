package se.navet.popup.tasker;

import android.app.Activity;
import android.content.*;
import android.os.Build;

/** Tasker runs the action by sending this broadcast. */
public class FireReceiver extends BroadcastReceiver {
    static final String BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE";
    static final String COMPLETION = "net.dinglisch.android.tasker.extras.COMPLETION_INTENT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"com.twofortyfouram.locale.intent.action.FIRE_SETTING".equals(intent.getAction())
                || intent.getBundleExtra(BUNDLE) == null) return;
        Intent service = new Intent(context, FireService.class).putExtra("fire", intent);
        try {
            if (Build.VERSION.SDK_INT >= 26)
                Context.class.getMethod("startForegroundService", Intent.class).invoke(context, service);
            else context.startService(service);
        } catch (Exception e) {
            if (isOrderedBroadcast()) setResultCode(Activity.RESULT_FIRST_USER + 1); // failed
            return;
        }
        // "Pending": the service reports back to Tasker when the answer is known.
        if (isOrderedBroadcast())
            setResultCode(intent.hasExtra(COMPLETION) ? Activity.RESULT_FIRST_USER + 2 : Activity.RESULT_OK);
    }
}
