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

    public static Grammar miniPascal() {
        Grammar g = new Grammar();
        g.add("Start", "Program");
        g.add("Program", "program", "id", ";", "Block", ".");
        g.add("Block", "VarSections", "ProcDecls", "begin", "Statements", "end");
        g.add("VarSections", "VarSections", "var", "Declarations");
        g.add("VarSections");
        g.add("Declarations", "Declarations", "Declaration");
        g.add("Declarations", "Declaration");
        g.add("Declaration", "Names", ":", "Type", ";");
        g.add("Names", "Names", ",", "id");
        g.add("Names", "id");
        for (String type : Arrays.asList("integer", "real", "char", "string")) g.add("Type", type);
        g.add("ProcDecls", "ProcDecls", "ProcDecl");
        g.add("ProcDecls");
        g.add("ProcDecl", "procedure", "id", "Params", ";", "Block", ";");
        g.add("Params", "(", "ParamGroups", ")");
        g.add("Params");
        g.add("ParamGroups", "ParamGroups", ";", "ParamGroup");
        g.add("ParamGroups", "ParamGroup");
        g.add("ParamGroup", "Reference", "Names", ":", "Type");
        g.add("Reference", "var");
        g.add("Reference");
        g.add("Statements", "Statements", "Statement", ";");
        g.add("Statements", "Statement", ";");
        // Comandos casados/não casados eliminam a ambiguidade do else.
        // O while participa das duas categorias para preservar o if mais próximo.
        g.add("Statement", "Matched");
        g.add("Statement", "Unmatched");
        g.add("Matched", "Simple");
        g.add("Matched", "if", "Expr", "then", "Matched", "else", "Matched");
        g.add("Matched", "while", "Expr", "do", "Matched");
        g.add("Unmatched", "if", "Expr", "then", "Statement");
        g.add("Unmatched", "if", "Expr", "then", "Matched", "else", "Unmatched");
        g.add("Unmatched", "while", "Expr", "do", "Unmatched");
        g.add("Simple", "id", ":=", "Expr");
        g.add("Simple", "id", "CallArgs");
        g.add("Simple", "begin", "Statements", "end");
        g.add("CallArgs", "(", "Arguments", ")");
        g.add("CallArgs");
        g.add("Arguments", "Arguments", ",", "Expr");
        g.add("Arguments", "Expr");
        g.add("Expr", "Additive");
        g.add("Expr", "Additive", "Relational", "Additive");
        for (String op : Arrays.asList("=", "<>", "<", ">", "<=", ">=")) g.add("Relational", op);
        g.add("Additive", "Additive", "+", "Term");
        g.add("Additive", "Additive", "-", "Term");
        g.add("Additive", "Term");
        g.add("Additive", "+", "Term");
        g.add("Additive", "-", "Term");
        for (String op : Arrays.asList("*", "div", "mod", "/")) g.add("Term", "Term", op, "Factor");
        g.add("Term", "Factor");
        g.add("Factor", "num");
        g.add("Factor", "id");
        g.add("Factor", "charlit");
        g.add("Factor", "stringlit");
        g.add("Factor", "(", "Expr", ")");
        for (Production p : g.productions) {
            for (String s : p.right) if (!g.nonterminals.contains(s)) g.terminals.add(s);
        }
        g.terminals.add(EOF);
        return g;
    }
}
