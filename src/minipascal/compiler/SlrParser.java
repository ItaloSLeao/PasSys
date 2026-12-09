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

    public ParseNode parse(List<Token> tokens, List<Diagnostic> diagnostics) {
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
                diagnostics.add(new Diagnostic(Diagnostic.Phase.SINTATICO, "UNEXPECTED_TOKEN",
                        "Encontrado '" + token.getLexeme() + "'; esperado: " + String.join(", ", table.expected(state)), token));
                return null;
            }
            switch (action.kind) {
                case SHIFT:
                    states.add(action.value);
                    nodes.add(new ParseNode(terminal, token, Collections.emptyList()));
                    cursor++;
                    break;
                case REDUCE:
                    Production p = table.grammar.productions().get(action.value);
                    int start = nodes.size() - p.right.size();
                    List<ParseNode> children = new ArrayList<>(nodes.subList(start, nodes.size()));
                    nodes.subList(start, nodes.size()).clear();
                    states.subList(states.size() - p.right.size(), states.size()).clear();
                    Integer target = table.goTo(states.get(states.size() - 1), p.left);
                    if (target == null) throw new IllegalStateException("GOTO ausente para " + p);
                    nodes.add(new ParseNode(p.left, null, children));
                    states.add(target);
                    break;
                case ACCEPT:
                    return nodes.get(0);
                default: throw new IllegalStateException("Ação desconhecida");
            }
        }
        return null;
    }
}
