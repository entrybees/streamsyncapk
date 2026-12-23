package M2;

import A1.AbstractC0001b;
import O.C0747d;
import O.C0750e0;
import O.C0756h0;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: renamed from: M2.g8, reason: case insensitive filesystem */
/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public abstract class AbstractC0381g8 {

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public static boolean f7685c;

    /* JADX INFO: renamed from: d, reason: collision with root package name */
    public static SharedPreferences f7686d;

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public static final C0750e0 f7683a = C0747d.M(0);

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public static final C0756h0 f7684b = C0747d.N(null, O.U.f10361p);

    /* JADX INFO: renamed from: e, reason: collision with root package name */
    public static final Object f7687e = p089t3.x.y(new p084s3.f("Soccer", 125), new p084s3.f("Basketball", 150), new p084s3.f("American Football", 210), new p084s3.f("Ice Hockey", 160), new p084s3.f("Rugby", 110), new p084s3.f("Fighting", 240), new p084s3.f("Motorsport", 150), new p084s3.f("Baseball", 200));

    /* JADX WARN: Type inference failed for: r1v2, types: [java.lang.Object, java.util.Map] */
    public static void a(J6 j6, List list) throws JSONException {
        String str;
        F3.k.e(j6, "g");
        F3.k.e(list, "where");
        ?? r3 = f7687e;
        String str2 = j6.f5821b;
        Integer num = (Integer) r3.get(str2);
        int iIntValue = num != null ? num.intValue() : 150;
        long j5 = j6.f5833o;
        long jS = p000a.a.s(Math.min((((long) (iIntValue + 30)) * 60000) + j5, 14400000 + j5), System.currentTimeMillis() + 3600000);
        String strY = AbstractC0485mb.Y(str2);
        boolean zA = j6.a();
        String str3 = j6.f5825f;
        String str4 = j6.f5824e;
        String strB = zA ? j6.b() : T0.b.G(i(str4), " v ", i(str3));
        C0756h0 c0756h0 = Je.f5873a;
        String str5 = strY + " " + strB + " · " + Je.b(j5, ((Boolean) Je.f5873a.getValue()).booleanValue());
        ArrayList arrayListB = b();
        ArrayList arrayList = new ArrayList();
        Iterator it = arrayListB.iterator();
        while (true) {
            boolean zHasNext = it.hasNext();
            str = j6.f5820a;
            if (!zHasNext) {
                break;
            }
            Object next = it.next();
            if (!((C0347e8) next).f7485a.equals(str)) {
                arrayList.add(next);
            }
        }
        ArrayList arrayList2 = new ArrayList(p089t3.m.O(list));
        Iterator it2 = list.iterator();
        while (it2.hasNext()) {
            C0550q8 c0550q8 = (C0550q8) it2.next();
            String str6 = c0550q8.f8598a.f6494a;
            C0526p1 c0526p1 = (C0526p1) c0550q8.f8600c;
            arrayList2.add(new C0364f8(str6, c0526p1.f8466a, c0526p1.f8467b, c0526p1.f8468c));
        }
        h(p089t3.k.k0(arrayList, new C0347e8(str, str5, j6.f5833o, jS, arrayList2, str4, str3, false)));
    }

    public static ArrayList b() {
        JSONArray jSONArray;
        String string;
        try {
            SharedPreferences sharedPreferences = f7686d;
            String str = "[]";
            if (sharedPreferences != null && (string = sharedPreferences.getString("pins", "[]")) != null) {
                str = string;
            }
            jSONArray = new JSONArray(str);
        } catch (Exception unused) {
            jSONArray = new JSONArray();
        }
        long jCurrentTimeMillis = System.currentTimeMillis();
        List listU = AbstractC0485mb.U(jSONArray);
        ArrayList arrayList = new ArrayList(p089t3.m.O(listU));
        Iterator it = listU.iterator();
        while (it.hasNext()) {
            JSONObject jSONObject = (JSONObject) it.next();
            String strOptString = jSONObject.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject, "title", "optString(...)");
            long jOptLong = jSONObject.optLong("ts");
            long jOptLong2 = jSONObject.optLong("until");
            List listU2 = AbstractC0485mb.U(jSONObject.optJSONArray("ch"));
            ArrayList arrayList2 = new ArrayList(p089t3.m.O(listU2));
            Iterator it2 = listU2.iterator();
            while (it2.hasNext()) {
                JSONObject jSONObject2 = (JSONObject) it2.next();
                Iterator it3 = it;
                String strOptString2 = jSONObject2.optString("s");
                Iterator it4 = it2;
                String strK2 = AbstractC0001b.k(strOptString2, "optString(...)", jSONObject2, "i", "optString(...)");
                long j5 = jCurrentTimeMillis;
                String strOptString3 = jSONObject2.optString("n");
                arrayList2.add(new C0364f8(strOptString2, strK2, strOptString3, AbstractC0001b.k(strOptString3, "optString(...)", jSONObject2, "c", "optString(...)")));
                it2 = it4;
                it = it3;
                jCurrentTimeMillis = j5;
            }
            String strOptString4 = jSONObject.optString("home");
            arrayList.add(new C0347e8(strOptString, strK, jOptLong, jOptLong2, arrayList2, strOptString4, AbstractC0001b.k(strOptString4, "optString(...)", jSONObject, "away", "optString(...)"), jSONObject.optBoolean("rem")));
            it = it;
        }
        long j6 = jCurrentTimeMillis;
        ArrayList arrayList3 = new ArrayList();
        for (Object obj : arrayList) {
            if (((C0347e8) obj).f7488d > j6) {
                arrayList3.add(obj);
            }
        }
        return arrayList3;
    }

    public static boolean c(String str) {
        ArrayList arrayListB = b();
        if (arrayListB.isEmpty()) {
            return false;
        }
        Iterator it = arrayListB.iterator();
        while (it.hasNext()) {
            if (((C0347e8) it.next()).f7485a.equals(str)) {
                return true;
            }
        }
        return false;
    }

    public static void d(Context context) {
        F3.k.e(context, "ctx");
        if (f7686d == null) {
            f7686d = context.getApplicationContext().getSharedPreferences("hubpins", 0);
        }
    }

    public static List e(S9 s9, String str) {
        Object next;
        Object next2;
        O1 o4;
        Iterator it = b().iterator();
        do {
            if (!it.hasNext()) {
                next = null;
                break;
            }
            next = it.next();
        } while (!((C0347e8) next).f7485a.equals(str));
        C0347e8 c0347e8 = (C0347e8) next;
        if (c0347e8 == null) {
            return p089t3.s.f18247k;
        }
        ArrayList arrayList = new ArrayList();
        for (C0364f8 c0364f8 : c0347e8.f7489e) {
            Iterator it2 = s9.f6567e.iterator();
            do {
                if (!it2.hasNext()) {
                    next2 = null;
                    break;
                }
                next2 = it2.next();
            } while (!((R9) next2).f6494a.equals(c0364f8.f7562a));
            R9 r9 = (R9) next2;
            C0550q8 c0550q8 = (r9 == null || (o4 = (O1) s9.f6568f.get(r9.f6494a)) == null) ? null : new C0550q8(r9, o4, new C0526p1(c0364f8.f7563b, c0364f8.f7564c, c0364f8.f7565d, null, 0L, 0, 56));
            if (c0550q8 != null) {
                arrayList.add(c0550q8);
            }
        }
        return arrayList;
    }

    /* JADX WARN: Code duplicated, block: B:15:0x0057  */
    /* JADX WARN: Type inference failed for: r8v1, types: [java.lang.Object, java.util.Map] */
    public static void f() throws JSONException {
        List<C0550q8> listA;
        ArrayList<C0347e8> arrayListB = b();
        ArrayList arrayList = new ArrayList(p089t3.m.O(arrayListB));
        boolean z4 = false;
        for (C0347e8 c0347e8A : arrayListB) {
            if (c0347e8A.f7487c - System.currentTimeMillis() <= 108000000) {
                C0380g7 c0380g7 = C0380g7.f7674a;
                String str = c0347e8A.f7485a;
                String str2 = c0347e8A.f7490f;
                F3.k.e(str2, "home");
                String str3 = c0347e8A.g;
                F3.k.e(str3, "away");
                A6 a6 = (A6) C0380g7.f7678e.get(str);
                if (a6 != null) {
                    listA = a6.f5051h;
                    if (listA.isEmpty()) {
                        listA = null;
                    }
                    if (listA == null) {
                        listA = C0380g7.a(str2, str3);
                    }
                } else {
                    listA = C0380g7.a(str2, str3);
                }
                if (!listA.isEmpty()) {
                    List list = c0347e8A.f7489e;
                    if (list.size() < listA.size() || list.isEmpty()) {
                        ArrayList arrayList2 = new ArrayList(p089t3.m.O(listA));
                        for (C0550q8 c0550q8 : listA) {
                            String str4 = c0550q8.f8598a.f6494a;
                            C0526p1 c0526p1 = (C0526p1) c0550q8.f8600c;
                            arrayList2.add(new C0364f8(str4, c0526p1.f8466a, c0526p1.f8467b, c0526p1.f8468c));
                        }
                        c0347e8A = C0347e8.a(c0347e8A, arrayList2, false, 239);
                        z4 = true;
                    }
                }
            }
            arrayList.add(c0347e8A);
        }
        if (z4) {
            h(arrayList);
        }
    }

    public static void g(String str) throws JSONException {
        ArrayList arrayListB = b();
        ArrayList arrayList = new ArrayList();
        for (Object obj : arrayListB) {
            if (!((C0347e8) obj).f7485a.equals(str)) {
                arrayList.add(obj);
            }
        }
        h(arrayList);
    }

    public static void h(ArrayList arrayList) throws JSONException {
        SharedPreferences.Editor editorEdit;
        SharedPreferences.Editor editorPutString;
        ArrayList arrayList2 = new ArrayList(p089t3.m.O(arrayList));
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            C0347e8 c0347e8 = (C0347e8) it.next();
            JSONObject jSONObjectPut = new JSONObject().put("id", c0347e8.f7485a).put("title", c0347e8.f7486b).put("ts", c0347e8.f7487c).put("until", c0347e8.f7488d).put("home", c0347e8.f7490f).put("away", c0347e8.g).put("rem", c0347e8.f7491h);
            List<C0364f8> list = c0347e8.f7489e;
            ArrayList arrayList3 = new ArrayList(p089t3.m.O(list));
            for (C0364f8 c0364f8 : list) {
                arrayList3.add(new JSONObject().put("s", c0364f8.f7562a).put("i", c0364f8.f7563b).put("n", c0364f8.f7564c).put("c", c0364f8.f7565d));
            }
            arrayList2.add(jSONObjectPut.put("ch", new JSONArray((Collection) arrayList3)));
        }
        JSONArray jSONArray = new JSONArray((Collection) arrayList2);
        SharedPreferences sharedPreferences = f7686d;
        if (sharedPreferences != null && (editorEdit = sharedPreferences.edit()) != null && (editorPutString = editorEdit.putString("pins", jSONArray.toString())) != null) {
            editorPutString.apply();
        }
        C0750e0 c0750e0 = f7683a;
        c0750e0.k(c0750e0.j() + 1);
    }

    public static String i(String str) {
        Pattern patternCompile = Pattern.compile("\\b(FC|AFC|CF|SC)\\b");
        F3.k.d(patternCompile, "compile(...)");
        String strReplaceAll = patternCompile.matcher(str).replaceAll("");
        F3.k.d(strReplaceAll, "replaceAll(...)");
        Pattern patternCompile2 = Pattern.compile("\\s+");
        F3.k.d(patternCompile2, "compile(...)");
        String strReplaceAll2 = patternCompile2.matcher(strReplaceAll).replaceAll(" ");
        F3.k.d(strReplaceAll2, "replaceAll(...)");
        return N3.h.i1(strReplaceAll2).toString();
    }
}
