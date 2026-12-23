package M2;

import O.C0750e0;
import android.content.Context;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class S9 {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public final T f6563a;

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public final C0553qb f6564b;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public final R9 f6565c;

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public final O1 f6566d;

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public final ArrayList f6567e;

    /* JADX INFO: renamed from: f, reason: collision with root package name */
    public final Map f6568f;
    public final C0750e0 g;

    /* JADX INFO: renamed from: h, reason: collision with root package name */
    public final E3.c f6569h;

    /* JADX INFO: renamed from: i, reason: collision with root package name */
    public final E3.a f6570i;

    /* JADX INFO: renamed from: j, reason: collision with root package name */
    public final E3.a f6571j;

    /* JADX INFO: renamed from: k, reason: collision with root package name */
    public final E3.a f6572k;

    /* JADX INFO: renamed from: l, reason: collision with root package name */
    public final E3.c f6573l;

    public S9(T t4, C0553qb c0553qb, R9 r9, O1 o4, ArrayList arrayList, Map map, C0750e0 c0750e0, E3.c cVar, E3.a aVar, E3.a aVar2, E3.a aVar3, E3.c cVar2) {
        F3.k.e(c0553qb, "store");
        F3.k.e(o4, "creds");
        F3.k.e(c0750e0, "ver");
        F3.k.e(cVar, "switchTo");
        F3.k.e(aVar, "addService");
        F3.k.e(aVar2, "signOut");
        F3.k.e(aVar3, "openSettings");
        F3.k.e(cVar2, "signOutOf");
        this.f6563a = t4;
        this.f6564b = c0553qb;
        this.f6565c = r9;
        this.f6566d = o4;
        this.f6567e = arrayList;
        this.f6568f = map;
        this.g = c0750e0;
        this.f6569h = cVar;
        this.f6570i = aVar;
        this.f6571j = aVar2;
        this.f6572k = aVar3;
        this.f6573l = cVar2;
    }

    public final long a() {
        return p033h0.L.c(this.f6563a.f6610d);
    }

    public final long b() {
        return p033h0.L.c(this.f6563a.f6611e);
    }

    public final void c(Context context, R9 r9, C0526p1 c0526p1, List list) {
        F3.k.e(context, "ctx");
        F3.k.e(r9, "sv");
        F3.k.e(c0526p1, "ch");
        F3.k.e(list, "zap");
        Map map = this.f6568f;
        String str = r9.f6494a;
        O1 o4 = (O1) map.get(str);
        if (o4 == null) {
            return;
        }
        this.f6564b.b(str, c0526p1);
        C0750e0 c0750e0 = this.g;
        c0750e0.k(c0750e0.j() + 1);
        Zb.a();
        AbstractC0432j9.a();
        P p4 = P.f6272a;
        String[] strArr = (String[]) P.o(r9, o4, c0526p1.f8466a).toArray(new String[0]);
        String[] strArr2 = (String[]) Arrays.copyOf(strArr, strArr.length);
        String strA = r9.a();
        List listK = ag.K(list, c0526p1);
        ag.E(context, c0526p1.f8467b, r9.f6495b, c0526p1.f8466a, str, strA, o4.f6196a, o4.f6197b, listK, strArr2);
    }
}
