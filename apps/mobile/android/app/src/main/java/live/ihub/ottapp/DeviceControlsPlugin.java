package live.ihub.ottapp;

import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.WindowManager;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Real phone volume and screen brightness for the web player's vertical swipes. The page cannot do
 * this itself: a web page can only attenuate video.volume and cannot touch screen brightness at all.
 * All values are 0..1.
 */
@CapacitorPlugin(name = "DeviceControls")
public class DeviceControlsPlugin extends Plugin {

    private static final String BAD_VALUE = "value must be a number between 0 and 1";

    private AudioManager audio() {
        return (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
    }

    private float currentVolume() {
        AudioManager am = audio();
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        return max > 0 ? (float) am.getStreamVolume(AudioManager.STREAM_MUSIC) / max : 0f;
    }

    /** Window override when one is set, else the system brightness setting. */
    private float currentBrightness() {
        float override = getActivity().getWindow().getAttributes().screenBrightness;
        if (override >= 0f) return override;
        int system = Settings.System.getInt(
            getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return Math.min(1f, Math.max(0f, system / 255f));
    }

    /** Reads a 0..1 `value`, rejecting the call (and returning null) when it is missing or not a number. */
    private Float readValue(PluginCall call) {
        Double raw = call.getDouble("value");
        if (raw == null || raw.isNaN() || raw.isInfinite()) {
            call.reject(BAD_VALUE);
            return null;
        }
        return (float) Math.min(1.0, Math.max(0.0, raw));
    }

    /**
     * Capacitor rethrows anything a plugin method throws as a RuntimeException, which takes the whole
     * app down. A failed volume or brightness call must only fail that call.
     */
    private interface Body {
        void run() throws Exception;
    }

    private void guarded(PluginCall call, Body body) {
        try {
            body.run();
        } catch (Exception e) {
            call.reject(e.getMessage() != null ? e.getMessage() : "device control failed");
        }
    }

    @PluginMethod
    public void getState(PluginCall call) {
        guarded(call, () -> {
            JSObject ret = new JSObject();
            ret.put("volume", currentVolume());
            ret.put("brightness", currentBrightness());
            ret.put("volumeControllable", !audio().isVolumeFixed());
            call.resolve(ret);
        });
    }

    @PluginMethod
    public void setVolume(PluginCall call) {
        Float value = readValue(call);
        if (value == null) return;
        guarded(call, () -> {
            AudioManager am = audio();
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            // Flags 0: no system volume panel on top of the player's own meter.
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(value * max), 0);
            JSObject ret = new JSObject();
            ret.put("volume", currentVolume());
            call.resolve(ret);
        });
    }

    @PluginMethod
    public void setBrightness(PluginCall call) {
        Float value = readValue(call);
        if (value == null) return;
        getActivity().runOnUiThread(() -> guarded(call, () -> {
            WindowManager.LayoutParams params = getActivity().getWindow().getAttributes();
            // Never 0: some devices turn the screen fully off at 0.
            params.screenBrightness = Math.max(0.01f, Math.min(1f, value));
            getActivity().getWindow().setAttributes(params);
            JSObject ret = new JSObject();
            ret.put("brightness", params.screenBrightness);
            call.resolve(ret);
        }));
    }

    @PluginMethod
    public void resetBrightness(PluginCall call) {
        getActivity().runOnUiThread(() -> guarded(call, () -> {
            WindowManager.LayoutParams params = getActivity().getWindow().getAttributes();
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getActivity().getWindow().setAttributes(params);
            call.resolve();
        }));
    }
}
