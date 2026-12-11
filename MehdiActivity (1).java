package com.v2ray.ang;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.widget.FrameLayout;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;
import java.lang.reflect.Method;

public class MehdiActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(this, "Native");
        web.loadUrl("file:///android_asset/app.html");
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF05030F);
        root.setFitsSystemWindows(true);
        root.addView(web);
        setContentView(root);
    }

    private void say(String m) {
        web.evaluateJavascript("say(" + JSONObject.quote(m) + ")", null);
    }

    // finds a Kotlin object method by name; fills extra arguments with defaults
    private boolean call(String cls, String name, Object first) {
        try {
            Class<?> c = Class.forName(cls);
            Object self = c.getField("INSTANCE").get(null);
            for (Method m : c.getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (!m.getName().equals(name) || p.length == 0 || !p[0].isInstance(first)) continue;
                Object[] a = new Object[p.length];
                a[0] = first;
                for (int i = 1; i < p.length; i++)
                    a[i] = p[i] == boolean.class ? Boolean.TRUE : p[i] == String.class ? "" : null;
                m.invoke(self, a);
                return true;
            }
            StringBuilder s = new StringBuilder("not found: " + name + " |");
            for (Method m : c.getDeclaredMethods()) s.append(' ').append(m.getName());
            say(s.toString());
        } catch (Exception e) {
            say(name + ": " + (e.getCause() != null ? e.getCause() : e));
        }
        return false;
    }

    // starts the app's own VPN service, found in the manifest by its permission
    private void start() {
        try {
            ServiceInfo[] all = getPackageManager()
                    .getPackageInfo(getPackageName(), PackageManager.GET_SERVICES).services;
            for (ServiceInfo s : all) {
                if (!"android.permission.BIND_VPN_SERVICE".equals(s.permission)) continue;
                Intent i = new Intent().setClassName(this, s.name);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                else startService(i);
                say("فرمان اتصال ارسال شد؛ علامت کلید بالای صفحه را ببینید");
                return;
            }
            say("VPN service not found");
        } catch (Exception e) {
            say("start: " + e);
        }
    }

    @JavascriptInterface
    public void connect() {
        runOnUiThread(() -> {
            Intent i = VpnService.prepare(this);
            if (i != null) startActivityForResult(i, 1);
            else start();
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && res == RESULT_OK) start();
    }

    @JavascriptInterface
    public void disconnect() {
        runOnUiThread(() -> {
            Intent i = new Intent("com.v2ray.ang.action.service");
            i.setPackage(getPackageName());
            i.putExtra("key", 4); // stop message
            i.putExtra("content", "");
            sendBroadcast(i);
            say("فرمان قطع ارسال شد");
        });
    }

    @JavascriptInterface
    public void add(String text) {
        runOnUiThread(() -> {
            if (call("com.v2ray.ang.handler.AngConfigManager", "importBatchConfig", text))
                say("اضافه شد؛ از «سرورها» یکی را انتخاب کنید");
        });
    }

    @JavascriptInterface
    public void servers() {
        runOnUiThread(() -> {
            try {
                for (ActivityInfo a : getPackageManager()
                        .getPackageInfo(getPackageName(), PackageManager.GET_ACTIVITIES).activities) {
                    if (!a.name.endsWith(".MainActivity")) continue;
                    startActivity(new Intent().setClassName(this, a.name));
                    return;
                }
                say("server list not found");
            } catch (Exception e) {
                say("servers: " + e);
            }
        });
    }
}
