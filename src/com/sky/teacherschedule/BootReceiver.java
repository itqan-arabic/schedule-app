package com.sky.teacherschedule;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){ Notifier.scheduleAll(c); }
}
