package minipascal.compiler;

import java.util.*;
import minipascal.Token;

/** Tabela de declarações por escopo, distinta do dicionário léxico SymbolTable. */
public final class SemanticTable {
    public enum Type { INTEGER, REAL, CHAR, STRING, BOOLEAN, ERROR }
    public enum Kind { VARIABLE, PARAMETER, PROCEDURE, BUILTIN, PROGRAM }
    public static final class Parameter {
        public final Token name;
        public final Type type;
        public final boolean reference;
        public Parameter(Token name, Type type, boolean reference) {
            this.name = name; this.type = type; this.reference = reference;
        }
    }
    public static final class Symbol {
        public final Token name;
        public final Kind kind;
        public final Type type;
        public final List<Parameter> parameters;
        public Symbol(Token name, Kind kind, Type type, List<Parameter> parameters) {
            this.name = name; this.kind = kind; this.type = type;
            this.parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
        }
        public boolean isVariable() { return kind == Kind.VARIABLE || kind == Kind.PARAMETER; }
    }
    public static final class Scope {
        private final Scope parent;
        private final Map<String, Symbol> symbols = new LinkedHashMap<>();
        public Scope(Scope parent) { this.parent = parent; }
        private String key(String name) { return name.toLowerCase(Locale.ROOT); }
        /** Retorna a declaração anterior no mesmo escopo sem substituí-la. */
        public Symbol define(Symbol symbol) { return symbols.putIfAbsent(key(symbol.name.getLexeme()), symbol); }
        public Symbol resolve(String name) {
            // O primeiro nome encontrado ganha: permite sombreamento local,
            // enquanto define() detecta duplicidade somente no escopo corrente.
            Symbol local = symbols.get(key(name));
            return local != null ? local : parent == null ? null : parent.resolve(name);
        }
    }
    private SemanticTable() { }
}
