package minipascal;

import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import java.util.Locale;

/**
 * Tabela de Símbolos inicializada com as palavras reservadas da linguagem Mini-Pascal.
 */
public class SymbolTable {
    private static final Map<String, TokenType> TABLE = createTable();

    public SymbolTable() {
        // O dicionário imutável é compartilhado entre todas as análises.
    }

    /**
     * Inicializa a tabela de símbolos de forma eficiente (usando Hash) 
     * com as palavras reservadas especificadas.
     */
    private static Map<String, TokenType> createTable() {
        Map<String, TokenType> table = new HashMap<>();
        // Lista de palavras reservadas fornecidas na especificação
        String[] reserved = {
            "ABSOLUTE", "ARRAY", "BEGIN", "CASE", "CHAR", "CONST", "DIV", "DO", "DOWTO", 
            "ELSE", "END", "EXTERNAL", "FILE", "FOR", "FORWARD", "FUNC", "FUNCTION", 
            "GOTO", "IF", "IMPLEMENTATION", "INTEGER", "INTERFACE", "INTERRUPT", "LABEL", 
            "MAIN", "NIL", "NIT", "OF", "PACKED", "PROC", "PROGRAM", "REAL", "RECORD", 
            "REPEAT", "SET", "SHL", "SHR", "STRING", "THEN", "TO", "TYPE", "UNIT", 
            "UNTIL", "USES", "VAR", "WHILE", "WITH", "XOR", "PROCEDURE"
        };
        
        // Consulta normalizada com Locale.ROOT; uma chave por palavra basta.
        for (String word : reserved) {
            table.put(word, TokenType.RESERVED_WORD);
        }

        // Operadores Lógicos (and, or, not)
        table.put("AND", TokenType.LOGICAL_OP);
        table.put("OR", TokenType.LOGICAL_OP);
        table.put("NOT", TokenType.LOGICAL_OP);
        
        // Operador Aritmético (mod)
        table.put("MOD", TokenType.ARITH_OP);
        return Collections.unmodifiableMap(table);
    }

    /**
     * Verifica se um lexema lido já está na tabela de símbolos (ex: palavra reservada)
     * Se não estiver, é classificado como identificador.
     * 
     * @param lexeme a cadeia lida
     * @return o TokenType correspondente
     */
    public TokenType checkSymbol(String lexeme) {
        // Busca na tabela. Se não encontrar, retorna como IDENTIFIER (padrão)
        return TABLE.getOrDefault(lexeme.toUpperCase(Locale.ROOT), TokenType.IDENTIFIER);
    }
}
