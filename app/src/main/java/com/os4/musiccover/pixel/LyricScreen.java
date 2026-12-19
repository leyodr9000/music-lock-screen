package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

/** Mirror LockLyrics.holdScreen on the Pixel artwork view, never on the AOD. */
final class LyricScreen implements SensorEventListener {
    private final View page;
    private SensorManager manager;
    private boolean watching,covered,requested;

    LyricScreen(View page) { this.page=page; }

    private final LyricTimer timer=new LyricTimer();
    private long scheduled;
    private final Runnable expire=() -> {
        scheduled=0;
        apply(false);
    };

    void touch() {
        timer.touch();
        page.postInvalidateOnAnimation();
    }

    void update(boolean reading,boolean playing,int seconds) {
        long now=SystemClock.elapsedRealtime();
        long remaining=timer.update(now,reading,playing,seconds);
        long deadline=remaining==0 || remaining==Long.MAX_VALUE ? 0 : now+remaining;
        if (deadline!=scheduled) {
            Gen.removeCallbacksOn(page,expire);
            scheduled=deadline;
            if (deadline!=0) Gen.postDelayedOn(page,expire,remaining);
        }
        apply(remaining>0);
    }

    private void apply(boolean active) {
        if (active!=requested) {
            requested=active;
            covered=false;
            try {
                if (active) {
                    manager=page.getContext().getSystemService(SensorManager.class);
                    Sensor sensor=manager==null ? null : manager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
                    watching=sensor!=null && Gen.sensorListener(manager,this,sensor,
                            SensorManager.SENSOR_DELAY_NORMAL,page.getHandler());
                } else if (watching) {
                    watching=false;
                    Gen.unsensorListener(manager,this);
                }
            } catch (RuntimeException e) {
                Log.w(PixelEntry.TAG,"Proximity sensor unavailable",e);
            }
        }
        boolean hold=active && !covered && page.isShown();
        if (page.getKeepScreenOn()!=hold) {
            page.setKeepScreenOn(hold);
            Log.i(PixelEntry.TAG,"lyrics keepScreenOn="+hold);
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (!requested || !watching) return;
        float distance=event.values[0];
        boolean near=distance>=0 && distance<Math.min(event.sensor.getMaximumRange(),5f);
        if (covered==near) return;
        covered=near;
        // Re-check visibility, keyguard, doze and playback on the next frame.
        page.postInvalidateOnAnimation();
    }

    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
}
