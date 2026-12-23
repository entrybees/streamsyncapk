package bv.vault.app;

import A1.t;
import D1.H;
import D2.F;
import E2.f;
import F3.r;
import G2.C0149b;
import M2.AbstractC0370fe;
import M2.AbstractC0381g8;
import M2.AbstractC0432j9;
import M2.AbstractC0532p7;
import M2.C0448k8;
import M2.C0553qb;
import M2.C0626v0;
import M2.C1;
import M2.K1;
import M2.O7;
import M2.U;
import M2.Y;
import M2.Zb;
import M2.rg;
import M2.sg;
import N2.i;
import N3.h;
import O.C0750e0;
import Y2.c;
import android.R;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import f4.d;
import f4.l;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.ref.WeakReference;
import java.util.Set;
import org.json.JSONObject;
import p000a.a;
import p003a3.e;
import p008c.k;
import p023f.b;
import p028g0.g;
import p112z0.C1395g0;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class MainActivity extends k {

    /* JADX INFO: renamed from: C, reason: collision with root package name */
    public static final /* synthetic */ int f13655C = 0;

    @Override // p008c.k, android.app.Activity
    public final void onActivityResult(int i4, int i5, Intent intent) {
        Bundle extras;
        if (i4 == 9) {
            rg rgVar = sg.f8855a;
            if (rgVar != null) {
                boolean z4 = i5 == -1;
                Config config = rgVar.g;
                rgVar.g = null;
                if (!z4 || config == null) {
                    rgVar.c("down", z4 ? "" : "Permission refused");
                    return;
                } else {
                    rgVar.f8763c.execute(new t(rgVar, 14, config));
                    return;
                }
            }
            return;
        }
        if (i4 != 11) {
            super.onActivityResult(i4, i5, intent);
            return;
        }
        p084s3.k kVar = a.f12741n;
        if (kVar == null) {
            return;
        }
        String str = (String) kVar.f17797k;
        JSONObject jSONObject = (JSONObject) kVar.f17798l;
        JSONObject jSONObject2 = (JSONObject) kVar.f17799m;
        a.f12741n = null;
        if (intent == null || (extras = intent.getExtras()) == null) {
            return;
        }
        long jA0 = a.a0(extras, "extra_duration", "duration");
        long jA1 = F3.k.a(extras.getString("end_by"), "playback_completion") ? jA0 : a.a0(extras, "extra_position", "position");
        if (jA0 <= 0 || jA1 <= 0) {
            return;
        }
        new C0553qb(this).F(str, jSONObject, jA1 / 1000.0d, jA0 / 1000.0d, jSONObject2);
    }

    @Override // p008c.k, p001a1.d, android.app.Activity
    public final void onCreate(Bundle bundle) {
        WeakReference weakReference;
        PlayerActivity playerActivity;
        super.onCreate(bundle);
        Y y4 = Y.f7005a;
        int i4 = 1;
        Y.f7008d = bundle != null;
        if (bundle == null && (weakReference = PlayerActivity.f13656G1) != null && (playerActivity = (PlayerActivity) weakReference.get()) != null) {
            PlayerActivity.f13656G1 = null;
            try {
                H h5 = playerActivity.f13660C;
                if (h5 != null) {
                    h5.i();
                }
                H h6 = playerActivity.f13660C;
                if (h6 != null) {
                    h6.f0(0.0f);
                }
                if (!playerActivity.isFinishing()) {
                    playerActivity.finish();
                }
            } catch (Throwable th) {
                b.n(th);
            }
        }
        final Context applicationContext = getApplicationContext();
        final Thread.UncaughtExceptionHandler defaultUncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() { // from class: M2.M1
            @Override // java.lang.Thread.UncaughtExceptionHandler
            public final void uncaughtException(Thread thread, Throwable th2) {
                Context context = applicationContext;
                try {
                    StringWriter stringWriter = new StringWriter();
                    th2.printStackTrace(new PrintWriter(stringWriter));
                    SharedPreferences.Editor editorEdit = context.getSharedPreferences("crashreport", 0).edit();
                    String string = stringWriter.toString();
                    F3.k.d(string, "toString(...)");
                    editorEdit.putString("stack", N3.h.h1(6000, string)).putString("thread", thread.getName()).putLong("when", System.currentTimeMillis()).commit();
                } catch (Throwable unused) {
                }
                Thread.UncaughtExceptionHandler uncaughtExceptionHandler = defaultUncaughtExceptionHandler;
                if (uncaughtExceptionHandler != null) {
                    uncaughtExceptionHandler.uncaughtException(thread, th2);
                }
            }
        });
        AbstractC0381g8.d(this);
        C0750e0 c0750e0 = AbstractC0532p7.f8502a;
        if (AbstractC0532p7.f8503b == null) {
            AbstractC0532p7.f8503b = getApplicationContext().getSharedPreferences("hub", 0);
        }
        new Thread(new f(getApplicationContext(), 2)).start();
        if (C0626v0.f9030b == null) {
            C0626v0.f9030b = getApplicationContext();
        }
        C0553qb c0553qb = new C0553qb(this);
        H3.a.Q(c0553qb);
        if (H3.a.f3445f && c0553qb.f8612a.getBoolean("tf_watching", false) && bundle != null) {
            l.f14402i = false;
        }
        if (bundle == null) {
            c0553qb.f8612a.edit().putBoolean("tf_watching", false).apply();
        }
        rg rgVar = sg.f8855a;
        sg.f8855a = new rg(this, new F(i4));
        C0149b c0149b = new C0149b(this);
        c0149b.f2722o = g.n(new K1(13));
        int i5 = !H3.a.f3445f ? 100 : 0;
        e aVar = i5 > 0 ? new p003a3.a(i5) : e.f12837a;
        c cVar = (c) c0149b.f2719l;
        c0149b.f2719l = new c(cVar.f12607a, cVar.f12608b, cVar.f12609c, cVar.f12610d, aVar, cVar.f12612f, cVar.g, cVar.f12613h, cVar.f12614i, cVar.f12615j, cVar.f12616k, cVar.f12617l, cVar.f12618m, cVar.f12619n, cVar.f12620o);
        c0149b.f2721n = g.n(new O7(this, 0));
        i iVarK = c0149b.k();
        synchronized (N2.a.class) {
            N2.a.f10184b = iVarK;
        }
        W.a aVar2 = C1.f5175a;
        ViewGroup.LayoutParams layoutParams = p013d.f.f13962a;
        View childAt = ((ViewGroup) getWindow().getDecorView().findViewById(R.id.content)).getChildAt(0);
        C1395g0 c1395g0 = childAt instanceof C1395g0 ? (C1395g0) childAt : null;
        if (c1395g0 != null) {
            c1395g0.setParentCompositionContext(null);
            c1395g0.setContent(aVar2);
        } else {
            C1395g0 c1395g1 = new C1395g0(this);
            c1395g1.setParentCompositionContext(null);
            c1395g1.setContent(aVar2);
            View decorView = getWindow().getDecorView();
            if (androidx.lifecycle.H.e(decorView) == null) {
                androidx.lifecycle.H.j(decorView, this);
            }
            if (androidx.lifecycle.H.f(decorView) == null) {
                decorView.setTag(bv.app.thetexan.R.id.view_tree_view_model_store_owner, this);
            }
            if (d.H(decorView) == null) {
                decorView.setTag(bv.app.thetexan.R.id.view_tree_saved_state_registry_owner, this);
            }
            setContentView(c1395g1, p013d.f.f13962a);
        }
        O7 o7 = new O7(this, 1);
        C0553qb c0553qb2 = new C0553qb(this);
        SharedPreferences sharedPreferences = getSharedPreferences("migrate", 0);
        if (sharedPreferences.getBoolean("webDone", false)) {
            return;
        }
        if (!c0553qb2.t().isEmpty()) {
            sharedPreferences.edit().putBoolean("webDone", true).apply();
            return;
        }
        String strF = T0.b.F(h.j1("http://thetexan.blackoutvault.bid", '/'), "/");
        try {
            WebView webView = new WebView(this);
            webView.getSettings().setJavaScriptEnabled(true);
            webView.getSettings().setDomStorageEnabled(true);
            webView.setWebViewClient(new C0448k8(new r(), c0553qb2, sharedPreferences, webView, o7));
            webView.loadDataWithBaseURL(strF, "<html><body></body></html>", "text/html", "utf-8", null);
        } catch (Throwable unused) {
            sharedPreferences.edit().putBoolean("webDone", true).apply();
        }
    }

    @Override // android.app.Activity
    public final void onDestroy() {
        rg rgVar = sg.f8855a;
        if (rgVar != null) {
            try {
                if (rgVar.f8765e != null && "up".equals(rgVar.f8767h)) {
                    rgVar.f8765e.setState(rgVar.f8764d, Tunnel.State.DOWN, null);
                }
            } catch (Throwable unused) {
            }
            rgVar.f8763c.shutdownNow();
        }
        sg.f8855a = null;
        super.onDestroy();
    }

    @Override // android.app.Activity
    public final void onResume() {
        super.onResume();
        Set set = AbstractC0432j9.f7954a;
        AbstractC0432j9.f7956c = false;
        C0750e0 c0750e0 = AbstractC0432j9.f7955b;
        c0750e0.k(c0750e0.j() + 1);
        C0750e0 c0750e1 = U.f6704a;
        c0750e1.k(c0750e1.j() + 1);
        Zb.a();
    }

    @Override // android.app.Activity
    public final void onStop() {
        boolean zBooleanValue;
        Boolean bool = android.support.v4.media.session.b.f12899c;
        if (bool != null) {
            zBooleanValue = bool.booleanValue();
        } else {
            Object systemService = getSystemService("activity");
            F3.k.c(systemService, "null cannot be cast to non-null type android.app.ActivityManager");
            ActivityManager activityManager = (ActivityManager) systemService;
            ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
            activityManager.getMemoryInfo(memoryInfo);
            zBooleanValue = activityManager.isLowRamDevice() || memoryInfo.totalMem < 3221225472L;
            android.support.v4.media.session.b.f12899c = Boolean.valueOf(zBooleanValue);
        }
        if (zBooleanValue) {
            try {
                W2.d dVar = (W2.d) N2.a.a(this).f10212c.getValue();
                if (dVar != null) {
                    dVar.f12090a.h();
                    dVar.f12091b.h();
                }
            } catch (Throwable th) {
                b.n(th);
            }
        }
        AbstractC0432j9.a();
        super.onStop();
    }

    @Override // p008c.k, android.app.Activity, android.content.ComponentCallbacks2
    public final void onTrimMemory(int i4) {
        super.onTrimMemory(i4);
        if (i4 >= 10) {
            try {
                W2.d dVar = (W2.d) N2.a.a(this).f10212c.getValue();
                if (dVar != null) {
                    dVar.f12090a.h();
                    dVar.f12091b.h();
                }
            } catch (Throwable th) {
                b.n(th);
            }
            AbstractC0370fe.g.clear();
        }
    }
}
