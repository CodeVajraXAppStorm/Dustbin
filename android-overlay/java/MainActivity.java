package com.vault.recycle;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.WindowManager;
import com.getcapacitor.BridgeActivity;
import java.util.ArrayList;

public class MainActivity extends BridgeActivity {

    // true करने पर स्क्रीनशॉट/Recents preview बंद हो जाते हैं (अभी debug के लिए false)
    private static final boolean SECURE = false;

    @Override
    public void onCreate(Bundle b) {
        registerPlugin(VaultPlugin.class);
        super.onCreate(b);
        if (SECURE) getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        handle(getIntent());
        debugWatchdog();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handle(i);
    }

    @SuppressWarnings("deprecation")
    private void handle(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        ArrayList<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(a)) {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null) uris.addAll(l);
        }
        if (uris.isEmpty()) return;
        i.setAction(Intent.ACTION_MAIN);

        new Thread(() -> {
            ArrayList<Uri> done = new ArrayList<>();
            for (Uri u : uris) if (VaultPlugin.importUri(this, u)) done.add(u);
            runOnUiThread(() -> {
                refreshJs();
                deleteOriginals(done);
            });
        }).start();
    }

    private void deleteOriginals(ArrayList<Uri> list) {
        ArrayList<Uri> media = new ArrayList<>();
        for (Uri u : list) {
            if ("media".equals(u.getAuthority())) media.add(u);
            else VaultPlugin.KEPT.incrementAndGet();
        }
        if (media.isEmpty()) return;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), media);
                startIntentSenderForResult(pi.getIntentSender(), 77, null, 0, 0, 0);
            } else {
                for (Uri u : media) getContentResolver().delete(u, null, null);
            }
        } catch (Exception e) {
            VaultPlugin.KEPT.addAndGet(media.size());
        }
    }

    private void refreshJs() {
        try {
            getBridge().getWebView().evaluateJavascript("window.dispatchEvent(new Event('vaultchanged'))", null);
        } catch (Exception ignored) {}
    }

    // 5 सेकंड बाद पेज खाली मिला तो स्क्रीन पर DEBUG डायलॉग दिखाता है
    private void debugWatchdog() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                getBridge().getWebView().evaluateJavascript(
                    "(function(){var a=document.getElementById('app');return (a?a.children.length:-1)+'|'+location.href+'|'+document.title;})()",
                    v -> {
                        String s = v == null ? "null" : v.replace("\"", "");
                        String first = s.contains("|") ? s.substring(0, s.indexOf('|')) : s;
                        if (first.equals("0") || first.equals("-1") || first.equals("null"))
                            showDebug("पेज खाली है।\n" + s);
                    });
            } catch (Exception e) {
                showDebug("WebView error: " + e);
            }
        }, 5000);
    }

    private void showDebug(String m) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("DEBUG - स्क्रीनशॉट भेजें")
            .setMessage(m)
            .setPositiveButton("OK", null)
            .show();
    }
}
