package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Asigna un unico numero a cada tipo de pieza.
 *
 * Reglas:
 *  - Mismo largo + mismos cortes en los extremos = mismo numero (todos los "1").
 *  - Si el largo es igual pero un lado tiene otro corte (otro angulo o sentido contrario)
 *    se numera aparte.
 *  - Los numeros crecen con el tamano: 1 = la mas corta, 2, 3... las mas largas.
 *  - Postes / relleno: 1, 2, 3...  Piezas del marco: M1, M2...
 *  - Despues reconstruye la lista de cortes agrupada por numero.
 */
public final class PieceNumbering {

    private PieceNumbering() {
    }

    private static final double LEN_TOL_CM = 0.15;

    private static final class Cls {
        final String group;
        final String sig;
        final boolean alt;
        double minLen;
        double maxLen;
        final List<ProjectModel.CutPiece> members = new ArrayList<>();
        int number;

        String spec = "";

        Cls(String group, String sig, double len, boolean alt) {
            this.group = group;
            this.sig = sig;
            this.alt = alt;
            this.minLen = len;
            this.maxLen = len;
        }
    }

    public static void assign(ProjectModel m) {
        List<ProjectModel.CutPiece> all = new ArrayList<>();
        all.addAll(m.outerSegments);
        all.addAll(m.innerSegments);

        for (ProjectModel.CutPiece p : all) {
            p.number = 0;
            p.label = "";
            p.sigKey = MiterGeometry.endSignature(p);
        }

        List<Cls> classes = new ArrayList<>();
        for (String group : new String[]{"Marco", "Interior"}) {
            List<ProjectModel.CutPiece> items = new ArrayList<>();
            for (ProjectModel.CutPiece p : all) {
                if (group.equals(p.group) && p.lengthCm > 0.0) items.add(p);
            }
            Collections.sort(items, new Comparator<ProjectModel.CutPiece>() {
                @Override
                public int compare(ProjectModel.CutPiece a, ProjectModel.CutPiece b) {
                    return Double.compare(a.lengthCm, b.lengthCm);
                }
            });
            List<Cls> groupClasses = new ArrayList<>();
            for (ProjectModel.CutPiece p : items) {
                Cls found = null;
                for (Cls c : groupClasses) {
                    // Piezas de otro material (intercalado redondo / cuadrado) nunca comparten numero.
                    if (c.alt == p.alt && c.sig.equals(p.sigKey) && c.spec.equals(specKeyOf(p))
                            && Math.abs(p.lengthCm - c.minLen) <= LEN_TOL_CM) {
                        found = c;
                        break;
                    }
                }
                if (found == null) {
                    found = new Cls(group, p.sigKey, p.lengthCm, p.alt);
                    found.spec = specKeyOf(p);
                    groupClasses.add(found);
                }
                found.members.add(p);
                found.maxLen = Math.max(found.maxLen, p.lengthCm);
            }
            Collections.sort(groupClasses, new Comparator<Cls>() {
                @Override
                public int compare(Cls a, Cls b) {
                    int c = Double.compare(a.minLen, b.minLen);
                    if (c != 0) return c;
                    int ca = MiterGeometry.complexity(a.sig);
                    int cb = MiterGeometry.complexity(b.sig);
                    if (ca != cb) return ca < cb ? -1 : 1;
                    int cs = a.sig.compareTo(b.sig);
                    if (cs != 0) return cs;
                    if (a.alt != b.alt) return a.alt ? 1 : -1;
                    return 0;
                }
            });
            int n = 1;
            for (Cls c : groupClasses) {
                c.number = n++;
                String label = "Marco".equals(group) ? ("M" + c.number) : String.valueOf(c.number);
                for (ProjectModel.CutPiece p : c.members) {
                    p.number = c.number;
                    p.label = label;
                }
            }
            classes.addAll(groupClasses);
        }

        rebuildCutList(m, classes);
    }

    private static String specKeyOf(ProjectModel.CutPiece p) {
        return p.spec == null ? "" : p.spec.key();
    }

    private static void rebuildCutList(ProjectModel m, List<Cls> classes) {
        int origMarco = 0;
        int origInterior = 0;
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Marco".equals(cp.group)) origMarco += cp.quantity;
            else origInterior += cp.quantity;
        }
        int newMarco = 0;
        int newInterior = 0;
        for (Cls c : classes) {
            if ("Marco".equals(c.group)) newMarco += c.members.size();
            else newInterior += c.members.size();
        }
        // Si algo no cuadra, no se toca la lista original (mas vale lista vieja que lista incorrecta).
        // El aro (marco circular) es una sola pieza curvada: su fila de la lista se conserva tal cual.
        boolean ring = (m.shape == ProjectModel.ShapeType.CIRCLE);
        if ((!ring && origMarco != newMarco) || origInterior != newInterior) return;

        List<ProjectModel.CutPiece> grouped = new ArrayList<>();
        if (ring) {
            for (ProjectModel.CutPiece cp : m.cutList) {
                if ("Marco".equals(cp.group)) grouped.add(cp);
            }
        }
        for (Cls c : classes) {
            ProjectModel.CutPiece first = c.members.get(0);
            String desc = cleanDesc(first.cutAngles);
            String tag = MiterGeometry.senseTag(c.sig);
            if (!tag.isEmpty() && !desc.contains(tag)) {
                desc = desc.isEmpty() ? tag : (desc + " | " + tag);
            }
            ProjectModel.CutPiece row = new ProjectModel.CutPiece(
                    c.group, first.profileName, c.members.size(), c.maxLen, desc, 0, 0, 0, 0);
            row.number = c.number;
            row.label = first.label;
            row.sigKey = c.sig;
            row.alt = c.alt;
            row.spec = first.spec;
            row.solera = first.solera;
            row.anchorPost = first.anchorPost;
            grouped.add(row);
        }
        m.cutList.clear();
        m.cutList.addAll(grouped);
    }

    /** Quita el "#n" del grupo de pincel (varios trazos pueden compartir numero de pieza). */
    static String cleanDesc(String d) {
        if (d == null) return "";
        return d.replaceAll("\\s#\\d+\\]", "]").trim();
    }

    public static String describe(ProjectModel.CutPiece cp) {
        return String.format(Locale.US, "%s %dx %.2f", cp.label, cp.quantity, cp.lengthCm);
    }
}


