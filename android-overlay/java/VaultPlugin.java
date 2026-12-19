package com.vault.recycle;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@CapacitorPlugin(name = "Vault")
public class VaultPlugin extends Plugin {

    // वो फ़ाइलें जिनका original गैलरी से अपने आप नहीं हट सकता (जैसे Google Photos)
    static final AtomicInteger KEPT = new AtomicInteger(0);

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "vault");
        d.mkdirs();
        return d;
    }

    static String mime(String name) {
        int i = name.lastIndexOf('.');
        String m = i < 0 ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(i + 1).toLowerCase());
        return m == null ? "" : m;
    }

    static boolean importUri(Context c, Uri u) {
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(c.getContentResolver().getType(u));
            if (ext == null) ext = "bin";
            File f = new File(dir(c), System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6) + "." + ext);
            try (OutputStream o = new FileOutputStream(f)) {
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @PluginMethod
    public void list(PluginCall call) {
        File[] fs = dir(getContext()).listFiles();
        JSArray a = new JSArray();
        if (fs != null) {
            for (File f : fs) {
                String n = f.getName();
                long ts = f.lastModified();
                try { ts = Long.parseLong(n.substring(0, n.indexOf('_'))); } catch (Exception ignored) {}
                JSObject o = new JSObject();
                o.put("name", n);
                o.put("path", f.getAbsolutePath());
                o.put("video", mime(n).startsWith("video"));
                o.put("size", f.length());
                o.put("ts", ts);
                a.put(o);
            }
        }
        JSObject r = new JSObject();
        r.put("items", a);
        call.resolve(r);
    }

    @PluginMethod
    public void kept(PluginCall call) {
        JSObject r = new JSObject();
        r.put("kept", KEPT.getAndSet(0));
        call.resolve(r);
    }

    @PluginMethod
    public void restore(PluginCall call) {
        JSArray names = call.getArray("names");
        String folder = call.getString("folder", "Restored").replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (folder.isEmpty()) folder = "Restored";
        int ok = 0;
        try {
            for (int i = 0; i < names.length(); i++) {
                File f = new File(dir(getContext()), new File(names.getString(i)).getName());
                String m = mime(f.getName());
                if (!f.exists() || m.isEmpty()) continue;
                boolean v = m.startsWith("video");
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, f.getName());
                cv.put(MediaStore.MediaColumns.MIME_TYPE, m);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, (v ? "Movies/" : "Pictures/") + folder);
                Uri base = v ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                Uri u = getContext().getContentResolver().insert(base, cv);
                if (u == null) continue;
                try (OutputStream o = getContext().getContentResolver().openOutputStream(u); InputStream in = new FileInputStream(f)) {
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                }
                f.delete();
                ok++;
            }
        } catch (Exception ignored) {}
        JSObject r = new JSObject();
        r.put("restored", ok);
        call.resolve(r);
    }

    @PluginMethod
    public void remove(PluginCall call) {
        JSArray names = call.getArray("names");
        try {
            for (int i = 0; i < names.length(); i++)
                new File(dir(getContext()), new File(names.getString(i)).getName()).delete();
        } catch (Exception ignored) {}
        call.resolve();
    }
}
