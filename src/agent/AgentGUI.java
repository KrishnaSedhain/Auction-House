package agent;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

/**
 * JavaFX application that prompts the user for bank connection parameters
 * and launches the main auction agent interface.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AgentGUI extends Application {

    /**
     * Application entry point. Launches the JavaFX runtime.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Called by the JavaFX runtime to initialize the primary stage.
     * Displays a configuration dialog for bank connection settings.
     *
     * @param primaryStage the primary application window
     */
    @Override
    public void start(Stage primaryStage) {
        showConfigDialog(primaryStage);
    }

    /**
     * Shows a modal dialog to gather bank IP, port, agent name, and initial balance.
     * Validates input and then initializes the main application window.
     *
     * @param owner the stage that owns this dialog
     */
    private void showConfigDialog(Stage owner) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Agent Configuration");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        Label ipLabel     = new Label("Bank IP:");
        TextField ipField = new TextField("localhost");

        Label portLabel     = new Label("Bank Port:");
        TextField portField = new TextField("9625");

        Label nameLabel     = new Label("Agent Name:");
        TextField nameField = new TextField("Alice");

        Label balLabel      = new Label("Initial Balance:");
        TextField balField  = new TextField("1000");

        grid.add(ipLabel,    0, 0);
        grid.add(ipField,    1, 0);
        grid.add(portLabel,  0, 1);
        grid.add(portField,  1, 1);
        grid.add(nameLabel,  0, 2);
        grid.add(nameField,  1, 2);
        grid.add(balLabel,   0, 3);
        grid.add(balField,   1, 3);

        Button submit = new Button("Submit");
        HBox hb = new HBox(submit);
        hb.setAlignment(Pos.CENTER_RIGHT);
        grid.add(hb, 1, 4);

        submit.setOnAction(e -> {
            String bankIp = ipField.getText().trim();
            String name   = nameField.getText().trim();
            int bankPort;
            double initialBalance;
            try {
                bankPort       = Integer.parseInt(portField.getText().trim());
                initialBalance = Double.parseDouble(balField.getText().trim());
            } catch (NumberFormatException ex) {
                Alert alert = new Alert(
                        Alert.AlertType.ERROR,
                        "Port must be an integer and balance must be a number.",
                        ButtonType.OK
                );
                alert.showAndWait();
                return;
            }

            dialog.close();
            initMainWindow(owner, bankIp, bankPort, name, initialBalance);
        });

        Scene scene = new Scene(grid);
        dialog.setScene(scene);
        dialog.showAndWait();
    }

    /**
     * Initializes and displays the main auction agent window.
     * Constructs the Agent and AgentController, then delegates UI setup.
     *
     * @param primaryStage    the main application stage
     * @param bankIp          the IP address of the bank server
     * @param bankPort        the port to connect to on the bank server
     * @param name            the name for the agent's bank account
     * @param initialBalance  the initial balance for the bank account
     */
    private void initMainWindow(
            Stage primaryStage,
            String bankIp,
            int bankPort,
            String name,
            double initialBalance
    ) {
        AgentController controller = new AgentController();
        Agent agent = new Agent(bankIp, bankPort, name, initialBalance, controller);
        controller.setAgent(agent);
        controller.initialize(primaryStage);
    }
}
