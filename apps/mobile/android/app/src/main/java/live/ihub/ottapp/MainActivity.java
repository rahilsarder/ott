package live.ihub.ottapp;

import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private FullscreenChromeClient chrome;

    @Override
    public void onCreate(Bundle savedInstanceState) {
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
