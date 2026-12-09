package minipascal.compiler;

import java.util.*;
import minipascal.Token;

/** Árvore concreta produzida por reduções: mantém a BNF e a origem dos terminais. */
public final class ParseNode {
    public final String symbol;
    public final Token token;
    public final List<ParseNode> children;
    public ParseNode(String symbol, Token token, List<ParseNode> children) {
        this.symbol = symbol;
        this.token = token;
        this.children = Collections.unmodifiableList(new ArrayList<>(children));
    }
    public ParseNode child(int index) { return children.get(index); }
    public Token origin() {
        if (token != null) return token;
        for (ParseNode child : children) {
            Token found = child.origin();
            if (found != null) return found;
        }
        return null;
    }
}
