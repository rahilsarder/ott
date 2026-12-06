package live.ihub.ottapp;

import android.content.pm.ActivityInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebChromeClient;

/**
 * Capacitor's stock client cancels HTML5 fullscreen the moment it starts (it calls
 * {@code onCustomViewHidden()} straight away), so the web player's fullscreen button does nothing.
 * This client actually shows the video view over the whole window, hides the system bars and
 * rotates to landscape, then undoes all of that when fullscreen ends.
 */
public class FullscreenChromeClient extends BridgeWebChromeClient {

    private final AppCompatActivity activity;
    private View customView;
    private CustomViewCallback customViewCallback;
    private int savedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;

    public FullscreenChromeClient(Bridge bridge, AppCompatActivity activity) {
        super(bridge);
        this.activity = activity;
    }

    public boolean isShowingCustomView() {
        return customView != null;
    }

    public void exitFullscreen() {
        onHideCustomView();
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        customView = view;
        customViewCallback = callback;

        FrameLayout decor = (FrameLayout) activity.getWindow().getDecorView();
        decor.addView(
            view,
            new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        );

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(activity.getWindow(), decor);
        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        savedOrientation = activity.getRequestedOrientation();
        activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @Override
    public void onHideCustomView() {
        if (customView == null) {
            return;
        }
        FrameLayout decor = (FrameLayout) activity.getWindow().getDecorView();
        decor.removeView(customView);

        WindowCompat.getInsetsController(activity.getWindow(), decor).show(WindowInsetsCompat.Type.systemBars());
        activity.setRequestedOrientation(savedOrientation);

        CustomViewCallback callback = customViewCallback;
        customView = null;
        customViewCallback = null;
        if (callback != null) {
            callback.onCustomViewHidden();
        }
    }
}
