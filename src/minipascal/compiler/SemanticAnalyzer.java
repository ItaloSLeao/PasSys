package minipascal.compiler;

import java.util.*;
import minipascal.*;
import minipascal.compiler.SemanticTable.*;

/** Percorre a árvore já aceita pelo SLR. Não participa de decisões sintáticas. */
public final class SemanticAnalyzer {
    private final List<Diagnostic> diagnostics;
    private static final class Value {
        // variable só permanece em identificador direto. Operações e parênteses
        // retiram esse atributo para impedir expressões em parâmetros por var.
        final Type type;
        final Symbol variable;
        Value(Type type, Symbol variable) { this.type = type; this.variable = variable; }
    }
    public SemanticAnalyzer(List<Diagnostic> diagnostics) { this.diagnostics = diagnostics; }
    private void error(String code, String message, Token token) {
        diagnostics.add(new Diagnostic(Diagnostic.Phase.SEMANTICO, code, message, token));
    }
    private Symbol symbol(Token name, Kind kind, Type type) {
        return new Symbol(name, kind, type, Collections.emptyList());
    }
    /** Não substitui a declaração anterior: um erro de duplicidade não altera
     * retroativamente os tipos já visíveis no restante da análise. */
    private void declare(Scope scope, Symbol symbol) {
        Symbol old = scope.define(symbol);
        if (old != null) error("DUPLICATE_DECLARATION", "Nome '" + symbol.name.getLexeme()
                + "' já declarado neste escopo (linha " + old.name.getLine() + ")", symbol.name);
    }
    public void analyze(ParseNode program) {
        Scope root = new Scope(null);
        for (String name : Arrays.asList("read", "write", "writeln")) {
            declare(root, symbol(new Token(TokenType.IDENTIFIER, name), Kind.BUILTIN, Type.ERROR));
        }
        declare(root, symbol(program.child(1).token, Kind.PROGRAM, Type.ERROR));
        block(program.child(3), root);
    }
    private Type type(ParseNode node) {
        return Type.valueOf(node.child(0).token.getLexeme().toUpperCase(Locale.ROOT));
    }
    private List<Token> names(ParseNode node) {
        List<Token> result = new ArrayList<>();
        if (node.children.size() == 1) result.add(node.child(0).token);
        else { result.addAll(names(node.child(0))); result.add(node.child(2).token); }
        return result;
    }
    /** Índices correspondem a Block -> VarSections ProcDecls begin Statements end.
     * Alterar a BNF exige atualizar esta ligação entre árvore e semântica. */
    private void block(ParseNode node, Scope scope) {
        variables(node.child(0), scope);
        procedures(node.child(1), scope);
        statements(node.child(3), scope);
    }
    private void variables(ParseNode node, Scope scope) {
        if (node.symbol.equals("Declaration")) {
            Type declaredType = type(node.child(2));
            for (Token name : names(node.child(0))) declare(scope, symbol(name, Kind.VARIABLE, declaredType));
        } else for (ParseNode child : node.children) {
            if (child.token == null) variables(child, scope);
        }
    }
    /** Expande grupos como var a,b: integer preservando ordem e modo de passagem,
     * pois a posição de cada formal será comparada com a dos argumentos reais. */
    private void parameterGroups(ParseNode node, List<Parameter> result) {
        if (node.symbol.equals("ParamGroup")) {
            boolean reference = !node.child(0).children.isEmpty();
            Type declaredType = type(node.child(3));
            for (Token name : names(node.child(1))) result.add(new Parameter(name, declaredType, reference));
        } else for (ParseNode child : node.children) {
            if (child.token == null) parameterGroups(child, result);
        }
    }
    private void procedures(ParseNode node, Scope parent) {
        if (!node.symbol.equals("ProcDecl")) {
            for (ParseNode child : node.children) if (child.token == null) procedures(child, parent);
            return;
        }
        List<Parameter> parameters = new ArrayList<>();
        parameterGroups(node.child(2), parameters);
        // A assinatura é registrada antes do corpo: permite recursão própria,
        // mas não chamadas a procedimentos irmãos declarados posteriormente.
        declare(parent, new Symbol(node.child(1).token, Kind.PROCEDURE, Type.ERROR, parameters));
        Scope local = new Scope(parent);
        for (Parameter p : parameters) declare(local, symbol(p.name, Kind.PARAMETER, p.type));
        block(node.child(4), local);
    }
    private void statements(ParseNode node, Scope scope) {
        if (node.children.size() == 3) {
            statements(node.child(0), scope);
            statement(node.child(1), scope);
        } else statement(node.child(0), scope);
    }
    /** BOOLEAN é interno: não há coerção de inteiro para condição. ERROR evita
     * repetir uma falha que já foi relatada dentro da expressão. */
    private void condition(ParseNode expression, Scope scope) {
        Value value = expression(expression, scope);
        if (value.type != Type.ERROR && value.type != Type.BOOLEAN)
            error("CONDITION_TYPE", "Condição deve ser uma comparação relacional", expression.origin());
    }
    private void statement(ParseNode node, Scope scope) {
        if (node.children.size() == 1) { statement(node.child(0), scope); return; }
        String first = node.child(0).symbol;
        if (first.equals("if")) {
            condition(node.child(1), scope);
            statement(node.child(3), scope);
            if (node.children.size() == 6) statement(node.child(5), scope);
        } else if (first.equals("while")) {
            condition(node.child(1), scope);
            statement(node.child(3), scope);
        } else if (first.equals("begin")) {
            statements(node.child(1), scope);
        } else if (first.equals("id")) {
            Token name = node.child(0).token;
            if (node.children.size() == 3) {
                Symbol target = variable(name, scope);
                Value value = expression(node.child(2), scope);
                if (target != null && !compatible(target.type, value.type))
                    error("ASSIGNMENT_TYPE", "Não é possível atribuir " + value.type + " a " + target.type, name);
            } else call(name, node.child(1), scope);
        } else throw new IllegalStateException("Comando sem ação semântica: " + node.symbol);
    }
    private Symbol variable(Token name, Scope scope) {
        Symbol found = scope.resolve(name.getLexeme());
        if (found == null) error("UNDECLARED_NAME", "Nome '" + name.getLexeme() + "' não declarado", name);
        else if (!found.isVariable()) {
            error("NOT_VARIABLE", "Nome '" + name.getLexeme() + "' não é variável", name);
            found = null;
        }
        return found;
    }
    private boolean numeric(Type type) { return type == Type.INTEGER || type == Type.REAL; }
    /** Compatibilidade por valor admite somente a promoção integer -> real.
     * Referências são verificadas separadamente e exigem igualdade de tipos. */
    private boolean compatible(Type target, Type source) {
        return target == Type.ERROR || source == Type.ERROR || target == source || target == Type.REAL && source == Type.INTEGER;
    }
    private Value value(Type type) { return new Value(type, null); }
    /** Usa a estrutura da árvore já construída pelo SLR, sem reanalisar texto:
     * um filho propaga tipo; sinal é unário; três filhos formam operação binária.
     * Assim a precedência definida na BNF também governa a checagem de tipos. */
    private Value expression(ParseNode node, Scope scope) {
        if (node.symbol.equals("Factor")) {
            if (node.children.size() == 3) return value(expression(node.child(1), scope).type);
            Token token = node.child(0).token;
            switch (token.getType()) {
                case INTEGER_CONST: return value(Type.INTEGER);
                case REAL_CONST: return value(Type.REAL);
                case CHAR_CONST: return value(Type.CHAR);
                case STRING_CONST: return value(Type.STRING);
                case IDENTIFIER:
                    Symbol found = variable(token, scope);
                    return new Value(found == null ? Type.ERROR : found.type, found);
                default: throw new IllegalStateException("Fator inesperado");
            }
        }
        if (node.children.size() == 1) return expression(node.child(0), scope);
        if (node.children.size() == 2) {
            Value operand = expression(node.child(1), scope);
            if (operand.type != Type.ERROR && !numeric(operand.type)) {
                error("OPERAND_TYPE", "Sinal exige operando numérico", node.origin());
                return value(Type.ERROR);
            }
            return value(operand.type);
        }
        Value left = expression(node.child(0), scope);
        Value right = expression(node.child(2), scope);
        Token operator = node.child(1).origin();
        if (left.type == Type.ERROR || right.type == Type.ERROR) return value(Type.ERROR);
        if (node.symbol.equals("Expr")) {
            boolean comparable = numeric(left.type) && numeric(right.type)
                    || left.type == right.type && (left.type == Type.CHAR || left.type == Type.STRING);
            if (!comparable) error("COMPARISON_TYPE", "Tipos incompatíveis na comparação: "
                    + left.type + " e " + right.type, operator);
            return value(comparable ? Type.BOOLEAN : Type.ERROR);
        }
        String op = operator.getLexeme().toLowerCase(Locale.ROOT);
        if (!numeric(left.type) || !numeric(right.type)) {
            error("OPERAND_TYPE", "Operador '" + op + "' exige operandos numéricos", operator);
            return value(Type.ERROR);
        }
        if ((op.equals("div") || op.equals("mod")) && (left.type != Type.INTEGER || right.type != Type.INTEGER)) {
            error("INTEGER_OPERANDS", "Operador '" + op + "' exige dois inteiros", operator);
            return value(Type.ERROR);
        }
        return value(op.equals("/") || left.type == Type.REAL || right.type == Type.REAL ? Type.REAL : Type.INTEGER);
    }
    private void arguments(ParseNode node, List<ParseNode> out) {
        if (node.symbol.equals("Expr")) out.add(node);
        else for (ParseNode child : node.children) if (child.token == null) arguments(child, out);
    }
    /** Analisa todos os argumentos antes da assinatura para coletar falhas
     * independentes. Parâmetro var exige destino direto e tipo exato. */
    private void call(Token name, ParseNode args, Scope scope) {
        List<ParseNode> expressions = new ArrayList<>();
        arguments(args, expressions);
        List<Value> values = new ArrayList<>();
        for (ParseNode e : expressions) values.add(expression(e, scope));
        Symbol target = scope.resolve(name.getLexeme());
        if (target == null) { error("UNDECLARED_NAME", "Procedimento '" + name.getLexeme() + "' não declarado", name); return; }
        if (target.kind == Kind.BUILTIN) {
            builtin(name, expressions, values);
            return;
        }
        if (target.kind != Kind.PROCEDURE) { error("NOT_PROCEDURE", "Nome '" + name.getLexeme() + "' não é procedimento", name); return; }
        if (values.size() != target.parameters.size()) error("ARGUMENT_COUNT", "Procedimento '" + name.getLexeme()
                + "' espera " + target.parameters.size() + " argumento(s), recebeu " + values.size(), name);
        for (int i = 0; i < Math.min(values.size(), target.parameters.size()); i++) {
            Value actual = values.get(i);
            Parameter formal = target.parameters.get(i);
            Token origin = expressions.get(i).origin();
            if (actual.type == Type.ERROR) continue;
            if (formal.reference && actual.variable == null)
                error("REFERENCE_REQUIRED", "Argumento " + (i + 1) + " deve ser uma variável para parâmetro var", origin);
            if (formal.reference ? actual.type != formal.type : !compatible(formal.type, actual.type))
                error("ARGUMENT_TYPE", "Argumento " + (i + 1) + ": esperado " + formal.type + ", recebido " + actual.type, origin);
        }
    }
    /** Os predefinidos são apenas verificados, nunca executados pelo compilador.
     * read exige destinos; write exige valores; writeln permite nenhum argumento. */
    private void builtin(Token name, List<ParseNode> expressions, List<Value> values) {
        String key = name.getLexeme().toLowerCase(Locale.ROOT);
        if (!key.equals("writeln") && values.isEmpty()) error("ARGUMENT_COUNT", key + " exige ao menos um argumento", name);
        for (int i = 0; i < values.size(); i++) {
            Value actual = values.get(i);
            if (actual.type == Type.ERROR) continue;
            if (key.equals("read") && actual.variable == null)
                error("REFERENCE_REQUIRED", "read exige variáveis como destino", expressions.get(i).origin());
            if (actual.type == Type.BOOLEAN)
                error("ARGUMENT_TYPE", key + " aceita integer, real, char ou string", expressions.get(i).origin());
        }
    }
}
