package minipascal;

public enum TokenType {
    RESERVED_WORD("Palavra reservada"),
    IDENTIFIER("Identificador"),
    INTEGER_CONST("Número inteiro"),
    REAL_CONST("Número real"),
    CHAR_CONST("Constante caractere"),
    STRING_CONST("Constante string"),
    ASSIGN_OP("Atribuição"),
    ARITH_OP("Operador aritmético"),
    REL_OP("Operador relacional"),
    LOGICAL_OP("Operador lógico"),
    SPECIAL_SYMBOL("Símbolo especial"),
    DOT("Fim"),
    EOF("EOF"),
    ERROR("Erro léxico");

    private final String description;

    TokenType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
