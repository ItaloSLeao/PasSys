package minipascal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/**
 * Analisador Léxico (Scanner) implementado como um Autômato Finito Determinístico (AFD).
 */
public class Lexer {
    private BufferedReader reader;
    private SymbolTable symbolTable;
    private int currentChar = ' '; 
    private int line = 1;
    private int column = 0;
    private boolean previousWasCR;
    private boolean initialized;
    
    private enum State {
        START, 
        IN_ID, 
        IN_INT, 
        IN_REAL_DOT,      // ponto apos parte inteira (exige ao menos um digito)
        IN_REAL, 
        IN_REAL_E,        // e ou E no float
        IN_REAL_E_SIGN,   // + ou - apos o e
        IN_REAL_EXP,      // digitos do expoente
        IN_STRING, 
        IN_CHAR, 
        IN_CHAR_END,
        IN_COMMENT_START, 
        IN_COMMENT, 
        IN_COMMENT_END,
        IN_ASSIGN, 
        IN_LESS, 
        IN_GREATER,
        DONE
    }

    public Lexer(Reader reader) {
        this.reader = new BufferedReader(reader);
        this.symbolTable = new SymbolTable();
        advance();
        // Arquivos UTF-8 de editores Windows podem começar com BOM.
        if (currentChar == '\uFEFF') {
            column = 0;
            advance();
        }
    }

    private void advance() {
        // A posição pertence ao caractere corrente, não ao buffer do Reader.
        if (initialized) {
            if (currentChar == '\r') {
                line++;
                column = 0;
                previousWasCR = true;
            } else if (currentChar == '\n') {
                if (!previousWasCR) line++;
                column = 0;
                previousWasCR = false;
            } else {
                previousWasCR = false;
            }
        }
        try {
            currentChar = reader.read();
            column++;
            initialized = true;
        } catch (IOException e) {
            // Uma leitura interrompida não pode ser confundida com EOF válido.
            throw new UncheckedIOException("Falha ao ler o código fonte", e);
        }
    }
    
    public Token nextToken() {
        State state = State.START;
        StringBuilder lexeme = new StringBuilder();
        TokenType currentType = null;
        int tokenLine = line;
        int tokenColumn = column;
        String errorMessage = null;
        
        while (state != State.DONE) {
            switch (state) {
                case START:
                    tokenLine = line;
                    tokenColumn = column;
                    if (currentChar == -1) {
                        return new Token(TokenType.EOF, "EOF", line, column);
                    } else if (Character.isWhitespace(currentChar)) {
                        advance();
                    } else if (Character.isLetter(currentChar) || currentChar == '_') {
                        state = State.IN_ID;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (Character.isDigit(currentChar)) {
                        state = State.IN_INT;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '"') {
                        state = State.IN_STRING;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '\'') {
                        state = State.IN_CHAR;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '/') {
                        state = State.IN_COMMENT_START;
                        advance();
                    } else if (currentChar == ':') {
                        state = State.IN_ASSIGN;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '<') {
                        state = State.IN_LESS;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '>') {
                        state = State.IN_GREATER;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '=') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.REL_OP;
                        state = State.DONE;
                        advance();
                    } else if (currentChar == '+' || currentChar == '-' || currentChar == '*') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.ARITH_OP;
                        state = State.DONE;
                        advance();
                    } else if (currentChar == '(' || currentChar == ')' || currentChar == ',' || currentChar == ';') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.SPECIAL_SYMBOL;
                        state = State.DONE;
                        advance();
                    } else if (currentChar == '.') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.DOT;
                        state = State.DONE;
                        advance();
                    } else {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.ERROR;
                        errorMessage = "Símbolo desconhecido";
                        state = State.DONE;
                        advance();
                    }
                    break;
                    
                case IN_ID:
                    if (Character.isLetterOrDigit(currentChar) || currentChar == '_') {
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = symbolTable.checkSymbol(lexeme.toString());
                        state = State.DONE;
                    }
                    break;
                    
                case IN_INT:
                    if (Character.isDigit(currentChar)) {
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == '.') {
                        state = State.IN_REAL_DOT;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == 'e' || currentChar == 'E') {
                        state = State.IN_REAL_E;
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.INTEGER_CONST;
                        state = State.DONE;
                    }
                    break;
                    
                case IN_REAL_DOT:
                    if (Character.isDigit(currentChar)) {
                        state = State.IN_REAL;
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.ERROR;
                        errorMessage = "Número real malformado: esperado dígito após '.'";
                        state = State.DONE;
                    }
                    break;

                case IN_REAL:
                    if (Character.isDigit(currentChar)) {
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (currentChar == 'e' || currentChar == 'E') {
                        state = State.IN_REAL_E;
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.REAL_CONST;
                        state = State.DONE;
                    }
                    break;
                    
                case IN_REAL_E:
                    if (currentChar == '+' || currentChar == '-') {
                        state = State.IN_REAL_E_SIGN;
                        lexeme.append((char) currentChar);
                        advance();
                    } else if (Character.isDigit(currentChar)) {
                        state = State.IN_REAL_EXP;
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.ERROR;
                        errorMessage = "Expoente sem dígitos";
                        state = State.DONE;
                    }
                    break;
                    
                case IN_REAL_E_SIGN:
                    if (Character.isDigit(currentChar)) {
                        state = State.IN_REAL_EXP;
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.ERROR;
                        errorMessage = "Expoente sem dígitos após o sinal";
                        state = State.DONE;
                    }
                    break;
                    
                case IN_REAL_EXP:
                    if (Character.isDigit(currentChar)) {
                        lexeme.append((char) currentChar);
                        advance();
                    } else {
                        currentType = TokenType.REAL_CONST;
                        state = State.DONE;
                    }
                    break;
                    
                case IN_STRING:
                    if (currentChar == '"') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.STRING_CONST;
                        state = State.DONE;
                        advance();
                    } else if (currentChar == -1 || currentChar == '\n' || currentChar == '\r') {
                        currentType = TokenType.ERROR; 
                        errorMessage = "String não fechada antes do fim da linha ou arquivo";
                        state = State.DONE;
                    } else {
                        lexeme.append((char) currentChar);
                        advance();
                    }
                    break;
                    
                case IN_CHAR:
                    if (currentChar == -1 || currentChar == '\n' || currentChar == '\r') {
                        currentType = TokenType.ERROR; 
                        errorMessage = "Constante caractere não fechada";
                        state = State.DONE;
                    } else if (currentChar == '\'') { 
                        lexeme.append((char) currentChar);
                        currentType = TokenType.ERROR;
                        errorMessage = "Constante caractere deve conter exatamente um caractere";
                        state = State.DONE;
                        advance();
                    } else {
                        lexeme.append((char) currentChar);
                        state = State.IN_CHAR_END;
                        advance();
                    }
                    break;
                    
                case IN_CHAR_END:
                    if (currentChar == '\'') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.CHAR_CONST;
                        state = State.DONE;
                        advance();
                    } else {
                        // Sincroniza no fechamento ou na próxima linha para evitar
                        // transformar o restante do literal em identificadores.
                        while (currentChar != -1 && currentChar != '\n'
                                && currentChar != '\r' && currentChar != '\'') {
                            lexeme.append((char) currentChar);
                            advance();
                        }
                        if (currentChar == '\'') {
                            lexeme.append('\'');
                            advance();
                        }
                        currentType = TokenType.ERROR; 
                        errorMessage = "Constante caractere deve conter exatamente um caractere e ser fechada";
                        state = State.DONE;
                    }
                    break;
                    
                case IN_COMMENT_START:
                    if (currentChar == '*') {
                        state = State.IN_COMMENT; 
                        advance();
                    } else {
                        lexeme.append('/');
                        currentType = TokenType.ARITH_OP;
                        state = State.DONE;
                    }
                    break;
                    
                case IN_COMMENT:
                    if (currentChar == '*') {
                        state = State.IN_COMMENT_END;
                        advance();
                    } else if (currentChar == -1) {
                        lexeme.append("/*...");
                        currentType = TokenType.ERROR;
                        errorMessage = "Comentário de bloco não fechado";
                        state = State.DONE;
                    } else {
                        advance();
                    }
                    break;
                    
                case IN_COMMENT_END:
                    if (currentChar == '/') {
                        state = State.START; 
                        lexeme.setLength(0);
                        advance();
                    } else if (currentChar == -1) {
                        lexeme.append("/*...");
                        currentType = TokenType.ERROR;
                        errorMessage = "Comentário de bloco não fechado";
                        state = State.DONE;
                    } else if (currentChar == '*') {
                        advance();
                    } else {
                        state = State.IN_COMMENT;
                        advance();
                    }
                    break;
                    
                case IN_ASSIGN:
                    if (currentChar == '=') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.ASSIGN_OP;
                        advance();
                    } else {
                        currentType = TokenType.SPECIAL_SYMBOL;
                    }
                    state = State.DONE;
                    break;
                    
                case IN_LESS:
                    if (currentChar == '=') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.REL_OP;
                        advance();
                    } else if (currentChar == '>') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.REL_OP;
                        advance();
                    } else {
                        currentType = TokenType.REL_OP;
                    }
                    state = State.DONE;
                    break;
                    
                case IN_GREATER:
                    if (currentChar == '=') {
                        lexeme.append((char) currentChar);
                        currentType = TokenType.REL_OP;
                        advance();
                    } else {
                        currentType = TokenType.REL_OP;
                    }
                    state = State.DONE;
                    break;
                    
                case DONE:
                    break;
            }
        }
        
        return new Token(currentType, lexeme.toString(), tokenLine, tokenColumn, errorMessage);
    }
}
