package M2;

import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonToken;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class P {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public static final P f6272a = new P();

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public static volatile Set f6273b = p089t3.u.f18249k;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public static final ConcurrentHashMap f6274c = new ConcurrentHashMap();

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public static final ConcurrentHashMap f6275d = new ConcurrentHashMap();

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public static final ConcurrentHashMap f6276e = new ConcurrentHashMap();

    /* JADX INFO: renamed from: f, reason: collision with root package name */
    public static final Set f6277f = p089t3.A.A("stream_id", "name", "stream_icon", "category_id", "tv_archive", "tv_archive_duration");
    public static final ConcurrentHashMap g = new ConcurrentHashMap();

    public static final String a(String str) {
        return N3.o.C0(str, "/", false) ? Q.d(str) : str;
    }

    public static final List b(String str, E3.a aVar) {
        ConcurrentHashMap concurrentHashMap = f6274c;
        p084s3.f fVar = (p084s3.f) concurrentHashMap.get(str);
        if (fVar == null || System.currentTimeMillis() - ((Number) fVar.f17790k).longValue() >= 600000) {
            List list = (List) aVar.b();
            concurrentHashMap.put(str, new p084s3.f(Long.valueOf(System.currentTimeMillis()), list));
            return list;
        }
        Object obj = fVar.f17791l;
        F3.k.c(obj, "null cannot be cast to non-null type kotlin.collections.List<T of bv.vault.app.Api.cachedList>");
        return (List) obj;
    }

    public static final List c(Object obj) {
        if (!(obj instanceof JSONArray)) {
            if (!(obj instanceof JSONObject)) {
                return p089t3.s.f18247k;
            }
            Iterator<String> itKeys = ((JSONObject) obj).keys();
            F3.k.d(itKeys, "keys(...)");
            return M3.l.z0(M3.l.y0(M3.l.t0(itKeys), new C0270a(0, obj)));
        }
        JSONArray jSONArray = (JSONArray) obj;
        K3.d dVarH0 = p000a.a.h0(0, jSONArray.length());
        ArrayList arrayList = new ArrayList();
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            JSONObject jSONObjectOptJSONObject = jSONArray.optJSONObject(((K3.c) it).a());
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        return arrayList;
    }

    public static final JSONObject d(String str, O1 o4) {
        try {
            String strD = Q.d("/api/svc/login");
            String string = new JSONObject().put("svc", str).put("u", o4.f6196a).put("p", o4.f6197b).toString();
            F3.k.d(string, "toString(...)");
            return new JSONObject(s(strD, 20000, string));
        } catch (Exception unused) {
            return null;
        }
    }

    public static final Map e(JSONObject jSONObject) {
        if (jSONObject == null) {
            return p089t3.t.f18248k;
        }
        HashMap map = new HashMap();
        Iterator<String> itKeys = jSONObject.keys();
        F3.k.d(itKeys, "keys(...)");
        while (itKeys.hasNext()) {
            String next = itKeys.next();
            JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray(next);
            if (jSONArrayOptJSONArray != null) {
                K3.d dVarH0 = p000a.a.h0(0, jSONArrayOptJSONArray.length());
                ArrayList arrayList = new ArrayList(p089t3.m.O(dVarH0));
                Iterator it = dVarH0.iterator();
                while (((K3.c) it).f4047m) {
                    arrayList.add(jSONArrayOptJSONArray.optString(((K3.c) it).a()));
                }
                map.put(next, p089t3.k.v0(arrayList));
            }
        }
        return map;
    }

    public static Object g(R9 r9, O1 o4, String str, int i4, String str2, p110y3.c cVar) {
        return O3.D.C(O3.L.f10690b, new C0439k(r9, o4, str, i4, str2, null), cVar);
    }

    public static /* synthetic */ Object h(P p4, R9 r9, O1 o4, String str, int i4, String str2, p110y3.c cVar, int i5) {
        int i6 = (i5 & 8) != 0 ? 3 : i4;
        if ((i5 & 16) != 0) {
            str2 = "";
        }
        p4.getClass();
        return g(r9, o4, str, i6, str2, cVar);
    }

    public static String i(R9 r9, O1 o4, String str, String str2) {
        F3.k.e(r9, "s");
        F3.k.e(o4, "c");
        F3.k.e(str, "id");
        F3.k.e(str2, "ext");
        String strA = r9.a();
        String strEncode = URLEncoder.encode(o4.f6196a, "UTF-8");
        String strEncode2 = URLEncoder.encode(o4.f6197b, "UTF-8");
        if (N3.h.P0(str2)) {
            str2 = "mp4";
        }
        return strA + "/series/" + strEncode + "/" + strEncode2 + "/" + str + "." + ((Object) str2);
    }

    public static String j(int i4, String str) throws IOException {
        p084s3.f fVarE;
        xg xgVar = xg.f9327a;
        if (xg.b(str)) {
            try {
                fVarE = xg.e(i4, "GET", str, null);
            } catch (Exception unused) {
                fVarE = null;
            }
            if (fVarE != null) {
                Object obj = fVarE.f17790k;
                int iIntValue = ((Number) obj).intValue();
                if (200 <= iIntValue && iIntValue < 300) {
                    return (String) fVarE.f17791l;
                }
                throw new IOException("HTTP " + obj);
            }
        }
        for (int i5 = 0; i5 < 6; i5++) {
            URLConnection uRLConnectionOpenConnection = new URL(str).openConnection();
            F3.k.c(uRLConnectionOpenConnection, "null cannot be cast to non-null type java.net.HttpURLConnection");
            HttpURLConnection httpURLConnection = (HttpURLConnection) uRLConnectionOpenConnection;
            try {
                httpURLConnection.setConnectTimeout(i4);
                httpURLConnection.setReadTimeout(i4);
                httpURLConnection.setInstanceFollowRedirects(false);
                httpURLConnection.setRequestProperty("User-Agent", "BlackoutVault-App/2.37 (Android)");
                int responseCode = httpURLConnection.getResponseCode();
                if (300 > responseCode || responseCode >= 400) {
                    if (200 > responseCode || responseCode >= 300) {
                        throw new IOException("HTTP " + responseCode);
                    }
                    InputStream inputStream = httpURLConnection.getInputStream();
                    F3.k.d(inputStream, "getInputStream(...)");
                    BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream, N3.a.f10216a), 8192);
                    try {
                        String strP = p073q0.c.P(bufferedReader);
                        f4.d.x(bufferedReader, null);
                        httpURLConnection.disconnect();
                        return strP;
                    } catch (Throwable th) {
                        try {
                            throw th;
                        } catch (Throwable th2) {
                            f4.d.x(bufferedReader, th);
                            throw th2;
                        }
                    }
                }
                String headerField = httpURLConnection.getHeaderField("Location");
                if (headerField == null) {
                    throw new IOException("Bad redirect");
                }
                str = new URL(new URL(str), headerField).toString();
                httpURLConnection.disconnect();
            } catch (Throwable th3) {
                httpURLConnection.disconnect();
                throw th3;
            }
        }
        throw new IOException("Too many redirects");
    }

    public static Object m(R9 r9, O1 o4, p110y3.c cVar) {
        return O3.D.C(O3.L.f10690b, new C0608u(r9, false, o4, null), cVar);
    }

    public static String n(R9 r9, O1 o4, String str, String str2) throws UnsupportedEncodingException {
        F3.k.e(r9, "s");
        F3.k.e(o4, "c");
        F3.k.e(str, "id");
        return r9.a() + "/live/" + URLEncoder.encode(o4.f6196a, "UTF-8") + "/" + URLEncoder.encode(o4.f6197b, "UTF-8") + "/" + str + "." + str2;
    }

    public static List o(R9 r9, O1 o4, String str) {
        F3.k.e(r9, "s");
        F3.k.e(o4, "c");
        F3.k.e(str, "id");
        return p089t3.l.I(n(r9, o4, str, "ts"), n(r9, o4, str, "m3u8"));
    }

    public static String q(R9 r9, O1 o4, String str, String str2) {
        F3.k.e(r9, "s");
        F3.k.e(o4, "c");
        F3.k.e(str, "id");
        F3.k.e(str2, "ext");
        String strA = r9.a();
        String strEncode = URLEncoder.encode(o4.f6196a, "UTF-8");
        String strEncode2 = URLEncoder.encode(o4.f6197b, "UTF-8");
        if (N3.h.P0(str2)) {
            str2 = "mp4";
        }
        return strA + "/movie/" + strEncode + "/" + strEncode2 + "/" + str + "." + ((Object) str2);
    }

    public static String s(String str, int i4, String str2) throws IOException {
        p084s3.f fVarE;
        String strP;
        xg xgVar = xg.f9327a;
        String strOptString = "";
        if (xg.b(str)) {
            try {
                fVarE = xg.e(i4, "POST", str, str2);
            } catch (Exception unused) {
                fVarE = null;
            }
            if (fVarE != null) {
                Object obj = fVarE.f17790k;
                int iIntValue = ((Number) obj).intValue();
                Object obj2 = fVarE.f17791l;
                if (200 <= iIntValue && iIntValue < 300) {
                    return (String) obj2;
                }
                try {
                    strOptString = new JSONObject((String) obj2).optString("error");
                } catch (JSONException unused2) {
                }
                if (strOptString.length() == 0) {
                    strOptString = "HTTP " + obj;
                }
                throw new IOException(strOptString);
            }
        }
        URLConnection uRLConnectionOpenConnection = new URL(str).openConnection();
        F3.k.c(uRLConnectionOpenConnection, "null cannot be cast to non-null type java.net.HttpURLConnection");
        HttpURLConnection httpURLConnection = (HttpURLConnection) uRLConnectionOpenConnection;
        try {
            httpURLConnection.setRequestMethod("POST");
            httpURLConnection.setDoOutput(true);
            httpURLConnection.setConnectTimeout(i4);
            httpURLConnection.setReadTimeout(i4);
            httpURLConnection.setRequestProperty("User-Agent", "BlackoutVault-App/2.37 (Android)");
            httpURLConnection.setRequestProperty("Content-Type", "application/json");
            OutputStream outputStream = httpURLConnection.getOutputStream();
            try {
                Charset charset = N3.a.f10216a;
                byte[] bytes = str2.getBytes(charset);
                F3.k.d(bytes, "getBytes(...)");
                outputStream.write(bytes);
                f4.d.x(outputStream, null);
                int responseCode = httpURLConnection.getResponseCode();
                InputStream errorStream = (200 > responseCode || responseCode >= 300) ? httpURLConnection.getErrorStream() : httpURLConnection.getInputStream();
                if (errorStream != null) {
                    BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(errorStream, charset), 8192);
                    try {
                        strP = p073q0.c.P(bufferedReader);
                        f4.d.x(bufferedReader, null);
                    } catch (Throwable th) {
                        try {
                            throw th;
                        } catch (Throwable th2) {
                            f4.d.x(bufferedReader, th);
                            throw th2;
                        }
                    }
                } else {
                    strP = "";
                }
                if (200 <= responseCode && responseCode < 300) {
                    httpURLConnection.disconnect();
                    return strP;
                }
                try {
                    strOptString = new JSONObject(strP).optString("error");
                } catch (JSONException unused3) {
                }
                if (strOptString.length() == 0) {
                    strOptString = "HTTP " + responseCode;
                }
                throw new IOException(strOptString);
            } catch (Throwable th3) {
                try {
                    throw th3;
                } catch (Throwable th4) {
                    f4.d.x(outputStream, th3);
                    throw th4;
                }
            }
        } catch (Throwable th5) {
            httpURLConnection.disconnect();
            throw th5;
        }
    }

    public static String t(R9 r9, O1 o4, String str, p084s3.f... fVarArr) throws UnsupportedEncodingException {
        StringBuilder sb = new StringBuilder(r9.a() + "/player_api.php?username=" + URLEncoder.encode(o4.f6196a, "UTF-8") + "&password=" + URLEncoder.encode(o4.f6197b, "UTF-8"));
        if (str != null) {
            sb.append("&action=");
            sb.append(str);
        }
        for (p084s3.f fVar : fVarArr) {
            String str2 = (String) fVar.f17790k;
            String str3 = (String) fVar.f17791l;
            sb.append("&");
            sb.append(str2);
            sb.append("=");
            sb.append(URLEncoder.encode(str3, "UTF-8"));
        }
        String string = sb.toString();
        F3.k.d(string, "toString(...)");
        return string;
    }

    public static ArrayList u(String str, int i4, Set set, E3.c cVar) throws IOException {
        for (int i5 = 0; i5 < 6; i5++) {
            URLConnection uRLConnectionOpenConnection = new URL(str).openConnection();
            F3.k.c(uRLConnectionOpenConnection, "null cannot be cast to non-null type java.net.HttpURLConnection");
            HttpURLConnection httpURLConnection = (HttpURLConnection) uRLConnectionOpenConnection;
            try {
                httpURLConnection.setConnectTimeout(i4);
                httpURLConnection.setReadTimeout(i4);
                httpURLConnection.setInstanceFollowRedirects(false);
                httpURLConnection.setRequestProperty("User-Agent", "BlackoutVault-App/2.37 (Android)");
                int responseCode = httpURLConnection.getResponseCode();
                if (300 > responseCode || responseCode >= 400) {
                    if (200 > responseCode || responseCode >= 300) {
                        throw new IOException("HTTP " + responseCode);
                    }
                    ArrayList arrayList = new ArrayList();
                    JsonReader jsonReader = new JsonReader(new BufferedReader(new InputStreamReader(httpURLConnection.getInputStream(), N3.a.f10216a), 65536));
                    try {
                        JsonToken jsonTokenPeek = jsonReader.peek();
                        int i6 = jsonTokenPeek == null ? -1 : AbstractC0304c.f7305a[jsonTokenPeek.ordinal()];
                        if (i6 == 2) {
                            jsonReader.beginArray();
                            while (jsonReader.hasNext()) {
                                if (jsonReader.peek() == JsonToken.BEGIN_OBJECT) {
                                    v(set, jsonReader, cVar, arrayList);
                                } else {
                                    jsonReader.skipValue();
                                }
                            }
                            jsonReader.endArray();
                        } else if (i6 != 3) {
                            jsonReader.skipValue();
                        } else {
                            jsonReader.beginObject();
                            while (jsonReader.hasNext()) {
                                jsonReader.nextName();
                                if (jsonReader.peek() == JsonToken.BEGIN_OBJECT) {
                                    v(set, jsonReader, cVar, arrayList);
                                } else {
                                    jsonReader.skipValue();
                                }
                            }
                            jsonReader.endObject();
                        }
                        f4.d.x(jsonReader, null);
                        arrayList.trimToSize();
                        httpURLConnection.disconnect();
                        return arrayList;
                    } catch (Throwable th) {
                        try {
                            throw th;
                        } catch (Throwable th2) {
                            f4.d.x(jsonReader, th);
                            throw th2;
                        }
                    }
                }
                String headerField = httpURLConnection.getHeaderField("Location");
                if (headerField == null) {
                    throw new IOException("Bad redirect");
                }
                str = new URL(new URL(str), headerField).toString();
                httpURLConnection.disconnect();
            } catch (Throwable th3) {
                httpURLConnection.disconnect();
                throw th3;
            }
        }
        throw new IOException("Too many redirects");
    }

    public static final void v(Set set, JsonReader jsonReader, E3.c cVar, ArrayList arrayList) throws IOException {
        HashMap map = new HashMap(set.size() * 2);
        jsonReader.beginObject();
        while (jsonReader.hasNext()) {
            String strNextName = jsonReader.nextName();
            if (set.contains(strNextName)) {
                JsonToken jsonTokenPeek = jsonReader.peek();
                int i4 = jsonTokenPeek == null ? -1 : AbstractC0304c.f7305a[jsonTokenPeek.ordinal()];
                String strNextString = "";
                if (i4 == 1) {
                    jsonReader.nextNull();
                } else if (i4 == 2 || i4 == 3) {
                    jsonReader.skipValue();
                } else if (i4 != 4) {
                    strNextString = jsonReader.nextString();
                    F3.k.d(strNextString, "nextString(...)");
                } else {
                    strNextString = jsonReader.nextBoolean() ? "1" : "0";
                }
                map.put(strNextName, strNextString);
            } else {
                jsonReader.skipValue();
            }
        }
        jsonReader.endObject();
        Object objA = cVar.a(map);
        if (objA != null) {
            arrayList.add(objA);
        }
    }

    /* JADX WARN: Code duplicated, block: B:38:0x00f1  */
    /* JADX WARN: Code duplicated, block: B:7:0x001d  */
    /* JADX WARN: Type inference failed for: r0v17, types: [java.lang.Object, java.util.Map] */
    /* JADX WARN: Type inference failed for: r9v2, types: [java.lang.Object, java.util.Map] */
    public final Serializable f(O1 o4, EnumC0599t7 enumC0599t7, R9 r9, p101w3.d dVar) {
        C0389h c0389h;
        P p4;
        O1 o5;
        EnumC0599t7 enumC0599t8;
        boolean z4;
        R9 r10 = r9;
        if (dVar instanceof C0389h) {
            c0389h = (C0389h) dVar;
            int i4 = c0389h.f7750t;
            if ((i4 & Integer.MIN_VALUE) != 0) {
                c0389h.f7750t = i4 - Integer.MIN_VALUE;
            } else {
                c0389h = new C0389h(this, dVar);
            }
        } else {
            c0389h = new C0389h(this, dVar);
        }
        Object objC = c0389h.f7748r;
        p105x3.a aVar = p105x3.a.f19195k;
        int i5 = c0389h.f7750t;
        if (i5 == 0) {
            p023f.b.v(objC);
            c0389h.f7744n = this;
            c0389h.f7745o = r10;
            c0389h.f7746p = o4;
            c0389h.f7747q = enumC0599t7;
            c0389h.f7750t = 1;
            objC = O3.D.C(O3.L.f10690b, new C0422j(o4, enumC0599t7, r10, null), c0389h);
            if (objC == aVar) {
                return aVar;
            }
            p4 = this;
            o5 = o4;
            enumC0599t8 = enumC0599t7;
        } else {
            if (i5 != 1) {
                throw new IllegalStateException("call to 'resume' before 'invoke' with coroutine");
            }
            enumC0599t8 = c0389h.f7747q;
            O1 o6 = c0389h.f7746p;
            r10 = c0389h.f7745o;
            p4 = c0389h.f7744n;
            p023f.b.v(objC);
            o5 = o6;
        }
        List list = (List) objC;
        C0651w8 c0651w8 = C0651w8.f9189a;
        String str = r10.f6494a;
        F3.k.e(enumC0599t8, "kind");
        F3.k.e(list, "raw");
        ConcurrentHashMap concurrentHashMap = C0651w8.f9197j;
        String strG = T0.b.G(str, "|", C0651w8.d(enumC0599t8));
        ArrayList arrayList = new ArrayList();
        for (Object obj : list) {
            C0542q0 c0542q0 = (C0542q0) obj;
            C0651w8 c0651w9 = C0651w8.f9189a;
            String strG2 = T0.b.G(str, "|", C0651w8.d(enumC0599t8));
            Set set = (Set) C0651w8.f9195h.get(strG2);
            if (set != null) {
                boolean zContains = set.contains(c0542q0.f8558a);
                z4 = true;
                if (zContains) {
                    arrayList.add(obj);
                }
            } else {
                z4 = true;
            }
            Set set2 = (Set) C0651w8.f9196i.get(strG2);
            if (set2 == null || set2.contains(c0542q0.f8558a) != z4) {
                String lowerCase = c0542q0.f8559b.toLowerCase(Locale.ROOT);
                F3.k.d(lowerCase, "toLowerCase(...)");
                if (!N3.h.G0(lowerCase, "adult swim", false) && (N3.h.G0(lowerCase, "xxx", false) || C0651w8.f9198k.f10228k.matcher(lowerCase).find())) {
                    arrayList.add(obj);
                }
            }
        }
        ArrayList arrayList2 = new ArrayList(p089t3.m.O(arrayList));
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            arrayList2.add(((C0542q0) it.next()).f8558a);
        }
        concurrentHashMap.put(strG, p089t3.k.v0(arrayList2));
        p4.getClass();
        C0651w8 c0651w10 = C0651w8.f9189a;
        C0553qb c0553qb = C0651w8.f9190b;
        if (c0553qb != null) {
            String strG3 = T0.b.G(r10.f6494a, "_", C0651w8.d(enumC0599t8));
            long jCurrentTimeMillis = System.currentTimeMillis();
            F3.k.e(strG3, "key");
            String strConcat = "folders_rep_".concat(strG3);
            SharedPreferences sharedPreferences = c0553qb.f8612a;
            if (jCurrentTimeMillis - sharedPreferences.getLong(strConcat, 0L) >= 86400000 && !list.isEmpty()) {
                sharedPreferences.edit().putLong("folders_rep_".concat(strG3), System.currentTimeMillis()).apply();
                O3.D.t(O3.D.a(O3.L.f10690b), null, null, new D(list, r10, enumC0599t8, o5, null), 3);
            }
        }
        String str2 = r10.f6494a;
        C0553qb c0553qb2 = C0651w8.f9190b;
        Set setP = c0553qb2 != null ? c0553qb2.p(str2, C0651w8.d(enumC0599t8)) : p089t3.u.f18249k;
        ArrayList<C0542q0> arrayList3 = new ArrayList();
        for (Object obj2 : list) {
            if (!setP.contains(((C0542q0) obj2).f8558a)) {
                arrayList3.add(obj2);
            }
        }
        ArrayList arrayList4 = new ArrayList(p089t3.m.O(arrayList3));
        for (C0542q0 c0542q1 : arrayList3) {
            C0651w8 c0651w11 = C0651w8.f9189a;
            if (C0651w8.e(r10.f6494a, enumC0599t8, c0542q1.f8558a)) {
                String strConcat2 = "🔒 ".concat(c0542q1.f8559b);
                String str3 = c0542q1.f8558a;
                F3.k.e(strConcat2, "name");
                c0542q1 = new C0542q0(str3, strConcat2);
            }
            arrayList4.add(c0542q1);
        }
        if (enumC0599t8 == EnumC0599t7.LIVE) {
            return arrayList4;
        }
        return p089t3.k.j0(p089t3.k.k0(((Boolean) ng.f8367a.getValue()).booleanValue() ? p025f1.d.u(new C0542q0("__all", enumC0599t8 == EnumC0599t7.MOVIE ? "All movies" : "All series")) : p089t3.s.f18247k, new C0542q0("__recent", "Recently added")), arrayList4);
    }

    /* JADX WARN: Code duplicated, block: B:27:0x0090  */
    /* JADX WARN: Code duplicated, block: B:40:0x00cc  */
    /* JADX WARN: Code duplicated, block: B:49:0x0115  */
    /* JADX WARN: Code duplicated, block: B:54:0x0124 A[SYNTHETIC] */
    /* JADX WARN: Code duplicated, block: B:56:0x010f A[SYNTHETIC] */
    /* JADX WARN: Code duplicated, block: B:59:0x009f A[SYNTHETIC] */
    /* JADX WARN: Code duplicated, block: B:61:0x008a A[SYNTHETIC] */
    /* JADX WARN: Code duplicated, block: B:8:0x001c  */
    public final Serializable k(R9 r9, O1 o4, EnumC0599t7 enumC0599t7, String str, String str2, p110y3.c cVar) throws IOException {
        C0541q c0541q;
        O1 o5;
        P p4;
        HashSet hashSet;
        ArrayList arrayList;
        HashSet hashSet2;
        ArrayList arrayList2;
        R9 r10 = r9;
        EnumC0599t7 enumC0599t8 = enumC0599t7;
        String str3 = str;
        if (cVar instanceof C0541q) {
            c0541q = (C0541q) cVar;
            int i4 = c0541q.u;
            if ((i4 & Integer.MIN_VALUE) != 0) {
                c0541q.u = i4 - Integer.MIN_VALUE;
            } else {
                c0541q = new C0541q(this, cVar);
            }
        } else {
            c0541q = new C0541q(this, cVar);
        }
        C0541q c0541q2 = c0541q;
        Object objA = c0541q2.f8556s;
        p105x3.a aVar = p105x3.a.f19195k;
        int i5 = c0541q2.u;
        if (i5 != 0) {
            if (i5 == 1) {
                p023f.b.v(objA);
                hashSet = new HashSet();
                arrayList = new ArrayList();
                for (Object obj : (Iterable) objA) {
                    if (hashSet.add(((C0549q7) obj).f8591a)) {
                        arrayList.add(obj);
                    }
                }
                return arrayList;
            }
            if (i5 == 2) {
                String str4 = c0541q2.f8555r;
                EnumC0599t7 enumC0599t9 = c0541q2.f8554q;
                o5 = c0541q2.f8553p;
                R9 r11 = c0541q2.f8552o;
                p4 = c0541q2.f8551n;
                p023f.b.v(objA);
                str3 = str4;
                enumC0599t8 = enumC0599t9;
                r10 = r11;
                if (!((Boolean) objA).booleanValue()) {
                    throw new IOException("This folder is locked. Enter the adult PIN to open it.");
                }
            } else {
                if (i5 != 3) {
                    throw new IllegalStateException("call to 'resume' before 'invoke' with coroutine");
                }
                p023f.b.v(objA);
            }
            hashSet2 = new HashSet();
            arrayList2 = new ArrayList();
            for (Object obj2 : (Iterable) objA) {
                if (hashSet2.add(((C0549q7) obj2).f8591a)) {
                    arrayList2.add(obj2);
                }
            }
            return arrayList2;
        }
        p023f.b.v(objA);
        if (Q.c(str)) {
            c0541q2.u = 1;
            objA = O3.D.C(O3.L.f10690b, new L(enumC0599t7, r9, o4, str, str2, null), c0541q2);
            if (objA == aVar) {
                return aVar;
            }
            hashSet = new HashSet();
            arrayList = new ArrayList();
            while (r1.hasNext()) {
                if (hashSet.add(((C0549q7) obj).f8591a)) {
                    arrayList.add(obj);
                }
            }
            return arrayList;
        }
        C0651w8 c0651w8 = C0651w8.f9189a;
        if (C0651w8.e(r10.f6494a, enumC0599t8, str3)) {
            c0541q2.f8551n = this;
            c0541q2.f8552o = r10;
            o5 = o4;
            c0541q2.f8553p = o5;
            c0541q2.f8554q = enumC0599t8;
            c0541q2.f8555r = str3;
            c0541q2.u = 2;
            objA = c0651w8.a(c0541q2);
            if (objA == aVar) {
                return aVar;
            }
            p4 = this;
            if (!((Boolean) objA).booleanValue()) {
                throw new IOException("This folder is locked. Enter the adult PIN to open it.");
            }
        } else {
            o5 = o4;
            p4 = this;
        }
        c0541q2.f8551n = null;
        c0541q2.f8552o = null;
        c0541q2.f8553p = null;
        c0541q2.f8554q = null;
        c0541q2.f8555r = null;
        c0541q2.u = 3;
        p4.getClass();
        objA = O3.D.C(O3.L.f10690b, new C0591t(enumC0599t8, r10, str3, o5, null), c0541q2);
        if (objA == aVar) {
            return aVar;
        }
        hashSet2 = new HashSet();
        arrayList2 = new ArrayList();
        while (r1.hasNext()) {
            if (hashSet2.add(((C0549q7) obj2).f8591a)) {
                arrayList2.add(obj2);
            }
        }
        return arrayList2;
    }

    /* JADX WARN: Code duplicated, block: B:17:0x004c  */
    /* JADX WARN: Code duplicated, block: B:19:0x006e A[RETURN] */
    /* JADX WARN: Code duplicated, block: B:20:0x006f  */
    /* JADX WARN: Code duplicated, block: B:25:0x007d  */
    /* JADX WARN: Code duplicated, block: B:26:0x007f  */
    /* JADX WARN: Code duplicated, block: B:30:0x008b  */
    /* JADX WARN: Code duplicated, block: B:7:0x0013  */
    /* JADX WARN: Unsupported multi-entry loop pattern (BACK_EDGE: B:20:0x006f -> B:21:0x0073). Please report as a decompilation issue!!! */
    /*  JADX ERROR: JadxOverflowException in pass: RegionMakerVisitor
        jadx.core.utils.exceptions.JadxOverflowException: Regions stack size limit reached
        	at jadx.core.utils.ErrorsCounter.addError(ErrorsCounter.java:59)
        	at jadx.core.utils.ErrorsCounter.error(ErrorsCounter.java:31)
        	at jadx.core.dex.attributes.nodes.NotificationAttrNode.addError(NotificationAttrNode.java:19)
        */
    public final java.io.Serializable p(java.util.List r10, M2.O1 r11, p110y3.c r12) {
        /*
            r9 = this;
            boolean r0 = r12 instanceof M2.C0642w
            if (r0 == 0) goto L13
            r0 = r12
            M2.w r0 = (M2.C0642w) r0
            int r1 = r0.u
            r2 = -2147483648(0xffffffff80000000, float:-0.0)
            r3 = r1 & r2
            if (r3 == 0) goto L13
            int r1 = r1 - r2
            r0.u = r1
            goto L18
        L13:
            M2.w r0 = new M2.w
            r0.<init>(r9, r12)
        L18:
            java.lang.Object r12 = r0.f9139s
            x3.a r1 = p105x3.a.f19195k
            int r2 = r0.u
            r3 = 1
            r4 = 0
            if (r2 == 0) goto L3a
            if (r2 != r3) goto L32
            M2.R9 r10 = r0.f9138r
            java.util.Iterator r11 = r0.f9137q
            java.lang.String r2 = r0.f9136p
            M2.O1 r5 = r0.f9135o
            M2.P r6 = r0.f9134n
            p023f.b.v(r12)
            goto L73
        L32:
            java.lang.IllegalStateException r10 = new java.lang.IllegalStateException
            java.lang.String r11 = "call to 'resume' before 'invoke' with coroutine"
            r10.<init>(r11)
            throw r10
        L3a:
            p023f.b.v(r12)
            java.util.Iterator r10 = r10.iterator()
            r6 = r9
            r2 = r4
            r8 = r11
            r11 = r10
            r10 = r8
        L46:
            boolean r12 = r11.hasNext()
            if (r12 == 0) goto L8d
            java.lang.Object r12 = r11.next()
            M2.R9 r12 = (M2.R9) r12
            r0.f9134n = r6
            r0.f9135o = r10
            r0.f9136p = r2
            r0.f9137q = r11
            r0.f9138r = r12
            r0.u = r3
            r6.getClass()
            V3.d r5 = O3.L.f10690b
            M2.v r7 = new M2.v
            r7.<init>(r12, r10, r4)
            java.lang.Object r5 = O3.D.C(r5, r7, r0)
            if (r5 != r1) goto L6f
            return r1
        L6f:
            r8 = r5
            r5 = r10
            r10 = r12
            r12 = r8
        L73:
            java.lang.String r12 = (java.lang.String) r12
            if (r12 != 0) goto L7d
            s3.f r11 = new s3.f
            r11.<init>(r10, r4)
            return r11
        L7d:
            if (r2 == 0) goto L8b
            r10 = 0
            java.lang.String r7 = "That username"
            boolean r10 = N3.o.C0(r2, r7, r10)
            if (r10 == 0) goto L89
            goto L8b
        L89:
            r10 = r5
            goto L46
        L8b:
            r2 = r12
            goto L89
        L8d:
            s3.f r10 = new s3.f
            r10.<init>(r4, r2)
            return r10
        */
        throw new UnsupportedOperationException("Method not decompiled: M2.P.p(java.util.List, M2.O1, y3.c):java.io.Serializable");
    }

    /* JADX WARN: Code duplicated, block: B:8:0x0014  */
    public final Object r(R9 r9, O1 o4, String str, p110y3.c cVar) {
        C0693z c0693z;
        if (cVar instanceof C0693z) {
            c0693z = (C0693z) cVar;
            int i4 = c0693z.f9434p;
            if ((i4 & Integer.MIN_VALUE) != 0) {
                c0693z.f9434p = i4 - Integer.MIN_VALUE;
            } else {
                c0693z = new C0693z(this, cVar);
            }
        } else {
            c0693z = new C0693z(this, cVar);
        }
        C0693z c0693z2 = c0693z;
        Object objH = c0693z2.f9432n;
        p105x3.a aVar = p105x3.a.f19195k;
        int i5 = c0693z2.f9434p;
        if (i5 == 0) {
            p023f.b.v(objH);
            c0693z2.f9434p = 1;
            objH = h(this, r9, o4, str, 0, null, c0693z2, 24);
            if (objH == aVar) {
                return aVar;
            }
        } else {
            if (i5 != 1) {
                throw new IllegalStateException("call to 'resume' before 'invoke' with coroutine");
            }
            p023f.b.v(objH);
        }
        C0273a2 c0273a2 = (C0273a2) p089t3.k.c0((List) objH);
        return c0273a2 != null ? c0273a2.f7179a : "";
    }

    /* JADX WARN: Code duplicated, block: B:7:0x0016  */
    public final Object w(pg pgVar, String str, String str2, String str3, String str4, p110y3.c cVar) {
        M m3;
        if (cVar instanceof M) {
            m3 = (M) cVar;
            int i4 = m3.f6057p;
            if ((i4 & Integer.MIN_VALUE) != 0) {
                m3.f6057p = i4 - Integer.MIN_VALUE;
            } else {
                m3 = new M(this, cVar);
            }
        } else {
            m3 = new M(this, cVar);
        }
        Object objC = m3.f6055n;
        p105x3.a aVar = p105x3.a.f19195k;
        int i5 = m3.f6057p;
        if (i5 == 0) {
            p023f.b.v(objC);
            V3.d dVar = O3.L.f10690b;
            N n4 = new N(str2, str3, str4, pgVar, str, null);
            m3.f6057p = 1;
            objC = O3.D.C(dVar, n4, m3);
            if (objC == aVar) {
                return aVar;
            }
        } else {
            if (i5 != 1) {
                throw new IllegalStateException("call to 'resume' before 'invoke' with coroutine");
            }
            p023f.b.v(objC);
        }
        F3.k.d(objC, "withContext(...)");
        return objC;
    }
}
