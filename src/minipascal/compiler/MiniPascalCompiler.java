package minipascal.compiler;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import minipascal.*;

/** Fachada: leitura, léxico, SLR e semântica, na mesma API para GUI e CLI. */
public final class MiniPascalCompiler {
    public AnalysisResult analyze(String source) { return analyze(new StringReader(source)); }
    public AnalysisResult analyze(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return analyze(reader);
        } catch (IOException e) {
            return ioFailure(e);
        }
    }
    private AnalysisResult ioFailure(Exception e) {
        return new AnalysisResult(Collections.emptyList(), Collections.singletonList(
                new Diagnostic(Diagnostic.Phase.IO, "READ_FAILURE", e.getMessage(), 1, 1)), null);
    }
    /** Igual a {@link #analyze(String)}, mas devolve também o rastro passo a passo do SLR. */
    public AnalysisResult analyzeWithTrace(String source) { return analyze(new StringReader(source), new ArrayList<ParseStep>()); }
    public AnalysisResult analyze(Reader reader) { return analyze(reader, null); }
    private AnalysisResult analyze(Reader reader, List<ParseStep> steps) {
        List<Token> tokens = new ArrayList<>();
        List<Diagnostic> diagnostics = new ArrayList<>();
        try {
            Lexer lexer = new Lexer(reader);
            while (true) {
                Token t = lexer.nextToken();
                tokens.add(t);
                if (t.getType() == TokenType.ERROR) diagnostics.add(new Diagnostic(Diagnostic.Phase.LEXICO,
                        "INVALID_TOKEN", t.getErrorMessage() + ": " + t.getLexeme(), t));
                if (t.getType() == TokenType.EOF) break;
            }
        } catch (UncheckedIOException e) {
            diagnostics.add(new Diagnostic(Diagnostic.Phase.IO, "READ_FAILURE", e.getCause().getMessage(),
                    tokens.isEmpty() ? new Token(TokenType.EOF, "EOF") : tokens.get(tokens.size() - 1)));
            return new AnalysisResult(tokens, diagnostics, null);
        }
        // Evita erros sintáticos em cascata sobre um fluxo léxico já corrompido.
        if (!diagnostics.isEmpty()) return new AnalysisResult(tokens, diagnostics, null);
        ParseNode tree = new SlrParser().parse(tokens, diagnostics, steps);
        if (tree != null && diagnostics.isEmpty()) new SemanticAnalyzer(diagnostics).analyze(tree);
        return new AnalysisResult(tokens, diagnostics, tree, steps == null ? Collections.<ParseStep>emptyList() : steps);
    }
}
