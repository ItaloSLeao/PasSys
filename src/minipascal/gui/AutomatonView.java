package minipascal.gui;

import java.util.*;
import java.util.function.IntConsumer;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import minipascal.compiler.ParseNode;
import minipascal.compiler.ParseStep;
import minipascal.compiler.SlrTable;

/**
 * Desenha o autômato LR(0) do analisador SLR(1) e o que o passo atual faz nele.
 *
 * Dois modos:
 *  - PILHA: a pilha de estados vira uma corrente (estado --símbolo--> estado). Mostra
 *    o que será empilhado (shift), o que será desempilhado e o GOTO (reduce) e as
 *    transições possíveis a partir do topo.
 *  - COMPLETO: todos os estados e transições, com o caminho da pilha em destaque.
 * Só lê a tabela e o passo: não altera nada do analisador.
 */
final class AutomatonView extends ScrollPane {
    enum Mode { STACK, FULL }

    private static final double R = 17;          // raio do nó
    private static final double MARGIN = 60;
    private static final double SPACING = 130;   // distância horizontal entre estados da pilha
    private static final double FAN_ROW = 36;
    private static final double FULL_COL = 125, FULL_ROW = 52;
    private static final int MAX_ROWS = 14;

    static final Color C_EDGE = Color.web("#8b00ff", 0.13);
    static final Color C_PATH = Color.web("#0077ff");
    static final Color C_ACTION = Color.web("#ff00ff");
    static final Color C_POP = Color.web("#ff3355");
    static final Color C_TOP = Color.web("#00ff88");
    static final Color C_EXPOSED = Color.web("#ffff00");

    private static final class Box {
        final int state; final double x, y;
        Box(int state, double x, double y) { this.state = state; this.x = x; this.y = y; }
    }

    private final SlrTable table;
    private final Canvas canvas = new Canvas();
    private final List<Box> boxes = new ArrayList<>();
    private Mode mode = Mode.STACK;
    private double zoom = 1.0;
    private boolean allLabels;
    private ParseStep step;
    private int focusState = -1;
    private IntConsumer onStateClick = s -> { };
    private double logicalW, logicalH;
    private double followX = -1, followY = -1;

    // layout do modo COMPLETO (calculado uma vez)
    private final Map<Integer, double[]> fullPos = new HashMap<>();
    private double fullW, fullH;

    AutomatonView(SlrTable table) {
        this.table = table;
        setContent(canvas);
        setPannable(true);
        getStyleClass().add("automaton-scroll");
        computeFullLayout();
        canvas.setOnMouseClicked(e -> {
            if (!e.isStillSincePress()) return;
            double lx = e.getX() / zoom, ly = e.getY() / zoom;
            Box best = null; double bestD = (R + 6) * (R + 6);
            for (Box b : boxes) {
                double d = (b.x - lx) * (b.x - lx) + (b.y - ly) * (b.y - ly);
                if (d <= bestD) { best = b; bestD = d; }
            }
            if (best != null) onStateClick.accept(best.state);
        });
        redraw();
    }

    void setOnStateClick(IntConsumer handler) { this.onStateClick = handler; }
    void setMode(Mode m) { this.mode = m; redraw(); }
    void setZoom(double z) { this.zoom = z; redraw(); }
    void setAllLabels(boolean on) { this.allLabels = on; redraw(); }
    void show(ParseStep s, int focus) { this.step = s; this.focusState = focus; redraw(); }

    // ------------------------------------------------------------------ layout completo

    /** Camadas por BFS a partir do estado 0; dentro da camada, ordena pela média das posições dos pais. */
    private void computeFullLayout() {
        int n = table.stateCount();
        int[] layer = new int[n];
        Arrays.fill(layer, -1);
        List<List<Integer>> layers = new ArrayList<>();
        Deque<Integer> queue = new ArrayDeque<>();
        layer[0] = 0; queue.add(0);
        while (!queue.isEmpty()) {
            int s = queue.poll();
            while (layers.size() <= layer[s]) layers.add(new ArrayList<Integer>());
            layers.get(layer[s]).add(s);
            for (int t : table.transitionsFrom(s).values()) {
                if (layer[t] < 0) { layer[t] = layer[s] + 1; queue.add(t); }
            }
        }
        Map<Integer, Double> order = new HashMap<>();
        int maxRows = 0;
        for (int l = 0; l < layers.size(); l++) {
            List<Integer> L = layers.get(l);
            if (l > 0) {
                final Map<Integer, Double> bary = new HashMap<>();
                for (int s : L) {
                    double sum = 0; int c = 0;
                    for (int p = 0; p < n; p++) {
                        if (layer[p] != l - 1) continue;
                        if (table.transitionsFrom(p).containsValue(s)) { sum += order.get(p); c++; }
                    }
                    bary.put(s, c == 0 ? 0.0 : sum / c);
                }
                Collections.sort(L, new Comparator<Integer>() {
                    @Override public int compare(Integer a, Integer b) {
                        int c = Double.compare(bary.get(a), bary.get(b));
                        return c != 0 ? c : Integer.compare(a, b);
                    }
                });
            }
            for (int i = 0; i < L.size(); i++) order.put(L.get(i), (double) i);
            maxRows = Math.max(maxRows, L.size());
        }
        // Camadas muito altas são quebradas em sub-colunas para o grafo ficar mais quadrado.
        int perColumn = Math.min(maxRows, MAX_ROWS);
        int column = 0;
        for (int l = 0; l < layers.size(); l++) {
            List<Integer> L = layers.get(l);
            int subColumns = (L.size() + perColumn - 1) / perColumn;
            for (int i = 0; i < L.size(); i++) {
                int sub = i / perColumn, row = i % perColumn;
                int inThis = Math.min(perColumn, L.size() - sub * perColumn);
                double offset = (perColumn - inThis) * FULL_ROW / 2.0;
                fullPos.put(L.get(i), new double[]{MARGIN + (column + sub) * FULL_COL, MARGIN + offset + row * FULL_ROW});
            }
            column += subColumns;
        }
        fullW = MARGIN * 2 + (column - 1) * FULL_COL;
        fullH = MARGIN * 2 + (perColumn - 1) * FULL_ROW;
    }

    // ------------------------------------------------------------------ desenho

    private void redraw() {
        boxes.clear();
        followX = followY = -1;
        // O tamanho lógico é conhecido só depois do layout do modo; calcula antes de desenhar.
        if (mode == Mode.STACK) prepareStackSize(); else { logicalW = fullW; logicalH = fullH; }
        double w = Math.min(logicalW * zoom, 8000), h = Math.min(logicalH * zoom, 8000);
        canvas.setWidth(Math.max(w, 10));
        canvas.setHeight(Math.max(h, 10));
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setTransform(1, 0, 0, 1, 0, 0);
        gc.setFill(Color.BLACK);
        gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        gc.save();
        gc.scale(zoom, zoom);
        if (mode == Mode.STACK) drawStack(gc); else drawFull(gc);
        gc.restore();
        if (followX >= 0) {
            final double fx = followX * zoom, fy = followY * zoom;
            Platform.runLater(new Runnable() {
                @Override public void run() { scrollTo(fx, fy); }
            });
        }
    }

    private void scrollTo(double x, double y) {
        double vw = getViewportBounds().getWidth(), vh = getViewportBounds().getHeight();
        if (canvas.getWidth() > vw) setHvalue(clamp((x - vw * 0.6) / (canvas.getWidth() - vw)));
        if (canvas.getHeight() > vh) setVvalue(clamp((y - vh * 0.5) / (canvas.getHeight() - vh)));
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    private int popCount() {
        return step != null && step.kind == ParseStep.Kind.REDUCE ? step.production.right.size() : 0;
    }

    private List<Map.Entry<String, Integer>> fanOf(int state) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(table.transitionsFrom(state).entrySet());
        final Set<String> terminals = table.grammar.terminals();
        Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                boolean ta = terminals.contains(a.getKey()), tb = terminals.contains(b.getKey());
                return ta == tb ? 0 : (ta ? -1 : 1); // terminais (shift) antes de não terminais (GOTO)
            }
        });
        return list;
    }

    private void prepareStackSize() {
        int depth = step == null ? 1 : step.states.size();
        int fan = step == null ? 0 : fanOf(step.topState()).size();
        logicalW = MARGIN * 2 + (depth + 1) * SPACING + 220;
        logicalH = Math.max(420, MARGIN * 2 + fan * FAN_ROW + 140);
    }

    private Font font(double size, boolean bold) {
        return Font.font("Consolas", bold ? FontWeight.BOLD : FontWeight.NORMAL, size);
    }

    private void drawStack(GraphicsContext gc) {
        gc.setFont(font(13, false));
        if (step == null) {
            gc.setFill(Color.web("#888899"));
            gc.fillText("Sem passos para exibir.", MARGIN, MARGIN);
            return;
        }
        List<Integer> st = step.states;
        int k = st.size() - 1;
        double baseY = logicalH / 2.0 + 50;
        double[] xs = new double[k + 1];
        for (int i = 0; i <= k; i++) xs[i] = MARGIN + i * SPACING;
        int exposedIdx = k - popCount();
        boolean reduce = step.kind == ParseStep.Kind.REDUCE;

        // arestas da corrente
        for (int i = 0; i < k; i++) {
            boolean pop = reduce && i >= exposedIdx;
            edge(gc, xs[i], baseY, xs[i + 1], baseY, 0, pop ? C_POP : C_PATH, pop ? 3 : 2.2,
                    stackSymbol(step.nodes.get(i)), pop ? C_POP : Color.web("#7fb6ff"), false);
        }
        // leque de transições possíveis a partir do topo
        double topX = xs[k];
        List<Map.Entry<String, Integer>> fan = fanOf(step.topState());
        double fanX = topX + SPACING * 1.35;
        double fanTop = baseY - (fan.size() - 1) * FAN_ROW / 2.0;
        for (int i = 0; i < fan.size(); i++) {
            String sym = fan.get(i).getKey();
            int target = fan.get(i).getValue();
            double fy = fanTop + i * FAN_ROW;
            boolean chosen = step.kind == ParseStep.Kind.SHIFT && sym.equals(step.terminal);
            boolean terminal = table.grammar.terminals().contains(sym);
            Color c = chosen ? C_ACTION : (terminal ? Color.web("#8b00ff", 0.45) : Color.web("#00aa77", 0.40));
            edge(gc, topX, baseY, fanX, fy, 0, c, chosen ? 3.2 : 1.1,
                    (terminal ? "" : "GOTO ") + sym, chosen ? C_ACTION : Color.web("#9a8cc0"), false);
            node(gc, target, fanX, fy, chosen ? "target" : "ghost");
        }
        // reduce: GOTO a partir do estado exposto
        if (reduce) {
            double gx = xs[exposedIdx] + SPACING * 0.55, gy = baseY - 125;
            edge(gc, xs[exposedIdx], baseY, gx, gy, 0, C_ACTION, 3.2,
                    "GOTO[" + st.get(exposedIdx) + ", " + step.production.left + "]", C_ACTION, true);
            node(gc, step.target, gx, gy, "target");
        }
        // nós da corrente (por cima das arestas)
        for (int i = 0; i <= k; i++) {
            String kind = "stack";
            if (i == k) kind = "top";
            if (reduce && i > exposedIdx) kind = "pop";
            if (reduce && i == exposedIdx) kind = "exposed";
            if (step.kind == ParseStep.Kind.ERROR && i == k) kind = "error";
            node(gc, st.get(i), xs[i], baseY, kind);
        }
        // topo/legenda de lookahead
        gc.setFill(Color.web("#e0e0ff"));
        gc.setFont(font(13, true));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("lookahead: '" + step.lookahead.getLexeme() + "'  (" + step.terminal + ")", MARGIN - 30, 28);
        followX = xs[k]; followY = baseY;
    }

    private String stackSymbol(ParseNode n) {
        if (n.token == null) return n.symbol;
        String lex = n.token.getLexeme();
        return n.symbol.equals(lex.toLowerCase(Locale.ROOT)) ? lex : n.symbol + ":" + lex;
    }

    private void drawFull(GraphicsContext gc) {
        int n = table.stateCount();
        Set<Integer> inStack = new HashSet<>();
        Set<Long> pathEdges = new HashSet<>(), popEdges = new HashSet<>();
        int top = -1, exposed = -1, target = -1;
        long actionEdge = -1;
        if (step != null) {
            List<Integer> st = step.states;
            inStack.addAll(st);
            top = step.topState();
            int exposedIdx = st.size() - 1 - popCount();
            for (int i = 0; i + 1 < st.size(); i++)
                (step.kind == ParseStep.Kind.REDUCE && i >= exposedIdx ? popEdges : pathEdges).add(key(st.get(i), st.get(i + 1)));
            if (step.kind == ParseStep.Kind.REDUCE) { exposed = st.get(exposedIdx); target = step.target; actionEdge = key(exposed, target); }
            if (step.kind == ParseStep.Kind.SHIFT) { target = step.target; actionEdge = key(top, target); }
        }
        // arestas comuns
        for (int s = 0; s < n; s++) {
            for (Map.Entry<String, Integer> e : table.transitionsFrom(s).entrySet()) {
                long k = key(s, e.getValue());
                if (k == actionEdge || pathEdges.contains(k) || popEdges.contains(k)) continue;
                boolean out = s == top;
                fullEdge(gc, s, e.getValue(), e.getKey(), out ? Color.web("#8b00ff", 0.7) : C_EDGE, out ? 1.6 : 0.9,
                        out || allLabels, Color.web("#9a8cc0"));
            }
        }
        for (long k : pathEdges) fullEdgeByKey(gc, k, C_PATH, 2.4);
        for (long k : popEdges) fullEdgeByKey(gc, k, C_POP, 3);
        if (actionEdge >= 0) fullEdgeByKey(gc, actionEdge, C_ACTION, 3.4);
        for (int s = 0; s < n; s++) {
            String kind = "plain";
            if (inStack.contains(s)) kind = "stack";
            if (s == target) kind = "target";
            if (s == exposed) kind = "exposed";
            if (s == top) kind = step != null && step.kind == ParseStep.Kind.ERROR ? "error" : "top";
            double[] p = fullPos.get(s);
            if (p != null) node(gc, s, p[0], p[1], kind);
        }
        if (top >= 0) { double[] p = fullPos.get(top); followX = p[0]; followY = p[1]; }
    }

    private static long key(int a, int b) { return ((long) a << 32) | b; }

    private void fullEdgeByKey(GraphicsContext gc, long k, Color c, double width) {
        int a = (int) (k >> 32), b = (int) k;
        for (Map.Entry<String, Integer> e : table.transitionsFrom(a).entrySet()) {
            if (e.getValue() == b) { fullEdge(gc, a, b, e.getKey(), c, width, true, c); return; }
        }
    }

    private void fullEdge(GraphicsContext gc, int a, int b, String label, Color c, double width, boolean showLabel, Color labelColor) {
        double[] pa = fullPos.get(a), pb = fullPos.get(b);
        if (pa == null || pb == null) return;
        double curve = 0;
        double dx = Math.abs(pb[0] - pa[0]);
        if (dx < 1) curve = 40;                       // mesma camada: arco lateral
        else if (dx > FULL_COL * 1.5) curve = 0.12 * dx; // salto longo: arco suave
        if (pb[0] < pa[0]) curve = -Math.max(30, 0.12 * dx);
        if (a == b) { loop(gc, pa[0], pa[1], c, width, showLabel ? label : null, labelColor); return; }
        edge(gc, pa[0], pa[1], pb[0], pb[1], curve, c, width, showLabel ? label : null, labelColor, false);
    }

    private void loop(GraphicsContext gc, double x, double y, Color c, double width, String label, Color lc) {
        gc.setStroke(c); gc.setLineWidth(width);
        gc.strokeOval(x - 9, y - R - 20, 18, 22);
        if (label != null) { gc.setFill(lc); gc.setFont(font(11, false)); gc.setTextAlign(TextAlignment.CENTER); gc.fillText(label, x, y - R - 24); }
    }

    /** Aresta de a para b (de borda a borda), reta ou em arco, com seta e rótulo opcional. */
    private void edge(GraphicsContext gc, double x1, double y1, double x2, double y2, double curve, Color c,
                      double width, String label, Color labelColor, boolean dashed) {
        double dx = x2 - x1, dy = y2 - y1, len = Math.hypot(dx, dy);
        if (len < 1) return;
        double nx = -dy / len, ny = dx / len;
        double cx = (x1 + x2) / 2 + nx * curve, cy = (y1 + y2) / 2 + ny * curve;
        // pontos de saída e chegada na borda dos nós, na direção da tangente
        double sx = cx - x1, sy = cy - y1, sl = Math.hypot(sx, sy);
        double ex = x2 - cx, ey = y2 - cy, el = Math.hypot(ex, ey);
        double ax = x1 + sx / sl * R, ay = y1 + sy / sl * R;
        double bx = x2 - ex / el * (R + 3), by = y2 - ey / el * (R + 3);
        gc.setStroke(c); gc.setFill(c); gc.setLineWidth(width);
        if (dashed) gc.setLineDashes(7, 5);
        gc.beginPath();
        gc.moveTo(ax, ay);
        gc.quadraticCurveTo(cx, cy, bx, by);
        gc.stroke();
        if (dashed) gc.setLineDashes((double[]) null);
        double ang = Math.atan2(by - cy, bx - cx), head = 6 + width * 1.2;
        gc.fillPolygon(new double[]{bx, bx - head * Math.cos(ang - 0.4), bx - head * Math.cos(ang + 0.4)},
                new double[]{by, by - head * Math.sin(ang - 0.4), by - head * Math.sin(ang + 0.4)}, 3);
        if (label != null && !label.isEmpty()) {
            double mx = 0.25 * ax + 0.5 * cx + 0.25 * bx, my = 0.25 * ay + 0.5 * cy + 0.25 * by;
            gc.setFont(font(11.5, true));
            gc.setTextAlign(TextAlignment.CENTER);
            double tw = label.length() * 7.0 + 6;
            gc.setFill(Color.web("#000000", 0.85));
            gc.fillRect(mx - tw / 2, my - 16, tw, 15);
            gc.setFill(labelColor);
            gc.fillText(label, mx, my - 4);
        }
    }

    private void node(GraphicsContext gc, int state, double x, double y, String kind) {
        Color fill, stroke;
        switch (kind) {
            case "top":     fill = Color.web("#00381f"); stroke = C_TOP; break;
            case "exposed": fill = Color.web("#3a3200"); stroke = C_EXPOSED; break;
            case "pop":     fill = Color.web("#3a0011"); stroke = C_POP; break;
            case "target":  fill = Color.web("#3a0040"); stroke = C_ACTION; break;
            case "error":   fill = Color.web("#4a0000"); stroke = Color.web("#ff2222"); break;
            case "stack":   fill = Color.web("#0a1a3a"); stroke = C_PATH; break;
            case "ghost":   fill = Color.web("#0d0d1a"); stroke = Color.web("#6a4bd0"); break;
            default:        fill = Color.web("#0b0b14"); stroke = Color.web("#4a2a90"); break;
        }
        gc.setFill(fill);
        gc.fillOval(x - R, y - R, 2 * R, 2 * R);
        gc.setStroke(stroke);
        gc.setLineWidth(kind.equals("plain") || kind.equals("ghost") ? 1.4 : 2.8);
        gc.strokeOval(x - R, y - R, 2 * R, 2 * R);
        if (state == focusState) {
            gc.setStroke(Color.WHITE); gc.setLineWidth(1.6);
            gc.strokeOval(x - R - 4, y - R - 4, 2 * R + 8, 2 * R + 8);
        }
        gc.setFill(Color.web("#f0f0ff"));
        gc.setFont(font(12, true));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(String.valueOf(state), x, y + 4.5);
        boxes.add(new Box(state, x, y));
    }
}
