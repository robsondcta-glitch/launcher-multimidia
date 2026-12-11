package com.k4811.launcher.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.provider.Settings;

import com.k4811.common.system.NwdSettings;

/**
 * Head unit master mute: uses NWD {@code com.nwd.action.ACTION_SET_MUTE} / {@code mcu_mute_state}
 * when the NWD service is installed, and falls back to Android {@link AudioManager#STREAM_MUSIC}
 * mute on standard Android head units.
 */
public final class MuteClient {

    public interface Listener {
        void onMute(boolean muted);
    }

    private static final String ACTION_SET_MUTE = "com.nwd.action.ACTION_SET_MUTE";
    private static final String EXTRA_MUTE = "extra_mute";
    private static final String ACTION_MUTE_STATE_CHANGE = "com.nwd.ACTION_MUTE_STATE_CHANGE";
    private static final String EXTRA_MUTE_STATE = "extra_mute_state";
    private static final String KEY_MUTE_STATE = "mcu_mute_state";
    private static final String ACTION_ANDROID_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String ACTION_ANDROID_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";

    private final Context context;
    private final boolean useNwd;
    private final AudioManager audioManager;
    private Listener listener;
    private boolean muted;
    private int savedVolume = 5;
    private boolean registered;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            if (useNwd) {
                update(intent.getByteExtra(EXTRA_MUTE_STATE, (byte) (muted ? 1 : 0)) == 1);
            } else {
                refresh();
            }
        }
    };

    public MuteClient(Context context) {
        this.context = context.getApplicationContext();
        this.useNwd = NwdSettings.isInstalled(this.context);
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void start() {
        if (!registered) {
            try {
                IntentFilter filter = new IntentFilter();
                if (useNwd) {
                    filter.addAction(ACTION_MUTE_STATE_CHANGE);
                } else {
                    filter.addAction(ACTION_ANDROID_MUTE_CHANGED);
                    filter.addAction(ACTION_ANDROID_VOLUME_CHANGED);
                }
                context.registerReceiver(receiver, filter);
                registered = true;
            } catch (Exception ignored) {
            }
        }
        refresh();
    }

    public void refresh() {
        if (useNwd) {
            int v = 0;
            try {
                v = Settings.System.getInt(context.getContentResolver(), KEY_MUTE_STATE, 0);
            } catch (Exception ignored) {
            }
            muted = v == 1;
        } else if (audioManager != null) {
            if (Build.VERSION.SDK_INT >= 23) {
                muted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
                    || audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
            } else {
                muted = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
            }
        }
        if (listener != null) listener.onMute(muted);
    }

    public boolean isMuted() {
        return muted;
    }

    public void toggle() {
        setMuted(!muted);
    }

    public void setMuted(boolean on) {
        if (useNwd) {
            Intent i = new Intent(ACTION_SET_MUTE);
            i.putExtra(EXTRA_MUTE, on);
            context.sendBroadcast(i);
            update(on);
            return;
        }
        if (audioManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
                } else if (on) {
                    int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                    if (cur > 0) savedVolume = cur;
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
                } else {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, savedVolume), 0);
                }
            } catch (Exception ignored) {
            }
        }
        update(on);
    }

    private void update(boolean m) {
        muted = m;
        if (listener != null) listener.onMute(m);
    }

    public void stop() {
        if (registered) {
            try {
                context.unregisterReceiver(receiver);
            } catch (Exception ignored) {
            }
            registered = false;
        }
    }
}
