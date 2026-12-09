package minipascal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import minipascal.compiler.*;

/**
 * Ponto de entrada unificado do programa.
 * Sem argumentos abre JavaFX; com argumentos oferece análise e exportação na CLI.
 */
public class Main {
    public static void main(String[] args) {
        if (args.length == 0) {
            try {
                Class.forName("minipascal.gui.MainApp").getMethod("main", String[].class).invoke(null, (Object) args);
            } catch (ReflectiveOperationException | LinkageError e) {
                System.err.println("Não foi possível iniciar a GUI. Confira JavaFX ou use --help. " + e.getMessage());
                System.exit(2);
            }
            return;
        }
        System.exit(run(args));
    }

    /** CLI sem dependência de JavaFX: útil para testes e integração automática. */
    public static int run(String[] args) {
        try {
            if (args[0].equals("--help")) {
                System.out.println("PasSyn: --analyze entrada.txt [saida.txt] | --tokens entrada.txt [saida.txt] | --tables [saida.txt]");
                return 0;
            }
            String output;
            int exit = 0;
            int destination;
            if (args[0].equals("--tables") && args.length <= 2) {
                output = SlrParser.table().describe();
                destination = 1;
            } else if ((args[0].equals("--analyze") || args[0].equals("--tokens")) && args.length >= 2 && args.length <= 3) {
                destination = 2;
                if (args[0].equals("--analyze")) {
                    AnalysisResult result = new MiniPascalCompiler().analyze(Paths.get(args[1]));
                    output = result.format();
                    exit = result.isSuccess() ? 0 : result.diagnostics.stream()
                            .anyMatch(d -> d.phase == Diagnostic.Phase.IO) ? 2 : 1;
                } else {
                    StringBuilder text = new StringBuilder();
                    try (Reader reader = Files.newBufferedReader(Paths.get(args[1]), StandardCharsets.UTF_8)) {
                        Lexer lexer = new Lexer(reader);
                        while (true) {
                            Token token = lexer.nextToken();
                            if (token.getType() == TokenType.EOF) break;
                            text.append('<').append(token.getLexeme()).append(", ")
                                    .append(token.getType().getDescription()).append(">\n");
                            if (token.getType() == TokenType.ERROR) exit = 1;
                        }
                    }
                    output = text.toString();
                }
            } else {
                System.err.println("Argumentos inválidos. Use --help.");
                return 2;
            }
            if (args.length > destination) Files.write(Paths.get(args[destination]), output.getBytes(StandardCharsets.UTF_8));
            else System.out.print(output);
            return exit;
        } catch (IOException | UncheckedIOException e) {
            System.err.println("Erro de arquivo: " + e.getMessage());
            return 2;
        }
    }
}
