package M2;

import A1.AbstractC0001b;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: renamed from: M2.qb, reason: case insensitive filesystem */
/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class C0553qb {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public final SharedPreferences f8612a;

    public C0553qb(Context context) {
        F3.k.e(context, "ctx");
        synchronized (S.f6513a) {
            try {
                if (S.f6514b == null) {
                    SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("bases", 0);
                    Map<String, ?> all = sharedPreferences.getAll();
                    F3.k.d(all, "getAll(...)");
                    for (Map.Entry<String, ?> entry : all.entrySet()) {
                        String key = entry.getKey();
                        Object value = entry.getValue();
                        if (value instanceof String) {
                            S.f6515c.put(key, value);
                        }
                    }
                    S.f6514b = sharedPreferences;
                }
            } catch (Throwable th) {
                throw th;
            }
        }
        this.f8612a = context.getSharedPreferences("sf", 0);
    }

    public static List K(JSONObject jSONObject) throws JSONException {
        List<String> listS = s(jSONObject);
        ArrayList arrayList = new ArrayList();
        for (String str : listS) {
            JSONObject jSONObjectOptJSONObject = jSONObject.optJSONObject(str);
            if (jSONObjectOptJSONObject == null) {
                jSONObjectOptJSONObject = null;
            } else if (!jSONObjectOptJSONObject.has("id")) {
                jSONObjectOptJSONObject.put("id", str);
            }
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        return p089t3.k.n0(arrayList, new C0355f(20));
    }

    public static /* synthetic */ JSONObject j(C0553qb c0553qb, String str) {
        return c0553qb.i(c0553qb.v("favs@" + str));
    }

    public static List s(JSONObject jSONObject) {
        Iterator<String> itKeys = jSONObject.keys();
        F3.k.d(itKeys, "keys(...)");
        return M3.l.z0(M3.l.t0(itKeys));
    }

    public final void A(String str) throws JSONException {
        JSONObject jSONObjectU = u("logins");
        jSONObjectU.remove(str);
        y(jSONObjectU, "logins");
        JSONObject jSONObjectPut = new JSONObject().put("sid", str).put("scope", "login");
        F3.k.d(jSONObjectPut, "put(...)");
        M(jSONObjectPut);
    }

    public final void B(String str, JSONObject jSONObject) throws JSONException {
        F3.k.e(jSONObject, "p");
        JSONObject jSONObjectX = x(str);
        if (F3.k.a(jSONObject.optString("type"), "movie")) {
            jSONObjectX.put(T0.b.R("hide:movie:", jSONObject.optString("id")), new JSONObject().put("type", "hide").put("ts", System.currentTimeMillis()));
        } else {
            jSONObjectX.put(T0.b.R("hide:", jSONObject.optString("seriesId")), new JSONObject().put("type", "hide").put("ts", System.currentTimeMillis()));
        }
        y(jSONObjectX, v("progress@".concat(str)));
    }

    public final void C(String str, String str2, String str3, String str4) throws JSONException {
        F3.k.e(str3, "id");
        F3.k.e(str4, "seriesId");
        JSONObject jSONObjectX = x(str);
        if (str2.equals("series")) {
            jSONObjectX.put("hide:".concat(str4), new JSONObject().put("type", "hide").put("ts", System.currentTimeMillis()));
        } else {
            jSONObjectX.put("hide:movie:".concat(str3), new JSONObject().put("type", "hide").put("ts", System.currentTimeMillis()));
        }
        y(jSONObjectX, v("progress@".concat(str)));
        JSONArray jSONArray = new JSONArray();
        for (JSONObject jSONObject : q(str)) {
            if (F3.k.a(jSONObject.optString("type"), str2)) {
                if (!F3.k.a(jSONObject.optString("id"), str2.equals("series") ? str4 : str3)) {
                }
            }
            jSONArray.put(jSONObject);
        }
        y(jSONArray, v("hist@".concat(str)));
    }

    public final void D(String str, String str2) throws JSONException {
        F3.k.e(str2, "id");
        JSONArray jSONArray = new JSONArray();
        for (C0526p1 c0526p1 : z(str)) {
            if (!F3.k.a(c0526p1.f8466a, str2)) {
                jSONArray.put(new JSONObject().put("id", c0526p1.f8466a).put("name", c0526p1.f8467b).put("icon", c0526p1.f8468c).put("cat", c0526p1.f8469d).put("ts", c0526p1.f8470e));
            }
        }
        y(jSONArray, v("recentLive@".concat(str)));
        if (m().length() == 0) {
            JSONObject jSONObjectPut = new JSONObject().put("sid", str).put("scope", "recent").put("id", str2);
            F3.k.d(jSONObjectPut, "put(...)");
            M(jSONObjectPut);
        }
    }

    public final void E(String str, O1 o4) throws JSONException {
        F3.k.e(o4, "c");
        JSONObject jSONObjectU = u("logins");
        jSONObjectU.put(str, new JSONObject().put("u", o4.f6196a).put("p", o4.f6197b).put("ts", System.currentTimeMillis()));
        y(jSONObjectU, "logins");
    }

    public final void F(String str, JSONObject jSONObject, double d5, double d6, JSONObject jSONObject2) {
        String str2;
        Object obj;
        F3.k.e(str, "sid");
        F3.k.e(jSONObject, "meta");
        if (d6 <= 0.0d || Double.isNaN(d6) || Double.isInfinite(d6)) {
            return;
        }
        String strOptString = jSONObject.optString("type");
        if (F3.k.a(strOptString, "live")) {
            return;
        }
        boolean z4 = d5 / d6 > 0.94d || (d6 > 600.0d && d6 - d5 < 150.0d);
        if (!z4 && d5 <= 20.0d) {
            str2 = "id";
            obj = "episode";
        } else if (F3.k.a(strOptString, "movie")) {
            String strOptString2 = jSONObject.optString("id");
            String strK = AbstractC0001b.k(strOptString2, "optString(...)", jSONObject, "name", "optString(...)");
            String strOptString3 = jSONObject.optString("img");
            str2 = "id";
            obj = "episode";
            a(str, "movie", strOptString2, strK, strOptString3, AbstractC0001b.k(strOptString3, "optString(...)", jSONObject, "ext", "optString(...)"));
        } else {
            str2 = "id";
            obj = "episode";
            if (F3.k.a(strOptString, obj)) {
                String strOptString4 = jSONObject.optString("seriesId");
                String strK2 = AbstractC0001b.k(strOptString4, "optString(...)", jSONObject, "seriesName", "optString(...)");
                String strOptString5 = jSONObject.optString("cover");
                if (strOptString5.length() == 0) {
                    strOptString5 = jSONObject.optString("img");
                }
                String str3 = strOptString5;
                F3.k.d(str3, "ifEmpty(...)");
                a(str, "series", strOptString4, strK2, str3, "");
            }
        }
        String strG = T0.b.G(strOptString, ":", jSONObject.optString(str2));
        JSONObject jSONObjectX = x(str);
        JSONObject jSONObject3 = new JSONObject(jSONObject.toString());
        Iterator it = p089t3.l.I("pos", "dur", "ts", "done", "next", "queue", "key").iterator();
        while (it.hasNext()) {
            jSONObject3.remove((String) it.next());
        }
        if (z4) {
            if (F3.k.a(strOptString, obj)) {
                jSONObject3.put("pos", d6).put("dur", d6).put("done", true).put("ts", System.currentTimeMillis()).put("next", jSONObject2 == null ? JSONObject.NULL : jSONObject2);
                jSONObjectX.put(strG, jSONObject3);
            } else {
                jSONObjectX.remove(strG);
            }
        } else if (d5 <= 20.0d) {
            return;
        } else {
            jSONObjectX.put(strG, jSONObject3.put("pos", d5).put("dur", d6).put("ts", System.currentTimeMillis()));
        }
        Iterator it2 = p089t3.k.X(400, p089t3.k.n0(s(jSONObjectX), new C0441k1(2, jSONObjectX))).iterator();
        while (it2.hasNext()) {
            jSONObjectX.remove((String) it2.next());
        }
        y(jSONObjectX, v("progress@".concat(str)));
    }

    public final ArrayList G() {
        JSONArray jSONArrayD = d(v("search_hist"));
        K3.d dVarH0 = p000a.a.h0(0, jSONArrayD.length());
        ArrayList arrayList = new ArrayList(p089t3.m.O(dVarH0));
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            arrayList.add(jSONArrayD.optString(((K3.c) it).a()));
        }
        ArrayList arrayList2 = new ArrayList();
        for (Object obj : arrayList) {
            String str = (String) obj;
            F3.k.b(str);
            if (str.length() > 0) {
                arrayList2.add(obj);
            }
        }
        return arrayList2;
    }

    public final void H(String str) {
        AbstractC0001b.r(this.f8612a, "cur", str);
    }

    public final void I(String str) {
        F3.k.e(str, "v");
        AbstractC0001b.r(this.f8612a, "sync_email", str);
    }

    public final void J(String str) {
        F3.k.e(str, "v");
        AbstractC0001b.r(this.f8612a, "sync_pass", str);
    }

    public final boolean L(String str, String str2, String str3, String str4, String str5, String str6) throws JSONException {
        boolean z4;
        F3.k.e(str, "sid");
        F3.k.e(str2, "type");
        F3.k.e(str3, "id");
        F3.k.e(str4, "name");
        F3.k.e(str5, "image");
        F3.k.e(str6, "ext");
        JSONObject jSONObjectJ = j(this, str);
        JSONObject jSONObject = jSONObjectJ.getJSONObject(str2);
        if (jSONObject.has(str3)) {
            jSONObject.remove(str3);
            if (m().length() == 0) {
                JSONObject jSONObjectPut = new JSONObject().put("sid", str).put("scope", "fav").put("type", str2).put("id", str3);
                F3.k.d(jSONObjectPut, "put(...)");
                M(jSONObjectPut);
            }
            z4 = false;
        } else {
            JSONObject jSONObjectPut2 = new JSONObject().put("id", str3).put("name", str4).put("ts", System.currentTimeMillis());
            if (str2.equals("live")) {
                jSONObjectPut2.put("icon", str5);
            } else {
                jSONObjectPut2.put("img", str5).put("cover", str5);
            }
            if (str6.length() > 0) {
                jSONObjectPut2.put("ext", str6);
            }
            jSONObject.put(str3, jSONObjectPut2);
            z4 = true;
        }
        y(jSONObjectJ, v("favs@".concat(str)));
        return z4;
    }

    public final void M(JSONObject jSONObject) {
        JSONArray jSONArrayD = d("sync_tombstones");
        jSONArrayD.put(jSONObject.put("ts", System.currentTimeMillis()));
        JSONArray jSONArray = new JSONArray();
        int length = jSONArrayD.length();
        for (int iMax = Math.max(0, jSONArrayD.length() - 200); iMax < length; iMax++) {
            jSONArray.put(jSONArrayD.get(iMax));
        }
        y(jSONArray, "sync_tombstones");
    }

    public final void a(String str, String str2, String str3, String str4, String str5, String str6) {
        F3.k.e(str, "sid");
        if (str3.length() == 0 || str4.length() == 0) {
            return;
        }
        ArrayList<JSONObject> arrayListQ = q(str);
        JSONObject jSONObject = (JSONObject) p089t3.k.c0(arrayListQ);
        if (jSONObject == null || !F3.k.a(jSONObject.optString("type"), str2) || !F3.k.a(jSONObject.optString("id"), str3) || System.currentTimeMillis() - jSONObject.optLong("ts") >= 60000) {
            JSONArray jSONArray = new JSONArray();
            jSONArray.put(new JSONObject().put("type", str2).put("id", str3).put("name", str4).put("img", str5).put("ext", str6).put("ts", System.currentTimeMillis()));
            for (JSONObject jSONObject2 : arrayListQ) {
                if (!F3.k.a(jSONObject2.optString("type"), str2) || !F3.k.a(jSONObject2.optString("id"), str3)) {
                    if (jSONArray.length() < 150) {
                        jSONArray.put(jSONObject2);
                    }
                }
            }
            y(jSONArray, v("hist@".concat(str)));
        }
    }

    public final void b(String str, C0526p1 c0526p1) {
        F3.k.e(c0526p1, "c");
        JSONArray jSONArray = new JSONArray();
        JSONObject jSONObject = new JSONObject();
        String str2 = c0526p1.f8466a;
        jSONArray.put(jSONObject.put("id", str2).put("name", c0526p1.f8467b).put("icon", c0526p1.f8468c).put("cat", c0526p1.f8469d).put("ts", System.currentTimeMillis()));
        for (C0526p1 c0526p2 : z(str)) {
            if (!F3.k.a(c0526p2.f8466a, str2) && jSONArray.length() < 20) {
                jSONArray.put(new JSONObject().put("id", c0526p2.f8466a).put("name", c0526p2.f8467b).put("icon", c0526p2.f8468c).put("cat", c0526p2.f8469d).put("ts", c0526p2.f8470e));
            }
        }
        y(jSONArray, v("recentLive@".concat(str)));
    }

    public final void c(JSONObject jSONObject) throws JSONException {
        JSONObject jSONObjectOptJSONObject;
        JSONObject jSONObjectOptJSONObject2;
        for (String str : s(jSONObject)) {
            if (!F3.k.a(str, "_logins") && !F3.k.a(str, "_tombstones") && (jSONObjectOptJSONObject2 = jSONObject.optJSONObject(str)) != null) {
                JSONObject jSONObjectOptJSONObject3 = jSONObjectOptJSONObject2.optJSONObject("favs");
                if (jSONObjectOptJSONObject3 != null) {
                    y(jSONObjectOptJSONObject3, "favs@" + str);
                }
                JSONObject jSONObjectOptJSONObject4 = jSONObjectOptJSONObject2.optJSONObject("progress");
                if (jSONObjectOptJSONObject4 != null) {
                    y(jSONObjectOptJSONObject4, "progress@" + str);
                }
                JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject2.optJSONArray("recentLive");
                if (jSONArrayOptJSONArray != null) {
                    y(jSONArrayOptJSONArray, "recentLive@" + str);
                }
            }
        }
        JSONObject jSONObjectOptJSONObject5 = jSONObject.optJSONObject("_logins");
        if (jSONObjectOptJSONObject5 != null) {
            JSONObject jSONObjectU = u("logins");
            for (String str2 : s(jSONObjectOptJSONObject5)) {
                JSONObject jSONObjectOptJSONObject6 = jSONObjectOptJSONObject5.optJSONObject(str2);
                if (jSONObjectOptJSONObject6 != null && ((jSONObjectOptJSONObject = jSONObjectU.optJSONObject(str2)) == null || jSONObjectOptJSONObject6.optLong("ts") >= jSONObjectOptJSONObject.optLong("ts"))) {
                    jSONObjectU.put(str2, jSONObjectOptJSONObject6);
                }
            }
            y(jSONObjectU, "logins");
        }
    }

    public final JSONArray d(String str) {
        String str2 = "[]";
        try {
            String string = this.f8612a.getString(str, "[]");
            if (string != null) {
                str2 = string;
            }
            return new JSONArray(str2);
        } catch (JSONException unused) {
            return new JSONArray();
        }
    }

    public final JSONObject e() throws JSONException {
        JSONObject jSONObject = new JSONObject();
        for (String str : t().keySet()) {
            jSONObject.put(str, new JSONObject().put("favs", i("favs@" + str)).put("progress", u("progress@" + str)).put("recentLive", d("recentLive@" + str)));
        }
        return jSONObject;
    }

    public final List f(String str) throws JSONException {
        JSONObject jSONObjectX = x(str);
        ArrayList arrayList = new ArrayList();
        HashMap map = new HashMap();
        Iterator it = s(jSONObjectX).iterator();
        while (it.hasNext()) {
            JSONObject jSONObjectOptJSONObject = jSONObjectX.optJSONObject((String) it.next());
            if (jSONObjectOptJSONObject != null) {
                String strOptString = jSONObjectOptJSONObject.optString("type");
                if (F3.k.a(strOptString, "episode")) {
                    String strOptString2 = jSONObjectOptJSONObject.optString("seriesId");
                    JSONObject jSONObject = (JSONObject) map.get(strOptString2);
                    if (jSONObject == null || jSONObject.optLong("ts") < jSONObjectOptJSONObject.optLong("ts")) {
                        map.put(strOptString2, jSONObjectOptJSONObject);
                    }
                } else if (F3.k.a(strOptString, "movie")) {
                    JSONObject jSONObjectOptJSONObject2 = jSONObjectX.optJSONObject("hide:movie:" + jSONObjectOptJSONObject.optString("id"));
                    if (!jSONObjectOptJSONObject.optBoolean("done") && (jSONObjectOptJSONObject2 == null || jSONObjectOptJSONObject2.optLong("ts") < jSONObjectOptJSONObject.optLong("ts"))) {
                        arrayList.add(jSONObjectOptJSONObject);
                    }
                }
            }
        }
        for (Object obj : map.values()) {
            F3.k.d(obj, "next(...)");
            JSONObject jSONObject2 = (JSONObject) obj;
            JSONObject jSONObjectOptJSONObject3 = jSONObjectX.optJSONObject("hide:" + jSONObject2.optString("seriesId"));
            if (jSONObjectOptJSONObject3 == null || jSONObjectOptJSONObject3.optLong("ts") < jSONObject2.optLong("ts")) {
                if (jSONObject2.optBoolean("done")) {
                    JSONObject jSONObjectOptJSONObject4 = jSONObject2.optJSONObject("next");
                    if (jSONObjectOptJSONObject4 != null) {
                        JSONObject jSONObjectPut = new JSONObject(jSONObjectOptJSONObject4.toString()).put("type", "episode").put("seriesId", jSONObject2.optString("seriesId")).put("seriesName", jSONObject2.optString("seriesName"));
                        String strOptString3 = jSONObjectOptJSONObject4.optString("cover");
                        if (strOptString3.length() == 0) {
                            strOptString3 = jSONObject2.optString("cover");
                        }
                        arrayList.add(jSONObjectPut.put("cover", strOptString3).put("upNext", true).put("ts", jSONObject2.optLong("ts")).put("pos", 0.0d).put("dur", 0.0d));
                    }
                } else {
                    arrayList.add(jSONObject2);
                }
            }
        }
        return p089t3.k.n0(arrayList, new C0355f(19));
    }

    public final ArrayList g(String str) throws JSONException {
        JSONObject jSONObject = j(this, str).getJSONObject("live");
        F3.k.d(jSONObject, "getJSONObject(...)");
        List<JSONObject> listK = K(jSONObject);
        ArrayList arrayList = new ArrayList(p089t3.m.O(listK));
        for (JSONObject jSONObject2 : listK) {
            String strOptString = jSONObject2.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject2, "name", "optString(...)");
            String strOptString2 = jSONObject2.optString("icon");
            F3.k.d(strOptString2, "optString(...)");
            arrayList.add(new C0526p1(strOptString, strK, strOptString2, null, 0L, 0, 56));
        }
        return arrayList;
    }

    public final ArrayList h(String str, String str2) throws JSONException {
        JSONObject jSONObject = j(this, str).getJSONObject(str2);
        F3.k.d(jSONObject, "getJSONObject(...)");
        List<JSONObject> listK = K(jSONObject);
        ArrayList arrayList = new ArrayList(p089t3.m.O(listK));
        for (JSONObject jSONObject2 : listK) {
            String strOptString = jSONObject2.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject2, "name", "optString(...)");
            String strOptString2 = jSONObject2.optString("img");
            if (strOptString2.length() == 0) {
                strOptString2 = jSONObject2.optString("cover");
                if (strOptString2.length() == 0) {
                    strOptString2 = jSONObject2.optString("icon");
                }
            }
            String str3 = strOptString2;
            arrayList.add(new C0549q7(strOptString, strK, str3, AbstractC0001b.k(str3, "ifEmpty(...)", jSONObject2, "ext", "optString(...)"), null, 0L, null, null, 240));
        }
        return arrayList;
    }

    public final JSONObject i(String str) throws JSONException {
        JSONObject jSONObjectU = u(str);
        for (String str2 : p089t3.l.I("live", "movie", "series")) {
            if (!jSONObjectU.has(str2)) {
                jSONObjectU.put(str2, new JSONObject());
            }
        }
        return jSONObjectU;
    }

    public final String k() {
        String string = this.f8612a.getString("infobar", "5");
        return string == null ? "5" : string;
    }

    public final long l() {
        return this.f8612a.getLong("msg_read", 0L);
    }

    public final String m() {
        String string = this.f8612a.getString("profile", "");
        return string == null ? "" : string;
    }

    public final String n() {
        String string = this.f8612a.getString("sync_email", "");
        return string == null ? "" : string;
    }

    public final String o() {
        String string = this.f8612a.getString("tf_last", "");
        return string == null ? "" : string;
    }

    public final Set p(String str, String str2) {
        F3.k.e(str, "sid");
        JSONArray jSONArrayD = d(v("hidcat@" + str + "|" + str2));
        K3.d dVarH0 = p000a.a.h0(0, jSONArrayD.length());
        ArrayList arrayList = new ArrayList(p089t3.m.O(dVarH0));
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            arrayList.add(jSONArrayD.optString(((K3.c) it).a()));
        }
        return p089t3.k.v0(arrayList);
    }

    public final ArrayList q(String str) {
        F3.k.e(str, "sid");
        JSONArray jSONArrayD = d(v("hist@".concat(str)));
        K3.d dVarH0 = p000a.a.h0(0, jSONArrayD.length());
        ArrayList arrayList = new ArrayList();
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            JSONObject jSONObjectOptJSONObject = jSONArrayD.optJSONObject(((K3.c) it).a());
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        return arrayList;
    }

    public final boolean r(String str, String str2, String str3) {
        F3.k.e(str, "sid");
        F3.k.e(str2, "type");
        F3.k.e(str3, "id");
        return j(this, str).getJSONObject(str2).has(str3);
    }

    public final LinkedHashMap t() {
        JSONObject jSONObjectU = u("logins");
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        for (String str : s(jSONObjectU)) {
            JSONObject jSONObjectOptJSONObject = jSONObjectU.optJSONObject(str);
            if (jSONObjectOptJSONObject != null) {
                String strOptString = jSONObjectOptJSONObject.optString("u");
                F3.k.d(strOptString, "optString(...)");
                if (strOptString.length() != 0) {
                    String strOptString2 = jSONObjectOptJSONObject.optString("u");
                    linkedHashMap.put(str, new O1(strOptString2, AbstractC0001b.k(strOptString2, "optString(...)", jSONObjectOptJSONObject, "p", "optString(...)")));
                }
            }
        }
        return linkedHashMap;
    }

    public final JSONObject u(String str) {
        String str2 = "{}";
        try {
            String string = this.f8612a.getString(str, "{}");
            if (string != null) {
                str2 = string;
            }
            return new JSONObject(str2);
        } catch (JSONException unused) {
            return new JSONObject();
        }
    }

    public final String v(String str) {
        String strM = m();
        return strM.length() == 0 ? str : T0.b.G(str, "~", strM);
    }

    public final ArrayList w() {
        JSONArray jSONArrayD = d("profiles");
        ArrayList arrayList = new ArrayList();
        int length = jSONArrayD.length();
        for (int i4 = 0; i4 < length; i4++) {
            JSONObject jSONObjectOptJSONObject = jSONArrayD.optJSONObject(i4);
            if (jSONObjectOptJSONObject != null) {
                String strOptString = jSONObjectOptJSONObject.optString("id");
                String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObjectOptJSONObject, "name", "optString(...)");
                String strOptString2 = jSONObjectOptJSONObject.optString("emoji");
                F3.k.d(strOptString2, "optString(...)");
                arrayList.add(new C0449k9(jSONObjectOptJSONObject.optInt("color"), strOptString, strK, strOptString2));
            }
        }
        if (arrayList.isEmpty()) {
            arrayList.add(0, new C0449k9(((Number) AbstractC0569rb.f8714a.get(0)).intValue(), "", "Me", "🙂"));
            break;
        }
        Iterator it = arrayList.iterator();
        do {
            if (!it.hasNext()) {
                arrayList.add(0, new C0449k9(((Number) AbstractC0569rb.f8714a.get(0)).intValue(), "", "Me", "🙂"));
                break;
            }
        } while (!F3.k.a(((C0449k9) it.next()).f8051a, ""));
        return arrayList;
    }

    public final JSONObject x(String str) {
        F3.k.e(str, "sid");
        return u(v("progress@".concat(str)));
    }

    public final void y(Object obj, String str) {
        this.f8612a.edit().putString(str, obj.toString()).apply();
    }

    public final ArrayList z(String str) {
        JSONArray jSONArrayD = d(v("recentLive@".concat(str)));
        K3.d dVarH0 = p000a.a.h0(0, jSONArrayD.length());
        ArrayList<JSONObject> arrayList = new ArrayList();
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            JSONObject jSONObjectOptJSONObject = jSONArrayD.optJSONObject(((K3.c) it).a());
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        ArrayList arrayList2 = new ArrayList(p089t3.m.O(arrayList));
        for (JSONObject jSONObject : arrayList) {
            String strOptString = jSONObject.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject, "name", "optString(...)");
            String strOptString2 = jSONObject.optString("icon");
            arrayList2.add(new C0526p1(strOptString, strK, strOptString2, AbstractC0001b.k(strOptString2, "optString(...)", jSONObject, "cat", "optString(...)"), jSONObject.optLong("ts"), 0, 32));
        }
        return arrayList2;
    }
}
