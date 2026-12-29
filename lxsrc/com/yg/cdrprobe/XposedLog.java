package com.yg.cdrprobe;

final class XposedLog {
    static volatile Entry entry;
    private XposedLog() {}
    static void msg(String s) {
        Entry e = entry;
        if (e != null) e.logg(s);
    }
}
