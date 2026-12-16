package com.proyectox.herreria;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Gestor de proyectos. Cada proyecto es un archivo JSON (en la memoria interna de la app) con su nombre y la lista
 * de diseños guardados. Cada diseño guarda los datos capturados del modelo (medidas, materiales, relleno, trazos del
 * pincel, etc.) y se vuelve a calcular al exportar, asi el PDF sale igual que el diseño guardado.
 */
final class ProjectStore {

    private ProjectStore() {
    }

    private static final String DIR = "proyectos";
    private static final String PREFS = "proyectox_projects";
    private static final String KEY_ACTIVE = "active_file";

    static final class Project {
        File file;
        String name = "";
        long created;
        final List<String> designNames = new ArrayList<>();
    }

    static File dir(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Todos los proyectos guardados, ordenados por nombre. */
    static List<Project> list(Context ctx) {
        List<Project> out = new ArrayList<>();
        File[] fs = dir(ctx).listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (!f.getName().endsWith(".json")) continue;
            Project p = load(f);
            if (p != null) out.add(p);
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    static Project load(File f) {
        try {
            JSONObject o = readJson(f);
            Project p = new Project();
            p.file = f;
            p.name = o.optString("name", f.getName());
            p.created = o.optLong("created", 0L);
            JSONArray ds = o.optJSONArray("designs");
            if (ds != null) {
                for (int i = 0; i < ds.length(); i++) {
                    p.designNames.add(ds.getJSONObject(i).optString("name", "Diseño " + (i + 1)));
                }
            }
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    /** true si ya hay un proyecto con ese nombre (sin importar mayusculas). */
    static boolean nameExists(Context ctx, String name) {
        for (Project p : list(ctx)) {
            if (p.name.equalsIgnoreCase(name.trim())) return true;
        }
        return false;
    }

    static Project create(Context ctx, String name) throws Exception {
        JSONObject o = new JSONObject();
        o.put("name", name.trim());
        o.put("created", System.currentTimeMillis());
        o.put("designs", new JSONArray());
        File f = new File(dir(ctx), "proyecto_" + System.currentTimeMillis() + ".json");
        writeJson(f, o);
        return load(f);
    }

    /** Proyecto sobre el que se esta trabajando (null = ninguno). */
    static Project active(Context ctx) {
        String fn = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, "");
        if (fn == null || fn.isEmpty()) return null;
        File f = new File(dir(ctx), fn);
        if (!f.exists()) return null;
        return load(f);
    }

    static void setActive(Context ctx, Project p) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_ACTIVE, p == null ? "" : p.file.getName()).apply();
    }

    /** Guarda un diseño dentro del proyecto. Si ya habia uno con el mismo nombre, se reemplaza (regresa true). */
    static boolean saveDesign(Project p, String designName, ProjectModel m) throws Exception {
        JSONObject o = readJson(p.file);
        JSONArray ds = o.optJSONArray("designs");
        if (ds == null) ds = new JSONArray();
        JSONObject d = new JSONObject();
        d.put("name", designName.trim());
        d.put("saved", System.currentTimeMillis());
        d.put("model", modelToJson(m));
        boolean replaced = false;
        JSONArray out = new JSONArray();
        for (int i = 0; i < ds.length(); i++) {
            JSONObject e = ds.getJSONObject(i);
            if (!replaced && e.optString("name", "").equalsIgnoreCase(designName.trim())) {
                out.put(d);
                replaced = true;
            } else {
                out.put(e);
            }
        }
        if (!replaced) out.put(d);
        o.put("designs", out);
        writeJson(p.file, o);
        return replaced;
    }

    /** Diseños del proyecto ya recalculados, en el orden en que se guardaron: {nombre (String), modelo (ProjectModel)}. */
    static List<Object[]> loadDesigns(Project p) throws Exception {
        List<Object[]> out = new ArrayList<>();
        JSONObject o = readJson(p.file);
        JSONArray ds = o.optJSONArray("designs");
        if (ds == null) return out;
        for (int i = 0; i < ds.length(); i++) {
            JSONObject d = ds.getJSONObject(i);
            JSONObject jm = d.optJSONObject("model");
            if (jm == null) continue;
            ProjectModel m = modelFromJson(jm);
            GeometryEngine.calculate(m);
            out.add(new Object[]{d.optString("name", "Diseño " + (i + 1)), m});
        }
        return out;
    }

    /** Nombre seguro para archivo (letras, numeros, guion y guion bajo). */
    static String safeName(String s) {
        String t = (s == null ? "" : s.trim()).replaceAll("[^\\p{L}\\p{N}_-]+", "_");
        if (t.isEmpty()) t = "Proyecto";
        return t.length() > 40 ? t.substring(0, 40) : t;
    }

    // ------------------------------------------------------------------
    // Modelo <-> JSON (solo los datos capturados; lo calculado se vuelve a sacar con el motor)
    // ------------------------------------------------------------------

    static JSONObject modelToJson(ProjectModel m) throws Exception {
        JSONObject o = new JSONObject();
        putFields(o, m);
        JSONArray strokes = new JSONArray();
        for (ProjectModel.CustomStroke st : m.customStrokes) {
            JSONObject js = new JSONObject();
            putFields(js, st);
            if (st.spec != null) {
                JSONObject sp = new JSONObject();
                putFields(sp, st.spec);
                js.put("_spec", sp);
            }
            if (st.altSpec != null) {
                JSONObject sp = new JSONObject();
                putFields(sp, st.altSpec);
                js.put("_altSpec", sp);
            }
            JSONArray pts = new JSONArray();
            for (double[] pt : st.pointsCm) {
                JSONArray a = new JSONArray();
                a.put(pt[0]);
                a.put(pt[1]);
                pts.put(a);
            }
            js.put("_points", pts);
            JSONArray sk = new JSONArray();
            for (Integer k : st.skippedIndices) sk.put(k.intValue());
            js.put("_skipped", sk);
            strokes.put(js);
        }
        o.put("_strokes", strokes);
        return o;
    }

    static ProjectModel modelFromJson(JSONObject o) throws Exception {
        ProjectModel m = new ProjectModel();
        getFields(o, m);
        JSONArray strokes = o.optJSONArray("_strokes");
        if (strokes != null) {
            for (int i = 0; i < strokes.length(); i++) {
                JSONObject js = strokes.getJSONObject(i);
                ProjectModel.CustomStroke st = new ProjectModel.CustomStroke();
                getFields(js, st);
                JSONObject sp = js.optJSONObject("_spec");
                if (sp != null) {
                    st.spec = new ProjectModel.MatSpec();
                    getFields(sp, st.spec);
                }
                JSONObject asp = js.optJSONObject("_altSpec");
                if (asp != null) {
                    st.altSpec = new ProjectModel.MatSpec();
                    getFields(asp, st.altSpec);
                }
                JSONArray pts = js.optJSONArray("_points");
                if (pts != null) {
                    for (int k = 0; k < pts.length(); k++) {
                        JSONArray a = pts.getJSONArray(k);
                        st.pointsCm.add(new double[]{a.getDouble(0), a.getDouble(1)});
                    }
                }
                JSONArray sk = js.optJSONArray("_skipped");
                if (sk != null) {
                    for (int k = 0; k < sk.length(); k++) st.skippedIndices.add(sk.getInt(k));
                }
                m.customStrokes.add(st);
            }
        }
        return m;
    }

    /** Copia los campos publicos simples (numeros, si/no, textos y listas fijas de opciones) de un objeto. */
    private static void putFields(JSONObject o, Object src) throws Exception {
        for (Field f : src.getClass().getFields()) {
            int mod = f.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isFinal(mod)) continue;
            Class<?> t = f.getType();
            String k = f.getName();
            if (t == double.class) {
                double v = f.getDouble(src);
                if (!Double.isNaN(v) && !Double.isInfinite(v)) o.put(k, v);
            } else if (t == int.class) {
                o.put(k, f.getInt(src));
            } else if (t == long.class) {
                o.put(k, f.getLong(src));
            } else if (t == boolean.class) {
                o.put(k, f.getBoolean(src));
            } else if (t == String.class) {
                Object v = f.get(src);
                if (v != null) o.put(k, v);
            } else if (t.isEnum()) {
                Object v = f.get(src);
                if (v != null) o.put(k, ((Enum<?>) v).name());
            }
        }
    }

    private static void getFields(JSONObject o, Object dst) {
        for (Field f : dst.getClass().getFields()) {
            int mod = f.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isFinal(mod)) continue;
            String k = f.getName();
            if (!o.has(k)) continue;
            Class<?> t = f.getType();
            try {
                if (t == double.class) {
                    f.setDouble(dst, o.getDouble(k));
                } else if (t == int.class) {
                    f.setInt(dst, o.getInt(k));
                } else if (t == long.class) {
                    f.setLong(dst, o.getLong(k));
                } else if (t == boolean.class) {
                    f.setBoolean(dst, o.getBoolean(k));
                } else if (t == String.class) {
                    f.set(dst, o.getString(k));
                } else if (t.isEnum()) {
                    String name = o.getString(k);
                    for (Object c : t.getEnumConstants()) {
                        if (((Enum<?>) c).name().equals(name)) {
                            f.set(dst, c);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
                // dato viejo o de otro tipo: se deja el valor por defecto
            }
        }
    }

    private static JSONObject readJson(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    private static void writeJson(File f, JSONObject o) throws Exception {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(o.toString().getBytes(StandardCharsets.UTF_8));
        }
        if (f.exists() && !f.delete()) throw new Exception("No se pudo actualizar el proyecto");
        if (!tmp.renameTo(f)) throw new Exception("No se pudo guardar el proyecto");
    }
}
