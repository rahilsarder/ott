package live.ihub.ottapp;

import android.os.Bundle;
import android.webkit.CookieManager;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private FullscreenChromeClient chrome;

    /**
     * Chromium writes cookies to disk in batches (about every 30 seconds). The API rotates the
     * refresh token on every launch, so a process killed inside that window would come back with an
     * already-revoked token and sign the viewer out. Flushing when the app leaves the foreground
     * closes the window.
     */
    @Override
    public void onPause() {
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Local plugins must be registered before super.onCreate builds the bridge.
        registerPlugin(DeviceControlsPlugin.class);
        super.onCreate(savedInstanceState);

        chrome = new FullscreenChromeClient(bridge, this);
        bridge.getWebView().setWebChromeClient(chrome);

        // Back: leave fullscreen video first, then walk the site's history, and only then close the app.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (chrome.isShowingCustomView()) {
                    chrome.exitFullscreen();
                } else if (bridge.getWebView().canGoBack()) {
                    bridge.getWebView().goBack();
                } else {
                    finish();
                }
            }
        });
    }
}
