package minipascal.gui;

import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Stage;
import minipascal.*;
import minipascal.compiler.MiniPascalCompiler;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** A GUI usa a mesma fachada da CLI e descarta resultados de entradas já editadas. */
public class LexerController {
    @FXML private TextArea inputArea;
    @FXML private TextArea outputArea;
    @FXML private Label fileNameLabel;
    @FXML private Button lexicalButton;
    @FXML private Button analyzeButton;
    private long revision;
    private boolean resultAvailable;

    @FXML void initialize() {
        inputArea.textProperty().addListener((observable, previous, current) -> {
            revision++;
            resultAvailable = false;
            outputArea.clear();
            fileNameLabel.setText("Entrada alterada — execute a análise");
        });
    }
    @FXML void abrirArquivo(ActionEvent event) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Abrir Código Mini Pascal");
        chooser.getExtensionFilters().add(new ExtensionFilter("Arquivos de Texto (*.txt)", "*.txt"));
        File file = chooser.showOpenDialog((Stage) inputArea.getScene().getWindow());
        if (file == null) return;
        try {
            inputArea.setText(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            fileNameLabel.setText(file.getName());
            outputArea.clear();
            resultAvailable = false;
        } catch (IOException e) { outputArea.setText("Erro ao abrir o arquivo: " + e.getMessage()); }
    }
    @FXML void analisarCodigo(ActionEvent event) { analyze(false); }
    @FXML void analisarPrograma(ActionEvent event) { analyze(true); }
    /** Abre a janela que reproduz a análise SLR(1) passo a passo para a entrada atual. */
    @FXML void visualizarAnalise(ActionEvent event) { TraceWindow.open(inputArea.getScene().getWindow(), inputArea.getText()); }

    /** Captura uma revisão e devolve o trabalho à thread JavaFX via Task.
     * A comparação de revisões impede uma tarefa antiga de sobrescrever o texto
     * editado enquanto o compilador trabalhava em segundo plano. */
    private void analyze(boolean complete) {
        final String source = inputArea.getText();
        final long requestedRevision = revision;
        resultAvailable = false;
        lexicalButton.setDisable(true);
        analyzeButton.setDisable(true);
        outputArea.setText("Analisando...");
        Task<String> task = new Task<String>() {
            @Override protected String call() {
                if (complete) return new MiniPascalCompiler().analyze(source).format();
                Lexer lexer = new Lexer(new StringReader(source));
                StringBuilder out = new StringBuilder();
                while (true) {
                    Token token = lexer.nextToken();
                    if (token.getType() == TokenType.EOF) return out.toString();
                    out.append('<').append(token.getLexeme()).append(", ")
                            .append(token.getType().getDescription()).append(">\n");
                }
            }
        };
        task.setOnSucceeded(event -> {
            if (revision == requestedRevision) {
                outputArea.setText(task.getValue());
                resultAvailable = true;
                fileNameLabel.setText(complete ? "Análise sintática e semântica concluída" : "Análise léxica concluída");
            }
            lexicalButton.setDisable(false);
            analyzeButton.setDisable(false);
        });
        task.setOnFailed(event -> {
            if (revision == requestedRevision) outputArea.setText("Falha na análise: " + task.getException().getMessage());
            lexicalButton.setDisable(false);
            analyzeButton.setDisable(false);
        });
        Thread worker = new Thread(task, "passyn-analysis");
        worker.setDaemon(true);
        worker.start();
    }
    @FXML void salvarSaida(ActionEvent event) {
        if (!resultAvailable) {
            outputArea.setText("Execute uma análise da entrada atual antes de salvar.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar Resultado");
        chooser.setInitialFileName("resultado.txt");
        chooser.getExtensionFilters().add(new ExtensionFilter("Arquivos de Texto (*.txt)", "*.txt"));
        File file = chooser.showSaveDialog((Stage) outputArea.getScene().getWindow());
        if (file == null) return;
        try (Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            writer.write(outputArea.getText());
            fileNameLabel.setText("Salvo: " + file.getName());
        } catch (IOException e) { outputArea.setText("Erro ao salvar o arquivo: " + e.getMessage()); resultAvailable = false; }
    }
}
