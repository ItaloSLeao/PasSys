package minipascal.compiler;

import minipascal.Token;

/** Diagnóstico estável para a API, o terminal e a interface. */
public final class Diagnostic {
    public enum Phase { LEXICO, SINTATICO, SEMANTICO, IO }
    public final Phase phase;
    public final String code;
    public final String message;
    public final int line;
    public final int column;

    public Diagnostic(Phase phase, String code, String message, Token token) {
        this(phase, code, message, token.getLine(), token.getColumn());
    }

    public Diagnostic(Phase phase, String code, String message, int line, int column) {
        this.phase = phase;
        this.code = code;
        this.message = message;
        this.line = line;
        this.column = column;
    }

    @Override public String toString() {
        return phase + " [" + code + "] linha " + line + ", coluna " + column + ": " + message;
    }
}
