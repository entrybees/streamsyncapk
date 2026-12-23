package M2;

import A1.AbstractC0001b;

/* JADX INFO: compiled from: x */
/* JADX INFO: loaded from: classes.dex */
public final class R9 {

    /* JADX INFO: renamed from: a, reason: collision with root package name */
    public final String f6494a;

    /* JADX INFO: renamed from: b, reason: collision with root package name */
    public final String f6495b;

    /* JADX INFO: renamed from: c, reason: collision with root package name */
    public final String f6496c;

    public R9(String str, String str2, String str3) {
        this.f6494a = str;
        this.f6495b = str2;
        this.f6496c = str3;
    }

    public final String a() {
        String str = this.f6496c;
        if (str.length() != 0) {
            return str;
        }
        S s4 = S.f6513a;
        return S.a(this.f6494a);
    }

    public final boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof R9)) {
            return false;
        }
        R9 r9 = (R9) obj;
        return F3.k.a(this.f6494a, r9.f6494a) && F3.k.a(this.f6495b, r9.f6495b) && F3.k.a(this.f6496c, r9.f6496c);
    }

    public final int hashCode() {
        return this.f6496c.hashCode() + AbstractC0001b.f(this.f6495b, this.f6494a.hashCode() * 31, 31);
    }

    public final String toString() {
        StringBuilder sb = new StringBuilder("Service(id=");
        sb.append(this.f6494a);
        sb.append(", name=");
        sb.append(this.f6495b);
        sb.append(", srv=");
        return T0.b.J(sb, this.f6496c, ")");
    }
}
