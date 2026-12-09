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
    }
    public int stateCount() { return states.size(); }
    public Action action(int state, String terminal) { return actions.get(state).get(terminal); }
    public Integer goTo(int state, String symbol) { return transitions.get(state).get(symbol); }
    public Set<String> expected(int state) { return Collections.unmodifiableSet(actions.get(state).keySet()); }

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
}
