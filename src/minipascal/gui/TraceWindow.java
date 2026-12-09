package minipascal.gui;

import java.util.*;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import minipascal.Token;
import minipascal.TokenType;
import minipascal.compiler.*;

/**
 * Janela "Visualizador da Análise SLR(1)": reproduz, passo a passo, o que o analisador
 * sintático fez com o código atual: pilha, entrada, ação, GOTO, tabela ACTION/GOTO,
 * autômato LR(0), árvore sintática e gramática. Só consome o rastro (ParseStep);
 * não altera o analisador.
 */
final class TraceWindow {
    private static final String BTN_FONT = "JetBrains Mono ExtraBold";
    private static final String LABEL_FONT = "Fira Code Medium";

    private final AnalysisResult result;
    private final List<ParseStep> steps;
    private final List<Token> tokens;
    private final SlrTable table = SlrParser.table();

    private int index = 0;
    private int focusState = -1;       // estado clicado pelo usuário; -1 = acompanha o topo da pilha
    private boolean updating;

    // controles
    private final Slider stepSlider = new Slider();
    private final Label stepLabel = new Label();
    private final Button playButton = new Button("▶  Reproduzir");
    private Timeline player;
    private final Label actionLabel = new Label();
    private final List<Label> chips = new ArrayList<>();
    private final FlowPane tokenFlow = new FlowPane(6, 6);
    private final ScrollPane tokenScroll = new ScrollPane(tokenFlow);
    private final VBox stackBox = new VBox(3);
    private final Label stateTitle = new Label();
    private final TextArea stateArea = new TextArea();
    private final TabPane tabs = new TabPane();
    private final TableView<ParseStep> stepsTable = new TableView<>();
    private final TableView<Integer> actionTable = new TableView<>();
    private final Map<String, TableColumn<Integer, String>> actionColumns = new HashMap<>();
    private AutomatonView automaton;
    private final TreeView<String> treeView = new TreeView<>();
    private final TableView<Grammar.Production> productionTable = new TableView<>();
    private Tab stepsTab, actionTab, automatonTab, treeTab, grammarTab, diagTab;

    private TraceWindow(AnalysisResult result) {
        this.result = result;
        this.steps = result.steps;
        this.tokens = result.tokens;
    }

    /** Analisa o código com rastro e abre a janela do visualizador. */
    static void open(Window owner, String source) {
        AnalysisResult result = new MiniPascalCompiler().analyzeWithTrace(source);
        TraceWindow window = new TraceWindow(result);
        Stage stage = new Stage();
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("PasSyn - Visualizador da Análise SLR(1)");
        Scene scene = new Scene(window.build(), 1400, 860);
        window.installKeys(scene);
        stage.setScene(scene);
        stage.setMinWidth(1000);
        stage.setMinHeight(620);
        stage.setOnHidden(e -> window.stopPlayer());
        stage.show();
        window.update();
    }

    /** Usado pelos testes de interface. */
    static TraceWindow forTest(String source) { return new TraceWindow(new MiniPascalCompiler().analyzeWithTrace(source)); }
    Parent buildForTest() { Parent p = build(); update(); return p; }
    void goToForTest(int i) { goTo(i); }
    void selectTabForTest(int i) { tabs.getSelectionModel().select(i); update(); }
    void setAutomatonModeForTest(AutomatonView.Mode m) { automaton.setMode(m); update(); }
    int stepCount() { return steps.size(); }

    // ------------------------------------------------------------------ construção da tela

    private static Font btn(double size) { return new Font(BTN_FONT, size); }
    private static Font label(double size) { return new Font(LABEL_FONT, size); }

    private Label section(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section-label");
        l.setFont(label(13));
        return l;
    }

    private Button button(String text, String styleClass, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add(styleClass);
        b.setFont(btn(13));
        b.setPadding(new Insets(8, 12, 8, 12));
        b.setMnemonicParsing(false);
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
        return b;
    }

    private Parent build() {
        VBox root = new VBox(10);
        root.getStyleClass().addAll("root-vbox", "trace-root");
        root.setPadding(new Insets(15));
        root.getStylesheets().add(getClass().getResource("rainbow.css").toExternalForm());

        Label title = new Label("Visualizador da Análise SLR(1) — PasSyn");
        title.getStyleClass().add("title-label");
        title.setAlignment(Pos.CENTER);
        title.setMaxWidth(Double.MAX_VALUE);
        title.setFont(new Font("Liga SFMono Nerd Font Bold", 22));

        // barra de navegação
        Button first = button("⏮  Início", "save-button", () -> goTo(0));
        Button prev = button("◀  Anterior", "open-button", () -> goTo(index - 1));
        Button next = button("Próximo  ▶", "open-button", () -> goTo(index + 1));
        Button last = button("Fim  ⏭", "save-button", () -> goTo(steps.size() - 1));
        playButton.getStyleClass().add("analyze-button");
        playButton.setFont(btn(13));
        playButton.setPadding(new Insets(8, 14, 8, 14));
        playButton.setFocusTraversable(false);
        playButton.setOnAction(e -> togglePlay());
        stepSlider.setMin(0);
        stepSlider.setMax(Math.max(0, steps.size() - 1));
        stepSlider.setMajorTickUnit(1);
        stepSlider.setMinorTickCount(0);
        stepSlider.setSnapToTicks(true);
        stepSlider.setFocusTraversable(false);
        HBox.setHgrow(stepSlider, Priority.ALWAYS);
        stepSlider.valueProperty().addListener((o, a, b) -> { if (!updating) goTo((int) Math.round(b.doubleValue())); });
        stepLabel.getStyleClass().add("file-label");
        stepLabel.setFont(new Font("Fira Code Medium", 12));
        stepLabel.setMinWidth(130);
        Label speedLabel = new Label("velocidade");
        speedLabel.getStyleClass().add("file-label");
        speedLabel.setFont(new Font("Fira Code Medium", 12));
        Slider speed = new Slider(0.4, 6, 1.4);
        speed.setPrefWidth(110);
        speed.setFocusTraversable(false);
        speed.valueProperty().addListener((o, a, b) -> { if (player != null) player.setRate(b.doubleValue()); });
        speedRate = speed;
        HBox toolbar = new HBox(8, first, prev, next, last, playButton, stepSlider, stepLabel, speedLabel, speed);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("toolbar-hbox");

        // entrada (tokens)
        tokenFlow.setPadding(new Insets(4));
        tokenFlow.getStyleClass().add("token-flow");
        for (Token t : tokens) {
            Label chip = new Label(t.getType() == TokenType.EOF ? "$" : t.getLexeme());
            chip.setTooltip(new Tooltip("linha " + t.getLine() + ", coluna " + t.getColumn() + "  —  " + t.getType().getDescription()));
            chips.add(chip);
            tokenFlow.getChildren().add(chip);
        }
        tokenScroll.setFitToWidth(true);
        tokenScroll.setPrefHeight(84);
        tokenScroll.setMinHeight(60);
        tokenScroll.getStyleClass().add("trace-scroll");
        VBox inputPanel = new VBox(5, section("Entrada: o token em destaque é o lookahead; os apagados já foram consumidos"), tokenScroll);
        inputPanel.getStyleClass().add("panel-vbox");

        // ação do passo
        actionLabel.setWrapText(true);
        actionLabel.setMaxWidth(Double.MAX_VALUE);
        actionLabel.setMinHeight(58);
        actionLabel.getStyleClass().add("trace-action");

        // pilha + estado
        ScrollPane stackScroll = new ScrollPane(stackBox);
        stackScroll.setFitToWidth(true);
        stackScroll.getStyleClass().add("trace-scroll");
        stackBox.setPadding(new Insets(4));
        VBox.setVgrow(stackScroll, Priority.ALWAYS);
        VBox stackPanel = new VBox(5, section("Pilha do analisador (topo no alto)"), stackScroll);
        stackPanel.getStyleClass().add("panel-vbox");
        VBox.setVgrow(stackPanel, Priority.ALWAYS);

        stateTitle.getStyleClass().add("section-label");
        stateTitle.setFont(label(13));
        stateArea.setEditable(false);
        stateArea.setFont(new Font("Consolas", 12));
        VBox.setVgrow(stateArea, Priority.ALWAYS);
        VBox statePanel = new VBox(5, stateTitle, stateArea);
        statePanel.getStyleClass().add("panel-vbox");
        statePanel.setPrefHeight(300);
        VBox left = new VBox(10, stackPanel, statePanel);
        left.setMinWidth(300);
        left.setPrefWidth(400);


        SplitPane main = new SplitPane(left, tabs);
        main.setDividerPositions(0.29);
        main.getStyleClass().add("split-pane");
        VBox.setVgrow(main, Priority.ALWAYS);

        root.getChildren().addAll(title, toolbar, inputPanel, actionLabel, main);
        if (steps.isEmpty()) {
            for (Node n : toolbar.getChildren()) if (n instanceof Button || n instanceof Slider) n.setDisable(true);
        }
        return root;
    }

    private Slider speedRate;

    // ------------------------------------------------------------------ navegação

    private ParseStep step() { return steps.isEmpty() ? null : steps.get(index); }

    private void goTo(int i) {
        if (steps.isEmpty()) return;
        int clamped = Math.max(0, Math.min(steps.size() - 1, i));
        if (clamped != index) focusState = -1;
        index = clamped;
        update();
        if (player != null && index == steps.size() - 1) stopPlayer();
    }

    private void togglePlay() {
        if (player != null) { stopPlayer(); return; }
        if (index >= steps.size() - 1) goTo(0);
        player = new Timeline(new KeyFrame(Duration.seconds(0.8), e -> goTo(index + 1)));
        player.setCycleCount(Timeline.INDEFINITE);
        player.setRate(speedRate.getValue());
        player.play();
        playButton.setText("⏸  Pausar");
    }

    private void stopPlayer() {
        if (player != null) player.stop();
        player = null;
        playButton.setText("▶  Reproduzir");
    }

    private void installKeys(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.RIGHT) { goTo(index + 1); e.consume(); }
            else if (e.getCode() == KeyCode.LEFT) { goTo(index - 1); e.consume(); }
            else if (e.getCode() == KeyCode.HOME) { goTo(0); e.consume(); }
            else if (e.getCode() == KeyCode.END) { goTo(steps.size() - 1); e.consume(); }
            else if (e.getCode() == KeyCode.SPACE) { togglePlay(); e.consume(); }
        });
    }

    // ------------------------------------------------------------------ atualização

    private void update() {
        ParseStep s = step();
        if (s == null) {
            actionLabel.setText("Não há passos do analisador para exibir. Corrija os erros léxicos (veja a aba Diagnósticos).");
            actionLabel.getStyleClass().removeAll("act-shift", "act-reduce", "act-accept", "act-error");
            actionLabel.getStyleClass().add("act-error");
            stepLabel.setText("Passo 0 / 0");
            for (Label chip : chips) setChip(chip, "token-pending");
            stateTitle.setText("Estado");
            return;
        }
        updating = true;
        try {
            stepLabel.setText("Passo " + s.number + " / " + steps.size());
            stepSlider.setValue(index);
            updateTokens(s);
            updateAction(s);
            updateStack(s);
            updateState(s);
            Tab sel = tabs.getSelectionModel().getSelectedItem();
            if (sel == stepsTab) {
                stepsTable.getSelectionModel().select(index);
                stepsTable.scrollTo(Math.max(0, index - 4));
            } else if (sel == actionTab) {
                actionTable.refresh();
                int row = s.kind == ParseStep.Kind.REDUCE && actionTable.isFocused() ? s.exposedState : s.topState();
                actionTable.scrollTo(Math.max(0, row - 3));
                TableColumn<Integer, String> col = actionColumns.get("A:" + s.terminal);
                if (col != null) actionTable.scrollToColumn(col);
            } else if (sel == automatonTab) {
                automaton.show(s, focusState);
            } else if (sel == treeTab) {
                updateTree(s);
            } else if (sel == grammarTab) {
                productionTable.refresh();
                if (s.production != null) productionTable.scrollTo(Math.max(0, s.production.index - 4));
            }
        } finally {
            updating = false;
        }
    }

    private static void setChip(Label chip, String kind) {
        chip.getStyleClass().removeAll("token-consumed", "token-current", "token-pending");
        if (!chip.getStyleClass().contains("token-chip")) chip.getStyleClass().add("token-chip");
        chip.getStyleClass().add(kind);
    }

    private void updateTokens(ParseStep s) {
        for (int i = 0; i < chips.size(); i++) setChip(chips.get(i), i < s.cursor ? "token-consumed" : (i == s.cursor ? "token-current" : "token-pending"));
        if (s.cursor < chips.size()) {
            final Label cur = chips.get(s.cursor);
            Platform.runLater(() -> {
                double h = tokenFlow.getHeight(), vh = tokenScroll.getViewportBounds().getHeight();
                if (h > vh && h > 0) tokenScroll.setVvalue(Math.max(0, Math.min(1, (cur.getBoundsInParent().getMinY() - 4) / (h - vh))));
            });
        }
    }

    private void updateAction(ParseStep s) {
        actionLabel.getStyleClass().removeAll("act-shift", "act-reduce", "act-accept", "act-error");
        actionLabel.getStyleClass().add("act-" + s.kind.name().toLowerCase(Locale.ROOT));
        String head = s.kind == ParseStep.Kind.ERROR
                ? "ACTION[" + s.topState() + ", " + s.terminal + "] = (vazio)"
                : "ACTION[" + s.topState() + ", " + s.terminal + "] = " + s.shortAction();
        actionLabel.setText(head + "\n" + s.message);
    }

    private void updateStack(ParseStep s) {
        stackBox.getChildren().clear();
        int k = s.states.size() - 1;
        int exposedIdx = k - (s.kind == ParseStep.Kind.REDUCE ? s.production.right.size() : 0);
        if (s.kind == ParseStep.Kind.SHIFT)
            stackBox.getChildren().add(stackRow(s.target, s.terminal + "  (será empilhado)", "stack-ghost"));
        if (s.kind == ParseStep.Kind.REDUCE)
            stackBox.getChildren().add(stackRow(s.target, s.production.left + "  (GOTO após reduzir)", "stack-ghost"));
        for (int i = k; i >= 0; i--) {
            String cls = i == k ? "stack-top" : "stack-normal";
            if (s.kind == ParseStep.Kind.REDUCE && i > exposedIdx) cls = "stack-pop";
            if (s.kind == ParseStep.Kind.REDUCE && i == exposedIdx) cls = "stack-exposed";
            String sym = i == 0 ? "$  (base da pilha)" : symbolText(s.nodes.get(i - 1));
            stackBox.getChildren().add(stackRow(s.states.get(i), sym, cls));
        }
    }

    private HBox stackRow(final int state, String symbol, String cls) {
        Label st = new Label("s" + state);
        st.getStyleClass().add("stack-state");
        Label sym = new Label(symbol);
        sym.getStyleClass().add("stack-symbol");
        sym.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(sym, Priority.ALWAYS);
        HBox row = new HBox(0, st, sym);
        row.getStyleClass().addAll("stack-row", cls);
        row.setOnMouseClicked(e -> { focusState = state; update(); });
        return row;
    }

    private void updateState(ParseStep s) {
        int st = focusState >= 0 ? focusState : s.topState();
        stateTitle.setText("Estado " + st + (focusState >= 0 ? "  (selecionado; clique no passo para voltar ao topo)" : "  (topo da pilha)")
                + " — itens LR(0)");
        StringBuilder sb = new StringBuilder();
        for (String item : table.stateItems(st)) sb.append("  ").append(item).append('\n');
        sb.append("\nTRANSIÇÕES\n");
        for (Map.Entry<String, Integer> e : table.transitionsFrom(st).entrySet()) {
            boolean terminal = table.grammar.terminals().contains(e.getKey());
            sb.append("  ").append(e.getKey()).append(terminal ? "  → shift " : "  → GOTO ").append(e.getValue()).append('\n');
        }
        Map<String, List<String>> reductions = new LinkedHashMap<>();
        for (Map.Entry<String, SlrTable.Action> e : table.actionsOf(st).entrySet()) {
            if (e.getValue().kind == SlrTable.Kind.REDUCE) {
                String key = "r" + e.getValue().value;
                if (!reductions.containsKey(key)) reductions.put(key, new ArrayList<String>());
                reductions.get(key).add(e.getKey());
            } else if (e.getValue().kind == SlrTable.Kind.ACCEPT) sb.append("  ").append(e.getKey()).append("  → accept\n");
        }
        if (!reductions.isEmpty()) sb.append("\nREDUÇÕES (com FOLLOW)\n");
        for (Map.Entry<String, List<String>> e : reductions.entrySet()) {
            Grammar.Production p = table.grammar.productions().get(Integer.parseInt(e.getKey().substring(1)));
            sb.append("  ").append(e.getKey()).append(": ").append(p.left).append(" → ")
                    .append(p.right.isEmpty() ? "ε" : String.join(" ", p.right)).append("\n     se lookahead ∈ {")
                    .append(String.join(" ", e.getValue())).append("}\n");
        }
        stateArea.setText(sb.toString());
        stateArea.positionCaret(0);
    }

    private void updateTree(ParseStep s) {
        TreeItem<String> root = new TreeItem<>("pilha");
        int exposedIdx = s.states.size() - 1 - (s.kind == ParseStep.Kind.REDUCE ? s.production.right.size() : 0);
        for (int i = 0; i < s.nodes.size(); i++) {
            boolean popped = s.kind == ParseStep.Kind.REDUCE && i + 1 > exposedIdx;
            root.getChildren().add(treeItem(s.nodes.get(i), popped ? "▶ " : ""));
        }
        root.setExpanded(true);
        treeView.setRoot(root);
    }
}
