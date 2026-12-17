package io.github.isxlan0.miappxspace;

import android.os.Process;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Custom per-clone display names. The registry is the source of truth; native Runtime reads a published TSV. */
final class CloneLabels {
    static final File FILE = new File(LauncherTitles.DIRECTORY, "miapp-clone-labels.tsv");
    static String key(int id, String pkg) { return "label." + id + "." + pkg; }
    static String get(Properties p, int id, String pkg) {
        String value = p.getProperty(key(id, pkg));
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
    static void set(Properties p, int id, String pkg, String name) {
        if (name == null) { p.remove(key(id, pkg)); return; }
        name = name.trim();
        if (name.isEmpty()) { p.remove(key(id, pkg)); return; }
        if (name.indexOf('\t') >= 0 || name.indexOf('\r') >= 0 || name.indexOf('\n') >= 0)
            throw new IllegalArgumentException("名称不能包含制表符或换行");
        if (name.getBytes(StandardCharsets.UTF_8).length > 64)
            throw new IllegalArgumentException("名称过长（最多 64 字节）");
        p.setProperty(key(id, pkg), name);
    }
    static String resolve(Properties p, int id, String pkg, CharSequence base) {
        String custom = get(p, id, pkg);
        return custom != null ? custom : CloneSlots.label(base, id);
    }
    static String display(String[] labels, int index, int id, CharSequence base) {
        if (labels != null && index >= 0 && index < labels.length && labels[index] != null && !labels[index].isEmpty())
            return labels[index];
        return CloneSlots.label(base, id);
    }
    static void publish(Properties p, int homeUid) throws Exception {
        TreeMap<String, String> rows = new TreeMap<>();
        for (String k : p.stringPropertyNames()) {
            if (!k.startsWith("label.")) continue;
            String rest = k.substring("label.".length());
            int dot = rest.indexOf('.');
            if (dot <= 0) continue;
            String idStr = rest.substring(0, dot), pkg = rest.substring(dot + 1);
            if (!idStr.matches("[0-9]+") || !Registry.PACKAGE.matcher(pkg).matches()) continue;
            String name = p.getProperty(k);
            if (name == null) continue;
            name = name.trim();
            if (name.isEmpty()) continue;
            rows.put(pkg + "\t" + idStr, name);
        }
        if (!LauncherTitles.DIRECTORY.isDirectory()) throw new IOException("Launcher files directory unavailable");
        File temp = File.createTempFile("miapp-clone-labels-", ".tmp", LauncherTitles.DIRECTORY);
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                for (Map.Entry<String, String> entry : rows.entrySet())
                    out.write((entry.getKey() + "\t" + entry.getValue() + "\n").getBytes("UTF-8"));
                out.getFD().sync();
            }
            Os.chown(temp.getPath(), homeUid, homeUid);
            Os.chmod(temp.getPath(), 0600);
            Control.run("/system/bin/restorecon", temp.getPath());
            Os.rename(temp.getPath(), FILE.getPath());
        } finally { temp.delete(); }
    }
    static void apply(Properties p) throws Exception {
        if (Process.myUid() != 0) throw new SecurityException("Root required");
        publish(p, LauncherTitles.homeUid());
        LauncherCleanup.restartHome();
    }
}
