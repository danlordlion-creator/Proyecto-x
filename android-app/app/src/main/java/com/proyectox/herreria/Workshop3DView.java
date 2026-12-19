package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class Workshop3DView extends View {

    private ProjectModel model;
    private float rotX = -22f;
    private float rotY = 28f;
    private float lastTouchX;
    private float lastTouchY;

    private boolean brushMode = false;
    private boolean deletePostMode = false;
    private Runnable onStrokeFinished;
    private Runnable onPostDeleted;
    private ProjectModel.CustomStroke currentStroke;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint seamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint miterLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Aditamentos: al soltar una bisagra o la chapa arrastrada, avisa el punto del marco (cm) donde se solto. */
    public interface OnHardwareDrop {
        void onDrop(boolean lock, double xCm, double yCm);
    }

    private OnHardwareDrop hardwareDrop;

    /** Avisa cuando la vista pasa a verse desde arriba o deja de verse asi (para los botones de la parrilla). */
    public interface OnViewChanged {
        void onViewChanged();
    }

    private OnViewChanged viewChanged;
    private boolean lastLookDown = false;

    public void setOnViewChanged(OnViewChanged l) {
        this.viewChanged = l;
    }

    private void checkViewChanged() {
        boolean now = isLookingDown();
        if (now != lastLookDown) {
            lastLookDown = now;
            if (viewChanged != null) viewChanged.onViewChanged();
        }
    }
    /** 0 = nada, 1 = arrastrando las bisagras, 2 = arrastrando la chapa. */
    private int hwDrag = 0;
    private float hwDragX;
    private float hwDragY;
    private float hwDownX;
    private float hwDownY;
    private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /**
     * Modo zoom: con dos dedos se acerca / aleja (pellizcar) y con un dedo se mueve el dibujo a cualquier lado.
     * Mientras esta activo no se gira la vista ni se dibuja; al apagarlo regresa a la vista general.
     */
    private boolean zoomMode = false;
    private float zoom = 1f;
    private float panX = 0f;
    private float panY = 0f;
    private float zoomLastX;
    private float zoomLastY;
    private int zoomPointerId = -1;
    private ScaleGestureDetector scaleDetector;
    private static final float ZOOM_MAX = 12f;

    private float lastScale = 1f;
    private float lastCx = 0f;
    private float lastCy = 0f;
    private double lastRx = 0.0;
    private double lastRy = 0.0;

    /**
     * Escalera helicoidal: se dibuja con profundidad por pixel (z-buffer) para que ninguna pieza se vea encima o
     * debajo de otra al girar o hacer zoom. Mientras el dedo se mueve se dibuja a media resolucion (mas fluido).
     */
    private boolean interacting = false;
    private int[] zbColor;
    private float[] zbDepth;
    private Bitmap zbBitmap;
    private int zbW = 0;
    private int zbH = 0;
    private final Paint zbPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    /** Colores del marco en la vista normal: los de siempre o el color de pintura elegido {cara, lado, orilla}. */
    private int[] frameCol = {Color.parseColor("#CBD5E1"), Color.parseColor("#64748B"), Color.parseColor("#1E293B")};

    private static class Quad3D {
        float[] sx = new float[4];
        float[] sy = new float[4];
        /** Profundidad de cada vertice (mas grande = mas cerca de quien mira). */
        float[] sz = new float[4];
        double avgZ;
        int fillColor;
        int edgeColor;
        /** null = se dibujan los 4 bordes; si no, solo los marcados (arista i = vertice i -> i+1). */
        boolean[] edgeMask;
        /** Pieza a la que pertenece (para tocarla y resaltarla); 0 = ninguna. */
        int pick;
    }

    // ---- Piezas que se pueden tocar en las escaleras (para resaltar, cantidades y menu rapido) ----

    static final int P_STEP = 1, P_INFILL = 2, P_STRINGER = 3, P_TRI = 4, P_RPOST = 5, P_HAND = 6, P_BAR = 7,
            P_ANCHOR = 8, P_VPOST = 9, P_HPOST = 10, P_PLATE = 11, P_LANDING = 12, P_LPOST = 13, P_POLE = 14,
            P_LINK = 15;
    /** Puertas de las escaleras (dato = 0 la de abajo, 1 la de arriba): marco con su relleno, bisagras y chapa. */
    static final int P_DOOR = 16, P_DHINGE = 17, P_DLOCK = 18;

    /** Colores de las puertas de la escalera: marco, relleno, bisagras y chapa. */
    private static final int SD_FRAME = 0xFF93C5FD, SD_INFILL = 0xFFFDE68A, SD_HINGE = 0xFF475569, SD_LOCK = 0xFF1F2937;

    /** Puertas de la escalera: al soltar las bisagras arrastradas, de que puerta y de que lado quedaron. */
    public interface OnStairDoorHinge {
        /** which = 0 abajo / 1 arriba; side: recta -1 izquierdo / 1 derecho; helicoidal -1 tubo / 1 poste. */
        void moved(int which, int side);
    }

    private OnStairDoorHinge onStairDoorHinge;
    /** Arrastre de las bisagras de una puerta de la escalera: puerta + 1 (0 = nada) y donde va el dedo. */
    private int sdDrag = 0;
    private float sdDragX, sdDragY, sdDownX, sdDownY;

    public void setOnStairDoorHinge(OnStairDoorHinge l) {
        this.onStairDoorHinge = l;
    }

    // ---- Piezas que se pueden tocar en las demas plantillas (marcos y cubo) ----

    /**
     * Marco, relleno de la plantilla, grupo del pincel (dato = grupo), poste de anclaje (dato 0 = de la plantilla,
     * grupo + 1 = del pincel), placa, bisagras, chapa, puerta del cubo, postes de las esquinas, patas, parrilla y
     * pieza del centro (tubo o aro de PTR del modo radial).
     */
    static final int G_FRAME = 20, G_INFILL = 21, G_STROKE = 22, G_ANCHOR = 23, G_PLATE = 24, G_HINGE = 25,
            G_LOCK = 26, G_DOOR = 27, G_POST = 28, G_LEG = 29, G_GRILL = 30, G_HUB = 31;

    /** Cubo: pieza que se toca segun su tipo (las soleras de las patas son de su grupo del pincel). */
    private static int cubePartPick(CubeBox.Part p) {
        switch (p.kind) {
            case CubeBox.K_POST: return pickId(G_POST, 0);
            case CubeBox.K_LEG: return pickId(G_LEG, 0);
            case CubeBox.K_SKIRT: return p.stroke >= 0 ? pickId(G_STROKE, p.stroke) : pickId(G_LEG, 0);
            case CubeBox.K_DOOR: return pickId(G_DOOR, 0);
            case CubeBox.K_GRILL_POST:
            case CubeBox.K_GRILL_FRAME:
            case CubeBox.K_GRILL_ROD:
            case CubeBox.K_GRILL_GUIDE: return pickId(G_GRILL, 0);
            default: return pickId(G_FRAME, 0);
        }
    }

    /** Numero de la pieza: tipo y un dato (peldaño, lado + 2 o grupo del pincel). */
    static int pickId(int kind, int aux) {
        return (kind << 12) | (Math.max(0, aux) & 0xFFF);
    }

    static int pickKind(int id) {
        return id >>> 12;
    }

    static int pickAux(int id) {
        return id & 0xFFF;
    }

    /** Pieza en turno mientras se arma el dibujo (cada cara que se agrega la lleva). */
    private int curPick = 0;
    private int[] zbPick;
    private float lastZbF = 1f;
    /** Piezas resaltadas: {tipo, dato} (dato -1 = todas las de ese tipo). */
    private int[][] highlight = new int[0][];

    public void setHighlight(int[][] parts) {
        highlight = parts == null ? new int[0][] : parts;
        invalidate();
    }

    private boolean highlighted(int id) {
        if (id == 0 || highlight.length == 0) return false;
        int k = pickKind(id);
        int a = pickAux(id);
        for (int[] h : highlight) if (h[0] == k && (h[1] < 0 || h[1] == a)) return true;
        return false;
    }

    private static int blendHl(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r = (r + 0xFA * 2) / 3;
        g = (g + 0xCC * 2) / 3;
        b = (b + 0x15 * 2) / 3;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Pieza que se ve en ese punto de la pantalla (la de enfrente); 0 = nada. */
    public int pickAt(float sx, float sy) {
        if (zbPick == null) return 0;
        int px = (int) (sx * lastZbF);
        int py = (int) (sy * lastZbF);
        int r = Math.max(2, Math.round(14 * lastZbF));
        int best = 0;
        int bestD = Integer.MAX_VALUE;
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int x = px + dx, y = py + dy;
                if (x < 0 || y < 0 || x >= zbW || y >= zbH) continue;
                int id = zbPick[y * zbW + x];
                if (id == 0) continue;
                int dd = dx * dx + dy * dy;
                if (dd < bestD) {
                    bestD = dd;
                    best = id;
                }
            }
        }
        return best;
    }

    /** Toque o doble toque sobre una pieza de la escalera (tipo, dato). */
    public interface OnPick {
        void picked(int kind, int aux, boolean doubleTap);
    }

    private OnPick onPick;

    public void setOnPick(OnPick l) {
        this.onPick = l;
    }

    /** Pincel sobre un peldaño: relleno a lo largo del fondo (true) o a lo largo del peldaño (false). */
    public interface OnStepInfill {
        void drawn(boolean alongDepth);
    }

    private OnStepInfill onStepInfill;

    public void setOnStepInfill(OnStepInfill l) {
        this.onStepInfill = l;
    }

    // Toques: uno solo (elige la pieza) o dos rapidos (menu rapido).
    private float tapX, tapY;
    private long tapT;
    private boolean tapMoved;
    private float lastTapX, lastTapY;
    private long lastTapT;
    // Dos dedos: zoom y mover el dibujo.
    private boolean multiTouch;
    private float multiLastX, multiLastY;

    public Workshop3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        bgPaint.setColor(Color.parseColor("#0B1120"));
        gridPaint.setColor(Color.parseColor("#1E293B"));
        gridPaint.setStrokeWidth(1.2f);

        faceFillPaint.setStyle(Paint.Style.FILL);
        faceEdgePaint.setStyle(Paint.Style.STROKE);
        faceEdgePaint.setStrokeWidth(1.0f);
        seamPaint.setStyle(Paint.Style.STROKE);
        seamPaint.setStrokeWidth(1.0f);
        faceEdgePaint.setStrokeJoin(Paint.Join.MITER);

        miterLinePaint.setStyle(Paint.Style.STROKE);
        miterLinePaint.setColor(Color.parseColor("#334155"));
        miterLinePaint.setStrokeWidth(2.2f);

        brushPaint.setColor(Color.parseColor("#22C55E"));
        brushPaint.setStyle(Paint.Style.STROKE);
        brushPaint.setStrokeWidth(5f);
        brushPaint.setStrokeCap(Paint.Cap.ROUND);
        brushPaint.setStrokeJoin(Paint.Join.ROUND);

        textPaint.setColor(Color.parseColor("#38BDF8"));
        textPaint.setTextSize(30f);

        labelFillPaint.setStyle(Paint.Style.FILL);
        labelRingPaint.setStyle(Paint.Style.STROKE);
        labelRingPaint.setStrokeWidth(2.2f);
        labelRingPaint.setColor(Color.parseColor("#0F172A"));
        labelTextPaint.setColor(Color.parseColor("#0F172A"));
        labelTextPaint.setTextAlign(Paint.Align.CENTER);
        labelTextPaint.setFakeBoldText(true);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float next = Math.max(1f, Math.min(ZOOM_MAX, zoom * d.getScaleFactor()));
                if (Math.abs(next - zoom) < 1e-6f) return true;
                // Se acerca hacia el punto entre los dos dedos (ese punto se queda quieto en la pantalla).
                float c0x = getWidth() / 2f;
                float c0y = getHeight() / 2f + 12f;
                float k = next / zoom;
                panX = d.getFocusX() - c0x - k * (d.getFocusX() - c0x - panX);
                panY = d.getFocusY() - c0y - k * (d.getFocusY() - c0y - panY);
                zoom = next;
                // De regreso al tamaño normal: la vista se vuelve a centrar.
                if (zoom <= 1.01f) {
                    zoom = 1f;
                    panX = 0f;
                    panY = 0f;
                }
                clampPan();
                invalidate();
                return true;
            }
        });
        // Dos toques rapidos son para el menu rapido (no para hacer zoom).
        scaleDetector.setQuickScaleEnabled(false);
    }

    /** Enciende o apaga el modo zoom. Al apagarlo regresa a la vista general (sin zoom ni desplazamiento). */
    public void setZoomMode(boolean on) {
        zoomMode = on;
        if (!on) {
            zoom = 1f;
            panX = 0f;
            panY = 0f;
        }
        zoomPointerId = -1;
        invalidate();
    }

    public boolean isZoomMode() {
        return zoomMode;
    }

    /** No deja que el dibujo se pierda por completo fuera de la pantalla. */
    private void clampPan() {
        // Lo mas que se puede recorrer: lo que crecio el dibujo con el zoom (sin zoom, nada).
        float lim = Math.max(getWidth(), getHeight()) * (zoom - 1f) * 0.6f;
        panX = Math.max(-lim, Math.min(lim, panX));
        panY = Math.max(-lim, Math.min(lim, panY));
    }

    private boolean handleZoomTouch(MotionEvent e) {
        if (e.getPointerCount() == 1 && handleHardwareDrag(e)) return true;
        scaleDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                interacting = true;
                zoomPointerId = e.getPointerId(0);
                zoomLastX = e.getX();
                zoomLastY = e.getY();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (scaleDetector.isInProgress() || e.getPointerCount() > 1) return true;
                int idx = e.findPointerIndex(zoomPointerId);
                if (idx < 0) {
                    idx = 0;
                    zoomPointerId = e.getPointerId(0);
                    zoomLastX = e.getX(0);
                    zoomLastY = e.getY(0);
                    return true;
                }
                float x = e.getX(idx);
                float y = e.getY(idx);
                panX += x - zoomLastX;
                panY += y - zoomLastY;
                zoomLastX = x;
                zoomLastY = y;
                clampPan();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                // El dedo que se queda sigue moviendo el dibujo sin brincos.
                int up = e.getActionIndex();
                int keep = (up == 0) ? 1 : 0;
                if (keep < e.getPointerCount()) {
                    zoomPointerId = e.getPointerId(keep);
                    zoomLastX = e.getX(keep);
                    zoomLastY = e.getY(keep);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                zoomPointerId = -1;
                if (interacting) {
                    interacting = false;
                    invalidate();
                }
                return true;
            default:
                return true;
        }
    }

    public void setModel(ProjectModel model) {
        this.model = model;
        invalidate();
    }

    public void setPresetView(float rx, float ry) {
        this.rotX = rx;
        this.rotY = ry;
        // Las vistas fijas regresan a la vista general (sin zoom ni desplazamiento).
        zoom = 1f;
        panX = 0f;
        panY = 0f;
        checkViewChanged();
        invalidate();
    }

    public void setBrushMode(boolean enabled, Runnable onFinished) {
        this.brushMode = enabled;
        if (enabled) {
            this.deletePostMode = false;
            if (model != null && model.shape.isCube()) {
                // Cubo: se dibuja en la cara que mas se estaba viendo; la vista se endereza hacia ella.
                cubePanel = facingPanel();
                float[][] views = {{0f, 0f}, {0f, 90f}, {0f, -90f}, {0f, 180f}, {-90f, 0f}};
                this.rotX = views[cubePanel][0];
                this.rotY = views[cubePanel][1];
            } else if (model == null || !model.shape.isStraightStair()) {
                this.rotX = 0f;
                this.rotY = 0f;
            }
        }
        this.onStrokeFinished = onFinished;
        checkViewChanged();
        invalidate();
    }

    public void setOnHardwareDrop(OnHardwareDrop l) {
        this.hardwareDrop = l;
    }

    public boolean isBrushMode() {
        return brushMode;
    }

    /** Cubo: cara donde se dibuja (0 = puerta, 1 = lado izq., 2 = lado der., 3 = atras, 4 = abajo); -1 = ninguna. */
    private int cubePanel = -1;

    /** Cara del cubo que mas se ve con el giro actual (la de arriba nunca: no lleva dibujo). */
    private int facingPanel() {
        if (rotX < -40f) return 4;
        double ry = ((rotY % 360f) + 540f) % 360f - 180f;
        if (Math.abs(ry) <= 45.0) return 0;
        if (ry > 45.0 && ry < 135.0) return 1;
        if (ry < -45.0 && ry > -135.0) return 2;
        return 3;
    }

    public void setDeletePostMode(boolean enabled, Runnable onDeleted) {
        this.deletePostMode = enabled;
        if (enabled) {
            this.brushMode = false;
            // En el cubo se borra en la cara que se este viendo (no se endereza la vista).
            if (model == null || !(model.shape.isCube() || model.shape.isStraightStair())) {
                this.rotX = 0f;
                this.rotY = 0f;
            }
        }
        this.onPostDeleted = onDeleted;
        checkViewChanged();
        invalidate();
    }

    public boolean isDeletePostMode() {
        return deletePostMode;
    }

    /**
     * Arrastre de aditamentos: tocar una bisagra o la chapa y moverla; al soltar se pega al lado del marco mas cercano
     * (lo decide la pantalla principal). true = el toque fue para el arrastre.
     */
    private boolean handleHardwareDrag(MotionEvent e) {
        if (model == null || model.hwData == null || model.shape.isStepStair()) return false;
        int act = e.getActionMasked();
        float x = e.getX();
        float y = e.getY();
        if (act == MotionEvent.ACTION_DOWN) {
            int hit = hardwareHit(x, y);
            if (hit == 0) return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            hwDrag = hit;
            hwDragX = x;
            hwDragY = y;
            hwDownX = x;
            hwDownY = y;
            interacting = true;
            invalidate();
            return true;
        }
        if (hwDrag == 0) return false;
        if (act == MotionEvent.ACTION_MOVE) {
            hwDragX = x;
            hwDragY = y;
            invalidate();
            return true;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            boolean lock = hwDrag == 2;
            hwDrag = 0;
            interacting = false;
            // Un toque sin arrastrar no la mueve (sirve para elegirla y abrir su menu con dos toques).
            boolean moved = Math.hypot(x - hwDownX, y - hwDownY) > 14f;
            if (act == MotionEvent.ACTION_UP && moved && hardwareDrop != null) {
                double[] p = screenToFramePlane(x, y);
                hardwareDrop.onDrop(lock, p[0], p[1]);
            }
            invalidate();
            return true;
        }
        return true;
    }

    /** 1 = toco una bisagra, 2 = toco la chapa, 0 = nada (radio de 70 px). */
    private int hardwareHit(float sx, float sy) {
        if (lastScale <= 0f) return 0;
        float[] best = {70f};
        int hit = hardwareHitOf(model.hwData, sx, sy, best);
        int hit2 = hardwareHitOf(model.hwData2, sx, sy, best);
        return hit2 != 0 ? hit2 : hit;
    }

    /** Toque sobre las bisagras (1) o la chapa (2) de una hoja; best = la distancia mas corta hasta ahora. */
    private int hardwareHitOf(Hardware.Data d, float sx, float sy, float[] bestIo) {
        if (d == null) return 0;
        float best = bestIo[0];
        int hit = 0;
        double zf = d.zFront;
        if (d.lock != null) {
            float[] p = project3D(d.lockX, d.lockY, zf, lastRx, lastRy, lastScale, lastCx, lastCy);
            float dd = (float) Math.hypot(p[0] - sx, p[1] - sy);
            if (dd < best) {
                best = dd;
                hit = 2;
            }
        }
        if (d.hinge != null) {
            for (double c : d.hingeCenters) {
                double[] w = d.toWorld(d.hingeSide, c, 1.0);
                float[] p = project3D(w[0], w[1], zf, lastRx, lastRy, lastScale, lastCx, lastCy);
                float dd = (float) Math.hypot(p[0] - sx, p[1] - sy);
                if (dd < best) {
                    best = dd;
                    hit = 1;
                }
            }
        }
        bestIo[0] = best;
        return hit;
    }

    /**
     * Punto de la pantalla llevado al plano del frente de los aditamentos (z = cara del frente del marco o de la
     * puerta del cubo), tomando en cuenta el giro de la vista. {x, y} cm.
     */
    private double[] screenToFramePlane(float sx, float sy) {
        double z = (model != null && model.hwData != null) ? model.hwData.zFront : 0.0;
        double cr = Math.cos(lastRy);
        double cx2 = Math.cos(lastRx);
        if (Math.abs(cr) < 0.15) cr = cr < 0 ? -0.15 : 0.15;
        if (Math.abs(cx2) < 0.15) cx2 = 0.15;
        double x = ((sx - lastCx) / lastScale - z * Math.sin(lastRy)) / cr;
        double z1 = -x * Math.sin(lastRy) + z * Math.cos(lastRy);
        double y = ((lastCy - sy) / lastScale + z1 * Math.sin(lastRx)) / cx2;
        return new double[]{x, y};
    }

    private double[] screenToModelCm(float sx, float sy) {
        double mx = (sx - lastCx) / lastScale;
        double my = -(sy - lastCy) / lastScale;
        return new double[]{mx, my};
    }

    private float distPointToSegmentPx(float px, float py, float x1, float y1, float x2, float y2) {
        float vx = x2 - x1;
        float vy = y2 - y1;
        float wx = px - x1;
        float wy = py - y1;
        float lenSq = vx * vx + vy * vy;
        float t = (lenSq > 1e-5f) ? ((wx * vx + wy * vy) / lenSq) : 0f;
        t = Math.max(0f, Math.min(1f, t));
        float projX = x1 + t * vx;
        float projY = y1 + t * vy;
        return (float) Math.hypot(px - projX, py - projY);
    }

    private boolean tryDeletePostAt(float sx, float sy) {
        if (model == null || model.innerSegments == null) return false;
        if (model.shape.isCube()) return tryDeleteCubeBarAt(sx, sy);
        float bestDist = 48f;
        ProjectModel.CutPiece bestPiece = null;
        double hz = Math.max(model.infillDepthCm, 5.0) / 2.0;

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            // Postes del pincel, o de la plantilla automatica (barrotes verticales, horizontales, cruz...).
            boolean auto = seg.sourceStrokeIndex < 0 && !seg.anchorPost && !seg.solera && !seg.noGap
                    && "Interior".equals(seg.group);
            if (!auto && (seg.sourceStrokeIndex < 0 || seg.generatedMemberIndex <= 0)) continue;
            float[] pA = project3D(seg.x1, seg.y1, hz, lastRx, lastRy, lastScale, lastCx, lastCy);
            float[] pB = project3D(seg.x2, seg.y2, hz, lastRx, lastRy, lastScale, lastCx, lastCy);
            float d = distPointToSegmentPx(sx, sy, pA[0], pA[1], pB[0], pB[1]);
            if (seg.solera) d += 10f; // si coinciden, se prefiere el poste sobre la solera de atras
            if (d < bestDist) {
                bestDist = d;
                bestPiece = seg;
            }
        }

        if (bestPiece != null && bestPiece.sourceStrokeIndex < 0) {
            // Plantilla automatica: se borra SOLO el poste que se toco (los demas se quedan donde estan).
            String sig = GeometryEngine.autoSig(model);
            if (!sig.equals(model.autoDeletedSig)) model.autoDeleted = "";
            String key = GeometryEngine.autoKey(bestPiece);
            model.autoDeleted = (model.autoDeleted == null || model.autoDeleted.isEmpty()) ? key
                    : model.autoDeleted + ";" + key;
            model.autoDeletedSig = sig;
            if (onPostDeleted != null) {
                onPostDeleted.run();
            } else {
                GeometryEngine.calculate(model);
            }
            invalidate();
            return true;
        }
        if (bestPiece != null && bestPiece.sourceStrokeIndex < model.customStrokes.size()) {
            ProjectModel.CustomStroke st = model.customStrokes.get(bestPiece.sourceStrokeIndex);
            if (!st.skippedIndices.contains(bestPiece.generatedMemberIndex)) {
                st.skippedIndices.add(bestPiece.generatedMemberIndex);
            }
            model.activeStrokeIndex = bestPiece.sourceStrokeIndex;
            if (onPostDeleted != null) {
                onPostDeleted.run();
            } else {
                GeometryEngine.calculate(model);
            }
            invalidate();
            return true;
        }
        return false;
    }

    /** Trazo del pincel que se dibuja en las patas (vista de frente de una cara: u = horizontal, y del mundo). */
    private boolean skirtDrawing;

    /**
     * Cubo con patas: si el trazo empieza en la zona de las patas (abajo del marco de abajo, en cualquiera de las 4
     * caras) se vuelve una solera alrededor de las patas a esa altura del piso. true = el toque ya se atendio.
     */
    private boolean handleSkirtBrush(MotionEvent event, double[] raw) {
        CubeBox.Data d = model.cubeData;
        int act = event.getAction();
        if (act == MotionEvent.ACTION_DOWN) {
            skirtDrawing = false;
            if (d.leg <= 0.0 || cubePanel > 3) return false;
            double half = (cubePanel == 1 || cubePanel == 2) ? d.D / 2.0 : d.W / 2.0;
            double yb = -d.H / 2.0;
            if (raw[1] > yb || raw[1] < d.floorY() - 2.0 || Math.abs(raw[0]) > half + d.skirtT + 3.0) return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            skirtDrawing = true;
            currentStroke = new ProjectModel.CustomStroke();
            currentStroke.cubeFace = CubeBox.STROKE_SKIRT;
            currentStroke.copies = 1;
            currentStroke.postMode = 0;
            currentStroke.floorCm = CubeBox.skirtFloorFor(d, raw[1]);
            currentStroke.pointsCm.add(new double[]{raw[0], raw[1]});
            model.customStrokes.add(currentStroke);
            model.activeStrokeIndex = model.customStrokes.size() - 1;
            invalidate();
            return true;
        }
        if (!skirtDrawing) return false;
        if (act == MotionEvent.ACTION_MOVE && currentStroke != null) {
            currentStroke.pointsCm.add(new double[]{raw[0], raw[1]});
            invalidate();
            return true;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            skirtDrawing = false;
            if (currentStroke != null && currentStroke.pointsCm.size() < 2) {
                // Un toque tambien sirve: la solera queda a la altura que se toco.
                double[] p0 = currentStroke.pointsCm.get(0);
                currentStroke.pointsCm.add(new double[]{p0[0] + 1.0, p0[1]});
            }
            currentStroke = null;
            if (onStrokeFinished != null) onStrokeFinished.run();
            invalidate();
            return true;
        }
        return true;
    }

    /** Cubo: borra la pieza del pincel mas cercana al toque, solo en la cara que se toco (puerta o esa pared). */
    private boolean tryDeleteCubeBarAt(float sx, float sy) {
        CubeBox.Data d = model.cubeData;
        if (d == null) return false;
        if (tryDeleteSkirtAt(sx, sy, d)) return true;
        float best = 48f;
        CubeBox.Bar hit = null;
        for (CubeBox.Bar b : d.bars) {
            if (b.stroke < 0 || b.member <= 0) continue;
            float[] pA = project3D(b.a[0], b.a[1], b.a[2], lastRx, lastRy, lastScale, lastCx, lastCy);
            float[] pB = project3D(b.b[0], b.b[1], b.b[2], lastRx, lastRy, lastScale, lastCx, lastCy);
            float dd = distPointToSegmentPx(sx, sy, pA[0], pA[1], pB[0], pB[1]);
            if (dd < best) {
                best = dd;
                hit = b;
            }
        }
        if (hit == null || hit.stroke >= model.customStrokes.size()) return false;
        ProjectModel.CustomStroke st = model.customStrokes.get(hit.stroke);
        if (hit.panel >= 1) {
            // Paredes: se borra solo en la pared que se toco (las otras conservan su poste).
            st.addPanelSkip(hit.panel, hit.member);
        } else if (!st.skippedIndices.contains(hit.member)) {
            st.skippedIndices.add(hit.member);
        }
        model.activeStrokeIndex = hit.stroke;
        if (onPostDeleted != null) onPostDeleted.run();
        else GeometryEngine.calculate(model);
        invalidate();
        return true;
    }

    /** Borrar: la solera de las patas que se toco (se quita esa vuelta completa, las 4 piezas). */
    private boolean tryDeleteSkirtAt(float sx, float sy, CubeBox.Data d) {
        float best = 30f;
        CubeBox.Part hit = null;
        for (CubeBox.Part p : d.parts) {
            if (p.kind != CubeBox.K_SKIRT || p.stroke < 0 || p.member <= 0) continue;
            double ym = (p.y0 + p.y1) / 2.0;
            double xm = (p.x0 + p.x1) / 2.0;
            double zm = (p.z0 + p.z1) / 2.0;
            float[] pA = p.axis == 'x' ? project3D(p.x0, ym, zm, lastRx, lastRy, lastScale, lastCx, lastCy)
                    : project3D(xm, ym, p.z0, lastRx, lastRy, lastScale, lastCx, lastCy);
            float[] pB = p.axis == 'x' ? project3D(p.x1, ym, zm, lastRx, lastRy, lastScale, lastCx, lastCy)
                    : project3D(xm, ym, p.z1, lastRx, lastRy, lastScale, lastCx, lastCy);
            float dd = distPointToSegmentPx(sx, sy, pA[0], pA[1], pB[0], pB[1]);
            if (dd < best) {
                best = dd;
                hit = p;
            }
        }
        if (hit == null || hit.stroke >= model.customStrokes.size()) return false;
        ProjectModel.CustomStroke st = model.customStrokes.get(hit.stroke);
        if (!st.skippedIndices.contains(hit.member)) st.skippedIndices.add(hit.member);
        model.activeStrokeIndex = hit.stroke;
        if (onPostDeleted != null) onPostDeleted.run();
        else GeometryEngine.calculate(model);
        invalidate();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Dos dedos, en cualquier momento: pellizcar = zoom y arrastrar = mover el dibujo. Lo que se este dibujando
        // con un dedo se cancela.
        scaleDetector.onTouchEvent(event);
        int am = event.getActionMasked();
        if (am == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) {
            startMultiTouch(event);
            return true;
        }
        if (multiTouch) {
            if (am == MotionEvent.ACTION_MOVE && event.getPointerCount() >= 2) {
                float fx = focusX(event), fy = focusY(event);
                // Mover con dos dedos solo con zoom (sin zoom el dibujo se queda centrado). Tambien mientras se
                // pellizca: el dibujo sigue a los dedos (antes, al estar pellizcando, ya no se movia).
                if (zoom > 1.01f) {
                    panX += fx - multiLastX;
                    panY += fy - multiLastY;
                    clampPan();
                    invalidate();
                }
                multiLastX = fx;
                multiLastY = fy;
            } else if (am == MotionEvent.ACTION_POINTER_UP || am == MotionEvent.ACTION_POINTER_DOWN) {
                multiLastX = focusX(event);
                multiLastY = focusY(event);
            } else if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) {
                multiTouch = false;
                interacting = false;
                getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
            }
            return true;
        }
        // Tocar una pieza la elige (escaleras y tambien las demas plantillas); dos toques = menu rapido.
        boolean picking = model != null && !brushMode && !deletePostMode;
        if (picking) trackTap(event);
        boolean r = handleOneFinger(event);
        if (picking && am == MotionEvent.ACTION_UP) finishTap(event);
        return r;
    }

    private static float focusX(MotionEvent e) {
        float s = 0f;
        for (int i = 0; i < e.getPointerCount(); i++) s += e.getX(i);
        return s / e.getPointerCount();
    }

    private static float focusY(MotionEvent e) {
        float s = 0f;
        for (int i = 0; i < e.getPointerCount(); i++) s += e.getY(i);
        return s / e.getPointerCount();
    }

    /** Entra el segundo dedo: se cancela lo que hacia el primero (trazo, arrastre o giro). */
    private void startMultiTouch(MotionEvent e) {
        multiTouch = true;
        tapMoved = true;
        multiLastX = focusX(e);
        multiLastY = focusY(e);
        getParent().requestDisallowInterceptTouchEvent(true);
        if (currentStroke != null && model != null) {
            model.customStrokes.remove(currentStroke);
            model.activeStrokeIndex = model.customStrokes.size() - 1;
            currentStroke = null;
        }
        stairBrushPts.clear();
        stepBrush = 0;
        if (brushHlSaved != null) {
            highlight = brushHlSaved;
            brushHlSaved = null;
        }
        railDragging = false;
        interacting = true;
        invalidate();
    }

    private void trackTap(MotionEvent e) {
        int am = e.getActionMasked();
        if (am == MotionEvent.ACTION_DOWN) {
            tapX = e.getX();
            tapY = e.getY();
            tapT = e.getEventTime();
            tapMoved = false;
        } else if (am == MotionEvent.ACTION_MOVE && !tapMoved) {
            if (Math.hypot(e.getX() - tapX, e.getY() - tapY) > 14f) tapMoved = true;
        }
    }

    /** Se solto el dedo: si fue un toque (sin moverse), se elige la pieza; dos toques rapidos = menu rapido. */
    private void finishTap(MotionEvent e) {
        if (tapMoved || e.getEventTime() - tapT > 400 || onPick == null) return;
        int id = pickAt(e.getX(), e.getY());
        boolean dbl = e.getEventTime() - lastTapT < 350 && Math.hypot(e.getX() - lastTapX, e.getY() - lastTapY) < 60f;
        lastTapT = dbl ? 0 : e.getEventTime();
        lastTapX = e.getX();
        lastTapY = e.getY();
        onPick.picked(pickKind(id), pickAux(id), dbl);
    }

    private boolean handleOneFinger(MotionEvent event) {
        if (model != null && model.shape.isHelical() && brushMode) return handleHelicalBrush(event);
        if (model != null && model.shape.isStepStair() && !brushMode && !deletePostMode && handleStairDoorDrag(event)) {
            return true;
        }
        if (model != null && model.shape.isStraightStair() && model.straightData != null) {
            if (deletePostMode) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    tryDeleteStairPost(event.getX(), event.getY());
                } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            }
            if (brushMode) return handleStairBrush(event);
            if (handleRailDrag(event)) return true;
        }
        if (deletePostMode && model != null) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                tryDeletePostAt(event.getX(), event.getY());
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return true;
        }

        if (brushMode && model != null) {
            float x = event.getX();
            float y = event.getY();
            double[] pt = screenToModelCm(x, y);
            boolean cube = model.shape.isCube() && model.cubeData != null && cubePanel >= 0;
            if (cube && handleSkirtBrush(event, pt)) return true;
            if (cube) {
                // Cubo: el punto va en fraccion del hueco de la cara (el mismo diseño se estira a las paredes).
                CubeBox.Panel pn = model.cubeData.panels[cubePanel];
                double cyOff = cubePanel == 0 ? model.cubeData.doorCy : 0.0;
                pt = new double[]{pt[0] / pn.w, (pt[1] - cyOff) / pn.h};
            }

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                currentStroke = new ProjectModel.CustomStroke();
                currentStroke.postMode = model.brushPostMode;
                currentStroke.altMaterial = model.brushAltOn;
                // El grupo conserva el material con que se dibujo (aunque despues se elija otro).
                currentStroke.spec = model.infillSpec();
                currentStroke.altSpec = model.brushAltOn ? model.altSpec() : null;
                // Pincel intercalado: arranca con el poste elegido y uno del otro material a cada lado.
                currentStroke.copies = model.brushAltOn ? 3 : 1;
                if (model.infillSolera && !(model.brushPostMode == 3 && model.shape.isStair())) {
                    // Solera: una sola pieza entera, detras de los postes.
                    currentStroke.solera = true;
                    currentStroke.altMaterial = false;
                    currentStroke.altSpec = null;
                    currentStroke.copies = 1;
                }
                currentStroke.angleOffsetDeg = 0.0;
                if (cube) currentStroke.cubeFace = cubePanel == 0 ? 0 : 1;
                currentStroke.pointsCm.add(pt);
                model.customStrokes.add(currentStroke);
                model.activeStrokeIndex = model.customStrokes.size() - 1;
                invalidate();
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE && currentStroke != null) {
                currentStroke.pointsCm.add(pt);
                invalidate();
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (currentStroke != null && currentStroke.pointsCm.size() < 2) {
                    model.customStrokes.remove(currentStroke);
                    model.activeStrokeIndex = model.customStrokes.size() - 1;
                } else if (currentStroke != null && currentStroke.postMode != 0) {
                    // Poste corto: siempre inicia en 1 cm (se ajusta con - / + de 1 cm en 1 cm).
                    currentStroke.shortLenCm = 1.0;
                }
                currentStroke = null;
                if (onStrokeFinished != null) {
                    onStrokeFinished.run();
                }
                invalidate();
                return true;
            }
        }

        float x = event.getX();
        float y = event.getY();

        if (handleHardwareDrag(event)) return true;

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            interacting = true;
            lastTouchX = x;
            lastTouchY = y;
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            if (!tapMoved && Math.hypot(x - tapX, y - tapY) <= 14f) {
                // Todavia puede ser un toque: no se gira hasta que el dedo se mueva de verdad.
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }
            float dx = x - lastTouchX;
            float dy = y - lastTouchY;
            if (zoom > 1.01f) {
                // Con zoom, un dedo desliza el dibujo (izquierda, derecha, arriba, abajo); para girar se regresa
                // al tamaño normal pellizcando o con los botones de vista.
                panX += dx;
                panY += dy;
                clampPan();
                lastTouchX = x;
                lastTouchY = y;
                invalidate();
                return true;
            }
            rotY += dx * 0.6f;
            rotX += dy * 0.6f;
            rotX = Math.max(-85f, Math.min(85f, rotX));
            lastTouchX = x;
            lastTouchY = y;
            checkViewChanged();
            invalidate();
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            if (interacting) {
                interacting = false;
                invalidate();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        canvas.drawRect(0, 0, w, h, bgPaint);

        int step = 36;
        for (int gx = 0; gx < w; gx += step) {
            canvas.drawLine(gx, 0, gx, h, gridPaint);
        }
        for (int gy = 0; gy < h; gy += step) {
            canvas.drawLine(0, gy, w, gy, gridPaint);
        }

        if (model == null) return;

        if (model.shape.isHelical()) {
            drawHelicalStair(canvas, w, h);
            return;
        }
        if (model.shape.isStraightStair()) {
            drawStraightStair(canvas, w, h);
            return;
        }
        if (model.shape.isCube()) {
            drawCube(canvas, w, h);
            return;
        }

        double maxDim = Math.max(40.0, Math.max(model.widthCm, model.heightCm));
        if (model.shape.isCustomPoly() || model.shape.isStair()) {
            // Arco / esquinas redondeadas / pasamanos inclinado: la escala sigue el tamano real del marco.
            double[] ob = PdfDesignPainter.outerBounds(model);
            maxDim = Math.max(40.0, Math.max(ob[2] - ob[0], ob[3] - ob[1]) + 8.0);
        }
        float scale = (float) (Math.min(w, h) * 0.62 / maxDim) * zoom;
        float cx = w / 2f + panX;
        float cy = h / 2f + 12f + panY;

        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);

        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;
        this.lastRx = rx;
        this.lastRy = ry;

        double frameFace = Math.max(model.frameFaceCm, 0.3);
        double frameDepth = Math.max(model.frameDepthCm, 0.3);
        double barFace = Math.max(model.infillFaceCm, 0.3);
        double barDepth = Math.max(model.infillDepthCm, 0.3);

        frameCol = paintTriple(model.paintFrameColor, "#CBD5E1", "#64748B", "#1E293B");
        int[] infCol = (model.paintInfillColor > 0) ? paintTriple(model.paintInfillColor, "#FBBF24", "#B45309", "#451A03") : null;
        List<Quad3D> outerQuads = new ArrayList<>();
        boolean circleRing = (model.shape == ProjectModel.ShapeType.CIRCLE)
                && model.outerSegments != null && !model.outerSegments.isEmpty();
        if (circleRing) {
            curPick = pickId(G_FRAME, 0);
            double[] rb = PdfDesignPainter.outerBounds(model);
            double rOutC = (rb[2] - rb[0]) / 2.0;
            double rInC = Math.max(0.5, rOutC - model.frameFaceCm);
            addCircleRing(outerQuads, rOutC, rInC, frameDepth, model.frameRound, rx, ry, scale, cx, cy);
        }
        for (ProjectModel.CutPiece seg : model.outerSegments) {
            if (circleRing) break;
            // Pieza que se toca: el marco, o un poste de anclaje de los extremos (barandal / pasamanos).
            curPick = seg.doorLeaf > 0 ? pickId(G_DOOR, seg.doorLeaf) : seg.anchorPost ? pickId(G_ANCHOR, 0) : pickId(G_FRAME, 0);
            if (seg.doorLeaf > 0) {
                // Marco de la hoja de la puerta: con su propio material (fondo y redondo o no).
                if (seg.spec != null && seg.spec.round) {
                    addRoundBar(outerQuads, seg, Math.max(seg.spec.faceCm, 0.6) / 2.0, rx, ry, scale, cx, cy, frameCol[0]);
                } else if (seg.contour2D != null && seg.contour2D.length >= 3) {
                    addPrismFromPoly(outerQuads, seg.contour2D, Math.max(0.3, model.depthOf(seg)) / 2.0, rx, ry, scale,
                            cx, cy, frameCol[0], frameCol[1], frameCol[2]);
                }
                continue;
            }
            if (seg.slices != null && !seg.slices.isEmpty()) {
                addArcPiece3D(outerQuads, seg, frameDepth, model.frameRound, frameFace, rx, ry, scale, cx, cy);
                continue;
            }
            if (model.frameRound) {
                // Tubo redondo: cilindro sombreado (con el mismo corte a inglete que la pieza).
                addRoundBar(outerQuads, seg, Math.max(model.frameFaceCm, 0.6) / 2.0, rx, ry, scale, cx, cy,
                        frameCol[0]);
                continue;
            }
            if (seg.contour2D != null && seg.contour2D.length >= 3) {
                // Contorno real con cortes a inglete: cada pieza empata con la vecina.
                addPrismFromPoly(outerQuads, seg.contour2D, (seg.anchorPost ? Math.max(0.3, model.postDepthCm) : frameDepth) / 2.0, rx, ry, scale, cx, cy,
                        frameCol[0], frameCol[1], frameCol[2]);
            } else {
                addExtendedBarQuads(outerQuads, seg.x1, seg.y1, seg.x2, seg.y2,
                        frameFace, frameDepth, 0.0, rx, ry, scale, cx, cy,
                        frameCol[0], frameCol[1], frameCol[2]);
            }
        }

        List<Quad3D> angledQuads = new ArrayList<>();
        List<Quad3D> primaryPostQuads = new ArrayList<>();
        List<Quad3D> soleraQuads = new ArrayList<>();

        double maxPostDepth = 0.3;
        for (ProjectModel.CutPiece seg : model.innerSegments) {
            if (!seg.solera) maxPostDepth = Math.max(maxPostDepth, model.depthOf(seg));
        }

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            double dx = seg.x2 - seg.x1;
            double dy = seg.y2 - seg.y1;
            double len = Math.hypot(dx, dy);
            if (len < 0.1) continue;
            double ux = dx / len;
            double uy = dy / len;
            boolean isAngled = (Math.abs(ux) > 0.08 && Math.abs(uy) > 0.08);

            boolean hasContour = seg.contour2D != null && seg.contour2D.length >= 3;
            // Pieza que se toca: grupo del pincel, poste de anclaje o el relleno de la plantilla.
            if (seg.sourceStrokeIndex >= 0) {
                curPick = seg.anchorPost ? pickId(G_ANCHOR, seg.sourceStrokeIndex + 1)
                        : pickId(G_STROKE, seg.sourceStrokeIndex);
            } else {
                curPick = seg.anchorPost ? pickId(G_ANCHOR, 0) : pickId(G_INFILL, 0);
            }
            if (seg.solera) {
                // Solera: plana, entera y DETRAS de los postes.
                double sD = Math.max(model.depthOf(seg), 0.3);
                double sF = Math.max(model.faceOf(seg), 0.3);
                double zc = -(maxPostDepth / 2.0 + sD / 2.0);
                double[][] spoly = hasContour ? seg.contour2D : new double[][]{
                        {seg.x1 - uy * sF / 2.0, seg.y1 + ux * sF / 2.0}, {seg.x2 - uy * sF / 2.0, seg.y2 + ux * sF / 2.0},
                        {seg.x2 + uy * sF / 2.0, seg.y2 - ux * sF / 2.0}, {seg.x1 + uy * sF / 2.0, seg.y1 - ux * sF / 2.0}};
                addPrismFromPolyZ(soleraQuads, spoly, zc, sD / 2.0, rx, ry, scale, cx, cy,
                        Color.parseColor("#A8A29E"), Color.parseColor("#57534E"), Color.parseColor("#292524"));
                continue;
            }
            // Cada poste usa su propio material (normal o alterno): forma, grosor y color.
            boolean pRound = model.roundOf(seg);
            double pFace = Math.max(model.faceOf(seg), 0.3);
            double pDepth = Math.max(model.depthOf(seg), 0.3);
            int cMain = Color.parseColor(seg.anchorPost ? "#CBD5E1" : (seg.alt ? "#34D399" : (isAngled ? "#F59E0B" : "#FBBF24")));
            int cSide = Color.parseColor(seg.alt ? "#047857" : "#B45309");
            int cEdge = Color.parseColor(seg.alt ? "#022C22" : "#451A03");
            if (infCol != null && !seg.alt && !seg.anchorPost) {
                // Color de pintura elegido para el interior.
                cMain = infCol[0];
                cSide = infCol[1];
                cEdge = infCol[2];
            }
            if (pRound) {
                addRoundBar(isAngled ? angledQuads : primaryPostQuads, seg,
                        Math.max(model.faceOf(seg), 0.6) / 2.0, rx, ry, scale, cx, cy, cMain);
                continue;
            }
            if (isAngled) {
                if (hasContour) {
                    addPrismFromPoly(angledQuads, seg.contour2D, (pDepth * 0.9) / 2.0, rx, ry, scale, cx, cy,
                            cMain, cSide, cEdge);
                } else {
                    addExtendedBarQuads(angledQuads, seg.x1, seg.y1, seg.x2, seg.y2,
                            pFace, pDepth * 0.9, 0.0, rx, ry, scale, cx, cy,
                            cMain, cSide, cEdge);
                }
            } else {
                if (hasContour) {
                    addPrismFromPoly(primaryPostQuads, seg.contour2D, pDepth / 2.0, rx, ry, scale, cx, cy,
                            cMain, cSide, cEdge);
                } else {
                    addExtendedBarQuads(primaryPostQuads, seg.x1, seg.y1, seg.x2, seg.y2,
                            pFace, pDepth, 0.0, rx, ry, scale, cx, cy,
                            cMain, cSide, cEdge);
                }
            }
        }

        // Placas de anclaje (1/4") bajo los postes de anclaje.
        List<Quad3D> plateQuads = new ArrayList<>();
        // Pieza del centro del modo radial (tubo o aro de PTR rolado).
        ProjectModel.HubPiece hub = model.hubPiece;
        if (hub != null && hub.rOut > hub.rIn) {
            curPick = pickId(G_HUB, 0);
            int[] keep = frameCol;
            frameCol = paintTriple(model.paintInfillColor, "#94A3B8", "#475569", "#0F172A");
            addCircleRing(plateQuads, hub.rOut, hub.rIn, Math.max(0.3, hub.depth), false, rx, ry, scale, cx, cy);
            frameCol = keep;
        }
        curPick = pickId(G_PLATE, 0);
        if (model.plates != null) {
            for (ProjectModel.Plate pl : model.plates) {
                double[][] pp = new double[][]{
                        {pl.cx - pl.widthCm / 2.0, pl.cy - pl.thickCm}, {pl.cx + pl.widthCm / 2.0, pl.cy - pl.thickCm},
                        {pl.cx + pl.widthCm / 2.0, pl.cy}, {pl.cx - pl.widthCm / 2.0, pl.cy}};
                addPrismFromPoly(plateQuads, pp, pl.depthCm / 2.0, rx, ry, scale, cx, cy,
                        Color.parseColor("#94A3B8"), Color.parseColor("#475569"), Color.parseColor("#0F172A"));
            }
        }
        Hardware.Data hwd = model.hwData;
        // Siempre con profundidad por pixel (como el cubo y las escaleras): los postes se ven pegados a la cara
        // interna del marco desde cualquier lado. Antes el marco se pintaba encima de todo y, girado, parecia que los
        // postes quedaban detras o recorridos.
        List<Quad3D> all = new ArrayList<>();
        all.addAll(soleraQuads);
        all.addAll(angledQuads);
        all.addAll(primaryPostQuads);
        all.addAll(outerQuads);
        all.addAll(plateQuads);
        if (hwd != null && (hwd.hinge != null || hwd.lock != null)) addHardwareQuads(all, hwd, rx, ry, scale, cx, cy);
        // Puerta doble: bisagras (y chapa, si la lleva) de la segunda hoja.
        Hardware.Data hwd2 = model.hwData2;
        if (hwd2 != null && (hwd2.hinge != null || hwd2.lock != null)) addHardwareQuads(all, hwd2, rx, ry, scale, cx, cy);
        curPick = 0;
        drawZBuffered(canvas, all, w, h);

        if (model.shape.isBoxShape()
                && model.frameMitreCut && !model.frameRound) {
            double hwIn = model.innerWidthCm / 2.0;
            double hhIn = model.innerHeightCm / 2.0;
            double trueFace = (model.frameFaceCm > 0.0) ? model.frameFaceCm : frameFace;
            double hwOut = hwIn + trueFace;
            double hhOut = hhIn + trueFace;
            double hz = frameDepth / 2.0;
            double[][] corners = new double[][]{
                    {-hwIn, -hhIn, -hwOut, -hhOut},
                    {hwIn, -hhIn, hwOut, -hhOut},
                    {hwIn, hhIn, hwOut, hhOut},
                    {-hwIn, hhIn, -hwOut, hhOut}
            };
            for (int ci = 0; ci < corners.length; ci++) {
                if (model.shape == ProjectModel.ShapeType.DOOR3 && ci < 2) continue; // sin pieza de abajo
                double[] cPt = corners[ci];
                float[] a = project3D(cPt[0], cPt[1], hz, rx, ry, scale, cx, cy);
                float[] b = project3D(cPt[2], cPt[3], hz, rx, ry, scale, cx, cy);
                canvas.drawLine(a[0], a[1], b[0], b[1], miterLinePaint);
            }
        }

        // La numeracion de piezas ya no se dibuja en la vista principal (solo en el PDF de taller).
        if (hwd != null) drawHardwareMarks(canvas, hwd, rx, ry, scale, cx, cy);

        if (brushMode) {
            for (ProjectModel.CustomStroke st : model.customStrokes) {
                if (st.pointsCm.size() < 2) continue;
                Path path = new Path();
                for (int i = 0; i < st.pointsCm.size(); i++) {
                    double[] pt = st.pointsCm.get(i);
                    float[] sp = project3D(pt[0], pt[1], 0.5, rx, ry, scale, cx, cy);
                    if (i == 0) path.moveTo(sp[0], sp[1]);
                    else path.lineTo(sp[0], sp[1]);
                }
                canvas.drawPath(path, brushPaint);
            }
        }

        String profDims = LocalizationHelper.formatProfileDims(
                model.frameSideAIn, model.frameSideBIn, model.frameEdgeOn, model.unitSystem);
        String hud;
        if (zoomMode || (zoom > 1.01f && !brushMode && !deletePostMode)) {
            hud = String.format(Locale.US, "ZOOM x%.1f · 1 dedo = mover · 2 dedos = zoom · toca una pieza", zoom);
        } else if (deletePostMode) {
            hud = "TOCA UN POSTE PARA BORRAR | " + profDims;
        } else if (brushMode) {
            hud = "PINCEL ACTIVO | " + profDims;
        } else {
            hud = String.format(Locale.US, "3D (%.0f°, %.0f°) | %s · 2 toques = menú", rotX, rotY, profDims);
        }
        canvas.drawText(hud, 18f, 42f, textPaint);

        if (model.clearSpacingCm > 0.5) {
            Paint spPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            spPaint.setColor(Color.parseColor("#38BDF8"));
            spPaint.setTextSize(26f);
            String spText = "Luz libre: " + LocalizationHelper.formatShortLength(model.clearSpacingCm, model.unitSystem);
            canvas.drawText(spText, 18f, h - 22f, spPaint);
        }
    }

    // ------------------------------------------------------------------
    // Escalera helicoidal: peldaños de angulo alrededor del poste central
    // ------------------------------------------------------------------

    /** Prisma vertical cuya base es un poligono en planta (X, Z), desde la altura y0 hasta y1. */
    private void addSolidXZ(List<Quad3D> out, double[][] poly, double y0, double y1, double yMid,
                            double rx, double ry, float scale, float cx, float cy,
                            int topColor, int sideColor, int edgeColor) {
        addSolidXZ(out, poly, y0, y1, 0.0, 0.0, yMid, rx, ry, scale, cx, cy, topColor, sideColor, edgeColor);
    }

    /**
     * Prisma vertical con las tapas inclinadas: cada punto de abajo / arriba sube s0 / s1 cm por cada cm a lo ancho
     * (en el sentido del giro de la escalera), medido desde el centro de la seccion. Sirve para que los postes del
     * pasamanos empaten contra la cara inclinada de las barandas y del pasamanos rolado.
     */
    private void addSolidXZ(List<Quad3D> out, double[][] poly, double y0, double y1, double s0, double s1, double yMid,
                            double rx, double ry, float scale, float cx, float cy,
                            int topColor, int sideColor, int edgeColor) {
        int n = poly.length;
        if (n < 3) return;
        double mx = 0.0;
        double mz = 0.0;
        for (double[] v : poly) {
            mx += v[0];
            mz += v[1];
        }
        mx /= n;
        mz /= n;
        double ml = Math.max(1e-6, Math.hypot(mx, mz));
        double tx = -mz / ml;
        double tz = mx / ml;
        double[][] t = new double[n][];
        double[][] b = new double[n][];
        for (int i = 0; i < n; i++) {
            double tw = (poly[i][0] - mx) * tx + (poly[i][1] - mz) * tz;
            t[i] = project3DWithZ(poly[i][0], y1 + s1 * tw - yMid, poly[i][1], rx, ry, scale, cx, cy);
            b[i] = project3DWithZ(poly[i][0], y0 + s0 * tw - yMid, poly[i][1], rx, ry, scale, cx, cy);
        }
        if (n == 4) {
            out.add(makeQuad(t[0], t[1], t[2], t[3], topColor, edgeColor));
            out.add(makeQuad(b[0], b[1], b[2], b[3], sideColor, edgeColor));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(t[0], t[i], t[i + 1], t[i + 1], topColor, topColor));
                out.add(makeQuad(b[0], b[i], b[i + 1], b[i + 1], sideColor, sideColor));
            }
        }
        for (int i = 0; i < n; i++) {
            int nx = (i + 1) % n;
            out.add(makeQuad(t[i], t[nx], b[nx], b[i], sideColor, edgeColor));
        }
    }

    /** Pasa un punto del peldaño (x ancho, y hacia afuera) a planta (X, Z) girado phi radianes. */
    private static double[] stepToPlan(double x, double y, double phi) {
        double sp = Math.sin(phi);
        double cp = Math.cos(phi);
        return new double[]{x * sp + y * cp, -x * cp + y * sp};
    }

    private static double[][] stepPoly(double[][] c, double phi) {
        double[][] o = new double[c.length][];
        for (int i = 0; i < c.length; i++) o[i] = stepToPlan(c[i][0], c[i][1], phi);
        return o;
    }

    /** Cubo / cajon: postes, marcos de arriba y abajo, puerta (y su marco, si lleva) y bisagras. */
    private void drawCube(Canvas canvas, int w, int h) {
        CubeBox.Data d = model.cubeData;
        if (d == null) return;
        // Alto de todo el conjunto: patas abajo y, con la parrilla, los PTR que suben arriba.
        double yLow = -d.H / 2.0 - d.leg;
        double yHigh = d.grill != null ? Math.max(d.H / 2.0, d.grill.postY1) : d.H / 2.0;
        double maxDim = Math.max(40.0, Math.max(d.W + (d.grill != null ? 2.0 * (CubeBox.CRANK_HANDLE_CM + 4.0) : 0.0),
                Math.max(yHigh - yLow, d.D)));
        float scale = (float) (Math.min(w, h) * 0.55 / maxDim) * zoom;
        float cx = w / 2f + panX;
        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);
        // Se centra el conjunto (cubo, patas y parrilla), no solo el cubo.
        float cy = h / 2f + 12f + panY + (float) ((yLow + yHigh) / 2.0 * Math.cos(rx) * scale);
        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;
        this.lastRx = rx;
        this.lastRy = ry;

        int[] fc = paintTriple(model.paintFrameColor, "#CBD5E1", "#64748B", "#1E293B");
        frameCol = fc;
        int postBase = Color.parseColor("#94A3B8");
        int postEdge = Color.parseColor("#1E293B");
        int doorBase = shadeColor(fc[0], 1.06);
        int skirtBase = Color.parseColor("#A8B3C1");
        int[] bc = paintTriple(model.paintInfillColor, "#FBBF24", "#B45309", "#451A03");
        int altBase = Color.parseColor("#6EE7B7");
        List<Quad3D> quads = new ArrayList<>();
        for (CubeBox.Part p : d.parts) {
            boolean postLike = p.kind == CubeBox.K_POST || p.kind == CubeBox.K_LEG;
            curPick = cubePartPick(p);
            if (postLike && p.round) {
                addCylW(quads, 'y', (p.x0 + p.x1) / 2.0, (p.z0 + p.z1) / 2.0, Math.abs(p.x1 - p.x0) / 2.0,
                        p.y0, p.y1, postBase, rx, ry, scale, cx, cy);
            } else if (postLike) {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, postBase, postEdge, rx, ry, scale, cx, cy);
            } else if (p.kind == CubeBox.K_SKIRT) {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, skirtBase, postEdge, rx, ry, scale, cx, cy);
            } else if (p.kind == CubeBox.K_GRILL_POST) {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, Color.parseColor("#7C8796"), postEdge,
                        rx, ry, scale, cx, cy);
            } else if (p.kind == CubeBox.K_GRILL_FRAME || p.kind == CubeBox.K_GRILL_ROD) {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, Color.parseColor("#6B7280"), Color.parseColor("#111827"),
                        rx, ry, scale, cx, cy);
            } else if (p.kind == CubeBox.K_GRILL_GUIDE) {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, Color.parseColor("#A3ADBA"), postEdge,
                        rx, ry, scale, cx, cy);
            } else {
                addBoxW(quads, p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, p.kind == CubeBox.K_DOOR ? doorBase : fc[0], fc[2],
                        rx, ry, scale, cx, cy);
            }
        }
        // Interior dibujado con el pincel (puerta y paredes).
        for (CubeBox.Bar b : d.bars) {
            curPick = b.stroke >= 0 ? pickId(G_STROKE, b.stroke) : pickId(G_INFILL, 0);
            addBar3D(quads, b, b.alt ? altBase : bc[0], b.alt ? Color.parseColor("#065F46") : bc[2],
                    rx, ry, scale, cx, cy);
        }
        curPick = pickId(G_GRILL, 0);
        if (d.grill != null) addGrillExtras(quads, d.grill, rx, ry, scale, cx, cy);
        Hardware.Data hwd = model.hwData;
        if (hwd != null) addHardwareQuads(quads, hwd, rx, ry, scale, cx, cy);
        curPick = 0;
        drawZBuffered(canvas, quads, w, h);

        // Ingletes del marco de arriba (lineas de 45° en sus esquinas, vistas desde arriba).
        double hwC = d.W / 2.0;
        double hdC = d.D / 2.0;
        double yTop = d.H / 2.0;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float[] a = project3D(sx * hwC, yTop, sz * hdC, rx, ry, scale, cx, cy);
                float[] b = project3D(sx * (hwC - d.fd), yTop, sz * (hdC - d.fd), rx, ry, scale, cx, cy);
                canvas.drawLine(a[0], a[1], b[0], b[1], miterLinePaint);
            }
        }
        // Ingletes de la puerta (lineas de 45° en el frente).
        double zf = d.D / 2.0;
        double hw = d.doorW / 2.0;
        double hh = d.doorH / 2.0;
        double f = d.fc;
        double[][] corners = {
                {-hw, d.doorCy - hh, -hw + f, d.doorCy - hh + f},
                {hw, d.doorCy - hh, hw - f, d.doorCy - hh + f},
                {hw, d.doorCy + hh, hw - f, d.doorCy + hh - f},
                {-hw, d.doorCy + hh, -hw + f, d.doorCy + hh - f}};
        for (double[] cn : corners) {
            float[] a = project3D(cn[0], cn[1], zf, rx, ry, scale, cx, cy);
            float[] b = project3D(cn[2], cn[3], zf, rx, ry, scale, cx, cy);
            canvas.drawLine(a[0], a[1], b[0], b[1], miterLinePaint);
        }
        if (hwd != null) drawHardwareMarks(canvas, hwd, rx, ry, scale, cx, cy);

        // Pincel: los trazos de la cara que se esta dibujando (puerta, o la pared que se ve).
        if (brushMode && cubePanel >= 0 && cubePanel < d.panels.length) {
            CubeBox.Panel pn = d.panels[cubePanel];
            int face = cubePanel == 0 ? 0 : 1;
            for (ProjectModel.CustomStroke st : model.customStrokes) {
                if (st.cubeFace != face || st.pointsCm.size() < 2) continue;
                Path path = new Path();
                for (int i = 0; i < st.pointsCm.size(); i++) {
                    double[] pt = st.pointsCm.get(i);
                    double[] w3 = pn.at(pt[0] * pn.w, pt[1] * pn.h);
                    float[] sp = project3D(w3[0] + pn.n[0], w3[1] + pn.n[1], w3[2] + pn.n[2], rx, ry, scale, cx, cy);
                    if (i == 0) path.moveTo(sp[0], sp[1]);
                    else path.lineTo(sp[0], sp[1]);
                }
                canvas.drawPath(path, brushPaint);
            }
            // Trazo en las patas (mientras se dibuja): se ve donde va a quedar la solera.
            ProjectModel.CustomStroke cs = currentStroke;
            if (cs != null && cs.cubeFace == CubeBox.STROKE_SKIRT && cs.pointsCm.size() >= 1) {
                Path path = new Path();
                for (int i = 0; i < cs.pointsCm.size(); i++) {
                    double[] pt = cs.pointsCm.get(i);
                    float px = cx + (float) (pt[0] * scale);
                    float py = cy - (float) (pt[1] * scale);
                    if (i == 0) path.moveTo(px, py);
                    else path.lineTo(px, py);
                }
                canvas.drawPath(path, brushPaint);
            }
        }

        String hud = (zoomMode || (zoom > 1.01f && !brushMode && !deletePostMode))
                ? String.format(Locale.US, "ZOOM x%.1f · 1 dedo = mover · 2 dedos = zoom · toca una pieza", zoom)
                : (d.grill != null && isLookingDown() && !brushMode && !deletePostMode)
                ? "PARRILLA (vista desde arriba): varillas, altura y largo de los PTR con los botones de abajo"
                : (brushMode && cubePanel >= 0)
                ? "PINCEL: " + CubeBox.PANEL_NAMES[cubePanel].toUpperCase(Locale.US)
                + (cubePanel == 0 ? "" : " (lados, atrás y abajo llevan el mismo diseño)")
                + (d.leg > 0.0 && cubePanel < 4 ? " | En las patas = solera alrededor" : "")
                : deletePostMode ? "TOCA UNA PIEZA DEL INTERIOR PARA BORRARLA"
                : String.format(Locale.US, "Cubo %s x %s x %s | 3D (%.0f°, %.0f°)",
                LocalizationHelper.formatShortLength(d.W, model.unitSystem),
                LocalizationHelper.formatShortLength(d.H, model.unitSystem),
                LocalizationHelper.formatShortLength(d.D, model.unitSystem), rotX, rotY);
        canvas.drawText(hud, 18f, 42f, textPaint);
        Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
        hp.setColor(Color.parseColor("#38BDF8"));
        hp.setTextSize(26f);
        String low = String.format(Locale.US, "Puerta %d%%: %s x %s", d.pct,
                LocalizationHelper.formatShortLength(d.doorW, model.unitSystem),
                LocalizationHelper.formatShortLength(d.doorH, model.unitSystem))
                + ((d.jambs || d.heads) ? " | con marco de puerta" : " | la cara del cubo es su marco");
        canvas.drawText(low, 18f, h - 22f, hp);
    }

    /** Parrilla: barra larga (redonda) con su manivela doblada y las cadenas en Y invertida. */
    private void addGrillExtras(List<Quad3D> out, CubeBox.Grill g, double rx, double ry, float scale, float cx, float cy) {
        int dark = Color.parseColor("#5B6472");
        double r = CubeBox.GRILL_BAR_D_CM / 2.0;
        // Barra larga que atraviesa los dos PTR (al centro del fondo) y manivela del lado derecho: baja y sale.
        addCylW(out, 'x', g.barY, 0.0, r, g.barX0, g.barX1, dark, rx, ry, scale, cx, cy);
        addSphereW(out, g.barX1, g.barY, 0.0, r, dark, rx, ry, scale, cx, cy);
        addCylW(out, 'y', g.barX1, 0.0, r, g.barY - CubeBox.CRANK_DROP_CM, g.barY, dark, rx, ry, scale, cx, cy);
        addSphereW(out, g.barX1, g.barY - CubeBox.CRANK_DROP_CM, 0.0, r, dark, rx, ry, scale, cx, cy);
        addCylW(out, 'x', g.barY - CubeBox.CRANK_DROP_CM, 0.0, r, g.barX1, g.barX1 + CubeBox.CRANK_HANDLE_CM, dark,
                rx, ry, scale, cx, cy);
        // Agarradera de la manivela.
        addCylW(out, 'x', g.barY - CubeBox.CRANK_DROP_CM, 0.0, r * 1.6, g.barX1 + CubeBox.CRANK_HANDLE_CM * 0.35,
                g.barX1 + CubeBox.CRANK_HANDLE_CM, Color.parseColor("#1F2937"), rx, ry, scale, cx, cy);
        // Cadenas: eslabones alternados (uno de frente, el siguiente de canto) a lo largo de cada tramo.
        int link = Color.parseColor("#9CA3AF");
        for (double[][] ch : g.chains) addChain3D(out, ch[0], ch[1], link, rx, ry, scale, cx, cy);
    }

    /** Cadena de a a b: eslabones de 2 cm alternados 90°, cada uno con sus dos lados de alambre. */
    private void addChain3D(List<Quad3D> out, double[] a, double[] b, int col, double rx, double ry, float scale,
                            float cx, float cy) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double dz = b[2] - a[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.5) return;
        double[] u = {dx / len, dy / len, dz / len};
        // Dos perpendiculares al tramo.
        double[] ref = Math.abs(u[1]) < 0.9 ? new double[]{0, 1, 0} : new double[]{1, 0, 0};
        double[] p = cross(u, ref);
        double pl = Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
        p = new double[]{p[0] / pl, p[1] / pl, p[2] / pl};
        double[] q = cross(u, p);
        double step = 1.6;
        int n = Math.max(1, (int) Math.round(len / step));
        double seg = len / n;
        double half = 0.38;
        double wire = 0.12;
        for (int i = 0; i < n; i++) {
            double[] side = (i % 2 == 0) ? p : q;
            double s0 = i * seg - 0.2;
            double s1 = (i + 1) * seg + 0.2;
            for (int k = -1; k <= 1; k += 2) {
                double ox = side[0] * half * k;
                double oy = side[1] * half * k;
                double oz = side[2] * half * k;
                double[] c0 = {a[0] + u[0] * s0 + ox, a[1] + u[1] * s0 + oy, a[2] + u[2] * s0 + oz};
                double[] c1 = {a[0] + u[0] * s1 + ox, a[1] + u[1] * s1 + oy, a[2] + u[2] * s1 + oz};
                addRodW(out, c0, c1, wire, side, col, rx, ry, scale, cx, cy);
            }
        }
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    /** Barrita cuadrada de lado 2*t de c0 a c1 (para los eslabones). */
    private void addRodW(List<Quad3D> out, double[] c0, double[] c1, double t, double[] side, int col,
                         double rx, double ry, float scale, float cx, float cy) {
        double dx = c1[0] - c0[0];
        double dy = c1[1] - c0[1];
        double dz = c1[2] - c0[2];
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-6) return;
        double[] u = {dx / l, dy / l, dz / l};
        double[] v = side;
        double[] w2 = cross(u, v);
        double[][] off = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        double[][] r0 = new double[4][];
        double[][] r1 = new double[4][];
        for (int i = 0; i < 4; i++) {
            double ox = (v[0] * off[i][0] + w2[0] * off[i][1]) * t;
            double oy = (v[1] * off[i][0] + w2[1] * off[i][1]) * t;
            double oz = (v[2] * off[i][0] + w2[2] * off[i][1]) * t;
            r0[i] = project3DWithZ(c0[0] + ox, c0[1] + oy, c0[2] + oz, rx, ry, scale, cx, cy);
            r1[i] = project3DWithZ(c1[0] + ox, c1[1] + oy, c1[2] + oz, rx, ry, scale, cx, cy);
        }
        int edge = Color.parseColor("#374151");
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            double nx = v[0] * (off[i][0] + off[j][0]) + w2[0] * (off[i][1] + off[j][1]);
            double ny = v[1] * (off[i][0] + off[j][0]) + w2[1] * (off[i][1] + off[j][1]);
            double nz = v[2] * (off[i][0] + off[j][0]) + w2[2] * (off[i][1] + off[j][1]);
            out.add(makeQuad(r0[i], r0[j], r1[j], r1[i], lit(col, nx, ny, nz), edge));
        }
    }

    /** true = se esta viendo el cubo desde arriba (para que los botones manejen la parrilla). */
    public boolean isLookingDown() {
        return rotX >= GRILL_VIEW_DEG;
    }

    /** Desde cuantos grados hacia abajo se considera "viendo la parrilla desde arriba". */
    public static final float GRILL_VIEW_DEG = 50f;

    /** Barra del interior del cubo (prisma a lo largo de a-b, ancho 'across', fondo 'nrm'). */
    private void addBar3D(List<Quad3D> out, CubeBox.Bar b, int base, int edge, double rx, double ry, float scale,
                          float cx, float cy) {
        if (b.contour != null && b.contour.length >= 3 && b.pn != null && !b.round) {
            addBarContour3D(out, b, base, edge, rx, ry, scale, cx, cy);
            return;
        }
        double hf = b.face / 2.0;
        double hd = b.depth / 2.0;
        double[][] c = new double[8][];
        int k = 0;
        for (int e = 0; e < 2; e++) {
            double[] p = e == 0 ? b.a : b.b;
            for (int i = 0; i < 4; i++) {
                double sa = (i == 0 || i == 3) ? -hf : hf;
                double sn = (i < 2) ? -hd : hd;
                c[k++] = project3DWithZ(p[0] + b.across[0] * sa + b.nrm[0] * sn, p[1] + b.across[1] * sa + b.nrm[1] * sn,
                        p[2] + b.across[2] * sa + b.nrm[2] * sn, rx, ry, scale, cx, cy);
            }
        }
        // 0..3 = punta a, 4..7 = punta b; 0-1 atras, 2-3 frente.
        double[] nAcross = b.across;
        double[] nN = b.nrm;
        out.add(makeQuad(c[2], c[3], c[7], c[6], lit(base, nN[0], nN[1], nN[2]), edge));
        out.add(makeQuad(c[0], c[1], c[5], c[4], lit(base, -nN[0], -nN[1], -nN[2]), edge));
        out.add(makeQuad(c[1], c[2], c[6], c[5], lit(base, nAcross[0], nAcross[1], nAcross[2]), edge));
        out.add(makeQuad(c[3], c[0], c[4], c[7], lit(base, -nAcross[0], -nAcross[1], -nAcross[2]), edge));
        out.add(makeQuad(c[0], c[1], c[2], c[3], base, edge));
        out.add(makeQuad(c[4], c[5], c[6], c[7], base, edge));
    }

    /**
     * Pieza del interior del cubo con su corte ideal: el contorno (en la cara) se levanta como prisma con el fondo de
     * la pieza, centrado en el plano de la cara.
     */
    private void addBarContour3D(List<Quad3D> out, CubeBox.Bar b, int base, int edge, double rx, double ry,
                                 float scale, float cx, float cy) {
        double[][] poly = b.contour;
        int n = poly.length;
        double hd = b.depth / 2.0;
        double[] nN = b.nrm;
        double[][] f = new double[n][];
        double[][] k = new double[n][];
        double[][] w = new double[n][];
        for (int i = 0; i < n; i++) {
            w[i] = b.pn.at(poly[i][0], poly[i][1]);
            f[i] = project3DWithZ(w[i][0] + nN[0] * hd, w[i][1] + nN[1] * hd, w[i][2] + nN[2] * hd, rx, ry, scale, cx, cy);
            k[i] = project3DWithZ(w[i][0] - nN[0] * hd, w[i][1] - nN[1] * hd, w[i][2] - nN[2] * hd, rx, ry, scale, cx, cy);
        }
        int front = lit(base, nN[0], nN[1], nN[2]);
        int back = lit(base, -nN[0], -nN[1], -nN[2]);
        if (n == 4) {
            out.add(makeQuad(f[0], f[1], f[2], f[3], front, edge));
            out.add(makeQuad(k[0], k[1], k[2], k[3], back, edge));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(f[0], f[i], f[i + 1], f[i + 1], front, front));
                out.add(makeQuad(k[0], k[i], k[i + 1], k[i + 1], back, back));
            }
        }
        // Orden del contorno (para que la normal de cada lado apunte hacia afuera).
        double area = 0.0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += poly[i][0] * poly[j][1] - poly[j][0] * poly[i][1];
        }
        double sg = area >= 0.0 ? 1.0 : -1.0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ex = poly[j][0] - poly[i][0];
            double ey = poly[j][1] - poly[i][1];
            if (Math.hypot(ex, ey) < 1e-6) continue;
            // Normal hacia afuera en la cara (ey, -ex) * sg, llevada al mundo.
            double ox = ey * sg, oy = -ex * sg;
            double[] wn = {b.pn.ex[0] * ox + b.pn.ey[0] * oy, b.pn.ex[1] * ox + b.pn.ey[1] * oy,
                    b.pn.ex[2] * ox + b.pn.ey[2] * oy};
            out.add(makeQuad(f[i], f[j], k[j], k[i], lit(base, wn[0], wn[1], wn[2]), edge));
        }
    }

    private void drawHelicalStair(Canvas canvas, int w, int h) {
        double R = model.helDiamCm / 2.0;
        double L = model.helPoleLenCm;
        double pt = model.plateThickCm;
        double rise = model.helRiseCm;
        int n = Math.max(1, model.helSteps);
        HelicalRail.Data rd = model.helRailData;
        double topH = HelicalRail.topHeight(model);
        double yMid = topH / 2.0;
        double maxDim = Math.max(model.helDiamCm, topH + 20.0 - pt);
        float scale = (float) (Math.min(w, h) * 0.8 / maxDim) * zoom;
        float cx = w / 2f + panX;
        float cy = h / 2f + 12f + panY;
        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);
        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;
        this.lastRx = rx;
        this.lastRy = ry;
        helYMid = yMid;

        double tl = Math.max(model.helThickCm, 0.15);
        double leg = Math.max(model.helLegCm, tl + 0.2);
        double half = Math.toRadians(model.helStepAngleDeg / 2.0);
        double s = Math.sin(half);
        double c = Math.cos(half);
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        // Giro entre peldaños (con el traslape de los postes de union, si los hay).
        double theta = Math.toRadians(model.helTurnDeg > 0.0 ? model.helTurnDeg : model.helStepAngleDeg);

        // Colores de siempre, o el color de pintura elegido en cada seccion.
        int[] fc = paintTriple(model.paintFrameColor, "#CBD5E1", "#64748B", "#1E293B");
        int[] bc = paintTriple(model.paintInfillColor, "#FBBF24", "#B45309", "#451A03");
        int[] lc = paintTriple(model.paintLinkColor, "#93C5FD", "#2563EB", "#172554");
        int[] hc = paintTriple(model.paintHandColor, "#F1F5F9", "#94A3B8", "#1E293B");
        // Esquina rolada: los postes son de la misma pieza/material que el pasamanos (mismo color).
        int[] pc = (rd != null && rd.style == 1) ? hc : paintTriple(model.paintPostColor, "#E2E8F0", "#94A3B8", "#1E293B");
        int[] rc = paintTriple(model.paintBarColor, "#F1F5F9", "#94A3B8", "#1E293B");
        int[] polc = paintTriple(model.paintPoleColor, "#E2E8F0", "#94A3B8", "#334155");
        int cFrameTop = fc[0];
        int cFrameSide = fc[1];
        int cFrameEdge = fc[2];
        int cBarTop = bc[0];
        int cBarSide = bc[1];
        int cBarEdge = bc[2];
        int cLinkTop = lc[0];
        int cLinkSide = lc[1];
        int cLinkEdge = lc[2];
        int cPostTop = pc[0];
        int cPostSide = pc[1];
        int cPostEdge = pc[2];
        int cRailTop = rc[0];
        int cRailSide = rc[1];
        int cRailEdge = rc[2];

        List<Quad3D> quads = new ArrayList<>();

        // Placa de anclaje y poste central.
        curPick = pickId(P_POLE, 0);
        double pw = rho + GeometryEngine.HEL_PLATE_OVERHANG_CM;
        addSolidXZ(quads, new double[][]{{-pw, -pw}, {pw, -pw}, {pw, pw}, {-pw, pw}}, 0.0, pt, yMid,
                rx, ry, scale, cx, cy, Color.parseColor("#94A3B8"), Color.parseColor("#475569"), Color.parseColor("#0F172A"));
        int facets = 16;
        double[][] circ = new double[facets][];
        for (int i = 0; i < facets; i++) {
            double a = 2.0 * Math.PI * i / facets;
            circ[i] = new double[]{rho * Math.cos(a), rho * Math.sin(a)};
        }
        addSolidXZ(quads, circ, pt, pt + L, yMid, rx, ry, scale, cx, cy, polc[0], polc[1], polc[2]);

        boolean inv = model.helAngleInverted;
        // Cada peldaño: mismo marco e interior, girado y subido.
        for (int i = 1; i <= n; i++) {
            double phi = Math.toRadians(-90.0) + (i - 1) * theta;
            double yTop = i * rise;
            // Angulo de siempre: la cara ancha arriba y el ala angosta cuelga hacia abajo por el borde exterior.
            // Angulo invertido: la cara plana abajo y el ala (pestaña) sube en vertical por el borde exterior.
            double fB = inv ? yTop - leg : yTop - tl;
            double fT = inv ? yTop - leg + tl : yTop;
            double yL = inv ? yTop - leg + tl : yTop - leg;
            double yLt = inv ? yTop : yTop - tl;
            curPick = pickId(P_STEP, i);
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                if (seg.slices != null && !seg.slices.isEmpty()) {
                    // Pieza curva (frente curvo): por tramos, sin lineas intermedias raras.
                    for (double[][] sl : seg.slices) {
                        addSolidXZ(quads, stepPoly(sl, phi), fB, fT, yMid, rx, ry, scale, cx, cy,
                                cFrameTop, cFrameSide, cFrameSide);
                    }
                    continue;
                }
                if (seg.contour2D == null || seg.contour2D.length < 3) continue;
                addSolidXZ(quads, stepPoly(seg.contour2D, phi), fB, fT, yMid, rx, ry, scale, cx, cy,
                        cFrameTop, cFrameSide, cFrameEdge);
            }
            // Ala de cada lado: del frente hasta la punta plana (base del peldaño contra el tubo).
            double hbE = model.helEndHalfCm > 0.0 ? model.helEndHalfCm : rho * s;
            double ybE = model.helEndHalfCm > 0.0 ? rho : rho * c;
            double lx = R * s - hbE;
            double ly = R * c - ybE;
            double ll = Math.max(1e-6, Math.hypot(lx, ly));
            double lnx = -ly / ll;
            double lny = lx / ll;
            double[][] rightLeg = {{R * s, R * c}, {hbE, ybE},
                    {hbE + tl * lnx, ybE + tl * lny}, {R * s + tl * lnx, R * c + tl * lny}};
            double[][] leftLeg = {{-R * s, R * c}, {-(R * s + tl * lnx), R * c + tl * lny},
                    {-(hbE + tl * lnx), ybE + tl * lny}, {-hbE, ybE}};
            addSolidXZ(quads, stepPoly(rightLeg, phi), yL, yLt, yMid, rx, ry, scale, cx, cy,
                    cFrameTop, cFrameSide, cFrameEdge);
            addSolidXZ(quads, stepPoly(leftLeg, phi), yL, yLt, yMid, rx, ry, scale, cx, cy,
                    cFrameTop, cFrameSide, cFrameEdge);
            if (model.helFrontCurved) {
                // Frente curvo: el ala sigue el arco del diametro.
                int kk = 16;
                for (int k = 0; k < kk; k++) {
                    double a0 = -half + 2.0 * half * k / kk;
                    double a1 = -half + 2.0 * half * (k + 1) / kk;
                    double[][] q = {{R * Math.sin(a0), R * Math.cos(a0)}, {R * Math.sin(a1), R * Math.cos(a1)},
                            {(R - tl) * Math.sin(a1), (R - tl) * Math.cos(a1)}, {(R - tl) * Math.sin(a0), (R - tl) * Math.cos(a0)}};
                    addSolidXZ(quads, stepPoly(q, phi), yL, yLt, yMid, rx, ry, scale, cx, cy,
                            cFrameTop, cFrameSide, cFrameSide);
                }
            } else {
                double[][] frontLeg = {{-R * s, R * c}, {R * s, R * c}, {R * s, R * c - tl}, {-R * s, R * c - tl}};
                addSolidXZ(quads, stepPoly(frontLeg, phi), yL, yLt, yMid, rx, ry, scale, cx, cy,
                        cFrameTop, cFrameSide, cFrameEdge);
            }
            // Interior: siempre por dentro de los angulos.
            //  - Solera: a ras con la orilla de arriba de las pestañas (angulo de siempre: a ras de la cara ancha;
            //    angulo invertido: a ras de la orilla de arriba de la pestaña vertical).
            //  - Otros perfiles: angulo de siempre = por debajo de la cara ancha, hasta el ala que cuelga;
            //    angulo invertido = apoyados sobre la cara plana, hasta la pestaña vertical.
            curPick = pickId(P_INFILL, i);
            for (ProjectModel.CutPiece seg : model.innerSegments) {
                double bd = Math.max(model.depthOf(seg), 0.3);
                double[][] poly = seg.contour2D;
                if (poly == null || poly.length < 3) {
                    double dx = seg.x2 - seg.x1;
                    double dy = seg.y2 - seg.y1;
                    double len = Math.hypot(dx, dy);
                    if (len < 0.1) continue;
                    double hf = Math.max(model.faceOf(seg), 0.3) / 2.0;
                    double nx = -dy / len * hf;
                    double ny = dx / len * hf;
                    poly = new double[][]{{seg.x1 + nx, seg.y1 + ny}, {seg.x2 + nx, seg.y2 + ny},
                            {seg.x2 - nx, seg.y2 - ny}, {seg.x1 - nx, seg.y1 - ny}};
                }
                boolean flat = (seg.spec != null) ? seg.spec.solera : (seg.alt ? model.altSolera : model.infillSolera);
                double z0;
                double z1;
                if (inv) {
                    if (flat) {
                        // A ras de la orilla de arriba de las pestañas (si es mas gruesa que el hueco, se apoya en la cara plana).
                        z1 = Math.max(yTop, fT + bd);
                        z0 = z1 - bd;
                    } else {
                        z0 = fT;
                        z1 = fT + bd;
                    }
                } else {
                    z1 = flat ? yTop : yLt;
                    z0 = z1 - bd;
                }
                addSolidXZ(quads, stepPoly(poly, phi), z0, z1, yMid, rx, ry, scale, cx, cy,
                        cBarTop, cBarSide, cBarEdge);
            }
            if (rd != null) {
                // Poste de union: de la esquina trasera de este escalon al escalon de abajo.
                if (rd.linkOn && i >= 2 && rd.linkPoly != null) {
                    curPick = pickId(P_LINK, i);
                    addSolidXZ(quads, stepPoly(rd.linkPoly, phi), yTop + rd.linkBotOff, yTop + rd.linkTopOff, yMid,
                            rx, ry, scale, cx, cy, cLinkTop, cLinkSide, cLinkEdge);
                }
                // Postes del pasamanos de este escalon (esquina e intermedios; enteros o en tramos entre barandas).
                if (rd.railOn) {
                    curPick = pickId(P_RPOST, 0);
                    for (HelicalRail.Post hp : rd.posts) {
                        if (hp.step != i || hp.poly == null) continue;
                        for (double[] sg : hp.segs) {
                            // Puntas contra la baranda / pasamanos inclinado: cortadas a su inclinacion.
                            double sb = sg.length > 2 ? sg[2] * hp.slope : 0.0;
                            double st = sg.length > 3 ? sg[3] * hp.slope : 0.0;
                            addSolidXZ(quads, stepPoly(hp.poly, phi), yTop + sg[0], yTop + sg[1], sb, st, yMid,
                                    rx, ry, scale, cx, cy, cPostTop, cPostSide, cPostEdge);
                        }
                    }
                }
            }
        }

        // Barandas inclinadas (roladas, de la primera a la ultima esquina) y pasamanos (rolado o escalonado).
        if (rd != null && rd.railOn) {
            double a0 = Math.toRadians(-90.0) - rd.postBeta - rd.extRad;
            double a1 = rd.railEndAngle(); // hasta el poste del final (final del ultimo escalon)
            double h0 = rise - rd.extRad * rd.risePerRad;
            curPick = pickId(P_BAR, 0);
            for (HelicalRail.Helix b : rd.bars) {
                addHelixSweep(quads, b, a0, a1, h0, rd.risePerRad, yMid, rx, ry, scale, cx, cy,
                        cRailTop, cRailSide, cRailEdge);
            }
            // Barandas en tramos cortos rectos de poste a poste (puntas a plomo contra las caras de los postes).
            for (HelicalRail.ShortBar sb : rd.shortList) {
                addShortBar(quads, sb, yMid, rx, ry, scale, cx, cy, cRailTop, cRailSide, cRailEdge);
            }
            curPick = pickId(P_HAND, 0);
            if (rd.style == 0 && rd.handrail != null) {
                addHelixSweep(quads, rd.handrail, a0, a1, h0, rd.risePerRad, yMid, rx, ry, scale, cx, cy,
                        hc[0], hc[1], hc[2]);
            } else if (rd.style == 1) {
                // Una pieza por escalon: poste, esquina rolada y horizontal con corte recto.
                for (List<double[]> piece : rd.roundPieces(rise)) {
                    addPathSweep(quads, piece, rd.handW, rd.handV, rd.handRound, rd.bendRadius,
                            yMid, rx, ry, scale, cx, cy, hc[0], hc[1], hc[2]);
                }
            } else {
                addPathSweep(quads, rd.steppedPath(rise), rd.handW, rd.handV, rd.handRound,
                        0.0, yMid, rx, ry, scale, cx, cy, hc[0], hc[1], hc[2]);
            }
        }

        // Puertas de la escalera (al inicio y / o arriba): marco, relleno, bisagras y chapa.
        if (rd != null) {
            for (HelicalRail.DoorPart dp : rd.doorParts) {
                double phi = Math.toRadians(-90.0) + (dp.step - 1) * theta;
                int col;
                switch (dp.part) {
                    case StairDoor.PART_FRAME: curPick = pickId(P_DOOR, dp.which); col = SD_FRAME; break;
                    case StairDoor.PART_INFILL: curPick = pickId(P_DOOR, dp.which); col = SD_INFILL; break;
                    case StairDoor.PART_HINGE: curPick = pickId(P_DHINGE, dp.which); col = SD_HINGE; break;
                    default: curPick = pickId(P_DLOCK, dp.which); col = SD_LOCK; break;
                }
                addSolidXZ(quads, stepPoly(dp.poly, phi), dp.z0, dp.z1, yMid, rx, ry, scale, cx, cy,
                        col, darker(col), Color.parseColor("#0F172A"));
            }
        }
        curPick = 0;
        helTheta = theta;
        drawZBuffered(canvas, quads, w, h);
        drawStairDoorDrag(canvas);
        if (!stairBrushPts.isEmpty()) {
            Path path = new Path();
            for (int i = 0; i < stairBrushPts.size(); i++) {
                float[] q = stairBrushPts.get(i);
                if (i == 0) path.moveTo(q[0], q[1]);
                else path.lineTo(q[0], q[1]);
            }
            canvas.drawPath(path, brushPaint);
        }

        String hud = brushMode ? "PINCEL: dibuja sobre un peldaño = relleno (a lo largo o a lo ancho)"
                : zoom > 1.01f ? String.format(Locale.US, "Zoom x%.1f · 1 dedo = mover · toca una pieza · 2 toques = menú", zoom)
                : String.format(Locale.US, "Escalera helicoidal | %d peldaños | giro %.1f° c/u · 2 toques = menú",
                n, Math.toDegrees(theta));
        canvas.drawText(hud, 18f, 42f, textPaint);
        Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
        hp.setColor(Color.parseColor("#38BDF8"));
        hp.setTextSize(26f);
        String low = "Poste " + LocalizationHelper.formatShortLength(L, model.unitSystem)
                + " | Ø " + LocalizationHelper.formatShortLength(model.helDiamCm, model.unitSystem)
                + " | Sube " + LocalizationHelper.formatShortLength(rise, model.unitSystem) + " por peldaño";
        canvas.drawText(low, 18f, h - 22f, hp);
    }

    // ---- Escalera recta: pincel de postes verticales, borrar postes y arrastrar el pasamanos ----

    /** Avisa a la pantalla principal que el pasamanos se arrastro a otro lado (1 = izquierdo, 2 = derecho). */
    public interface OnRailSide {
        void side(int opt);
    }

    private OnRailSide onRailSide;
    private double stairYMid, stairZOff;
    private final List<float[]> stairBrushPts = new ArrayList<>();
    private boolean railDragging;

    public void setOnRailSide(OnRailSide l) {
        this.onRailSide = l;
    }

    /** Se toco el pasamanos de la escalera recta (los botones de cantidad pasan a ser del pasamanos). */
    private Runnable onRailTouched;

    public void setOnRailTouched(Runnable r) {
        this.onRailTouched = r;
    }

    /** Punto de la escalera recta {x, avance, altura} del tramo seg en la pantalla. */
    private float[] stairToScreen(int seg, double x, double X, double Z) {
        double[] w = stairWorld(seg, x, X);
        return project3D(w[0], Z - stairYMid, w[1], lastRx, lastRy, lastScale, lastCx, lastCy);
    }

    private float[] stairToScreen(double x, double X, double Z) {
        return stairToScreen(0, x, X, Z);
    }

    /** {x 3D, z 3D} de un punto de la escalera recta (con la vuelta del segundo tramo). */
    private double[] stairWorld(int seg, double x, double X) {
        StraightStair.Data d = model.straightData;
        double[] p = StraightStair.toPlan(d, seg, X, x);
        double[] bb = StraightStair.planBounds(d);
        return new double[]{p[1] - (bb[2] + bb[3]) / 2.0, stairZOff - p[0]};
    }

    /** Lado (-1 / 1) de la escalera mas cerca de un punto de la pantalla (por el centro de cada zanca). */
    private int nearestStairSide(float sx, float sy) {
        StraightStair.Data d = model.straightData;
        double X = d.stepX(Math.max(1, d.twoFlights() ? d.landK / 2 : d.n / 2));
        double Z = d.zc0 + X * d.tanA;
        float[] l = stairToScreen(-d.W / 2.0, X, Z);
        float[] r = stairToScreen(d.W / 2.0, X, Z);
        return Math.hypot(sx - l[0], sy - l[1]) <= Math.hypot(sx - r[0], sy - r[1]) ? -1 : 1;
    }

    /** Lado (-1 / 1) de la escalera que se esta viendo (el que queda hacia el frente de la vista). */
    private int facingStairSide() {
        StraightStair.Data d = model.straightData;
        double X = d.stepX(Math.max(1, d.twoFlights() ? d.landK / 2 : d.n / 2));
        double Z = d.zc0 + X * d.tanA;
        double[] wl = stairWorld(0, -d.W / 2.0, X);
        double[] wr = stairWorld(0, d.W / 2.0, X);
        double[] l = project3DWithZ(wl[0], Z - stairYMid, wl[1], lastRx, lastRy, lastScale, lastCx, lastCy);
        double[] r = project3DWithZ(wr[0], Z - stairYMid, wr[1], lastRx, lastRy, lastScale, lastCx, lastCy);
        // Mas grande = mas cerca de quien ve (como el z-buffer).
        return l[2] >= r[2] ? -1 : 1;
    }

    /** Pincel en la escalera recta: una linea de un lado = grupo de postes verticales de ese lado. */
    /** Peldaño sobre el que se esta dibujando con el pincel (0 = ninguno) y el resaltado de antes. */
    private int stepBrush = 0;
    private int[][] brushHlSaved;
    private double helYMid, helTheta;

    /** Empieza un trazo: si cae sobre un peldaño, se resalta su marco y el trazo sera su relleno. */
    private void beginStepBrush(MotionEvent e) {
        int id = pickAt(e.getX(), e.getY());
        int k = pickKind(id);
        stepBrush = (k == P_STEP || k == P_INFILL) ? pickAux(id) : 0;
        if (stepBrush > 0) {
            brushHlSaved = highlight;
            highlight = new int[][]{{P_STEP, stepBrush}};
        }
    }

    /** Termina un trazo sobre un peldaño: el relleno va a lo largo del fondo o a lo largo del peldaño. */
    private void endStepBrush() {
        if (stepBrush > 0 && stairBrushPts.size() >= 2 && onStepInfill != null) {
            float[] a = stairBrushPts.get(0);
            float[] b = stairBrushPts.get(stairBrushPts.size() - 1);
            float[][] ax = stepAxesScreen(stepBrush);
            if (ax != null) {
                double dx = b[0] - a[0], dy = b[1] - a[1];
                double dl = Math.max(1e-6, Math.hypot(dx, dy));
                double lx = ax[1][0] - ax[0][0], ly = ax[1][1] - ax[0][1];
                double fx = ax[2][0] - ax[0][0], fy = ax[2][1] - ax[0][1];
                double cl = Math.abs(dx * lx + dy * ly) / (dl * Math.max(1e-6, Math.hypot(lx, ly)));
                double cf = Math.abs(dx * fx + dy * fy) / (dl * Math.max(1e-6, Math.hypot(fx, fy)));
                onStepInfill.drawn(cf >= cl);
            }
        }
        if (brushHlSaved != null) {
            highlight = brushHlSaved;
            brushHlSaved = null;
        }
        stepBrush = 0;
    }

    /** Centro del peldaño k, un punto a lo largo del peldaño y uno hacia el fondo, en la pantalla. */
    private float[][] stepAxesScreen(int k) {
        if (model.shape.isStraightStair()) {
            StraightStair.Data d = model.straightData;
            if (d == null || k < 1 || k > d.n) return null;
            int sg = d.segOf(k);
            double X = d.stepX(k) + d.stepDepth / 2.0;
            double Z = d.stepZ(k);
            return new float[][]{stairToScreen(sg, 0.0, X, Z), stairToScreen(sg, 10.0, X, Z), stairToScreen(sg, 0.0, X + 10.0, Z)};
        }
        if (model.shape.isHelical()) {
            double half = Math.toRadians(model.helStepAngleDeg / 2.0);
            double R = model.helDiamCm / 2.0;
            double y0 = (R * Math.cos(half) + GeometryEngine.HEL_POLE_OD_CM / 2.0) / 2.0;
            double phi = Math.toRadians(-90.0) + (k - 1) * helTheta;
            double yTop = k * model.helRiseCm - helYMid;
            double[] c = stepToPlan(0.0, y0, phi);
            double[] l = stepToPlan(10.0, y0, phi);
            double[] f = stepToPlan(0.0, y0 + 10.0, phi);
            return new float[][]{project3D(c[0], yTop, c[1], lastRx, lastRy, lastScale, lastCx, lastCy),
                    project3D(l[0], yTop, l[1], lastRx, lastRy, lastScale, lastCx, lastCy),
                    project3D(f[0], yTop, f[1], lastRx, lastRy, lastScale, lastCx, lastCy)};
        }
        return null;
    }

    /** Helicoidal con el pincel: solo se dibuja sobre los peldaños (su relleno). */
    private boolean handleHelicalBrush(MotionEvent e) {
        int act = e.getAction();
        if (act == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            stairBrushPts.clear();
            stairBrushPts.add(new float[]{e.getX(), e.getY()});
            beginStepBrush(e);
            invalidate();
        } else if (act == MotionEvent.ACTION_MOVE) {
            stairBrushPts.add(new float[]{e.getX(), e.getY()});
            invalidate();
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            if (act == MotionEvent.ACTION_UP) endStepBrush();
            else stepBrush = 0;
            stairBrushPts.clear();
            invalidate();
        }
        return true;
    }

    private boolean handleStairBrush(MotionEvent e) {
        int act = e.getAction();
        if (act == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            stairBrushPts.clear();
            stairBrushPts.add(new float[]{e.getX(), e.getY()});
            beginStepBrush(e);
            invalidate();
        } else if (act == MotionEvent.ACTION_MOVE) {
            stairBrushPts.add(new float[]{e.getX(), e.getY()});
            invalidate();
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            if (stepBrush > 0) {
                // Sobre un peldaño: es su relleno (no postes).
                if (act == MotionEvent.ACTION_UP) endStepBrush();
                else stepBrush = 0;
                stairBrushPts.clear();
                invalidate();
                return true;
            }
            if (stairBrushPts.size() >= 2) {
                float mx = 0f, my = 0f;
                for (float[] q : stairBrushPts) {
                    mx += q[0];
                    my += q[1];
                }
                mx /= stairBrushPts.size();
                my /= stairBrushPts.size();
                float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
                for (float[] q : stairBrushPts) {
                    minX = Math.min(minX, q[0]);
                    maxX = Math.max(maxX, q[0]);
                    minY = Math.min(minY, q[1]);
                    maxY = Math.max(maxY, q[1]);
                }
                ProjectModel.CustomStroke st = new ProjectModel.CustomStroke();
                // Linea vertical = postes verticales al piso; linea horizontal = postes horizontales a la pared.
                // (Zanca central: solo postes horizontales a los lados.)
                boolean central = model.straightData.central();
                st.cubeFace = !central && (maxY - minY) >= (maxX - minX) ? StraightStair.STROKE_VPOST
                        : StraightStair.STROKE_HPOST;
                // Siempre del lado de la escalera que se esta viendo.
                st.stairSide = facingStairSide();
                st.copies = model.straightData.n >= 4 ? 2 : 1;
                st.pointsCm.add(new double[]{0.0, 0.0});
                st.pointsCm.add(new double[]{0.0, 1.0});
                model.customStrokes.add(st);
                model.activeStrokeIndex = model.customStrokes.size() - 1;
            }
            stairBrushPts.clear();
            if (onStrokeFinished != null) onStrokeFinished.run();
            invalidate();
        }
        return true;
    }

    /** Borrar en la escalera recta: el poste de anclaje o poste vertical mas cercano al toque. */
    private void tryDeleteStairPost(float sx, float sy) {
        StraightStair.Data d = model.straightData;
        StraightStair.Solid best = null;
        double bestD = 44.0;
        for (StraightStair.Solid so : d.solids) {
            if (so.kind != StraightStair.K_ANCHOR && so.kind != StraightStair.K_VPOST
                    && so.kind != StraightStair.K_HPOST) continue; // (los del descanso no se borran)
            double X = 0.0, Z = 0.0;
            for (double[] q : so.side2) {
                X += q[0];
                Z += q[1];
            }
            X /= so.side2.length;
            Z /= so.side2.length;
            float[] c = stairToScreen(so.seg, (so.x0 + so.x1) / 2.0, X, Z);
            double dd = Math.hypot(sx - c[0], sy - c[1]);
            if (dd < bestD) {
                bestD = dd;
                best = so;
            }
        }
        if (best == null) return;
        if (best.kind == StraightStair.K_ANCHOR) {
            String k = best.side + ":" + best.num + ";";
            if (model.stairAnchorSkip == null) model.stairAnchorSkip = "";
            if (!model.stairAnchorSkip.contains(k)) model.stairAnchorSkip += k;
        } else if (best.stroke >= 0 && best.stroke < model.customStrokes.size()) {
            ProjectModel.CustomStroke st = model.customStrokes.get(best.stroke);
            if (!st.skippedIndices.contains(best.member)) st.skippedIndices.add(best.member);
            model.activeStrokeIndex = best.stroke;
        }
        if (onPostDeleted != null) onPostDeleted.run();
        else GeometryEngine.calculate(model);
        invalidate();
    }

    /** Arrastrar el pasamanos (de un solo lado) al otro lado de la escalera. true = el toque fue para eso. */
    private boolean handleRailDrag(MotionEvent e) {
        StraightStair.Data d = model.straightData;
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            railDragging = false;
            if (d.railSides.isEmpty()) return false;
            double best = 40.0;
            for (StraightStair.Sweep w : d.sweeps) {
                if (w.kind != StraightStair.K_HAND) continue;
                for (int i = 0; i + 1 < w.pts.size(); i++) {
                    double[] a = w.pts.get(i);
                    double[] b = w.pts.get(i + 1);
                    float[] pa = stairToScreen(w.seg, a[0], a[1], a[2]);
                    float[] pb = stairToScreen(w.seg, b[0], b[1], b[2]);
                    best = Math.min(best, distPointToSegmentPx(e.getX(), e.getY(), pa[0], pa[1], pb[0], pb[1]));
                }
            }
            if (best >= 40.0) return false;
            if (onRailTouched != null) onRailTouched.run();
            // Con un pasamanos de cada lado ya no hay a donde arrastrarlo (el toque solo lo elige).
            if (d.railSides.size() != 1) return false;
            railDragging = true;
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (!railDragging) return false;
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            railDragging = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            int s = nearestStairSide(e.getX(), e.getY());
            int cur = d.railSides.get(0);
            // Solo si de verdad se arrastro (un toque solo elige el pasamanos).
            if (act == MotionEvent.ACTION_UP && tapMoved && s != cur && onRailSide != null) onRailSide.side(s < 0 ? 1 : 2);
        }
        return true;
    }

    /**
     * Escalera recta con zancas laterales: los peldaños (el mismo peldaño editado: marco de angulo e interior) uno tras
     * otro subiendo hacia atras, entre las dos zancas (canal en C o PTR) cortadas a nivel y a plomo.
     */
    private void drawStraightStair(Canvas canvas, int w, int h) {
        StraightStair.Data d = model.straightData;
        if (d == null) return;
        int n = Math.max(1, d.n);
        double rise = d.rise;
        double H = d.H;
        double yMid = H / 2.0;
        // Lo que ocupa en planta (con dos tramos, el segundo da vuelta): se centra en la vista.
        double[] bb = StraightStair.planBounds(d);
        double zOff = (bb[0] + bb[1]) / 2.0;
        stairYMid = yMid;
        stairZOff = zOff;
        mapD = d;
        mapAOff = (bb[2] + bb[3]) / 2.0;
        double maxDim = Math.max(Math.max(bb[1] - bb[0], H + (d.railSides.isEmpty() ? 0.0 : d.railH)), bb[3] - bb[2]) + 20.0;
        float scale = (float) (Math.min(w, h) * 0.75 / maxDim) * zoom;
        float cx = w / 2f + panX;
        float cy = h / 2f + 12f + panY;
        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);
        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;
        this.lastRx = rx;
        this.lastRy = ry;

        double tl = Math.max(model.helThickCm, 0.15);
        double leg = Math.max(model.helLegCm, tl + 0.2);
        int[] fc = paintTriple(model.paintFrameColor, "#CBD5E1", "#64748B", "#1E293B");
        int[] bc = paintTriple(model.paintInfillColor, "#FBBF24", "#B45309", "#451A03");
        int zBase = Color.parseColor("#94A3B8");
        int zEdge = Color.parseColor("#0F172A");
        List<Quad3D> quads = new ArrayList<>();
        boolean inv = model.helAngleInverted;
        double a = d.stepLen / 2.0;
        double e = d.stepDepth / 2.0;

        for (int i = 1; i <= n; i++) {
            if (i == d.landK) continue; // el descanso se dibuja aparte
            mapSeg = d.segOf(i);
            double zc = d.stepX(i) + e;
            double yTop = d.stepZ(i);
            double fB = inv ? yTop - leg : yTop - tl;
            double fT = inv ? yTop - leg + tl : yTop;
            double yL = inv ? yTop - leg + tl : yTop - leg;
            double yLt = inv ? yTop : yTop - tl;
            curPick = pickId(P_STEP, i);
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                if (seg.contour2D == null || seg.contour2D.length < 3) continue;
                addSolidXZ(quads, mapStep(seg.contour2D, zc, zOff), fB, fT, yMid, rx, ry, scale, cx, cy, fc[0], fc[1], fc[2]);
            }
            // Ala del angulo por las 4 orillas de afuera del peldaño.
            double[][][] legs = {
                    {{-a, e}, {a, e}, {a, e - tl}, {-a, e - tl}},
                    {{-a, -e + tl}, {a, -e + tl}, {a, -e}, {-a, -e}},
                    {{-a, -e}, {-a + tl, -e}, {-a + tl, e}, {-a, e}},
                    {{a - tl, -e}, {a, -e}, {a, e}, {a - tl, e}}};
            for (double[][] lg : legs) {
                addSolidXZ(quads, mapStep(lg, zc, zOff), yL, yLt, yMid, rx, ry, scale, cx, cy, fc[0], fc[1], fc[2]);
            }
            // Interior (como en la helicoidal): por dentro de los angulos.
            curPick = pickId(P_INFILL, i);
            for (ProjectModel.CutPiece seg : model.innerSegments) {
                double bd = Math.max(model.depthOf(seg), 0.3);
                double[][] poly = seg.contour2D;
                if (poly == null || poly.length < 3) {
                    double dx = seg.x2 - seg.x1;
                    double dy = seg.y2 - seg.y1;
                    double len = Math.hypot(dx, dy);
                    if (len < 0.1) continue;
                    double hf = Math.max(model.faceOf(seg), 0.3) / 2.0;
                    double nx = -dy / len * hf;
                    double ny = dx / len * hf;
                    poly = new double[][]{{seg.x1 + nx, seg.y1 + ny}, {seg.x2 + nx, seg.y2 + ny},
                            {seg.x2 - nx, seg.y2 - ny}, {seg.x1 - nx, seg.y1 - ny}};
                }
                boolean flat = (seg.spec != null) ? seg.spec.solera : (seg.alt ? model.altSolera : model.infillSolera);
                double z0;
                double z1;
                if (inv) {
                    if (flat) {
                        z1 = Math.max(yTop, fT + bd);
                        z0 = z1 - bd;
                    } else {
                        z0 = fT;
                        z1 = fT + bd;
                    }
                } else {
                    z1 = flat ? yTop : yLt;
                    z0 = z1 - bd;
                }
                addSolidXZ(quads, mapStep(poly, zc, zOff), z0, z1, yMid, rx, ry, scale, cx, cy, bc[0], bc[1], bc[2]);
            }
        }

        mapSeg = 0;
        curPick = pickId(P_LANDING, 0);
        if (d.twoFlights()) drawLanding(quads, d, zOff, yMid, rx, ry, scale, cx, cy, fc, bc);
        // Zancas (laterales, central o quebrada) y triangulos bajo los peldaños.
        for (StraightStair.Beam bm : d.beams) {
            if (bm.poly == null || bm.poly.length < 3) continue;
            mapSeg = bm.seg;
            int bs = d.central() ? 0 : (bm.y0 + bm.y1 < 0 ? -1 : 1);
            curPick = pickId(bm.kind == StraightStair.Beam.TRIANGLE ? P_TRI : P_STRINGER, bs + 2);
            if (bm.web == 0) {
                addPrismRun(quads, bm.poly, bm.y0, bm.y1, zOff, yMid, rx, ry, scale, cx, cy, zBase, zEdge);
                continue;
            }
            // Canal en C: el alma de un lado y las alas por las orillas paralelas al eje de la pieza.
            double w0 = bm.web < 0 ? bm.y0 : bm.y1 - d.t;
            double w1 = bm.web < 0 ? bm.y0 + d.t : bm.y1;
            addPrismRun(quads, bm.poly, w0, w1, zOff, yMid, rx, ry, scale, cx, cy, zBase, zEdge);
            double ux = Math.cos(Math.toRadians(bm.axisDeg));
            double uz = Math.sin(Math.toRadians(bm.axisDeg));
            double gx = 0.0, gz = 0.0;
            for (double[] q : bm.poly) {
                gx += q[0];
                gz += q[1];
            }
            gx /= bm.poly.length;
            gz /= bm.poly.length;
            int np = bm.poly.length;
            for (int k = 0; k < np; k++) {
                double[] pa = bm.poly[k];
                double[] pb = bm.poly[(k + 1) % np];
                double ex = pb[0] - pa[0];
                double ez = pb[1] - pa[1];
                double el = Math.hypot(ex, ez);
                if (el < 0.5 || Math.abs(ex * uz - ez * ux) / el > 0.02) continue;
                // Normal hacia adentro de la pieza.
                double nx = -uz;
                double nz = ux;
                if ((gx - pa[0]) * nx + (gz - pa[1]) * nz < 0) {
                    nx = -nx;
                    nz = -nz;
                }
                double[][] fl = {pa, pb, {pb[0] + nx * d.t, pb[1] + nz * d.t}, {pa[0] + nx * d.t, pa[1] + nz * d.t}};
                addPrismRun(quads, fl, bm.y0, bm.y1, zOff, yMid, rx, ry, scale, cx, cy, zBase, zEdge);
            }
        }

        // Postes de anclaje, postes verticales, placas y barandal.
        int[] pc = paintTriple(model.paintPostColor, "#E2E8F0", "#94A3B8", "#1E293B");
        int[] hc = paintTriple(model.paintHandColor, "#F1F5F9", "#94A3B8", "#1E293B");
        int[] rc = paintTriple(model.paintBarColor, "#F1F5F9", "#94A3B8", "#1E293B");
        int anchorBase = Color.parseColor("#7DD3FC");
        int plateBase = Color.parseColor("#64748B");
        for (StraightStair.Solid so : d.solids) {
            int base = so.kind == StraightStair.K_PLATE ? plateBase
                    : so.kind == StraightStair.K_RPOST ? pc[0] : anchorBase;
            if (StraightStair.doorKind(so.kind)) {
                base = so.kind == StraightStair.K_DOOR ? SD_FRAME : so.kind == StraightStair.K_DINF ? SD_INFILL
                        : so.kind == StraightStair.K_DHINGE ? SD_HINGE : SD_LOCK;
            }
            mapSeg = so.seg;
            switch (so.kind) {
                case StraightStair.K_DOOR:
                case StraightStair.K_DINF: curPick = pickId(P_DOOR, so.num); break;
                case StraightStair.K_DHINGE: curPick = pickId(P_DHINGE, so.num); break;
                case StraightStair.K_DLOCK: curPick = pickId(P_DLOCK, so.num); break;
                case StraightStair.K_RPOST: curPick = pickId(P_RPOST, so.side + 2); break;
                case StraightStair.K_ANCHOR: curPick = pickId(P_ANCHOR, so.side + 2); break;
                case StraightStair.K_VPOST: curPick = pickId(P_VPOST, so.stroke); break;
                case StraightStair.K_HPOST: curPick = pickId(P_HPOST, so.stroke); break;
                case StraightStair.K_LPOST: curPick = pickId(P_LPOST, 0); break;
                default: curPick = pickId(P_PLATE, so.side + 2); break;
            }
            addPrismRun(quads, so.side2, so.x0, so.x1, zOff, yMid, rx, ry, scale, cx, cy, base, zEdge);
        }
        for (StraightStair.Sweep sw : d.sweeps) {
            mapSeg = sw.seg;
            curPick = pickId(sw.kind == StraightStair.K_HAND ? P_HAND : P_BAR, sw.side + 2);
            List<double[]> raw = new ArrayList<>();
            for (double[] q : sw.pts) {
                double[] wp = mapPt(q[1], q[0], zOff);
                raw.add(new double[]{wp[0], wp[1], q[2]});
            }
            int[] col = sw.kind == StraightStair.K_HAND ? hc : rc;
            if (sw.seg == 1) {
                // Descanso: el camino da vuelta en planta; la seccion se orienta con la vertical.
                addPathSweepDir(quads, raw, sw.v, sw.w, sw.round, sw.bend, yMid, rx, ry, scale, cx, cy,
                        col[0], col[1], col[2], new double[]{0.0, 1.0, 0.0});
            } else {
                double[] od = mapDir(0.0, 1.0);
                addPathSweepDir(quads, raw, sw.w, sw.v, sw.round, sw.bend, yMid, rx, ry, scale, cx, cy,
                        col[0], col[1], col[2], new double[]{od[0], 0.0, od[1]});
            }
        }
        mapSeg = 0;
        mapD = null;
        curPick = 0;

        drawZBuffered(canvas, quads, w, h);
        drawStairDoorDrag(canvas);
        if (!stairBrushPts.isEmpty()) {
            Path path = new Path();
            for (int i = 0; i < stairBrushPts.size(); i++) {
                float[] q = stairBrushPts.get(i);
                if (i == 0) path.moveTo(q[0], q[1]);
                else path.lineTo(q[0], q[1]);
            }
            canvas.drawPath(path, brushPaint);
        }
        String hud = brushMode ? "PINCEL: sobre un peldaño = relleno · a un lado: vertical = postes al piso, horizontal = a la pared"
                : deletePostMode ? "BORRAR: toca el poste que quieras quitar"
                : zoom > 1.01f ? String.format(Locale.US, "Zoom x%.1f · 1 dedo = mover · toca una pieza · 2 toques = menú", zoom)
                : String.format(Locale.US, "Escalera recta | %d peldaños | %.0f° · toca una pieza · 2 toques = menú",
                n, d.angleDeg);
        canvas.drawText(hud, 18f, 42f, textPaint);
        Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
        hp.setColor(Color.parseColor("#38BDF8"));
        hp.setTextSize(26f);
        String low = "Altura " + LocalizationHelper.formatShortLength(H, model.unitSystem)
                + " | Sube " + LocalizationHelper.formatShortLength(rise, model.unitSystem)
                + " | Avanza " + LocalizationHelper.formatShortLength(d.going, model.unitSystem)
                + " | Ancho " + LocalizationHelper.formatShortLength(d.W, model.unitSystem);
        canvas.drawText(low, 18f, h - 22f, hp);
    }

    // ---- Puertas de la escalera: arrastrar sus bisagras al otro lado ----

    private static int darker(int c) {
        int r = ((c >> 16) & 0xFF) * 3 / 4, g = ((c >> 8) & 0xFF) * 3 / 4, b = (c & 0xFF) * 3 / 4;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Punto de la helicoidal (peldaño, x, y del peldaño, altura) en la pantalla. */
    private float[] helStepToScreen(int step, double x, double y, double z) {
        double phi = Math.toRadians(-90.0) + (step - 1) * helTheta;
        double[] q = stepToPlan(x, y, phi);
        return project3D(q[0], z - helYMid, q[1], lastRx, lastRy, lastScale, lastCx, lastCy);
    }

    /**
     * Bisagras (centros en la pantalla) y las dos orillas de la puerta {orilla -1, orilla 1} de la puerta which.
     * Recta: orilla izquierda / derecha. Helicoidal: tubo / poste. null si no hay esa puerta.
     */
    private float[][] stairDoorScreen(int which, List<float[]> hinges) {
        if (model.shape.isStraightStair() && model.straightData != null) {
            StraightStair.Data d = model.straightData;
            double xmin = Double.MAX_VALUE, xmax = -Double.MAX_VALUE, zmin = Double.MAX_VALUE, zmax = -Double.MAX_VALUE;
            double xs = 0.0;
            int seg = 0;
            int cnt = 0;
            for (StraightStair.Solid so : d.solids) {
                if (so.num != which || !StraightStair.doorKind(so.kind)) continue;
                double X = (so.side2[0][0] + so.side2[1][0]) / 2.0;
                double Z = (so.side2[0][1] + so.side2[2][1]) / 2.0;
                if (so.kind == StraightStair.K_DHINGE && hinges != null) {
                    hinges.add(stairToScreen(so.seg, (so.x0 + so.x1) / 2.0, X, Z));
                }
                if (so.kind != StraightStair.K_DOOR) continue;
                xmin = Math.min(xmin, so.x0);
                xmax = Math.max(xmax, so.x1);
                zmin = Math.min(zmin, so.side2[0][1]);
                zmax = Math.max(zmax, so.side2[2][1]);
                xs += X;
                seg = so.seg;
                cnt++;
            }
            if (cnt == 0) return null;
            double X = xs / cnt;
            double Z = (zmin + zmax) / 2.0;
            return new float[][]{stairToScreen(seg, xmin, X, Z), stairToScreen(seg, xmax, X, Z)};
        }
        if (model.shape.isHelical() && model.helRailData != null) {
            HelicalRail.Data rd = model.helRailData;
            double[] in = null, out = null;
            double rIn = Double.MAX_VALUE, rOut = -1.0, zmin = Double.MAX_VALUE, zmax = -Double.MAX_VALUE;
            int step = 1;
            for (HelicalRail.DoorPart dp : rd.doorParts) {
                if (dp.which != which) continue;
                double cxp = 0.0, cyp = 0.0;
                for (double[] q : dp.poly) {
                    cxp += q[0] / dp.poly.length;
                    cyp += q[1] / dp.poly.length;
                }
                if (dp.part == StairDoor.PART_HINGE && hinges != null) {
                    hinges.add(helStepToScreen(dp.step, cxp, cyp, (dp.z0 + dp.z1) / 2.0));
                }
                if (dp.part != StairDoor.PART_FRAME) continue;
                step = dp.step;
                zmin = Math.min(zmin, dp.z0);
                zmax = Math.max(zmax, dp.z1);
                for (double[] q : dp.poly) {
                    double r = Math.hypot(q[0], q[1]);
                    if (r < rIn) {
                        rIn = r;
                        in = q;
                    }
                    if (r > rOut) {
                        rOut = r;
                        out = q;
                    }
                }
            }
            if (in == null || out == null) return null;
            double z = (zmin + zmax) / 2.0;
            return new float[][]{helStepToScreen(step, in[0], in[1], z), helStepToScreen(step, out[0], out[1], z)};
        }
        return null;
    }

    /** Tocar una bisagra de la puerta de la escalera y arrastrarla: al soltar, se pasa a la orilla mas cercana. */
    private boolean handleStairDoorDrag(MotionEvent e) {
        int act = e.getActionMasked();
        float x = e.getX();
        float y = e.getY();
        if (act == MotionEvent.ACTION_DOWN) {
            sdDrag = 0;
            if (lastScale <= 0f || StairDoor.of(model).isEmpty()) return false;
            float best = 60f;
            for (int which = 0; which <= 1; which++) {
                List<float[]> hs = new ArrayList<>();
                if (stairDoorScreen(which, hs) == null) continue;
                for (float[] p : hs) {
                    float dd = (float) Math.hypot(p[0] - x, p[1] - y);
                    if (dd < best) {
                        best = dd;
                        sdDrag = which + 1;
                    }
                }
            }
            if (sdDrag == 0) return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            sdDragX = x;
            sdDragY = y;
            sdDownX = x;
            sdDownY = y;
            interacting = true;
            invalidate();
            return true;
        }
        if (sdDrag == 0) return false;
        if (act == MotionEvent.ACTION_MOVE) {
            sdDragX = x;
            sdDragY = y;
            invalidate();
            return true;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            int which = sdDrag - 1;
            sdDrag = 0;
            interacting = false;
            // Un toque sin arrastrar no la mueve (sirve para elegirla y abrir su menu con dos toques).
            boolean moved = Math.hypot(x - sdDownX, y - sdDownY) > 14f;
            float[][] ends = stairDoorScreen(which, null);
            if (act == MotionEvent.ACTION_UP && moved && ends != null && onStairDoorHinge != null) {
                double d0 = Math.hypot(x - ends[0][0], y - ends[0][1]);
                double d1 = Math.hypot(x - ends[1][0], y - ends[1][1]);
                onStairDoorHinge.moved(which, d0 <= d1 ? -1 : 1);
            }
            invalidate();
            return true;
        }
        return true;
    }

    /** Mientras se arrastran las bisagras: un punto bajo el dedo y a que orilla quedarian. */
    private void drawStairDoorDrag(Canvas canvas) {
        if (sdDrag == 0 || model == null) return;
        float[][] ends = stairDoorScreen(sdDrag - 1, null);
        if (ends == null) return;
        double d0 = Math.hypot(sdDragX - ends[0][0], sdDragY - ends[0][1]);
        double d1 = Math.hypot(sdDragX - ends[1][0], sdDragY - ends[1][1]);
        float[] e = d0 <= d1 ? ends[0] : ends[1];
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(Color.parseColor("#FACC15"));
        canvas.drawCircle(sdDragX, sdDragY, 18f, dot);
        dot.setStyle(Paint.Style.STROKE);
        dot.setStrokeWidth(4f);
        canvas.drawCircle(e[0], e[1], 26f, dot);
        Paint ht = new Paint(Paint.ANTI_ALIAS_FLAG);
        ht.setColor(Color.parseColor("#FACC15"));
        ht.setTextSize(30f);
        String side = model.shape.isHelical() ? (d0 <= d1 ? "tubo central" : "poste del pasamanos")
                : (d0 <= d1 ? "poste izquierdo" : "poste derecho");
        canvas.drawText("Bisagras → " + side, 18f, 78f, ht);
    }

    /** Escalera recta: tramo en turno y su vuelta en planta (null = sin vuelta). */
    private StraightStair.Data mapD;
    private int mapSeg;
    private double mapAOff;

    /** Punto (avance desarrollado X, a lo ancho x) del tramo en turno a la vista: {x 3D, z 3D}. */
    private double[] mapPt(double X, double x, double zOff) {
        if (mapD == null) return new double[]{x, zOff - X};
        double[] p = StraightStair.toPlan(mapD, mapSeg, X, x);
        return new double[]{p[1] - mapAOff, zOff - p[0]};
    }

    /** Direccion (dX, dx) del tramo en turno a la vista: {x 3D, z 3D}. */
    private double[] mapDir(double dX, double dx) {
        if (mapD == null) return new double[]{dx, -dX};
        double[] p = StraightStair.toPlanDir(mapD, mapSeg, dX, dx);
        return new double[]{p[1], -p[0]};
    }

    /** Pasa un contorno del peldaño (x, y; el frente hacia +y) a la vista, con el centro del peldaño en el avance xc. */
    private double[][] mapStep(double[][] c, double xc, double zOff) {
        double[][] o = new double[c.length][];
        for (int i = 0; i < c.length; i++) o[i] = mapPt(xc - c[i][1], c[i][0], zOff);
        return o;
    }

    /** Descanso: marco de angulo (pestaña y ala) con sus barras por dentro. */
    private void drawLanding(List<Quad3D> quads, StraightStair.Data d, double zOff, double yMid, double rx, double ry,
                             float scale, float cx, float cy, int[] fc, int[] bc) {
        double[] r = d.landRect;
        if (r == null) return;
        double tl = Math.max(model.helThickCm, 0.15);
        double leg = Math.max(model.helLegCm, tl + 0.2);
        double fl = Math.max(model.helFlangeCm, tl + 0.2);
        boolean inv = model.helAngleInverted;
        double yTop = d.landZ;
        double fB = inv ? yTop - leg : yTop - tl;
        double fT = inv ? yTop - leg + tl : yTop;
        double yL = inv ? yTop - leg + tl : yTop - leg;
        double yLt = inv ? yTop : yTop - tl;
        double x0 = r[0], x1 = r[1], a0 = r[2], a1 = r[3];
        mapSeg = 1;
        // Pestaña (4 trapecios a inglete) y ala por las 4 orillas.
        double[][][] fls = {
                {{x0, a0}, {x0, a1}, {x0 + fl, a1 - fl}, {x0 + fl, a0 + fl}},
                {{x1, a0}, {x1 - fl, a0 + fl}, {x1 - fl, a1 - fl}, {x1, a1}},
                {{x0, a0}, {x0 + fl, a0 + fl}, {x1 - fl, a0 + fl}, {x1, a0}},
                {{x0, a1}, {x1, a1}, {x1 - fl, a1 - fl}, {x0 + fl, a1 - fl}}};
        double[][][] lgs = {
                {{x0, a0}, {x0, a1}, {x0 + tl, a1}, {x0 + tl, a0}},
                {{x1 - tl, a0}, {x1 - tl, a1}, {x1, a1}, {x1, a0}},
                {{x0, a0}, {x0, a0 + tl}, {x1, a0 + tl}, {x1, a0}},
                {{x0, a1 - tl}, {x0, a1}, {x1, a1}, {x1, a1 - tl}}};
        for (double[][] f : fls) addSolidXZ(quads, planPoly(f, zOff), fB, fT, yMid, rx, ry, scale, cx, cy, fc[0], fc[1], fc[2]);
        for (double[][] f : lgs) addSolidXZ(quads, planPoly(f, zOff), yL, yLt, yMid, rx, ry, scale, cx, cy, fc[0], fc[1], fc[2]);
        StraightStair.Landing ld = d.landing;
        if (ld != null) {
            double z1 = inv ? fT + ld.barD : yLt;
            double z0 = z1 - ld.barD;
            for (double a : ld.barsA) {
                double[][] b = {{x0 + ld.inset, a - ld.barW / 2.0}, {x0 + ld.inset, a + ld.barW / 2.0},
                        {x1 - ld.inset, a + ld.barW / 2.0}, {x1 - ld.inset, a - ld.barW / 2.0}};
                addSolidXZ(quads, planPoly(b, zOff), z0, z1, yMid, rx, ry, scale, cx, cy, bc[0], bc[1], bc[2]);
            }
        }
    }

    /** Contorno en planta {X, A} del descanso a la vista. */
    private double[][] planPoly(double[][] c, double zOff) {
        double[][] o = new double[c.length][];
        for (int i = 0; i < c.length; i++) o[i] = mapPt(c[i][0], c[i][1], zOff);
        return o;
    }

    /**
     * Prisma de la zanca: contorno visto de lado {avance, altura} de x0 a x1 (a lo ancho de la escalera). El avance
     * va hacia atras (z = zOff - avance).
     */
    private void addPrismRun(List<Quad3D> out, double[][] poly, double x0, double x1, double zOff, double yMid,
                             double rx, double ry, float scale, float cx, float cy, int base, int edge) {
        int n = poly.length;
        if (n < 3) return;
        double[][] p0 = new double[n][];
        double[][] p1 = new double[n][];
        double area = 0.0;
        for (int i = 0; i < n; i++) {
            double[] w0 = mapPt(poly[i][0], x0, zOff);
            double[] w1 = mapPt(poly[i][0], x1, zOff);
            p0[i] = project3DWithZ(w0[0], poly[i][1] - yMid, w0[1], rx, ry, scale, cx, cy);
            p1[i] = project3DWithZ(w1[0], poly[i][1] - yMid, w1[1], rx, ry, scale, cx, cy);
            int j = (i + 1) % n;
            area += poly[i][0] * poly[j][1] - poly[j][0] * poly[i][1];
        }
        double sx = x1 >= x0 ? 1.0 : -1.0;
        double[] na = mapDir(0.0, sx);
        int c0 = lit(base, -na[0], 0, -na[1]);
        int c1 = lit(base, na[0], 0, na[1]);
        if (n == 4) {
            out.add(makeQuad(p0[0], p0[1], p0[2], p0[3], c0, edge));
            out.add(makeQuad(p1[0], p1[1], p1[2], p1[3], c1, edge));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(p0[0], p0[i], p0[i + 1], p0[i + 1], c0, c0));
                out.add(makeQuad(p1[0], p1[i], p1[i + 1], p1[i + 1], c1, c1));
            }
        }
        double sg = area >= 0.0 ? 1.0 : -1.0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ex = poly[j][0] - poly[i][0];
            double ez = poly[j][1] - poly[i][1];
            if (Math.hypot(ex, ez) < 1e-6) continue;
            // Normal hacia afuera en el plano de lado (avance, altura) -> mundo (avance va hacia -z).
            double ox = ez * sg;
            double oz = -ex * sg;
            double[] nw = mapDir(ox, 0.0);
            out.add(makeQuad(p0[i], p0[j], p1[j], p1[i], lit(base, nw[0], oz, nw[1]), edge));
        }
    }

    /** Tramo recto de baranda entre dos postes: caras de lado y tapas (las tapas son los cortes contra los postes). */
    private void addShortBar(List<Quad3D> out, HelicalRail.ShortBar sb, double yMid, double rx, double ry,
                             float scale, float cx, float cy, int topColor, int sideColor, int edgeColor) {
        int ns = sb.ringA.length;
        if (ns < 3) return;
        double[][] pa = new double[ns][];
        double[][] pb = new double[ns][];
        for (int j = 0; j < ns; j++) {
            pa[j] = project3DWithZ(sb.ringA[j][0], sb.ringA[j][2] - yMid, sb.ringA[j][1], rx, ry, scale, cx, cy);
            pb[j] = project3DWithZ(sb.ringB[j][0], sb.ringB[j][2] - yMid, sb.ringB[j][1], rx, ry, scale, cx, cy);
        }
        for (int j = 0; j < ns; j++) {
            int j2 = (j + 1) % ns;
            int col;
            if (sb.round) {
                double am = 2.0 * Math.PI * (j + 0.5) / ns;
                col = shadeColor(topColor, 0.55 + 0.45 * Math.sin(am));
            } else {
                col = (j == 2) ? topColor : sideColor;
            }
            out.add(makeQuad(pa[j], pa[j2], pb[j2], pb[j], col, sb.round ? col : edgeColor));
        }
        for (int j = 1; j + 1 < ns; j++) {
            out.add(makeQuad(pa[0], pa[j], pa[j + 1], pa[j + 1], sideColor, sideColor));
            out.add(makeQuad(pb[0], pb[j], pb[j + 1], pb[j + 1], sideColor, sideColor));
        }
    }

    /**
     * Pieza rolada en espiral: la seccion (rectangulo o tubo redondo) se barre de a0 a a1 (angulo en planta), subiendo
     * dhdA por radian. h0 = altura de la cara de arriba del escalon en a0 (la pieza va hx.offset mas arriba).
     */
    private void addHelixSweep(List<Quad3D> out, HelicalRail.Helix hx, double a0, double a1, double h0, double dhdA,
                               double yMid, double rx, double ry, float scale, float cx, float cy,
                               int topColor, int sideColor, int edgeColor) {
        double[][] sec;
        if (hx.round) {
            int nf = 12;
            sec = new double[nf][];
            double rr = hx.width / 2.0;
            for (int i = 0; i < nf; i++) {
                double a = 2.0 * Math.PI * i / nf;
                sec[i] = new double[]{rr * Math.cos(a), rr * Math.sin(a)};
            }
        } else {
            double hw = hx.width / 2.0;
            double hv = hx.height / 2.0;
            sec = new double[][]{{-hw, -hv}, {hw, -hv}, {hw, hv}, {-hw, hv}};
        }
        int ns = sec.length;
        int steps = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / Math.toRadians(3.0)));
        double[][][] ring = new double[steps + 1][ns][];
        for (int k = 0; k <= steps; k++) {
            double a = a0 + (a1 - a0) * k / steps;
            double hc = h0 + hx.offset + dhdA * (a - a0);
            double ca = Math.cos(a);
            double sa = Math.sin(a);
            for (int j = 0; j < ns; j++) {
                double r = hx.radius + sec[j][0];
                ring[k][j] = project3DWithZ(r * ca, hc + sec[j][1] - yMid, r * sa, rx, ry, scale, cx, cy);
            }
        }
        for (int k = 0; k < steps; k++) {
            for (int j = 0; j < ns; j++) {
                int j2 = (j + 1) % ns;
                int col;
                if (hx.round) {
                    // Tubo redondo: sombreado por la direccion de cada cara (mas claro arriba).
                    double am = 2.0 * Math.PI * (j + 0.5) / ns;
                    col = shadeColor(topColor, 0.55 + 0.45 * Math.sin(am));
                } else {
                    col = (j == 2) ? topColor : sideColor;
                }
                Quad3D q = makeQuad(ring[k][j], ring[k][j2], ring[k + 1][j2], ring[k + 1][j], col,
                        hx.round ? col : edgeColor);
                if (!hx.round) q.edgeMask = new boolean[]{k == 0, true, k == steps - 1, true};
                out.add(q);
            }
        }
        // Tapas de los extremos.
        for (int e = 0; e < 2; e++) {
            double[][] r = ring[e == 0 ? 0 : steps];
            for (int j = 1; j + 1 < ns; j++) {
                out.add(makeQuad(r[0], r[j], r[j + 1], r[j + 1], sideColor, sideColor));
            }
        }
    }

    // ------------------------------------------------------------------
    // Aditamentos: bisagras y chapas (solo lo de afuera, representacion)
    // ------------------------------------------------------------------

    private static final double[] LIGHT = {-0.35, 0.75, 0.56};

    private int lit(int base, double nx, double ny, double nz) {
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9) return base;
        double d = (nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]) / l;
        return shadeColor(base, 0.5 + 0.5 * Math.max(0.0, d) + 0.15 * Math.max(0.0, -d));
    }

    /** Caja alineada con los ejes, con caras iluminadas y orillas marcadas. */
    private void addBoxW(List<Quad3D> out, double x0, double x1, double y0, double y1, double z0, double z1,
                         int base, int edge, double rx, double ry, float scale, float cx, float cy) {
        double ax = Math.min(x0, x1), bx = Math.max(x0, x1);
        double ay = Math.min(y0, y1), by = Math.max(y0, y1);
        double az = Math.min(z0, z1), bz = Math.max(z0, z1);
        double[][] p = new double[8][];
        int k = 0;
        for (int iz = 0; iz < 2; iz++) {
            for (int iy = 0; iy < 2; iy++) {
                for (int ix = 0; ix < 2; ix++) {
                    p[k++] = project3DWithZ(ix == 0 ? ax : bx, iy == 0 ? ay : by, iz == 0 ? az : bz, rx, ry, scale, cx, cy);
                }
            }
        }
        // indices: x + 2*y + 4*z
        out.add(makeQuad(p[4], p[5], p[7], p[6], lit(base, 0, 0, 1), edge));   // frente
        out.add(makeQuad(p[0], p[1], p[3], p[2], lit(base, 0, 0, -1), edge));  // atras
        out.add(makeQuad(p[2], p[3], p[7], p[6], lit(base, 0, 1, 0), edge));   // arriba
        out.add(makeQuad(p[0], p[1], p[5], p[4], lit(base, 0, -1, 0), edge));  // abajo
        out.add(makeQuad(p[1], p[3], p[7], p[5], lit(base, 1, 0, 0), edge));   // derecha
        out.add(makeQuad(p[0], p[2], p[6], p[4], lit(base, -1, 0, 0), edge));  // izquierda
    }

    /** Cilindro sobre el eje 'x', 'y' o 'z'; (a, b) = centro en los otros dos ejes; de t0 a t1 a lo largo. */
    private void addCylW(List<Quad3D> out, char axis, double a, double b, double r, double t0, double t1, int base,
                         double rx, double ry, float scale, float cx, float cy) {
        int nf = 16;
        double[][] r0 = new double[nf][];
        double[][] r1 = new double[nf][];
        double[][] nrm = new double[nf][];
        for (int i = 0; i < nf; i++) {
            double an = 2.0 * Math.PI * (i + 0.5) / nf;
            double u = Math.cos(an);
            double v = Math.sin(an);
            double[] w0;
            double[] w1;
            if (axis == 'x') {
                w0 = new double[]{t0, a + r * u, b + r * v};
                w1 = new double[]{t1, a + r * u, b + r * v};
                nrm[i] = new double[]{0, u, v};
            } else if (axis == 'y') {
                w0 = new double[]{a + r * u, t0, b + r * v};
                w1 = new double[]{a + r * u, t1, b + r * v};
                nrm[i] = new double[]{u, 0, v};
            } else {
                w0 = new double[]{a + r * u, b + r * v, t0};
                w1 = new double[]{a + r * u, b + r * v, t1};
                nrm[i] = new double[]{u, v, 0};
            }
            r0[i] = project3DWithZ(w0[0], w0[1], w0[2], rx, ry, scale, cx, cy);
            r1[i] = project3DWithZ(w1[0], w1[1], w1[2], rx, ry, scale, cx, cy);
        }
        for (int i = 0; i < nf; i++) {
            int j = (i + 1) % nf;
            int col = lit(base, nrm[i][0] + nrm[j][0], nrm[i][1] + nrm[j][1], nrm[i][2] + nrm[j][2]);
            out.add(makeQuad(r0[i], r0[j], r1[j], r1[i], col, col));
        }
        double sgn = t1 >= t0 ? 1.0 : -1.0;
        int capA = axis == 'x' ? lit(base, -sgn, 0, 0) : (axis == 'y' ? lit(base, 0, -sgn, 0) : lit(base, 0, 0, -sgn));
        int capB = axis == 'x' ? lit(base, sgn, 0, 0) : (axis == 'y' ? lit(base, 0, sgn, 0) : lit(base, 0, 0, sgn));
        for (int i = 1; i + 1 < nf; i++) {
            out.add(makeQuad(r0[0], r0[i], r0[i + 1], r0[i + 1], capA, capA));
            out.add(makeQuad(r1[0], r1[i], r1[i + 1], r1[i + 1], capB, capB));
        }
    }

    /** Esfera (perilla). */
    private void addSphereW(List<Quad3D> out, double x, double y, double z, double r, int base,
                            double rx, double ry, float scale, float cx, float cy) {
        int nl = 10;
        int nm = 16;
        double[][][] g = new double[nl + 1][nm][];
        double[][][] n = new double[nl + 1][nm][];
        for (int i = 0; i <= nl; i++) {
            double th = Math.PI * i / nl;
            for (int j = 0; j < nm; j++) {
                double ph = 2.0 * Math.PI * j / nm;
                double nx = Math.sin(th) * Math.cos(ph);
                double ny = Math.cos(th);
                double nz = Math.sin(th) * Math.sin(ph);
                n[i][j] = new double[]{nx, ny, nz};
                g[i][j] = project3DWithZ(x + r * nx, y + r * ny, z + r * nz, rx, ry, scale, cx, cy);
            }
        }
        for (int i = 0; i < nl; i++) {
            for (int j = 0; j < nm; j++) {
                int j2 = (j + 1) % nm;
                double[] a = n[i][j];
                double[] c = n[i + 1][j2];
                int col = lit(base, a[0] + c[0], a[1] + c[1], a[2] + c[2]);
                out.add(makeQuad(g[i][j], g[i][j2], g[i + 1][j2], g[i + 1][j], col, col));
            }
        }
    }

    /** Bisagras (en el lado elegido, por fuera) y chapa con su base. */
    private void addHardwareQuads(List<Quad3D> out, Hardware.Data d, double rx, double ry, float scale, float cx, float cy) {
        int steel = Color.parseColor("#C9CED6");
        int steelEdge = Color.parseColor("#3F4650");
        double zf = d.zFront;
        if (d.hinge != null) {
            curPick = pickId(G_HINGE, 0);
            Hardware.HingeType h = d.hinge;
            int side = d.hingeSide;
            char axis = side <= 1 ? 'y' : 'x';
            for (double c : d.hingeCenters) {
                double s0 = c - h.len / 2.0;
                double s1 = c + h.len / 2.0;
                if (h.barrel) {
                    // Tubular: dos mitades (macho y hembra) pegadas a la orilla de afuera, al ras del frente.
                    double r = h.width / 2.0;
                    double zc = Math.max(-zf + r, zf - r);
                    double[] cw = d.toWorld(side, 0.0, r);
                    if (d.cube || d.leaf) {
                        // Puerta del cubo (y hojas de la puerta): el barril va soldado sobre la junta (en la holgura),
                        // por delante del frente.
                        zc = zf + r;
                        cw = d.toWorld(side, 0.0, CubeBox.GAP_CM / 2.0);
                    }
                    double a = side <= 1 ? cw[0] : cw[1];
                    double gap = Math.min(0.12, h.len * 0.03);
                    addCylW(out, axis, a, zc, r, s0, c - gap, steel, rx, ry, scale, cx, cy);
                    addCylW(out, axis, a, zc, r, c + gap, s1, shadeColor(steel, 0.9), rx, ry, scale, cx, cy);
                } else {
                    // De libro: una hoja sobre la cara de afuera del lado, la otra abierta al frente, y el nudillo.
                    double t = Math.max(0.12, h.thick);
                    double half = h.width / 2.0;
                    double[] a0 = d.toWorld(side, s0, 0.0);
                    double[] a1 = d.toWorld(side, s1, t);
                    double back = Math.max(-zf, zf - half);
                    addBoxW(out, a0[0], a1[0], a0[1], a1[1], back, zf, steel, steelEdge, rx, ry, scale, cx, cy);
                    double[] b0 = d.toWorld(side, s0, 0.0);
                    double[] b1 = d.toWorld(side, s1, half);
                    addBoxW(out, b0[0], b1[0], b0[1], b1[1], zf, zf + t, steel, steelEdge, rx, ry, scale, cx, cy);
                    double kr = Math.max(0.45, 1.6 * t + 0.2);
                    double[] kw = d.toWorld(side, 0.0, t / 2.0);
                    double ka = side <= 1 ? kw[0] : kw[1];
                    addCylW(out, axis, ka, zf + t / 2.0, kr, s0 - 0.15, s1 + 0.15, shadeColor(steel, 0.95), rx, ry, scale, cx, cy);
                }
            }
        }
        if (d.lock != null) {
            curPick = pickId(G_LOCK, 0);
            Hardware.LockType t = d.lock;
            double sg = d.lockSide == 1 ? 1.0 : -1.0;
            double x = d.lockX;
            double y = d.lockY;
            int frameTop = frameCol[0];
            if (d.plateOn) {
                addBoxW(out, d.plateX0, d.plateX1, d.plateY0, d.plateY1, zf - d.plateThick, zf, frameTop, frameCol[2],
                        rx, ry, scale, cx, cy);
            }
            int body = t.chrome ? Color.parseColor("#D7DCE3") : Color.parseColor(t.kind == Hardware.LOCK_BOX ? "#8A8F98" : "#2B2B2B");
            int bodyEdge = Color.parseColor("#1F2329");
            int chrome = Color.parseColor("#D7DCE3");
            int brass = Color.parseColor("#D4A62A");
            if (t.kind == Hardware.LOCK_BAR || t.kind == Hardware.LOCK_BOX) {
                double bw = t.bodyW / 2.0;
                double bh = t.bodyH / 2.0;
                addBoxW(out, x - bw, x + bw, y - bh, y + bh, zf, zf + t.bodyD, body, bodyEdge, rx, ry, scale, cx, cy);
                // Cilindro de la llave.
                addCylW(out, 'z', x - sg * bw * 0.25, y - bh * 0.35, 1.15, zf + t.bodyD, zf + t.bodyD + 0.35, brass,
                        rx, ry, scale, cx, cy);
                // Sin contra (marcos sueltos) la barra llega a la orilla del marco; en la puerta del cubo llega a la
                // contra, que va sobre el marco del cubo a ras de su cara interna.
                double reach = d.contraOn ? (d.contraX0 + d.contraX1) / 2.0 : d.ox + sg * d.hwOut;
                if (t.kind == Hardware.LOCK_BAR) {
                    double xa = x - sg * (bw + 2.5);
                    addBoxW(out, xa, reach, y - 1.1, y + 1.1, zf + t.bodyD * 0.3, zf + t.bodyD * 0.3 + 1.4, chrome, bodyEdge,
                            rx, ry, scale, cx, cy);
                    // Jaladera de la barra.
                    addCylW(out, 'z', xa + sg * 1.2, y, 0.55, zf + t.bodyD * 0.3 + 1.4, zf + t.bodyD + 1.0, chrome,
                            rx, ry, scale, cx, cy);
                } else {
                    // Boton del pasador.
                    addCylW(out, 'z', x + sg * bw * 0.35, y + bh * 0.45, 0.45, zf + t.bodyD, zf + t.bodyD + 0.8, chrome,
                            rx, ry, scale, cx, cy);
                }
                if (d.contraOn) {
                    addBoxW(out, d.contraX0, d.contraX1, d.contraY0, d.contraY1, zf, zf + d.contraD, body, bodyEdge,
                            rx, ry, scale, cx, cy);
                }
            } else if (t.kind == Hardware.LOCK_LATCH || t.kind == Hardware.LOCK_BOLT || t.kind == Hardware.LOCK_PADBOLT) {
                addSurfaceBolt(out, d, t, x, y, sg, zf, rx, ry, scale, cx, cy);
            } else {
                if (d.contraOn) {
                    // Contra (placa) en el marco del cubo, a ras de su cara interna.
                    addBoxW(out, d.contraX0, d.contraX1, d.contraY0, d.contraY1, zf, zf + d.contraD, chrome,
                            Color.parseColor("#6B7280"), rx, ry, scale, cx, cy);
                }
                // Perilla o palanca, con roseta, por los dos lados del marco.
                for (int face = 0; face < 2; face++) {
                    double dir = face == 0 ? 1.0 : -1.0;
                    // Cara de atras: el fondo del marco (o de la puerta del cubo) detras del frente.
                    double z0 = face == 0 ? zf : zf - d.depth;
                    addCylW(out, 'z', x, y, 3.25, z0, z0 + dir * 0.9, chrome, rx, ry, scale, cx, cy);
                    if (t.kind == Hardware.LOCK_KNOB) {
                        addCylW(out, 'z', x, y, 1.05, z0 + dir * 0.9, z0 + dir * 2.6, chrome, rx, ry, scale, cx, cy);
                        addSphereW(out, x, y, z0 + dir * (2.6 + 2.4), 2.55, chrome, rx, ry, scale, cx, cy);
                        if (face == 0) {
                            addCylW(out, 'z', x, y, 0.55, z0 + dir * (2.6 + 4.85), z0 + dir * (2.6 + 5.0), brass,
                                    rx, ry, scale, cx, cy);
                        }
                    } else {
                        addCylW(out, 'z', x, y, 1.15, z0 + dir * 0.9, z0 + dir * 3.4, chrome, rx, ry, scale, cx, cy);
                        double za = z0 + dir * 2.0;
                        double zb = z0 + dir * 3.4;
                        addBoxW(out, x, x - sg * 11.0, y - 0.9, y + 0.9, za, zb, chrome, Color.parseColor("#6B7280"),
                                rx, ry, scale, cx, cy);
                        if (face == 0) {
                            addCylW(out, 'z', x, y, 0.5, zb, zb + dir * 0.15, brass, rx, ry, scale, cx, cy);
                        }
                    }
                }
            }
        }
    }

    /**
     * Picaporte de palanca y pasadores de sobreponer: van sobre la cara del frente, con la barra corriendo hacia la
     * orilla (sg) y su contra del otro lado de la junta.
     */
    private void addSurfaceBolt(List<Quad3D> out, Hardware.Data d, Hardware.LockType t, double x, double y, double sg,
                                double zf, double rx, double ry, float scale, float cx, float cy) {
        boolean galv = !t.chrome;
        int body = galv ? Color.parseColor("#B8C2CC") : Color.parseColor("#D7DCE3");
        int dark = Color.parseColor("#3F4650");
        // Sin contra: el pasador llega a la orilla del marco. Puerta del cubo: entra en la contra (marco del cubo).
        double edge = d.ox + sg * d.hwOut;
        double reach = d.contraOn ? (d.contraX0 + d.contraX1) / 2.0 : edge;
        double bw = t.bodyW / 2.0;
        double bh = t.bodyH / 2.0;
        if (t.kind == Hardware.LOCK_LATCH) {
            // Tira base, pasador cuadrado con sus guias y palanca con argolla.
            addBoxW(out, x - sg * bw, x + sg * bw, y - bh / 2.0, y + bh / 2.0, zf, zf + 0.15, body, dark, rx, ry, scale, cx, cy);
            addBoxW(out, x - sg * bw * 0.2, reach, y - 0.55, y + 0.55, zf + 0.15, zf + 1.25,
                    shadeColor(body, 1.05), dark, rx, ry, scale, cx, cy);
            for (double f : new double[]{0.35, 0.8}) {
                double gx = x + sg * bw * f;
                addBoxW(out, gx - 0.7, gx + 0.7, y - 1.0, y + 1.0, zf, zf + 1.45, body, dark, rx, ry, scale, cx, cy);
            }
            double lx = x - sg * bw * 0.55;
            addBoxW(out, lx - 0.15, lx + 0.15, y - 0.9, y + 0.9, zf + 0.15, zf + 5.0, body, dark, rx, ry, scale, cx, cy);
            addCylW(out, 'x', y, zf + 6.0, 1.4, lx - 0.15, lx + 0.15, body, rx, ry, scale, cx, cy);
            if (d.contraOn) {
                addBoxW(out, d.contraX0, d.contraX1, d.contraY0, d.contraY1, zf, zf + d.contraD, body, dark,
                        rx, ry, scale, cx, cy);
            }
            return;
        }
        // Pasadores: placa, dos casquillos y barra redonda con su manija (y su contra solo en la puerta del cubo).
        double r = t.kind == Hardware.LOCK_BOLT ? 0.7 : 0.55;
        double zc = zf + 0.2 + r + 0.25;
        addBoxW(out, x - sg * bw, x + sg * bw, y - bh, y + bh, zf, zf + 0.2, body, dark, rx, ry, scale, cx, cy);
        addCylW(out, 'x', y, zc, r + 0.3, x - sg * bw * 0.9, x - sg * bw * 0.45, body, rx, ry, scale, cx, cy);
        addCylW(out, 'x', y, zc, r + 0.3, x + sg * bw * 0.45, x + sg * bw * 0.95, body, rx, ry, scale, cx, cy);
        addCylW(out, 'x', y, zc, r, x - sg * bw * 0.95, reach, shadeColor(body, 1.08), rx, ry, scale, cx, cy);
        double kx = x - sg * bw * 0.05;
        addCylW(out, 'y', kx, zc, 0.35, y - bh * 0.95, y, body, rx, ry, scale, cx, cy);
        addSphereW(out, kx, y - bh * 0.95, zc, 0.6, body, rx, ry, scale, cx, cy);
        if (d.contraOn) {
            addBoxW(out, d.contraX0, d.contraX1, d.contraY0, d.contraY1, zf, zf + 0.2, body, dark, rx, ry, scale, cx, cy);
            double c0 = Math.min(d.contraX0, d.contraX1) + 0.4;
            double c1 = Math.max(d.contraX0, d.contraX1) - 0.4;
            addCylW(out, 'x', y, zc, r + 0.3, c0, c1, body, rx, ry, scale, cx, cy);
        }
        if (t.kind == Hardware.LOCK_PADBOLT) {
            // Oreja para el candado: placa parada con su ojo en la placa del pasador (y en la contra, si la lleva).
            java.util.List<Double> ears = new java.util.ArrayList<>();
            ears.add(x + sg * bw * 0.1);
            if (d.contraOn) ears.add((d.contraX0 + d.contraX1) / 2.0);
            for (double ex : ears) {
                addBoxW(out, ex - 0.13, ex + 0.13, y - bh - 2.4, y - bh, zf, zf + 2.4, body, dark, rx, ry, scale, cx, cy);
                addCylW(out, 'x', y - bh - 1.6, zf + 1.4, 0.55, ex - 0.2, ex + 0.2, Color.parseColor("#1F2329"),
                        rx, ry, scale, cx, cy);
            }
        }
    }

    /** Cotas de referencia de bisagras y chapa (desde el piso / esquinas) y ayuda al arrastrar. */
    private void drawHardwareMarks(Canvas canvas, Hardware.Data d, double rx, double ry, float scale, float cx, float cy) {
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setColor(Color.parseColor("#F472B6"));
        ln.setStrokeWidth(2.2f);
        Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
        tx.setColor(Color.parseColor("#F9A8D4"));
        tx.setTextSize(24f);
        tx.setFakeBoldText(true);
        double zf = d.zFront;
        if (d.hinge != null && d.hingeCenters.length > 0) {
            int side = d.hingeSide;
            double off = (d.hinge.barrel ? d.hinge.width : d.hinge.width / 2.0) + 4.0;
            double s0 = d.sideStart(side);
            double s1 = d.sideEnd(side);
            double L = d.hinge.len;
            java.util.List<double[]> spans = new java.util.ArrayList<>();
            spans.add(new double[]{s0, d.hingeCenters[0] - L / 2.0});
            for (int i = 0; i + 1 < d.hingeCenters.length; i++) {
                spans.add(new double[]{d.hingeCenters[i] + L / 2.0, d.hingeCenters[i + 1] - L / 2.0});
            }
            spans.add(new double[]{d.hingeCenters[d.hingeCenters.length - 1] + L / 2.0, s1});
            for (double[] sp : spans) {
                if (sp[1] - sp[0] < 0.2) continue;
                dimLine(canvas, d.toWorld(side, sp[0], off), d.toWorld(side, sp[1], off), zf,
                        LocalizationHelper.formatShortLength(sp[1] - sp[0], model.unitSystem), ln, tx, rx, ry, scale, cx, cy);
            }
        }
        if (d.lock != null) {
            double sg = d.lockSide == 1 ? 1.0 : -1.0;
            double xo = d.ox + sg * (d.hwOut + 12.0);
            dimLine(canvas, new double[]{xo, d.floorY}, new double[]{xo, d.lockY}, zf,
                    "chapa " + LocalizationHelper.formatShortLength(d.lockY - d.floorY, model.unitSystem),
                    ln, tx, rx, ry, scale, cx, cy);
        }
        if (hwDrag != 0) {
            // Mientras se arrastra: el lado donde se va a pegar y el punto del dedo.
            double[] p = screenToFramePlane(hwDragX, hwDragY);
            int side = Hardware.nearestSide(model, p[0], p[1], hwDrag == 2);
            Paint hl = new Paint(Paint.ANTI_ALIAS_FLAG);
            hl.setColor(Color.parseColor("#FDE047"));
            hl.setStrokeWidth(7f);
            float[] a = project3D(d.toWorld(side, d.sideStart(side), 0.0)[0], d.toWorld(side, d.sideStart(side), 0.0)[1], zf, rx, ry, scale, cx, cy);
            float[] b = project3D(d.toWorld(side, d.sideEnd(side), 0.0)[0], d.toWorld(side, d.sideEnd(side), 0.0)[1], zf, rx, ry, scale, cx, cy);
            canvas.drawLine(a[0], a[1], b[0], b[1], hl);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(Color.parseColor("#FDE047"));
            canvas.drawCircle(hwDragX, hwDragY, 18f, dot);
            Paint ht = new Paint(Paint.ANTI_ALIAS_FLAG);
            ht.setColor(Color.parseColor("#FDE047"));
            ht.setTextSize(26f);
            canvas.drawText((hwDrag == 2 ? "Chapa" : "Bisagras") + " → lado " + Hardware.SIDE_NAMES[side], 18f, 78f, ht);
        }
    }

    private void dimLine(Canvas canvas, double[] a, double[] b, double z, String label, Paint ln, Paint tx,
                         double rx, double ry, float scale, float cx, float cy) {
        float[] p = project3D(a[0], a[1], z, rx, ry, scale, cx, cy);
        float[] q = project3D(b[0], b[1], z, rx, ry, scale, cx, cy);
        canvas.drawLine(p[0], p[1], q[0], q[1], ln);
        float dx = q[0] - p[0];
        float dy = q[1] - p[1];
        float l = (float) Math.max(1e-3, Math.hypot(dx, dy));
        float nx = -dy / l * 9f;
        float ny = dx / l * 9f;
        canvas.drawLine(p[0] - nx, p[1] - ny, p[0] + nx, p[1] + ny, ln);
        canvas.drawLine(q[0] - nx, q[1] - ny, q[0] + nx, q[1] + ny, ln);
        canvas.drawText(label, (p[0] + q[0]) / 2f + 10f, (p[1] + q[1]) / 2f - 6f, tx);
    }

    /** {arriba, lado, orilla}: el color de pintura elegido (indice de PaintColors) o los colores de siempre. */
    private static int[] paintTriple(int idx, String top, String side, String edge) {
        int c = PaintColors.color(idx);
        if (c == 0) return new int[]{Color.parseColor(top), Color.parseColor(side), Color.parseColor(edge)};
        int r = Color.red(c);
        int g = Color.green(c);
        int b = Color.blue(c);
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        int sideC = (lum < 0.25)
                ? Color.rgb(Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40))
                : Color.rgb((int) (r * 0.72), (int) (g * 0.72), (int) (b * 0.72));
        int edgeC = (lum < 0.35) ? Color.parseColor("#94A3B8") : Color.rgb((int) (r * 0.35), (int) (g * 0.35), (int) (b * 0.35));
        return new int[]{c, sideC, edgeC};
    }

    /**
     * Pieza que sigue un camino de puntos {X, Z, altura} (pasamanos escalonado). bend &gt; 0 = esquinas redondeadas con
     * ese radio (dobladas); bend = 0 = esquinas cuadradas con corte a 45° (inglete).
     */
    private void addPathSweep(List<Quad3D> out, List<double[]> raw, double w, double v, boolean round, double bend,
                              double yMid, double rx, double ry, float scale, float cx, float cy,
                              int topColor, int sideColor, int edgeColor) {
        addPathSweepDir(out, raw, w, v, round, bend, yMid, rx, ry, scale, cx, cy, topColor, sideColor, edgeColor, null);
    }

    /** Igual, con la direccion "hacia afuera" de la seccion dada (null = desde el centro de la escalera helicoidal). */
    private void addPathSweepDir(List<Quad3D> out, List<double[]> raw, double w, double v, boolean round, double bend,
                                 double yMid, double rx, double ry, float scale, float cx, float cy,
                                 int topColor, int sideColor, int edgeColor, double[] outward) {
        if (raw == null || raw.size() < 2) return;
        // Puntos en 3D (x, altura, z) y esquinas redondeadas si se pide.
        List<double[]> pts = new ArrayList<>();
        List<Boolean> sharp = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            double[] q = raw.get(i);
            double[] p = {q[0], q[2], q[1]};
            boolean end = (i == 0 || i == raw.size() - 1);
            if (end || bend <= 0.0) {
                pts.add(p);
                sharp.add(true);
                continue;
            }
            double[] a = {raw.get(i - 1)[0], raw.get(i - 1)[2], raw.get(i - 1)[1]};
            double[] b = {raw.get(i + 1)[0], raw.get(i + 1)[2], raw.get(i + 1)[1]};
            double[] u1 = norm3(sub3(p, a));
            double[] u2 = norm3(sub3(b, p));
            double cosT = Math.max(-1.0, Math.min(1.0, dot3(u1, u2)));
            double th = Math.acos(cosT);
            double t = Math.min(bend * Math.tan(th / 2.0),
                    0.49 * Math.min(len3(sub3(p, a)), len3(sub3(b, p))));
            double[] p1 = {p[0] - u1[0] * t, p[1] - u1[1] * t, p[2] - u1[2] * t};
            double[] p2 = {p[0] + u2[0] * t, p[1] + u2[1] * t, p[2] + u2[2] * t};
            int kk = 6;
            for (int k = 0; k <= kk; k++) {
                double s = (double) k / kk;
                double c0 = (1 - s) * (1 - s);
                double c1 = 2 * s * (1 - s);
                double c2 = s * s;
                pts.add(new double[]{c0 * p1[0] + c1 * p[0] + c2 * p2[0], c0 * p1[1] + c1 * p[1] + c2 * p2[1],
                        c0 * p1[2] + c1 * p[2] + c2 * p2[2]});
                sharp.add(false);
            }
        }
        // Seccion: rectangulo (ancho hacia afuera x alto) o tubo redondo.
        double[][] sec;
        if (round) {
            int nf = 12;
            sec = new double[nf][];
            for (int i = 0; i < nf; i++) {
                double an = 2.0 * Math.PI * i / nf;
                sec[i] = new double[]{w / 2.0 * Math.cos(an), w / 2.0 * Math.sin(an)};
            }
        } else {
            sec = new double[][]{{-w / 2.0, -v / 2.0}, {w / 2.0, -v / 2.0}, {w / 2.0, v / 2.0}, {-w / 2.0, v / 2.0}};
        }
        int np = pts.size();
        int ns = sec.length;
        double[][][] ring = new double[np][ns][];
        double[][][] world = new double[np][ns][];
        double[] prevV = null;
        for (int i = 0; i < np; i++) {
            double[] p = pts.get(i);
            double[] t1 = (i > 0) ? norm3(sub3(p, pts.get(i - 1))) : norm3(sub3(pts.get(i + 1), p));
            double[] t2 = (i < np - 1) ? norm3(sub3(pts.get(i + 1), p)) : t1;
            double[] bis = norm3(new double[]{t1[0] + t2[0], t1[1] + t2[1], t1[2] + t2[2]});
            // Hacia afuera: horizontal desde el centro de la escalera, perpendicular al camino.
            double[] radial = outward != null ? outward : norm3(new double[]{p[0], 0.0, p[2]});
            double dr = dot3(radial, bis);
            double[] wv = norm3(new double[]{radial[0] - dr * bis[0], radial[1] - dr * bis[1], radial[2] - dr * bis[2]});
            double[] vv = norm3(cross3(bis, wv));
            // El "alto" de la seccion empieza hacia arriba y se voltea parejo en cada esquina (sin torcerse).
            if (prevV == null ? vv[1] < 0.0 : dot3(vv, prevV) < 0.0) vv = new double[]{-vv[0], -vv[1], -vv[2]};
            prevV = vv;
            double[] bendDir = sub3(t2, t1);
            double bl = len3(bendDir);
            double cosHalf = Math.max(0.2, dot3(t1, bis));
            for (int j = 0; j < ns; j++) {
                double[] o = {sec[j][0] * wv[0] + sec[j][1] * vv[0], sec[j][0] * wv[1] + sec[j][1] * vv[1],
                        sec[j][0] * wv[2] + sec[j][1] * vv[2]};
                if (bl > 1e-6) {
                    // Inglete: la seccion se alarga en la direccion del doblez para cerrar la esquina.
                    double[] nb = {bendDir[0] / bl, bendDir[1] / bl, bendDir[2] / bl};
                    double k = dot3(o, nb) * (1.0 / cosHalf - 1.0);
                    o = new double[]{o[0] + k * nb[0], o[1] + k * nb[1], o[2] + k * nb[2]};
                }
                double[] wp = {p[0] + o[0], p[1] + o[1], p[2] + o[2]};
                world[i][j] = wp;
                ring[i][j] = project3DWithZ(wp[0], wp[1] - yMid, wp[2], rx, ry, scale, cx, cy);
            }
        }
        for (int i = 0; i < np - 1; i++) {
            for (int j = 0; j < ns; j++) {
                int j2 = (j + 1) % ns;
                double[] mid = {(world[i][j][0] + world[i][j2][0]) / 2.0 - pts.get(i)[0],
                        (world[i][j][1] + world[i][j2][1]) / 2.0 - pts.get(i)[1],
                        (world[i][j][2] + world[i][j2][2]) / 2.0 - pts.get(i)[2]};
                double ml = Math.max(1e-6, len3(mid));
                int col;
                if (round) {
                    col = shadeColor(topColor, 0.55 + 0.45 * (mid[1] / ml));
                } else {
                    col = (mid[1] / ml > 0.6) ? topColor : sideColor;
                }
                Quad3D q = makeQuad(ring[i][j], ring[i][j2], ring[i + 1][j2], ring[i + 1][j], col, round ? col : edgeColor);
                if (!round) q.edgeMask = new boolean[]{sharp.get(i), true, sharp.get(i + 1), true};
                out.add(q);
            }
        }
        for (int e = 0; e < 2; e++) {
            double[][] r = ring[e == 0 ? 0 : np - 1];
            for (int j = 1; j + 1 < ns; j++) out.add(makeQuad(r[0], r[j], r[j + 1], r[j + 1], sideColor, sideColor));
        }
    }

    private static double[] sub3(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double dot3(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double len3(double[] a) {
        return Math.sqrt(dot3(a, a));
    }

    private static double[] norm3(double[] a) {
        double l = Math.max(1e-9, len3(a));
        return new double[]{a[0] / l, a[1] / l, a[2] / l};
    }

    private static double[] cross3(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    // ------------------------------------------------------------------
    // Dibujo con profundidad por pixel (z-buffer)
    // ------------------------------------------------------------------

    private void drawZBuffered(Canvas canvas, List<Quad3D> quads, int w, int h) {
        float f = interacting ? 0.5f : 1f;
        int bw = Math.max(1, Math.round(w * f));
        int bh = Math.max(1, Math.round(h * f));
        if (zbBitmap == null || zbW != bw || zbH != bh) {
            zbW = bw;
            zbH = bh;
            zbColor = new int[bw * bh];
            zbDepth = new float[bw * bh];
            zbPick = new int[bw * bh];
            zbBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        }
        if (zbPick == null || zbPick.length != bw * bh) zbPick = new int[bw * bh];
        Arrays.fill(zbColor, 0);
        Arrays.fill(zbDepth, -Float.MAX_VALUE);
        Arrays.fill(zbPick, 0);
        lastZbF = f;
        for (Quad3D q : quads) {
            int fill = 0xFF000000 | q.fillColor;
            if (highlighted(q.pick)) {
                fill = blendHl(fill);
                q.edgeColor = 0xB45309;
            }
            fillTri(q, 0, 1, 2, f, fill, q.pick);
            fillTri(q, 0, 2, 3, f, fill, q.pick);
        }
        // Orillas: solo las que quedan a la vista (con un margen pequeño de profundidad).
        float bias = 0.25f;
        for (Quad3D q : quads) {
            if (q.edgeColor == q.fillColor) continue;
            int ec = 0xFF000000 | q.edgeColor;
            for (int e = 0; e < 4; e++) {
                if (q.edgeMask != null && !q.edgeMask[e]) continue;
                int e2 = (e + 1) % 4;
                if (q.sx[e] == q.sx[e2] && q.sy[e] == q.sy[e2]) continue;
                drawZLine(q.sx[e] * f, q.sy[e] * f, q.sz[e], q.sx[e2] * f, q.sy[e2] * f, q.sz[e2], ec, bias);
            }
        }
        zbBitmap.setPixels(zbColor, 0, bw, 0, 0, bw, bh);
        canvas.drawBitmap(zbBitmap, null, new RectF(0f, 0f, w, h), zbPaint);
    }

    private void fillTri(Quad3D q, int i0, int i1, int i2, float f, int color, int pick) {
        float x0 = q.sx[i0] * f, y0 = q.sy[i0] * f, z0 = q.sz[i0];
        float x1 = q.sx[i1] * f, y1 = q.sy[i1] * f, z1 = q.sz[i1];
        float x2 = q.sx[i2] * f, y2 = q.sy[i2] * f, z2 = q.sz[i2];
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(area) < 1e-4f) return;
        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(zbW - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(zbH - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) return;
        float inv = 1f / area;
        // Funciones de borde: w0 + a*x + b*y (incrementales por pixel).
        float a0 = (y1 - y2) * inv, b0 = (x2 - x1) * inv;
        float a1 = (y2 - y0) * inv, b1 = (x0 - x2) * inv;
        float a2 = (y0 - y1) * inv, b2 = (x1 - x0) * inv;
        float eps = -1e-5f;
        for (int py = minY; py <= maxY; py++) {
            float yc = py + 0.5f;
            float xs = minX + 0.5f;
            float w0 = ((x1 - xs) * (y2 - yc) - (x2 - xs) * (y1 - yc)) * inv;
            float w1 = ((x2 - xs) * (y0 - yc) - (x0 - xs) * (y2 - yc)) * inv;
            float w2 = 1f - w0 - w1;
            int row = py * zbW;
            for (int px = minX; px <= maxX; px++) {
                if (w0 >= eps && w1 >= eps && w2 >= eps) {
                    float z = w0 * z0 + w1 * z1 + w2 * z2;
                    int idx = row + px;
                    if (z > zbDepth[idx]) {
                        zbDepth[idx] = z;
                        zbColor[idx] = color;
                        zbPick[idx] = pick;
                    }
                }
                w0 += a0;
                w1 += a1;
                w2 += a2;
            }
        }
    }

    private void drawZLine(float x0, float y0, float z0, float x1, float y1, float z1, int color, float bias) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        if (steps <= 0) steps = 1;
        if (steps > 20000) return;
        for (int k = 0; k <= steps; k++) {
            float t = (float) k / steps;
            int px = (int) Math.floor(x0 + dx * t);
            int py = (int) Math.floor(y0 + dy * t);
            if (px < 0 || py < 0 || px >= zbW || py >= zbH) continue;
            int idx = py * zbW + px;
            float z = z0 + (z1 - z0) * t;
            if (z >= zbDepth[idx] - bias) zbColor[idx] = color;
        }
    }

    /** Un solo numero por pieza: postes dentro (1,2,3...), marco afuera (M1, M2...), sin encimarse. */
    private void drawPieceLabels(Canvas canvas, double rx, double ry, float scale, float cx, float cy,
                                 double frameHz, double barHz) {
        if (model == null) return;
        final float baseR = 11f;
        List<double[]> fixed = new ArrayList<>();

        if (model.outerSegments != null) {
            double off = model.frameFaceCm / 2.0 + (baseR + 7f) / scale;
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                if (seg.number <= 0 || seg.label == null || seg.label.isEmpty()) continue;
                double mx = (seg.x1 + seg.x2) / 2.0;
                double my = (seg.y1 + seg.y2) / 2.0;
                double ml = Math.hypot(mx, my);
                if (ml < 1e-6) continue;
                float[] pt = project3D(mx + mx / ml * off, my + my / ml * off, frameHz, rx, ry, scale, cx, cy);
                drawLabel(canvas, pt[0], pt[1], seg.label, true, baseR);
                fixed.add(new double[]{pt[0], pt[1]});
            }
        }

        if (model.innerSegments == null) return;
        List<ProjectModel.CutPiece> posts = new ArrayList<>();
        for (ProjectModel.CutPiece seg : model.innerSegments) {
            if (seg.number > 0 && seg.label != null && !seg.label.isEmpty()
                    && Math.hypot(seg.x2 - seg.x1, seg.y2 - seg.y1) > 0.1) {
                posts.add(seg);
            }
        }
        double[][] segs = new double[posts.size()][4];
        for (int i = 0; i < posts.size(); i++) {
            ProjectModel.CutPiece seg = posts.get(i);
            float[] a = project3D(seg.x1, seg.y1, barHz, rx, ry, scale, cx, cy);
            float[] b = project3D(seg.x2, seg.y2, barHz, rx, ry, scale, cx, cy);
            segs[i] = new double[]{a[0], a[1], b[0], b[1]};
        }
        double[][] pos = LabelPlacer.place(segs, baseR * 2.0 + 3.0, fixed);
        for (int i = 0; i < posts.size(); i++) {
            drawLabel(canvas, (float) pos[i][0], (float) pos[i][1], posts.get(i).label, false, baseR);
        }
    }

    private void drawLabel(Canvas canvas, float x, float y, String text, boolean frame, float baseR) {
        float ts = frame ? 13f : 15f;
        labelTextPaint.setTextSize(ts);
        float r = Math.max(baseR, labelTextPaint.measureText(text) / 2f + 4f);
        labelFillPaint.setColor(Color.parseColor(frame ? "#38BDF8" : "#F8FAFC"));
        canvas.drawCircle(x, y, r, labelFillPaint);
        canvas.drawCircle(x, y, r, labelRingPaint);
        canvas.drawText(text, x, y + ts * 0.36f, labelTextPaint);
    }

    private void drawSortedQuads(Canvas canvas, List<Quad3D> quads) {
        Collections.sort(quads, new Comparator<Quad3D>() {
            @Override
            public int compare(Quad3D a, Quad3D b) {
                return Double.compare(a.avgZ, b.avgZ);
            }
        });

        for (Quad3D q : quads) {
            Path p = new Path();
            p.moveTo(q.sx[0], q.sy[0]);
            p.lineTo(q.sx[1], q.sy[1]);
            p.lineTo(q.sx[2], q.sy[2]);
            p.lineTo(q.sx[3], q.sy[3]);
            p.close();
            faceFillPaint.setColor(q.fillColor);
            faceEdgePaint.setColor(q.edgeColor);
            canvas.drawPath(p, faceFillPaint);
            if (q.edgeMask == null) {
                canvas.drawPath(p, faceEdgePaint);
            } else {
                seamPaint.setColor(q.fillColor);
                canvas.drawPath(p, seamPaint);
                for (int e = 0; e < 4; e++) {
                    if (!q.edgeMask[e]) continue;
                    int e2 = (e + 1) % 4;
                    canvas.drawLine(q.sx[e], q.sy[e], q.sx[e2], q.sy[e2], faceEdgePaint);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Tubo redondo: cilindro con sombreado (y cortes a inglete segun el contorno de la pieza)
    // ------------------------------------------------------------------

    private static final int ROUND_FACETS = 18;

    private int shadeColor(int base, double lambert) {
        double k = 0.34 + 0.66 * lambert;
        double spec = Math.pow(lambert, 14.0) * 0.30;
        int r = (int) Math.min(255, Color.red(base) * k + 255 * spec);
        int g = (int) Math.min(255, Color.green(base) * k + 255 * spec);
        int b = (int) Math.min(255, Color.blue(base) * k + 255 * spec);
        return Color.rgb(r, g, b);
    }

    private void addRoundBar(List<Quad3D> out, ProjectModel.CutPiece seg, double r,
                             double rx, double ry, float scale, float cx, float cy, int baseColor) {
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;
        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy;
        double ny = ux;

        double[][] poly = seg.contour2D;
        if (poly == null || poly.length < 3) {
            poly = new double[][]{
                    {seg.x1 + nx * r, seg.y1 + ny * r}, {seg.x2 + nx * r, seg.y2 + ny * r},
                    {seg.x2 - nx * r, seg.y2 - ny * r}, {seg.x1 - nx * r, seg.y1 - ny * r}};
        }

        int k = ROUND_FACETS;
        double[] v = new double[k];
        double[] z = new double[k];
        double[] s0 = new double[k];
        double[] s1 = new double[k];
        boolean[] ok = new boolean[k];
        for (int i = 0; i < k; i++) {
            double th = 2.0 * Math.PI * i / k;
            v[i] = Math.max(-r * 0.995, Math.min(r * 0.995, r * Math.cos(th)));
            z[i] = r * Math.sin(th);
            double lo = Double.MAX_VALUE;
            double hi = -Double.MAX_VALUE;
            int n = poly.length;
            for (int e = 0; e < n; e++) {
                double[] a = poly[e];
                double[] b = poly[(e + 1) % n];
                double da = (a[0] - seg.x1) * nx + (a[1] - seg.y1) * ny - v[i];
                double db = (b[0] - seg.x1) * nx + (b[1] - seg.y1) * ny - v[i];
                if (da * db > 0 || Math.abs(da - db) < 1e-12) continue;
                double t = da / (da - db);
                double px = a[0] + t * (b[0] - a[0]);
                double py = a[1] + t * (b[1] - a[1]);
                double sPar = (px - seg.x1) * ux + (py - seg.y1) * uy;
                if (sPar < lo) lo = sPar;
                if (sPar > hi) hi = sPar;
            }
            ok[i] = hi > lo;
            s0[i] = lo;
            s1[i] = hi;
        }

        double lx = -0.35, ly = 0.55, lz = 0.76;
        double ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll;
        ly /= ll;
        lz /= ll;

        for (int i = 0; i < k; i++) {
            int j = (i + 1) % k;
            if (!ok[i] || !ok[j]) continue;
            double thm = 2.0 * Math.PI * (i + 0.5) / k;
            double ca = Math.cos(thm);
            double sa = Math.sin(thm);
            double Nx = ca * nx;
            double Ny = ca * ny;
            double Nz = sa;

            // Solo las caras que miran al observador (el resto queda oculto).
            double nx1 = Nx * Math.cos(ry) + Nz * Math.sin(ry);
            double nz1 = -Nx * Math.sin(ry) + Nz * Math.cos(ry);
            double nzFinal = Ny * Math.sin(rx) + nz1 * Math.cos(rx);
            if (nzFinal <= 0.0) continue;

            double lam = Math.max(0.0, Nx * lx + Ny * ly + Nz * lz);
            int col = shadeColor(baseColor, lam);

            double[] p0 = project3DWithZ(seg.x1 + ux * s0[i] + nx * v[i], seg.y1 + uy * s0[i] + ny * v[i], z[i], rx, ry, scale, cx, cy);
            double[] p1 = project3DWithZ(seg.x1 + ux * s1[i] + nx * v[i], seg.y1 + uy * s1[i] + ny * v[i], z[i], rx, ry, scale, cx, cy);
            double[] p2 = project3DWithZ(seg.x1 + ux * s1[j] + nx * v[j], seg.y1 + uy * s1[j] + ny * v[j], z[j], rx, ry, scale, cx, cy);
            double[] p3 = project3DWithZ(seg.x1 + ux * s0[j] + nx * v[j], seg.y1 + uy * s0[j] + ny * v[j], z[j], rx, ry, scale, cx, cy);
            out.add(makeQuad(p0, p1, p2, p3, col, col));
        }
    }

    /** Aro continuo (curva de una sola pieza): facetas finas sin lineas de union; solo se dibujan los bordes reales. */
    private void addCircleRing(List<Quad3D> out, double rOut, double rIn, double depth, boolean round,
                               double rx, double ry, float scale, float cx, float cy) {
        int front = frameCol[0];
        int side = frameCol[1];
        int edge = frameCol[2];
        if (round) {
            // Tubo redondo rolado: toro sombreado.
            double rc = (rOut + rIn) / 2.0;
            double r = Math.max(0.2, (rOut - rIn) / 2.0);
            int kt = 120;
            int km = 14;
            double lx = -0.35, ly = 0.55, lz = 0.76;
            double ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
            lx /= ll;
            ly /= ll;
            lz /= ll;
            for (int i = 0; i < kt; i++) {
                double t0 = 2.0 * Math.PI * i / kt;
                double t1 = 2.0 * Math.PI * (i + 1) / kt;
                double tm = (t0 + t1) / 2.0;
                for (int j = 0; j < km; j++) {
                    double p0 = 2.0 * Math.PI * j / km;
                    double p1 = 2.0 * Math.PI * (j + 1) / km;
                    double pm = (p0 + p1) / 2.0;
                    double Nx = Math.cos(pm) * Math.cos(tm);
                    double Ny = Math.cos(pm) * Math.sin(tm);
                    double Nz = Math.sin(pm);
                    double nx1 = Nx * Math.cos(ry) + Nz * Math.sin(ry);
                    double nz1 = -Nx * Math.sin(ry) + Nz * Math.cos(ry);
                    double nzFinal = Ny * Math.sin(rx) + nz1 * Math.cos(rx);
                    if (nzFinal <= 0.0) continue;
                    double lam = Math.max(0.0, Nx * lx + Ny * ly + Nz * lz);
                    int col = shadeColor(front, lam);
                    double[] a = project3DWithZ((rc + r * Math.cos(p0)) * Math.cos(t0), (rc + r * Math.cos(p0)) * Math.sin(t0), r * Math.sin(p0), rx, ry, scale, cx, cy);
                    double[] b = project3DWithZ((rc + r * Math.cos(p0)) * Math.cos(t1), (rc + r * Math.cos(p0)) * Math.sin(t1), r * Math.sin(p0), rx, ry, scale, cx, cy);
                    double[] c = project3DWithZ((rc + r * Math.cos(p1)) * Math.cos(t1), (rc + r * Math.cos(p1)) * Math.sin(t1), r * Math.sin(p1), rx, ry, scale, cx, cy);
                    double[] d = project3DWithZ((rc + r * Math.cos(p1)) * Math.cos(t0), (rc + r * Math.cos(p1)) * Math.sin(t0), r * Math.sin(p1), rx, ry, scale, cx, cy);
                    Quad3D q = makeQuad(a, b, c, d, col, col);
                    q.edgeMask = new boolean[]{false, false, false, false};
                    out.add(q);
                }
            }
            return;
        }
        double hz = depth / 2.0;
        int k = 144;
        for (int i = 0; i < k; i++) {
            double t0 = 2.0 * Math.PI * i / k;
            double t1 = 2.0 * Math.PI * (i + 1) / k;
            double c0 = Math.cos(t0), s0 = Math.sin(t0), c1 = Math.cos(t1), s1 = Math.sin(t1);
            // cara frontal y trasera (anillo): arcos exterior e interior marcados
            double[] fa = project3DWithZ(rIn * c0, rIn * s0, hz, rx, ry, scale, cx, cy);
            double[] fb = project3DWithZ(rOut * c0, rOut * s0, hz, rx, ry, scale, cx, cy);
            double[] fc = project3DWithZ(rOut * c1, rOut * s1, hz, rx, ry, scale, cx, cy);
            double[] fd = project3DWithZ(rIn * c1, rIn * s1, hz, rx, ry, scale, cx, cy);
            Quad3D qf = makeQuad(fa, fb, fc, fd, front, edge);
            qf.edgeMask = new boolean[]{false, true, false, true};
            out.add(qf);
            double[] ba = project3DWithZ(rIn * c0, rIn * s0, -hz, rx, ry, scale, cx, cy);
            double[] bb = project3DWithZ(rOut * c0, rOut * s0, -hz, rx, ry, scale, cx, cy);
            double[] bc = project3DWithZ(rOut * c1, rOut * s1, -hz, rx, ry, scale, cx, cy);
            double[] bd = project3DWithZ(rIn * c1, rIn * s1, -hz, rx, ry, scale, cx, cy);
            Quad3D qb = makeQuad(ba, bb, bc, bd, side, edge);
            qb.edgeMask = new boolean[]{false, true, false, true};
            out.add(qb);
            // paredes exterior e interior
            double[] oa = project3DWithZ(rOut * c0, rOut * s0, hz, rx, ry, scale, cx, cy);
            double[] ob = project3DWithZ(rOut * c1, rOut * s1, hz, rx, ry, scale, cx, cy);
            double[] oc = project3DWithZ(rOut * c1, rOut * s1, -hz, rx, ry, scale, cx, cy);
            double[] od = project3DWithZ(rOut * c0, rOut * s0, -hz, rx, ry, scale, cx, cy);
            Quad3D qo = makeQuad(oa, ob, oc, od, side, edge);
            qo.edgeMask = new boolean[]{true, false, true, false};
            out.add(qo);
            double[] ia = project3DWithZ(rIn * c0, rIn * s0, hz, rx, ry, scale, cx, cy);
            double[] ib = project3DWithZ(rIn * c1, rIn * s1, hz, rx, ry, scale, cx, cy);
            double[] ic = project3DWithZ(rIn * c1, rIn * s1, -hz, rx, ry, scale, cx, cy);
            double[] id = project3DWithZ(rIn * c0, rIn * s0, -hz, rx, ry, scale, cx, cy);
            Quad3D qi = makeQuad(ia, ib, ic, id, side, edge);
            qi.edgeMask = new boolean[]{true, false, true, false};
            out.add(qi);
        }
    }

    /** Pieza curva del marco (arco / esquina redondeada): tubo cuadrado en tramos o tubo redondo rolado. */
    private void addArcPiece3D(List<Quad3D> out, ProjectModel.CutPiece seg, double depth, boolean round,
                               double frameFace, double rx, double ry, float scale, float cx, float cy) {
        if (round && seg.centerline != null) {
            double r = Math.max(frameFace, 0.6) / 2.0;
            for (int i = 0; i + 1 < seg.centerline.length; i++) {
                double[] a = seg.centerline[i];
                double[] b = seg.centerline[i + 1];
                double dx = b[0] - a[0];
                double dy = b[1] - a[1];
                double l = Math.hypot(dx, dy);
                if (l < 1e-6) continue;
                double nx = -dy / l * r;
                double ny = dx / l * r;
                ProjectModel.CutPiece tmp = new ProjectModel.CutPiece("Marco", "", 1, l, "", a[0], a[1], b[0], b[1]);
                tmp.contour2D = new double[][]{{a[0] + nx, a[1] + ny}, {b[0] + nx, b[1] + ny},
                        {b[0] - nx, b[1] - ny}, {a[0] - nx, a[1] - ny}};
                addRoundBar(out, tmp, r, rx, ry, scale, cx, cy, frameCol[0]);
            }
            return;
        }
        double hz = depth / 2.0;
        int front = frameCol[0];
        int side = frameCol[1];
        int edge = frameCol[2];
        int n = seg.slices.size();
        for (int i = 0; i < n; i++) {
            double[][] q = seg.slices.get(i);
            double[][] f = new double[4][];
            double[][] b = new double[4][];
            for (int k = 0; k < 4; k++) {
                f[k] = project3DWithZ(q[k][0], q[k][1], hz, rx, ry, scale, cx, cy);
                b[k] = project3DWithZ(q[k][0], q[k][1], -hz, rx, ry, scale, cx, cy);
            }
            Quad3D qf = makeQuad(f[0], f[1], f[2], f[3], front, edge);
            qf.edgeMask = new boolean[]{true, false, true, false};
            out.add(qf);
            Quad3D qb = makeQuad(b[0], b[1], b[2], b[3], side, edge);
            qb.edgeMask = new boolean[]{true, false, true, false};
            out.add(qb);
            Quad3D qo = makeQuad(f[0], f[1], b[1], b[0], side, edge);
            qo.edgeMask = new boolean[]{true, false, true, false};
            out.add(qo);
            Quad3D qi = makeQuad(f[3], f[2], b[2], b[3], side, edge);
            qi.edgeMask = new boolean[]{true, false, true, false};
            out.add(qi);
            if (i == 0) {
                out.add(makeQuad(f[0], f[3], b[3], b[0], side, edge));
            }
            if (i == n - 1) {
                out.add(makeQuad(f[1], f[2], b[2], b[1], side, edge));
            }
        }
    }

    private void addMiteredRectangleFrameQuads(List<Quad3D> out,
                                               double innerW, double innerH,
                                               double frameFace, double frameDepth,
                                               double rx, double ry, float scale, float cx, float cy,
                                               int frontColor, int sideColor, int edgeColor) {
        double hwIn = innerW / 2.0;
        double hhIn = innerH / 2.0;
        double hwOut = hwIn + frameFace;
        double hhOut = hhIn + frameFace;
        double hz = frameDepth / 2.0;

        double[][][] trapezoids = new double[][][]{
                {{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwIn, -hhIn}, {-hwIn, -hhIn}},
                {{-hwIn, hhIn}, {hwIn, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}},
                {{-hwOut, -hhOut}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}},
                {{hwIn, -hhIn}, {hwOut, -hhOut}, {hwOut, hhOut}, {hwIn, hhIn}}
        };

        for (double[][] poly : trapezoids) {
            addPrismFromPoly(out, poly, hz, rx, ry, scale, cx, cy, frontColor, sideColor, edgeColor);
        }
    }

    private void addPrismFromPoly(List<Quad3D> out, double[][] poly, double hz,
                                  double rx, double ry, float scale, float cx, float cy,
                                  int frontColor, int sideColor, int edgeColor) {
        int n = poly.length;
        if (n < 3) return;
        double[][] fPts = new double[n][3];
        double[][] bPts = new double[n][3];
        for (int i = 0; i < n; i++) {
            fPts[i] = project3DWithZ(poly[i][0], poly[i][1], hz, rx, ry, scale, cx, cy);
            bPts[i] = project3DWithZ(poly[i][0], poly[i][1], -hz, rx, ry, scale, cx, cy);
        }

        if (n == 4) {
            out.add(makeQuad(fPts[0], fPts[1], fPts[2], fPts[3], frontColor, edgeColor));
            out.add(makeQuad(bPts[0], bPts[1], bPts[2], bPts[3], sideColor, edgeColor));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(fPts[0], fPts[i], fPts[i + 1], fPts[i + 1], frontColor, frontColor));
                out.add(makeQuad(bPts[0], bPts[i], bPts[i + 1], bPts[i + 1], sideColor, sideColor));
            }
        }
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            out.add(makeQuad(fPts[i], fPts[next], bPts[next], bPts[i], sideColor, edgeColor));
        }
    }

    /** Igual que addPrismFromPoly pero con el prisma centrado en la profundidad zc (para soleras detras de los postes). */
    private void addPrismFromPolyZ(List<Quad3D> out, double[][] poly, double zc, double hz,
                                   double rx, double ry, float scale, float cx, float cy,
                                   int frontColor, int sideColor, int edgeColor) {
        int n = poly.length;
        if (n < 3) return;
        double[][] fPts = new double[n][3];
        double[][] bPts = new double[n][3];
        for (int i = 0; i < n; i++) {
            fPts[i] = project3DWithZ(poly[i][0], poly[i][1], zc + hz, rx, ry, scale, cx, cy);
            bPts[i] = project3DWithZ(poly[i][0], poly[i][1], zc - hz, rx, ry, scale, cx, cy);
        }
        if (n == 4) {
            out.add(makeQuad(fPts[0], fPts[1], fPts[2], fPts[3], frontColor, edgeColor));
            out.add(makeQuad(bPts[0], bPts[1], bPts[2], bPts[3], sideColor, edgeColor));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(fPts[0], fPts[i], fPts[i + 1], fPts[i + 1], frontColor, frontColor));
                out.add(makeQuad(bPts[0], bPts[i], bPts[i + 1], bPts[i + 1], sideColor, sideColor));
            }
        }
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            out.add(makeQuad(fPts[i], fPts[next], bPts[next], bPts[i], sideColor, edgeColor));
        }
    }

    private void addExtendedBarQuads(List<Quad3D> out,
                                     double x1, double y1, double x2, double y2,
                                     double faceCm, double depthCm, double extCm,
                                     double rx, double ry, float scale, float cx, float cy,
                                     int frontColor, int sideColor, int edgeColor) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;

        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy * (faceCm / 2.0);
        double ny = ux * (faceCm / 2.0);
        double hz = depthCm / 2.0;

        double ax1 = x1 - ux * extCm;
        double ay1 = y1 - uy * extCm;
        double ax2 = x2 + ux * extCm;
        double ay2 = y2 + uy * extCm;

        double[][] poly = new double[][]{
                {ax1 + nx, ay1 + ny},
                {ax2 + nx, ay2 + ny},
                {ax2 - nx, ay2 - ny},
                {ax1 - nx, ay1 - ny}
        };

        addPrismFromPoly(out, poly, hz, rx, ry, scale, cx, cy, frontColor, sideColor, edgeColor);
    }

    private Quad3D makeQuad(double[] a, double[] b, double[] c, double[] d, int fill, int edge) {
        Quad3D q = new Quad3D();
        q.sx[0] = (float) a[0]; q.sy[0] = (float) a[1];
        q.sx[1] = (float) b[0]; q.sy[1] = (float) b[1];
        q.sx[2] = (float) c[0]; q.sy[2] = (float) c[1];
        q.sx[3] = (float) d[0]; q.sy[3] = (float) d[1];
        q.avgZ = (a[2] + b[2] + c[2] + d[2]) / 4.0;
        q.sz[0] = (float) a[2];
        q.sz[1] = (float) b[2];
        q.sz[2] = (float) c[2];
        q.sz[3] = (float) d[2];
        q.fillColor = fill;
        q.edgeColor = edge;
        q.pick = curPick;
        return q;
    }

    private double[] project3DWithZ(double x, double y, double z,
                                    double rx, double ry, float scale, float cx, float cy) {
        double x1 = x * Math.cos(ry) + z * Math.sin(ry);
        double z1 = -x * Math.sin(ry) + z * Math.cos(ry);
        double y2 = y * Math.cos(rx) - z1 * Math.sin(rx);
        double zFinal = y * Math.sin(rx) + z1 * Math.cos(rx);
        return new double[]{cx + x1 * scale, cy - y2 * scale, zFinal};
    }

    private float[] project3D(double x, double y, double z,
                              double rx, double ry, float scale, float cx, float cy) {
        double[] p = project3DWithZ(x, y, z, rx, ry, scale, cx, cy);
        return new float[]{(float) p[0], (float) p[1]};
    }
}
