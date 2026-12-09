package minipascal.compiler;

import java.util.*;
import minipascal.Token;

/** Resultado independente da GUI; OK só é possível sem nenhum diagnóstico. */
public final class AnalysisResult {
    public final List<Token> tokens;
    public final List<Diagnostic> diagnostics;
    public final ParseNode tree;
    /** Rastro do SLR para o visualizador; vazio quando o parser não chegou a rodar. */
    public final List<ParseStep> steps;
    AnalysisResult(List<Token> tokens, List<Diagnostic> diagnostics, ParseNode tree) {
        this(tokens, diagnostics, tree, Collections.<ParseStep>emptyList());
    }
    AnalysisResult(List<Token> tokens, List<Diagnostic> diagnostics, ParseNode tree, List<ParseStep> steps) {
        this.tokens = Collections.unmodifiableList(new ArrayList<>(tokens));
        this.diagnostics = Collections.unmodifiableList(new ArrayList<>(diagnostics));
        this.tree = tree;
        this.steps = Collections.unmodifiableList(new ArrayList<>(steps));
    }
    public boolean isSuccess() { return tree != null && diagnostics.isEmpty(); }
    public String format() {
        if (isSuccess()) return "OK\n";
        StringBuilder out = new StringBuilder();
        for (Diagnostic d : diagnostics) out.append(d).append('\n');
        return out.toString();
    }
}
