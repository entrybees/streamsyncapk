package M2;

import android.content.SharedPreferences;
import j$.util.concurrent.ConcurrentHashMap;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class S {

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public static SharedPreferences f6514b;

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public static final S f6513a = new S();

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public static final ConcurrentHashMap f6515c = new ConcurrentHashMap();

    public static String a(String str) {
        String str2 = (String) f6515c.get(str);
        return str2 == null ? "" : str2;
    }

    public static void b(String str, String str2) {
        SharedPreferences.Editor editorEdit;
        SharedPreferences.Editor editorPutString;
        f6515c.put(str, str2);
        SharedPreferences sharedPreferences = f6514b;
        if (sharedPreferences == null || (editorEdit = sharedPreferences.edit()) == null || (editorPutString = editorEdit.putString(str, str2)) == null) {
            return;
        }
        editorPutString.apply();
    }
}
