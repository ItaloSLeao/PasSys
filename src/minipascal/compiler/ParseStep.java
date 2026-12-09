package minipascal.compiler;

import java.util.*;
import minipascal.Token;

/**
 * Um passo do analisador SLR(1), capturado ANTES de a ação ser executada.
 * Serve apenas para visualização: a decisão do parser continua vindo só de ACTION/GOTO.
 */
public final class ParseStep {
    public enum Kind { SHIFT, REDUCE, ACCEPT, ERROR }

    /** Número do passo, começando em 1. */
    public final int number;
    public final Kind kind;
    /** Pilha de estados, base primeiro (o estado 0 sempre está presente). */
    public final List<Integer> states;
    /** Símbolos da pilha, alinhados a states[1..]: um nó a menos que estados. */
    public final List<ParseNode> nodes;
    /** Índice, na lista de tokens, do símbolo de lookahead. */
    public final int cursor;
    public final Token lookahead;
    /** Terminal da gramática correspondente ao lookahead (id, num, ;, begin, $...). */
    public final String terminal;
    /** Produção reduzida (apenas em REDUCE; senão null). */
    public final Grammar.Production production;
    /** Estado empilhado: destino do shift ou do GOTO após reduzir; -1 nos demais casos. */
    public final int target;
    /** Estado que fica no topo depois de desempilhar o lado direito (REDUCE); -1 nos demais. */
    public final int exposedState;
    /** Explicação em português do que o analisador faz neste passo. */
    public final String message;

    ParseStep(int number, Kind kind, List<Integer> states, List<ParseNode> nodes, int cursor, Token lookahead,
              String terminal, Grammar.Production production, int target, int exposedState, String message) {
        this.number = number;
        this.kind = kind;
        this.states = Collections.unmodifiableList(new ArrayList<>(states));
        this.nodes = Collections.unmodifiableList(new ArrayList<>(nodes));
        this.cursor = cursor;
        this.lookahead = lookahead;
        this.terminal = terminal;
        this.production = production;
        this.target = target;
        this.exposedState = exposedState;
        this.message = message;
    }

    /** Estado no topo da pilha. */
    public int topState() { return states.get(states.size() - 1); }

    /** Abreviação usada nas tabelas: s5, r12, acc ou erro. */
    public String shortAction() {
        switch (kind) {
            case SHIFT: return "s" + target;
            case REDUCE: return "r" + production.index;
            case ACCEPT: return "acc";
            default: return "erro";
        }
    }
}
