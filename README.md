# PasSyn - Analisador Sintático Mini Pascal (UESB)

Este projeto (**PasSyn**) é um Analisador Léxico, Sintático **SLR(1)** e Semântico para uma versão simplificada da linguagem **Pascal (Mini_Pascal)**. Evolui o analisador léxico (`PasLex`, baseado em Autômatos Finitos Determinísticos) com parsing ascendente shift-reduce e verificação semântica em Java, respeitando as especificações da disciplina de Compiladores (2026.2).

## Estrutura do Projeto
- `src/minipascal/`
  - `Lexer.java`: Implementação baseada no AFD, gerenciando as transições de estado para a identificação dos tokens.
  - `SymbolTable.java`: Tabela de Símbolos desenvolvida com Hashes, contendo todas as palavras reservadas.
  - `Token.java` / `TokenType.java`: Classes auxiliares para armazenar categoria, lexema, linha e coluna.
  - `Main.java`: Ponto de entrada unificado — delega para a Interface Gráfica (ou execução via terminal).
- `src/minipascal/compiler/`
  - `Grammar.java`: Gramática livre de contexto da linguagem Mini_Pascal e cálculo de FIRST e FOLLOW.
  - `SlrTable.java` / `SlrParser.java`: Construção das tabelas ACTION/GOTO e motor do analisador sintático SLR(1).
  - `ParseNode.java`: Estrutura da árvore sintática gerada nas reduções.
  - `ParseStep.java`: Registro de cada passo do analisador (pilha, lookahead, ação), usado pelo visualizador.
  - `SemanticAnalyzer.java` / `SemanticTable.java`: Validação de escopos, declarações, tipos e parâmetros.
  - `MiniPascalCompiler.java`: Fachada que integra as análises léxica, sintática e semântica.
  - `AnalysisResult.java` / `Diagnostic.java`: Formatação do resultado (`OK` ou erros com linha e coluna).
- `src/minipascal/gui/`
  - `MainApp.java`: Inicializa a janela JavaFX.
  - `LexerController.java`: Controlador FXML com lógica de abertura/salvamento de arquivos e execução das análises.
  - `TraceWindow.java`: Janela do Visualizador da Análise SLR(1) (pilha, ACTION/GOTO, autômato, árvore, gramática).
  - `AutomatonView.java`: Desenho do autômato LR(0) e do passo atual sobre ele.
  - `MainView.fxml`: Layout da interface gráfica.
  - `rainbow.css`: Tema visual arco-íris.

---

## 🚀 Como Executar o Projeto

Certifique-se de ter o **Java 8 (JDK 1.8.x)** ou superior instalado na sua máquina. O Java 8 é a versão mais recomendada pois o JavaFX é embutido nativamente.

### 1. Compilar

**Linux / macOS:**
```bash
mkdir -p bin
javac -encoding UTF-8 -d bin -sourcepath src src/minipascal/*.java src/minipascal/compiler/*.java src/minipascal/gui/*.java
```

**Windows (CMD):**
```cmd
mkdir bin
javac -encoding UTF-8 -d bin -sourcepath src src\minipascal\*.java src\minipascal\compiler\*.java src\minipascal\gui\*.java
```

---

### 2. Copiar recursos de interface

**Linux / macOS:**
```bash
cp src/minipascal/gui/MainView.fxml bin/minipascal/gui/
cp src/minipascal/gui/rainbow.css bin/minipascal/gui/
```

**Windows (CMD):**
```cmd
copy src\minipascal\gui\MainView.fxml bin\minipascal\gui\
copy src\minipascal\gui\rainbow.css bin\minipascal\gui\
```

---

### 3. Executar

```bash
java -cp bin minipascal.gui.MainApp
```

---

## 🖥️ Como usar a Interface

1. Clique em **"📂 Abrir Arquivo .txt"** e selecione o arquivo com o código Pascal a ser analisado.
2. O conteúdo do arquivo será carregado automaticamente na área de **Código Fonte (Entrada)**.
3. Clique em **"Analisar Programa (SLR)"** para executar a análise sintática e semântica (retornando `OK` ou os erros com linha e coluna).
4. Clique em **"Visualizar Passos (SLR)"** para abrir o Visualizador da Análise (veja abaixo).
5. *(Alternativo)* Clique em **"Listar Tokens"** para executar apenas o Analisador Léxico no formato `<lexema, categoria>`.
6. *(Opcional)* Clique em **"💾 Salvar Saída .txt"** para exportar o resultado da análise para um arquivo.

> **Dica:** Você também pode digitar ou colar código diretamente na área de entrada sem precisar abrir um arquivo.

---

## 🔍 Visualizador da Análise SLR(1)

O botão **"Visualizar Passos (SLR)"** abre uma segunda janela que reproduz, passo a passo, o que o analisador sintático fez com o código que está na área de entrada. A janela principal continua funcionando normalmente.

**Controles:** `⏮ Início`, `◀ Anterior`, `Próximo ▶`, `Fim ⏭`, `▶ Reproduzir` (com controle de velocidade) e a barra de passos. Atalhos: `←` `→` (passo anterior/próximo), `Home` `End` e `Espaço` (reproduzir/pausar).

**O que aparece a cada passo:**
- **Entrada:** os tokens, com o *lookahead* em destaque e os já consumidos apagados.
- **Ação:** `ACTION[estado, lookahead]` e o que ela faz (shift, reduce com o `GOTO` calculado, accept ou erro).
- **Pilha:** estados e símbolos (topo no alto). Em um *shift* mostra o estado que será empilhado; em um *reduce* mostra em vermelho o que será desempilhado, em amarelo o estado exposto e o destino do `GOTO`.
- **Estado:** itens LR(0), transições e reduções (com FOLLOW) do estado no topo. Clique em qualquer estado da pilha ou do grafo para inspecioná-lo.

**Abas:**
- **Passos:** tabela com todos os passos (pilha, entrada restante e ação). Clique em uma linha para ir até ela.
- **Tabela ACTION / GOTO:** a tabela SLR(1) completa, com a célula consultada no passo (amarela) e a célula de GOTO usada em um reduce (magenta).
- **Autômato LR(0):** modo *Pilha, passo a passo* (a pilha vira uma corrente de estados, com o leque de transições possíveis a partir do topo e o `GOTO` tracejado) e modo *Autômato completo* (todos os estados e transições, com o caminho da pilha destacado; aceita zoom).
- **Árvore sintática:** as árvores que estão na pilha naquele passo; ao final do *accept* resta uma só.
- **Gramática, FIRST e FOLLOW:** produções numeradas (`rN`) e a tabela de FIRST/FOLLOW.
- **Diagnósticos:** a mesma saída da análise. Se houver erro léxico, o SLR(1) não roda e a janela avisa.

> O visualizador apenas observa o analisador: o resultado da análise (`OK` ou erros) é o mesmo com ou sem ele.

---

## 📐 Gramática

A gramática é a do enunciado do trabalho (`PROG`, `BLOCO`, `PALIST`, `COMANDO`, `EXPR`, `SIEXPR`, `TERMO`, `FATOR`). Os operadores lógicos `and`, `or` e `not` são reconhecidos pelo analisador léxico, mas **não fazem parte da gramática sintática** do enunciado, então uma condição como `if (a <> b) and (c > 1) then` é rejeitada. Ajustes feitos para a gramática ser SLR(1) e cobrir os tipos da linguagem: `else` associado ao `if` mais próximo (`Matched`/`Unmatched`), `ident`/`variavel`/`proc` unificados em `id`, e `FATOR` aceitando constantes `char`/`string` e `TERMO` aceitando `/`.

O arquivo `entrada.txt` é um programa de exemplo aceito pela linguagem (resultado `OK`).
