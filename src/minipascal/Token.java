package minipascal;

/**
 * Representa um Token gerado pelo Analisador Léxico.
 */
public class Token {
    private TokenType type;
    private String lexeme;
    private final int line;
    private final int column;
    private final String errorMessage;

    public Token(TokenType type, String lexeme) {
        this(type, lexeme, 1, 1, null);
    }

    public Token(TokenType type, String lexeme, int line, int column) {
        this(type, lexeme, line, column, null);
    }

    public Token(TokenType type, String lexeme, int line, int column, String errorMessage) {
        this.type = type;
        this.lexeme = lexeme;
        this.line = line;
        this.column = column;
        this.errorMessage = errorMessage;
    }

    public int getLine() { return line; }
    public int getColumn() { return column; }
    public String getErrorMessage() { return errorMessage; }

    public TokenType getType() { 
        return type; 
    }
    
    public String getLexeme() { 
        return lexeme; 
    }

    @Override
    public String toString() {
        return "<" + type.toString().toLowerCase() + ", " + lexeme + ">";
    }
}
