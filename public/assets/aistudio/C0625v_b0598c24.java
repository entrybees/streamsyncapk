package M2;

import java.io.IOException;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: renamed from: M2.v, reason: case insensitive filesystem */
/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class C0625v extends p110y3.i implements E3.e {

    /* JADX INFO: renamed from: o, reason: collision with root package name */
    public final /* synthetic */ R9 f9027o;

    /* JADX INFO: renamed from: p, reason: collision with root package name */
    public final /* synthetic */ O1 f9028p;

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public C0625v(R9 r9, O1 o4, p101w3.d dVar) {
        super(2, dVar);
        this.f9027o = r9;
        this.f9028p = o4;
    }

    @Override // E3.e
    public final Object h(Object obj, Object obj2) {
        return ((C0625v) i((O3.B) obj, (p101w3.d) obj2)).k(p084s3.m.f17801a);
    }

    @Override // p110y3.a
    public final p101w3.d i(Object obj, p101w3.d dVar) {
        return new C0625v(this.f9027o, this.f9028p, dVar);
    }

    @Override // p110y3.a
    public final Object k(Object obj) {
        JSONObject jSONObject;
        String strOptString;
        String str = "Couldn't reach the server. Check your connection and try again.";
        R9 r9 = this.f9027o;
        p023f.b.v(obj);
        try {
            boolean z4 = r9.f6496c.length() == 0;
            O1 o4 = this.f9028p;
            String str2 = r9.f6494a;
            if (z4) {
                P p4 = P.f6272a;
                jSONObject = P.d(str2, o4);
                if (jSONObject != null && (strOptString = jSONObject.optString("error")) != null) {
                    int iHashCode = strOptString.hashCode();
                    if (iHashCode != 0) {
                        if (iHashCode != 3035641) {
                            if (iHashCode == 113405357 && strOptString.equals("wrong")) {
                                return "That username or password is incorrect, or the account has expired.";
                            }
                        } else if (strOptString.equals("busy")) {
                            return "Too many tries. Wait a few minutes, then try again.";
                        }
                    } else if (strOptString.equals("")) {
                        String strOptString2 = jSONObject.optString("base");
                        F3.k.d(strOptString2, "optString(...)");
                        String strJ1 = N3.h.j1(strOptString2, '/');
                        if (!N3.o.C0(strJ1, "http", false)) {
                            return "Couldn't reach the server. Check your connection and try again.";
                        }
                        S s4 = S.f6513a;
                        S.b(str2, strJ1);
                    }
                }
                return "Couldn't reach the server. Check your connection and try again.";
            }
            P p5 = P.f6272a;
            jSONObject = new JSONObject(P.j(20000, P.t(r9, o4, null, new p084s3.f[0])));
            JSONObject jSONObjectOptJSONObject = jSONObject.optJSONObject("user_info");
            if (jSONObjectOptJSONObject != null && F3.k.a(jSONObjectOptJSONObject.optString("auth"), "1")) {
                String strOptString3 = jSONObjectOptJSONObject.optString("exp_date");
                F3.k.d(strOptString3, "optString(...)");
                Long lF0 = N3.o.F0(strOptString3);
                long jLongValue = lF0 != null ? lF0.longValue() : 0L;
                if (jLongValue > 0 && jLongValue * ((long) 1000) < System.currentTimeMillis()) {
                    return "This account has expired. Contact your provider to renew.";
                }
                String strOptString4 = jSONObjectOptJSONObject.optString("status");
                F3.k.b(strOptString4);
                if (strOptString4.length() <= 0 || strOptString4.equals("Active") || strOptString4.equals("Trial")) {
                    xg xgVar = xg.f9327a;
                    xg.d(str2, o4, true);
                    return null;
                }
                String lowerCase = strOptString4.toLowerCase(Locale.ROOT);
                F3.k.d(lowerCase, "toLowerCase(...)");
                return "This account is " + lowerCase + ". Contact your provider.";
            }
            return "That username or password is incorrect, or the account has expired.";
        } catch (IOException e5) {
            String message = e5.getMessage();
            if (message != null && N3.o.C0(message, "HTTP 4", false)) {
                str = "That username or password is incorrect, or the account has expired.";
            }
            return str;
        } catch (JSONException unused) {
            return "That username or password is incorrect, or the account has expired.";
        }
    }
}
