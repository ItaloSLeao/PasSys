package minipascal.compiler;

import java.util.*;
import minipascal.compiler.Grammar.Production;

/** Gera ACTION/GOTO por itens LR(0) e FOLLOW, sem precedências ocultas.
 * Qualquer conflito impede a criação da tabela em vez de escolher uma ação. */
public final class SlrTable {
    public enum Kind { SHIFT, REDUCE, ACCEPT }
    public static final class Action {
        public final Kind kind;
        public final int value;
        Action(Kind kind, int value) { this.kind = kind; this.value = value; }
        @Override public boolean equals(Object other) {
            return other instanceof Action && kind == ((Action) other).kind && value == ((Action) other).value;
        }
        @Override public int hashCode() { return Objects.hash(kind, value); }
        @Override public String toString() { return kind == Kind.ACCEPT ? "accept" : (kind == Kind.SHIFT ? "s" : "r") + value; }
    }
    private static final class Item {
        final int production, dot;
        Item(int production, int dot) { this.production = production; this.dot = dot; }
        @Override public boolean equals(Object other) {
            return other instanceof Item && production == ((Item) other).production && dot == ((Item) other).dot;
        }
        @Override public int hashCode() { return 31 * production + dot; }
    }

    public final Grammar grammar;
    private final Map<String, Set<String>> first = new LinkedHashMap<>();
    private final Map<String, Set<String>> follow = new LinkedHashMap<>();
    private final List<Set<Item>> states = new ArrayList<>();
    private final Map<Integer, Map<String, Integer>> transitions = new LinkedHashMap<>();
    private final Map<Integer, Map<String, Action>> actions = new LinkedHashMap<>();

    public SlrTable(Grammar grammar) {
        this.grammar = grammar;
        computeFirstFollow();
        buildStates();
        buildActions();
    }
    public int stateCount() { return states.size(); }
    public Action action(int state, String terminal) { return actions.get(state).get(terminal); }
    public Integer goTo(int state, String symbol) { return transitions.get(state).get(symbol); }
    public Set<String> expected(int state) { return Collections.unmodifiableSet(actions.get(state).keySet()); }

    // --- Acessores somente leitura, usados pelo visualizador ---
    /** Transições do estado: símbolo (terminal ou não terminal) para estado destino. */
    public Map<String, Integer> transitionsFrom(int state) { return Collections.unmodifiableMap(transitions.get(state)); }
    /** Linha ACTION do estado: terminal para ação. */
    public Map<String, Action> actionsOf(int state) { return Collections.unmodifiableMap(actions.get(state)); }
    public Set<String> firstSet(String nonterminal) { return Collections.unmodifiableSet(first.get(nonterminal)); }
    public Set<String> followSet(String nonterminal) { return Collections.unmodifiableSet(follow.get(nonterminal)); }
    /** Itens LR(0) do estado, já formatados com o ponto: A -> alfa • beta. */
    public List<String> stateItems(int state) {
        List<String> result = new ArrayList<>();
        for (Item item : states.get(state)) {
            Production p = grammar.productions().get(item.production);
            List<String> right = new ArrayList<>(p.right);
            right.add(item.dot, "•");
            result.add(p.left + " → " + String.join(" ", right));
        }
        return result;
    }

    /** FIRST de uma sequência: propaga pelos símbolos anuláveis, acrescentando
     * epsilon somente quando toda a sequência pode desaparecer (inclusive vazia). */
    private Set<String> firstOf(List<String> sequence) {
        Set<String> result = new LinkedHashSet<>();
        boolean nullable = true;
        for (String s : sequence) {
            for (String t : first.get(s)) if (!t.equals(Grammar.EPSILON)) result.add(t);
            if (!first.get(s).contains(Grammar.EPSILON)) { nullable = false; break; }
        }
        if (nullable) result.add(Grammar.EPSILON);
        return result;
    }
    /** Os dois conjuntos crescem monotonamente até um ponto fixo. No FOLLOW de
     * B em A -> alfa B beta entram FIRST(beta) sem epsilon e, quando beta é
     * anulável, FOLLOW(A). O marcador $ nasce no símbolo aumentado. */
    private void computeFirstFollow() {
        for (String s : grammar.terminals()) first.put(s, new LinkedHashSet<>(Collections.singleton(s)));
        for (String s : grammar.nonterminals()) {
            first.put(s, new LinkedHashSet<>());
            follow.put(s, new LinkedHashSet<>());
        }
        boolean changed;
        do {
            changed = false;
            for (Production p : grammar.productions()) changed |= first.get(p.left).addAll(firstOf(p.right));
        } while (changed);
        follow.get("Start").add(Grammar.EOF);
        do {
            changed = false;
            for (Production p : grammar.productions()) {
                for (int i = 0; i < p.right.size(); i++) {
                    String symbol = p.right.get(i);
                    if (!grammar.nonterminals().contains(symbol)) continue;
                    Set<String> suffix = firstOf(p.right.subList(i + 1, p.right.size()));
                    for (String t : suffix) if (!t.equals(Grammar.EPSILON)) changed |= follow.get(symbol).add(t);
                    if (suffix.contains(Grammar.EPSILON)) changed |= follow.get(symbol).addAll(follow.get(p.left));
                }
            }
        } while (changed);
    }
    /** Para A -> alfa . B beta, inclui todas as produções B -> . gama.
     * Itens são pares produção/posição; a igualdade elimina repetições. */
    private Set<Item> closure(Set<Item> seed) {
        Set<Item> result = new LinkedHashSet<>(seed);
        boolean changed;
        do {
            changed = false;
            for (Item item : new ArrayList<>(result)) {
                Production p = grammar.productions().get(item.production);
                if (item.dot == p.right.size()) continue;
                String next = p.right.get(item.dot);
                for (Production candidate : grammar.productions()) {
                    if (candidate.left.equals(next)) changed |= result.add(new Item(candidate.index, 0));
                }
            }
        } while (changed);
        return Collections.unmodifiableSet(result);
    }
    /** GOTO(I, X) desloca o ponto sobre X e calcula o fechamento do conjunto.
     * Estados com o mesmo conjunto de itens são reutilizados, não duplicados.
     * A ordem de inserção mantém a numeração e a exportação determinísticas. */
    private void buildStates() {
        Set<Item> initial = closure(Collections.singleton(new Item(0, 0)));
        states.add(initial);
        Map<Set<Item>, Integer> indices = new HashMap<>();
        indices.put(initial, 0);
        for (int i = 0; i < states.size(); i++) {
            Map<String, Set<Item>> grouped = new LinkedHashMap<>();
            for (Item item : states.get(i)) {
                Production p = grammar.productions().get(item.production);
                if (item.dot < p.right.size()) grouped.computeIfAbsent(p.right.get(item.dot), k -> new LinkedHashSet<>())
                        .add(new Item(item.production, item.dot + 1));
            }
            Map<String, Integer> row = new LinkedHashMap<>();
            for (Map.Entry<String, Set<Item>> entry : grouped.entrySet()) {
                Set<Item> target = closure(entry.getValue());
                Integer index = indices.get(target);
                if (index == null) { index = states.size(); indices.put(target, index); states.add(target); }
                row.put(entry.getKey(), index);
            }
            transitions.put(i, row);
            actions.put(i, new LinkedHashMap<>());
        }
    }
    /** Impede resolver conflitos por ordem de inserção ou precedência implícita. */
    private void put(int state, String terminal, Action action) {
        Action old = actions.get(state).putIfAbsent(terminal, action);
        if (old != null && !old.equals(action)) {
            throw new IllegalStateException("Conflito SLR no estado " + state + " em '" + terminal + "': " + old + " / " + action);
        }
    }
    /** A restrição das reduções a FOLLOW(A) é a decisão específica de SLR(1).
     * Transições terminais geram shift; só a produção aumentada gera accept. */
    private void buildActions() {
        for (int i = 0; i < states.size(); i++) {
            for (Map.Entry<String, Integer> edge : transitions.get(i).entrySet()) {
                if (grammar.terminals().contains(edge.getKey())) put(i, edge.getKey(), new Action(Kind.SHIFT, edge.getValue()));
            }
            for (Item item : states.get(i)) {
                Production p = grammar.productions().get(item.production);
                if (item.dot != p.right.size()) continue;
                if (p.index == 0) put(i, Grammar.EOF, new Action(Kind.ACCEPT, 0));
                else for (String terminal : follow.get(p.left)) put(i, terminal, new Action(Kind.REDUCE, p.index));
            }
        }
    }

    /** Exporta a evidência do algoritmo para estudo e apresentação do trabalho. */
    public String describe() {
        StringBuilder out = new StringBuilder("SLR(1) - conflitos: 0\nPRODUCOES\n");
        for (Production p : grammar.productions()) out.append(p).append('\n');
        out.append("\nFIRST / FOLLOW\n");
        for (String n : grammar.nonterminals()) out.append(n).append(" FIRST=").append(display(first.get(n)))
                .append(" FOLLOW=").append(follow.get(n)).append('\n');
        for (int i = 0; i < states.size(); i++) {
            out.append("\nESTADO ").append(i).append('\n');
            for (Item item : states.get(i)) {
                Production p = grammar.productions().get(item.production);
                List<String> right = new ArrayList<>(p.right);
                right.add(item.dot, "•");
                out.append("  ").append(p.left).append(" -> ").append(String.join(" ", right)).append('\n');
            }
            out.append("ACTION ").append(actions.get(i)).append('\n').append("GOTO ");
            for (Map.Entry<String, Integer> e : transitions.get(i).entrySet()) {
                if (grammar.nonterminals().contains(e.getKey())) out.append(e.getKey()).append('=').append(e.getValue()).append(' ');
            }
            out.append('\n');
        }
        return out.toString();
    }
    private String display(Set<String> symbols) {
        List<String> readable = new ArrayList<>();
        for (String symbol : symbols) readable.add(symbol.equals(Grammar.EPSILON) ? "ε" : symbol);
        return readable.toString();
    }
}
