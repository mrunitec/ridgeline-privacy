package com.blackoutstudios.ridgeline;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;

/** Ridgeline: one full-screen page. The game ships inside the app; only online rooms use the network. */
public class MainActivity extends Activity {
    // The bundled game answers at the public address, so invite links copied in the app open for anyone.
    private static final String HOST = "mrunitec.github.io";
    private static final String PATH = "/ridgeline-privacy/play/";
    private static final int ASK_MIC = 7;

    private WebView web;
    private PermissionRequest waiting;
    private long lastBack;
    private Ads ads;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0E1512);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new App(), "RidgelineApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!isGame(r.getUrl())) return null;
                try {
                    return new WebResourceResponse("text/html", "utf-8", getAssets().open("game.html"));
                } catch (IOException e) {
                    return null;
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (isGame(r.getUrl())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                // Photo mode saves through a download link, which a WebView ignores: hand the picture to Android.
                v.evaluateJavascript(
                    "(()=>{if(window.__rlSave)return;window.__rlSave=1;const c=HTMLAnchorElement.prototype.click;"
                        + "HTMLAnchorElement.prototype.click=function(){if(this.download&&this.href.startsWith('blob:')){"
                        + "fetch(this.href).then(r=>r.blob()).then(b=>{const f=new FileReader();"
                        + "f.onload=()=>RidgelineApp.save(f.result.split(',')[1]);f.readAsDataURL(b)});return}"
                        + "return c.call(this)}})()",
                    null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest r) {
                boolean mic = false;
                for (String x : r.getResources()) mic |= PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x);
                if (!mic || !HOST.equals(r.getOrigin().getHost())) {
                    r.deny();
                } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    r.grant(new String[] {PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    waiting = r;
                    requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, ASK_MIC);
                }
            }
        });

        ads = new Ads(this, earned ->
            web.evaluateJavascript("window.RLads&&RLads.done(" + earned + ")", null));
        web.loadUrl("https://" + HOST + PATH);
        ads.start();
    }

    private static boolean isGame(Uri u) {
        return "https".equals(u.getScheme()) && HOST.equals(u.getHost())
            && (PATH.equals(u.getPath()) || (PATH + "index.html").equals(u.getPath()));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] got) {
        super.onRequestPermissionsResult(code, names, got);
        if (code != ASK_MIC || waiting == null) return;
        if (got.length > 0 && got[0] == PackageManager.PERMISSION_GRANTED) {
            waiting.grant(new String[] {PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        } else {
            waiting.deny();
        }
        waiting = null;
    }

    // Back works like Escape (pause, or one screen back). Two quick presses leave the game.
    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        if (key != KeyEvent.KEYCODE_BACK) return super.onKeyDown(key, e);
        if (e.getRepeatCount() > 0) return true;
        long now = SystemClock.uptimeMillis();
        if (now - lastBack < 1500) {
            finish();
            return true;
        }
        lastBack = now;
        web.evaluateJavascript(
            "for(const t of ['keydown','keyup'])document.body.dispatchEvent(new KeyboardEvent(t,"
                + "{key:'Escape',code:'Escape',bubbles:true,cancelable:true}))", null);
        Toast.makeText(this, "Press back again to leave", Toast.LENGTH_SHORT).show();
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) hideBars();
    }

    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        ads.refresh();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** What the game may ask the app to do. */
    private class App {
        @JavascriptInterface
        public boolean adReady() {
            return ads.ready();
        }

        @JavascriptInterface
        public void showAd() {
            runOnUiThread(() -> ads.show());
        }

        @JavascriptInterface
        public boolean adChoices() {
            return ads.choices();
        }

        @JavascriptInterface
        public void openAdChoices() {
            runOnUiThread(() -> ads.openChoices());
        }

        /** Saves a picture to Pictures/Ridgeline. */
        @JavascriptInterface
        public void save(String b64) {
            boolean ok = false;
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Images.Media.DISPLAY_NAME, "ridgeline-" + System.currentTimeMillis() + ".jpg");
                    v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                    v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Ridgeline");
                    Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                    if (u != null) {
                        try (OutputStream o = getContentResolver().openOutputStream(u)) {
                            o.write(Base64.decode(b64, Base64.DEFAULT));
                            ok = true;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            final String m = ok ? "Photo saved" : "Could not save the photo";
            runOnUiThread(() -> Toast.makeText(MainActivity.this, m, Toast.LENGTH_SHORT).show());
        }
    }
}
