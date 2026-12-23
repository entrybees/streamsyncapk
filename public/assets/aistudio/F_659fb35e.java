package M2;

import java.io.IOException;
import java.net.URLEncoder;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class F extends p110y3.i implements E3.e {

    /* JADX INFO: renamed from: o, reason: collision with root package name */
    public final /* synthetic */ C0483m9 f5452o;

    /* JADX INFO: renamed from: p, reason: collision with root package name */
    public final /* synthetic */ int f5453p;

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public F(C0483m9 c0483m9, int i4, p101w3.d dVar) {
        super(2, dVar);
        this.f5452o = c0483m9;
        this.f5453p = i4;
    }

    @Override // E3.e
    public final Object h(Object obj, Object obj2) {
        return ((F) i((O3.B) obj, (p101w3.d) obj2)).k(p084s3.m.f17801a);
    }

    @Override // p110y3.a
    public final p101w3.d i(Object obj, p101w3.d dVar) {
        return new F(this.f5452o, this.f5453p, dVar);
    }

    @Override // p110y3.a
    public final Object k(Object obj) {
        int i4 = this.f5453p;
        C0483m9 c0483m9 = this.f5452o;
        p023f.b.v(obj);
        try {
            P p4 = P.f6272a;
            JSONObject jSONObject = new JSONObject(P.j(12000, Q.d("/api/rsearch/poll?c=" + URLEncoder.encode(c0483m9.f8231a, "UTF-8") + "&s=" + URLEncoder.encode(c0483m9.f8232b, "UTF-8") + "&n=" + i4)));
            return new p084s3.k(jSONObject.optString("status"), jSONObject.optString("q"), new Integer(jSONObject.optInt("n", i4)));
        } catch (IOException | JSONException unused) {
            return null;
        }
    }
}
