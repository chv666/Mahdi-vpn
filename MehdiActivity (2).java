package com.v2ray.ang;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.widget.FrameLayout;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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

    private static final String STORE = "com.v2ray.ang.handler.MmkvManager";

    // calls a MmkvManager method with exactly these arguments
    private Object store(String name, Object... args) throws Exception {
        Class<?> c = Class.forName(STORE);
        Object self = c.getField("INSTANCE").get(null);
        for (Method m : c.getMethods())
            if (m.getName().equals(name) && m.getParameterTypes().length == args.length)
                return m.invoke(self, args);
        StringBuilder s = new StringBuilder(name + " |");
        for (Method m : c.getDeclaredMethods()) s.append(' ').append(m.getName());
        throw new NoSuchMethodException(s.toString());
    }

    private List<?> guids() throws Exception {
        try {
            return (List<?>) store("decodeAllServerList");
        } catch (NoSuchMethodException e) {
            LinkedHashSet<Object> all = new LinkedHashSet<>((List<?>) store("decodeServerList", ""));
            try {
                for (Object sub : (List<?>) store("decodeSubsList"))
                    all.addAll((List<?>) store("decodeServerList", sub));
            } catch (NoSuchMethodException ignored) {
            }
            return new ArrayList<>(all);
        }
    }

    @JavascriptInterface
    public void servers() {
        runOnUiThread(() -> {
            try {
                Object selected = store("getSelectServer");
                JSONArray list = new JSONArray();
                for (Object guid : guids()) {
                    Object p = store("decodeServerConfig", guid);
                    if (p == null) continue;
                    Object name = p.getClass().getMethod("getRemarks").invoke(p);
                    list.put(new JSONObject().put("id", guid).put("name", name)
                            .put("on", guid.equals(selected))
                            .put("host", String.valueOf(p.getClass().getMethod("getServer").invoke(p)))
                            .put("port", String.valueOf(p.getClass().getMethod("getServerPort").invoke(p))));
                    if (list.length() >= 300) break;
                }
                if (list.length() == 0) {
                    say("سروری نیست؛ اول «سرور رایگان» را بزنید");
                    return;
                }
                web.evaluateJavascript(SHOW + "(" + list + ")", null);
                say(list.length() + " سرور؛ در حال تست پینگ…");
            } catch (Exception e) {
                say("servers: " + (e.getCause() != null ? e.getCause() : e));
            }
        });
    }

    @JavascriptInterface
    public void select(String guid) {
        runOnUiThread(() -> {
            try {
                store("setSelectServer", guid);
                say("انتخاب شد؛ «اتصال» را بزنید");
            } catch (Exception e) {
                say("select: " + (e.getCause() != null ? e.getCause() : e));
            }
        });
    }

    private final ExecutorService pool = Executors.newFixedThreadPool(16);

    // TCP ping: time needed to open a connection to the server, -1 if it fails
    @JavascriptInterface
    public void ping(String id, String host, String port) {
        pool.execute(() -> {
            long ms = -1;
            try (Socket socket = new Socket()) {
                long start = System.currentTimeMillis();
                socket.connect(new InetSocketAddress(host.replace("[", "").replace("]", ""),
                        Integer.parseInt(port.split("[,-]")[0].trim())), 3000);
                ms = System.currentTimeMillis() - start;
            } catch (Exception ignored) {
            }
            String js = "pong(" + JSONObject.quote(id) + "," + ms + ")";
            runOnUiThread(() -> web.evaluateJavascript(js, null));
        });
    }

    // draws the server list inside the page
    private static final String SHOW = "(function(a){"
            + "var l=document.getElementById('l');"
            + "if(!l){l=document.createElement('div');l.id='l';l.className='c';"
            + "l.style.maxHeight='320px';l.style.overflow='auto';document.body.appendChild(l)}"
            + "l.textContent='';var rows={},left=a.length,picked=false;"
            + "function mark(d){Array.from(l.children).forEach(function(c){c.style.borderColor='#fff2'});d.style.borderColor='#0ff'}"
            + "a.forEach(function(x){var d=document.createElement('div');d.textContent=x.name;"
            + "d.style.cssText='padding:12px;margin:6px 0;border-radius:12px;background:#0006;direction:ltr;border:1px solid #fff2';"
            + "if(x.on)d.style.borderColor='#0ff';d.ms=1e9;rows[x.id]={d:d,x:x};"
            + "d.onclick=function(){picked=true;mark(d);Native.select(x.id)};l.appendChild(d)});"
            + "window.pong=function(id,ms){var r=rows[id];if(!r)return;"
            + "r.d.textContent=(ms<0?'\\u274C ':ms+' ms  ')+r.x.name;r.d.ms=ms<0?1e9:ms;left--;"
            + "if(left>0){say('\\u23F3 '+(a.length-left)+' / '+a.length);return}"
            + "Array.from(l.children).sort(function(p,q){return p.ms-q.ms}).forEach(function(c){l.appendChild(c)});"
            + "var best=l.firstChild;if(best.ms>=1e9){say('\\u274C');return}"
            + "if(!picked){var k=Object.keys(rows).find(function(i){return rows[i].d===best});mark(best);Native.select(k)}"
            + "l.scrollTop=0};"
            + "a.forEach(function(x){Native.ping(x.id,x.host,x.port)});"
            + "l.scrollIntoView({behavior:'smooth'})})";
}
