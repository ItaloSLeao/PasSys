package minipascal.compiler;

import java.util.*;

/** BNF normalizada. Cada produção tem um índice usado nas reduções SLR. */
public final class Grammar {
    public static final String EOF = "$";
    public static final String EPSILON = "";

    public static final class Production {
        public final int index;
        public final String left;
        public final List<String> right;
        Production(int index, String left, String... right) {
            this.index = index;
            this.left = left;
            this.right = Collections.unmodifiableList(Arrays.asList(right));
        }
        @Override public String toString() {
            return index + ": " + left + " -> " + (right.isEmpty() ? "ε" : String.join(" ", right));
        }
    }

    private final List<Production> productions = new ArrayList<>();
    private final Set<String> nonterminals = new LinkedHashSet<>();
    private final Set<String> terminals = new LinkedHashSet<>();

    private void add(String left, String... right) {
        productions.add(new Production(productions.size(), left, right));
        nonterminals.add(left);
    }

    public List<Production> productions() { return Collections.unmodifiableList(productions); }
    public Set<String> nonterminals() { return Collections.unmodifiableSet(nonterminals); }
    public Set<String> terminals() { return Collections.unmodifiableSet(terminals); }

}
