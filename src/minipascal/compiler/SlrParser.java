package minipascal.compiler;

import java.util.*;
import minipascal.*;
import minipascal.compiler.Grammar.Production;

/** Driver SLR iterativo. A decisão vem exclusivamente de ACTION/GOTO. */
public final class SlrParser {
    private static final class Holder {
        static final SlrTable TABLE = new SlrTable(Grammar.miniPascal());
    }
    public static SlrTable table() { return Holder.TABLE; }

    /** Preserva os atributos do token, mas separa terminais que compartilham
     * categoria léxica. id/num são classes; operadores usam o próprio lexema. */
    public static String terminal(Token token) {
        switch (token.getType()) {
            case IDENTIFIER: return "id";
            case INTEGER_CONST: case REAL_CONST: return "num";
            case CHAR_CONST: return "charlit";
            case STRING_CONST: return "stringlit";
            case EOF: return Grammar.EOF;
            case ERROR: return "<erro>";
            default: return token.getLexeme().toLowerCase(Locale.ROOT);
        }
    }

    /** Consome um fluxo terminado por EOF. Invariante das pilhas: existe um
     * estado a mais que nós; a pilha de estados começa em 0. Cada redução
     * substitui exatamente seu lado direito por um nó do lado esquerdo. */
    public ParseNode parse(List<Token> tokens, List<Diagnostic> diagnostics) {
        return parse(tokens, diagnostics, null);
    }

    /** Mesmo algoritmo, mas, se {@code steps} não for null, registra cada passo
     * (pilha, lookahead e ação) para o visualizador. O registro só observa:
     * nenhuma decisão do parser depende dele. */
    public ParseNode parse(List<Token> tokens, List<Diagnostic> diagnostics, List<ParseStep> steps) {
        SlrTable table = table();
        List<Integer> states = new ArrayList<>();
        List<ParseNode> nodes = new ArrayList<>();
        states.add(0);
        int cursor = 0;
        while (cursor < tokens.size()) {
            Token token = tokens.get(cursor);
            String terminal = terminal(token);
            int state = states.get(states.size() - 1);
            SlrTable.Action action = table.action(state, terminal);
            if (action == null) {
                String expected = "Encontrado '" + token.getLexeme() + "'; esperado: " + String.join(", ", table.expected(state));
                diagnostics.add(new Diagnostic(Diagnostic.Phase.SINTATICO, "UNEXPECTED_TOKEN", expected, token));
                if (token.getType() == TokenType.EOF) {
                    if (steps != null) steps.add(new ParseStep(steps.size() + 1, ParseStep.Kind.ERROR, states, nodes,
                            cursor, token, terminal, null, -1, -1, "Erro sintático: " + expected + ". Fim da entrada: análise interrompida."));
                    return null;
                }
                List<Integer> beforeStates = steps == null ? null : new ArrayList<>(states);
                List<ParseNode> beforeNodes = steps == null ? null : new ArrayList<>(nodes);
                int before = cursor;
                cursor = recover(table, tokens, states, nodes, cursor);
                if (steps != null) {
                    String note = cursor < 0 ? "Não foi possível se recuperar: análise interrompida."
                            : "Recuperação (modo pânico): descartou " + (cursor - before) + " token(s) e a pilha ficou com "
                            + (states.size() - 1) + " símbolo(s).";
                    steps.add(new ParseStep(steps.size() + 1, ParseStep.Kind.ERROR, beforeStates, beforeNodes,
                            before, token, terminal, null, -1, -1, "Erro sintático: " + expected + ". " + note));
                }
                if (cursor < 0) return null;
                continue;
            }
            switch (action.kind) {
                case SHIFT:
                    if (steps != null) steps.add(new ParseStep(steps.size() + 1, ParseStep.Kind.SHIFT, states, nodes,
                            cursor, token, terminal, null, action.value, -1,
                            "Shift: lê '" + token.getLexeme() + "' (" + terminal + ") e empilha o estado " + action.value));
                    states.add(action.value);
                    nodes.add(new ParseNode(terminal, token, Collections.emptyList()));
                    cursor++;
                    break;
                case REDUCE:
                    // Produções epsilon removem zero elementos. O novo estado
                    // depende do topo que restou e do não terminal reduzido.
                    Production p = table.grammar.productions().get(action.value);
                    int start = nodes.size() - p.right.size();
                    List<ParseNode> children = new ArrayList<>(nodes.subList(start, nodes.size()));
                    List<Integer> beforeStates = steps == null ? null : new ArrayList<>(states);
                    List<ParseNode> beforeNodes = steps == null ? null : new ArrayList<>(nodes);
                    nodes.subList(start, nodes.size()).clear();
                    states.subList(states.size() - p.right.size(), states.size()).clear();
                    int exposed = states.get(states.size() - 1);
                    Integer target = table.goTo(exposed, p.left);
                    if (target == null) throw new IllegalStateException("GOTO ausente para " + p);
                    if (steps != null) steps.add(new ParseStep(steps.size() + 1, ParseStep.Kind.REDUCE, beforeStates, beforeNodes,
                            cursor, token, terminal, p, target, exposed,
                            "Reduce r" + p.index + ": " + p.left + " → " + (p.right.isEmpty() ? "ε" : String.join(" ", p.right))
                            + "  |  desempilha " + p.right.size() + " símbolo(s); o topo passa a ser o estado " + exposed
                            + "; GOTO[" + exposed + ", " + p.left + "] = " + target));
                    nodes.add(new ParseNode(p.left, null, children));
                    states.add(target);
                    break;
                case ACCEPT:
                    if (steps != null) steps.add(new ParseStep(steps.size() + 1, ParseStep.Kind.ACCEPT, states, nodes,
                            cursor, token, terminal, null, -1, -1, diagnostics.isEmpty() ? "Accept: a entrada foi reconhecida como um programa válido"
                            : "Accept: o analisador chegou ao fim da entrada, mas houve erros sintáticos antes (a entrada NÃO é válida)"));
                    // A fachada mantém diagnósticos de recuperação; esta árvore
                    // só chega à semântica se nenhum erro tiver sido emitido.
                    return nodes.get(0);
                default: throw new IllegalStateException("Ação desconhecida");
            }
        }
        return null;
    }

    /** Modo pânico LR (Aho et al.): sincroniza via GOTO em não-terminais de comando
     * ou declaração sem destruir o escopo do programa principal. */
    private int recover(SlrTable table, List<Token> tokens, List<Integer> states, List<ParseNode> nodes, int cursor) {
        boolean acceptsElse = false;
        for (int s : states) {
            Integer target = table.goTo(s, "Matched");
            if (target != null && table.action(target, "else") != null) { acceptsElse = true; break; }
        }
        int depth = 0;
        while (cursor < tokens.size() - 1) {
            String t = terminal(tokens.get(cursor));
            if (t.equals("begin")) {
                depth++;
            } else if (t.equals("end")) {
                if (depth == 0) break;
                depth--;
            } else if (depth == 0 && (t.equals(";") || t.equals(".") || (acceptsElse && t.equals("else")))) {
                break;
            }
            cursor++;
        }
        String boundary = terminal(tokens.get(cursor));
        if (boundary.equals(";") || boundary.equals("else")) {
            for (int i = states.size() - 1; i >= 0; i--) {
                Integer target = table.goTo(states.get(i), "Matched");
                if (target != null && table.action(target, boundary) != null) {
                    trimStack(states, nodes, i + 1);
                    nodes.add(new ParseNode("Matched", null, Collections.emptyList()));
                    states.add(target);
                    return cursor;
                }
            }
        }
        if (boundary.equals("end")) {
            for (int i = states.size() - 1; i >= 0; i--) {
                int s = states.get(i);
                if (table.action(s, "end") != null) {
                    trimStack(states, nodes, i + 1);
                    return cursor;
                }
                Integer target = table.goTo(s, "Statements");
                if (target != null && table.action(target, "end") != null) {
                    trimStack(states, nodes, i + 1);
                    nodes.add(new ParseNode("Statements", null, Collections.emptyList()));
                    states.add(target);
                    return cursor;
                }
            }
        }
        if (boundary.equals(";")) {
            for (int i = states.size() - 1; i >= 0; i--) {
                Integer target = table.goTo(states.get(i), "Declaration");
                if (target != null) {
                    trimStack(states, nodes, i + 1);
                    nodes.add(new ParseNode("Declaration", null, Collections.emptyList()));
                    states.add(target);
                    return cursor + 1;
                }
            }
        }
        return -1;
    }

    private void trimStack(List<Integer> states, List<ParseNode> nodes, int keepStates) {
        states.subList(keepStates, states.size()).clear();
        nodes.subList(keepStates - 1, nodes.size()).clear();
    }
}
