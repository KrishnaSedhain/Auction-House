import auctionhouse.Item;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

public class AgentGUI extends Application {
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        showConfigDialog(primaryStage);
    }

    private void showConfigDialog(Stage owner) {
        // Create a modal dialog
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Agent Configuration");

        // Build form
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        Label ipLabel      = new Label("Bank IP:");
        TextField ipField  = new TextField("localhost");

        Label portLabel      = new Label("Bank Port:");
        TextField portField  = new TextField("9625");

        Label nameLabel      = new Label("Agent Name:");
        TextField nameField  = new TextField("Alice");

        Label balLabel       = new Label("Initial Balance:");
        TextField balField   = new TextField("1000");

        grid.add(ipLabel,     0, 0);
        grid.add(ipField,     1, 0);
        grid.add(portLabel,   0, 1);
        grid.add(portField,   1, 1);
        grid.add(nameLabel,   0, 2);
        grid.add(nameField,   1, 2);
        grid.add(balLabel,    0, 3);
        grid.add(balField,    1, 3);

        // Submit button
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
                Alert alert = new Alert(Alert.AlertType.ERROR,
                        "Port must be an integer and balance must be a number.",
                        ButtonType.OK);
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

    private void initMainWindow(Stage primaryStage,
                                String bankIp,
                                int bankPort,
                                String name,
                                double initialBalance)
    {
        // your existing initialization:
        AgentController controller = new AgentController();
        Agent agent = new Agent(bankIp, bankPort, name, initialBalance, controller);
        controller.setAgent(agent);
        controller.initialize(primaryStage);
    }
}
