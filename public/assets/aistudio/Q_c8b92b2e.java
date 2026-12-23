package M2;

import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONObject;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public abstract class Q {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public static final N3.e f6358a = new N3.e("\\(((?:19|20)\\d\\d)\\)");

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public static final List f6359b = p089t3.l.I(new p084s3.f("playlist", "Playlist order"), new p084s3.f("added", "Newest added"), new p084s3.f("added_old", "Oldest added"), new p084s3.f("year", "Release date (newest)"), new p084s3.f("year_old", "Release date (oldest)"), new p084s3.f("name", "A–Z"), new p084s3.f("rating", "Rating"));

    public static final String a(String str, JSONObject jSONObject) {
        if (jSONObject.isNull(str)) {
            return "";
        }
        String strOptString = jSONObject.optString(str);
        F3.k.d(strOptString, "optString(...)");
        return strOptString;
    }

    public static final String b(String str) {
        F3.k.e(str, "n");
        Pattern patternCompile = Pattern.compile("\\s*\\((\\d{4})\\)\\s*\\(\\d{4}\\)\\s*$");
        F3.k.d(patternCompile, "compile(...)");
        String strReplaceAll = patternCompile.matcher(str).replaceAll(" ($1)");
        F3.k.d(strReplaceAll, "replaceAll(...)");
        return N3.h.i1(strReplaceAll).toString();
    }

    public static final boolean c(String str) {
        F3.k.e(str, "id");
        return str.equals("__all") || str.equals("__recent");
    }

    public static final String d(String str) {
        F3.k.e(str, "path");
        return "http://thetexan.blackoutvault.bid".concat(str);
    }

    public static final String e(String str, String str2) {
        F3.k.e(str, "field");
        F3.k.e(str2, "name");
        String strH1 = N3.h.h1(4, N3.h.i1(str).toString());
        if (strH1.length() == 4) {
            if (N3.o.C0(strH1, "19", false) || N3.o.C0(strH1, "20", false)) {
                for (int i4 = 0; i4 < strH1.length(); i4++) {
                    if (Character.isDigit(strH1.charAt(i4))) {
                    }
                }
                return strH1;
            }
        }
        A2.y yVarA = N3.e.a(f6358a, str2);
        if (yVarA != null) {
            if (((N3.d) yVarA.f454n) == null) {
                yVarA.f454n = new N3.d(yVarA);
            }
            N3.d dVar = (N3.d) yVarA.f454n;
            F3.k.b(dVar);
            String str3 = (String) dVar.get(1);
            if (str3 != null) {
                return str3;
            }
        }
        return "";
    }

    public static final List f(String str, List list) {
        int i4 = 5;
        int i5 = 6;
        int i6 = 4;
        int i7 = 3;
        F3.k.e(list, "l");
        F3.k.e(str, "order");
        switch (str.hashCode()) {
            case -1539506395:
                return !str.equals("year_old") ? list : p089t3.k.n0(list, p028g0.c.f(new C0287b(8), new C0287b(9)));
            case -938102371:
                return !str.equals("rating") ? list : p089t3.k.n0(list, new C0355f(i4));
            case 3373707:
                return !str.equals("name") ? list : p089t3.k.n0(list, new C0355f(i6));
            case 3704893:
                return !str.equals("year") ? list : p089t3.k.n0(list, p028g0.c.f(new C0287b(i4), new C0287b(i5), new C0287b(7)));
            case 92659968:
                return !str.equals("added") ? list : p089t3.k.n0(list, new C0355f(i5));
            case 500842088:
                return !str.equals("added_old") ? list : p089t3.k.n0(list, p028g0.c.f(new C0287b(i7), new C0287b(i6)));
            default:
                return list;
        }
    }

    public static final int g(C0549q7 c0549q7) {
        Integer numE0 = N3.o.E0(c0549q7.f8597h);
        if (numE0 != null) {
            return numE0.intValue();
        }
        return 0;
    }
}
