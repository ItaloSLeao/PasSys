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
}
