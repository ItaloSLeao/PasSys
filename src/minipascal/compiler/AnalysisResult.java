package minipascal.compiler;

import java.util.*;
import minipascal.Token;

/** Resultado independente da GUI; OK só é possível sem nenhum diagnóstico. */
public final class AnalysisResult {
    public final List<Token> tokens;
    public final List<Diagnostic> diagnostics;
    public final ParseNode tree;
    AnalysisResult(List<Token> tokens, List<Diagnostic> diagnostics, ParseNode tree) {
        this.tokens = Collections.unmodifiableList(new ArrayList<>(tokens));
        this.diagnostics = Collections.unmodifiableList(new ArrayList<>(diagnostics));
        this.tree = tree;
    }
    public boolean isSuccess() { return tree != null && diagnostics.isEmpty(); }
    public String format() {
        if (isSuccess()) return "OK\n";
        StringBuilder out = new StringBuilder();
        for (Diagnostic d : diagnostics) out.append(d).append('\n');
        return out.toString();
    }
}
