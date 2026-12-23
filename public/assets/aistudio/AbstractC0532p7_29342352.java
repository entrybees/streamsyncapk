package M2;

import A1.AbstractC0001b;
import O.C0747d;
import O.C0750e0;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: renamed from: M2.p7, reason: case insensitive filesystem */
/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public abstract class AbstractC0532p7 {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public static final C0750e0 f8502a = C0747d.M(0);

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public static SharedPreferences f8503b;

    public static JSONArray a(String str) {
        String string;
        try {
            SharedPreferences sharedPreferences = f8503b;
            String str2 = "[]";
            if (sharedPreferences != null && (string = sharedPreferences.getString(str, "[]")) != null) {
                str2 = string;
            }
            return new JSONArray(str2);
        } catch (Exception unused) {
            return new JSONArray();
        }
    }

    public static Set b() {
        ArrayList arrayListC = c();
        ArrayList arrayList = new ArrayList(p089t3.m.O(arrayListC));
        Iterator it = arrayListC.iterator();
        while (it.hasNext()) {
            arrayList.add(((C0498n7) it.next()).f8315a);
        }
        ArrayList arrayListG = g();
        ArrayList arrayList2 = new ArrayList(p089t3.m.O(arrayListG));
        Iterator it2 = arrayListG.iterator();
        while (it2.hasNext()) {
            arrayList2.add(((C0515o7) it2.next()).f8408d);
        }
        ArrayList arrayListJ0 = p089t3.k.j0(arrayList, arrayList2);
        ArrayList arrayList3 = new ArrayList();
        for (Object obj : arrayListJ0) {
            if (((String) obj).length() > 0) {
                arrayList3.add(obj);
            }
        }
        return p089t3.k.v0(arrayList3);
    }

    public static ArrayList c() {
        List<JSONObject> listU = AbstractC0485mb.U(a("leagues"));
        ArrayList arrayList = new ArrayList(p089t3.m.O(listU));
        for (JSONObject jSONObject : listU) {
            String strOptString = jSONObject.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject, "name", "optString(...)");
            String strOptString2 = jSONObject.optString("badge");
            arrayList.add(new C0498n7(strOptString, strK, strOptString2, AbstractC0001b.k(strOptString2, "optString(...)", jSONObject, "sport", "optString(...)")));
        }
        return arrayList;
    }

    public static JSONObject d(C0498n7 c0498n7) {
        return new JSONObject().put("id", c0498n7.f8315a).put("name", c0498n7.f8316b).put("badge", c0498n7.f8317c).put("sport", c0498n7.f8318d);
    }

    public static void e(String str, JSONArray jSONArray) {
        SharedPreferences.Editor editorEdit;
        SharedPreferences.Editor editorPutString;
        SharedPreferences sharedPreferences = f8503b;
        if (sharedPreferences != null && (editorEdit = sharedPreferences.edit()) != null && (editorPutString = editorEdit.putString(str, jSONArray.toString())) != null) {
            editorPutString.apply();
        }
        C0750e0 c0750e0 = f8502a;
        c0750e0.k(c0750e0.j() + 1);
    }

    public static ArrayList f() {
        JSONArray jSONArrayA = a("sports");
        K3.d dVarH0 = p000a.a.h0(0, jSONArrayA.length());
        ArrayList arrayList = new ArrayList(p089t3.m.O(dVarH0));
        Iterator it = dVarH0.iterator();
        while (((K3.c) it).f4047m) {
            arrayList.add(jSONArrayA.optString(((K3.c) it).a()));
        }
        return arrayList;
    }

    public static ArrayList g() {
        List<JSONObject> listU = AbstractC0485mb.U(a("teams"));
        ArrayList arrayList = new ArrayList(p089t3.m.O(listU));
        for (JSONObject jSONObject : listU) {
            String strOptString = jSONObject.optString("id");
            String strK = AbstractC0001b.k(strOptString, "optString(...)", jSONObject, "name", "optString(...)");
            String strOptString2 = jSONObject.optString("badge");
            arrayList.add(new C0515o7(strOptString, strK, strOptString2, AbstractC0001b.k(strOptString2, "optString(...)", jSONObject, "leagueId", "optString(...)")));
        }
        return arrayList;
    }

    /* JADX WARN: Code duplicated, block: B:13:0x0047  */
    public static void h(C0498n7 c0498n7) {
        String str;
        ArrayList arrayListT0 = p089t3.k.t0(c());
        if (arrayListT0.isEmpty()) {
            arrayListT0.add(c0498n7);
            str = c0498n7.f8318d;
            F3.k.e(str, "n");
            if (!f().contains(str)) {
                e("sports", new JSONArray((Collection) p089t3.k.k0(f(), str)));
            }
        } else {
            Iterator it = arrayListT0.iterator();
            while (true) {
                if (!it.hasNext()) {
                    arrayListT0.add(c0498n7);
                    str = c0498n7.f8318d;
                    F3.k.e(str, "n");
                    if (!f().contains(str)) {
                        e("sports", new JSONArray((Collection) p089t3.k.k0(f(), str)));
                    }
                } else if (F3.k.a(((C0498n7) it.next()).f8315a, c0498n7.f8315a)) {
                    p089t3.q.T(arrayListT0, new C0270a(3, c0498n7));
                }
            }
        }
        ArrayList arrayList = new ArrayList(p089t3.m.O(arrayListT0));
        Iterator it2 = arrayListT0.iterator();
        while (it2.hasNext()) {
            arrayList.add(d((C0498n7) it2.next()));
        }
        e("leagues", new JSONArray((Collection) arrayList));
    }

    public static void i(C0515o7 c0515o7) {
        ArrayList<C0515o7> arrayListT0 = p089t3.k.t0(g());
        if (arrayListT0.isEmpty()) {
            arrayListT0.add(c0515o7);
            break;
        }
        Iterator it = arrayListT0.iterator();
        while (true) {
            if (it.hasNext()) {
                if (F3.k.a(((C0515o7) it.next()).f8405a, c0515o7.f8405a)) {
                    p089t3.q.T(arrayListT0, new C0270a(2, c0515o7));
                    break;
                }
            } else {
                arrayListT0.add(c0515o7);
                break;
            }
        }
        ArrayList arrayList = new ArrayList(p089t3.m.O(arrayListT0));
        for (C0515o7 c0515o8 : arrayListT0) {
            arrayList.add(new JSONObject().put("id", c0515o8.f8405a).put("name", c0515o8.f8406b).put("badge", c0515o8.f8407c).put("leagueId", c0515o8.f8408d));
        }
        e("teams", new JSONArray((Collection) arrayList));
    }
}
