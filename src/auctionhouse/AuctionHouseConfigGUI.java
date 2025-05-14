package auctionhouse;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.Socket;
import java.util.*;
import java.util.stream.Collectors;

/**
 * JavaFX application for configuring multiple AuctionHouse instances.
 * Guides the user through connecting to the bank, specifying how many houses to register,
 * defining items for each house, and launching individual monitoring windows.
 * Implements AuctionHouseListener to receive updates from each house.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AuctionHouseConfigGUI extends Application implements AuctionHouseListener {
    private Stage primaryStage;
    private String bankHost;
    private int bankPort;
    private int houseCount;
    private final List<Integer> houseItemCounts = new ArrayList<>();
    private final List<ItemConfig> configs = new ArrayList<>();
    private final List<AuctionHouse> createdHouses = new ArrayList<>();
    private final Map<AuctionHouse, HouseMonitor> monitors = new HashMap<>();
    private final List<TextField> houseNameFields = new ArrayList<>();
    private final List<String> houseNames = new ArrayList<>();
    private int nextPort = 10000;
    /**
     * Entry point for JavaFX application. Shows the initial connection scene.
     * @param primaryStage the main application window
     */
    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        primaryStage.setTitle("Auction House Configuration");
        showConnectionScene();
        primaryStage.show();
    }

    /**
     * Scene for entering bank IP and port, verifies connectivity.
     */
    private void showConnectionScene() {
        Label hostLbl = new Label("Bank IP Address:");
        TextField hostField = new TextField();
        hostField.setPromptText("0.0.0.0");

        Label portLbl = new Label("Bank Port:");
        TextField portField = new TextField();
        portField.setPromptText("5000");

        Button connectBtn = new Button("Connect to Bank");
        connectBtn.setOnAction(e -> {
            bankHost = hostField.getText().trim();
            try {
                bankPort = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                showErrorAlert("Invalid port number.");
                return;
            }
            try (Socket sock = new Socket(bankHost, bankPort)) {
                showHouseCountScene();
            } catch (IOException ex) {
                showErrorAlert("Connection failed: " + ex.getMessage());
            }
        });

        VBox layout = new VBox(15, hostLbl, hostField, portLbl, portField, connectBtn);
        layout.setAlignment(Pos.CENTER);
        layout.setPadding(new Insets(20));
        primaryStage.setScene(new Scene(layout, 400, 300));
    }

    /**
     * Scene to select the number of AuctionHouse instances to register.
     */
    private void showHouseCountScene() {
        Label prompt = new Label("Number of Auction Houses to Register:");
        prompt.setStyle("-fx-font-size:14px;-fx-font-weight:bold;");
        Spinner<Integer> spinner = new Spinner<>(1, 10, 1);
        spinner.setEditable(true);

        Button nextBtn = new Button("Next");
        nextBtn.setOnAction(e -> {
            houseCount = spinner.getValue();
            houseItemCounts.clear();
            configs.clear();
            showItemCountScene(0);
        });

        VBox layout = new VBox(15, prompt, spinner, nextBtn);
        layout.setAlignment(Pos.CENTER);
        layout.setPadding(new Insets(20));
        primaryStage.setScene(new Scene(layout, 400, 200));
    }

    /**
     * Scene to specify how many items each AuctionHouse should have.
     * Calls itself recursively until all counts are entered.
     * @param index the current house index being configured
     */
    private void showItemCountScene(int index) {
        Label prompt = new Label("Number of items for Auction House " + (index + 1) + ":");
        prompt.setStyle("-fx-font-size:14px;-fx-font-weight:bold;");
        Spinner<Integer> spinner = new Spinner<>(1, 20, 1);
        spinner.setEditable(true);

        Button nextBtn = new Button(index < houseCount - 1 ? "Next House" : "Configure Items");
        nextBtn.setOnAction(e -> {
            houseItemCounts.add(spinner.getValue());
            if (index < houseCount - 1) {
                showItemCountScene(index + 1);
            } else {
                showItemConfigScene();
            }
        });

        VBox layout = new VBox(15, prompt, spinner, nextBtn);
        layout.setAlignment(Pos.CENTER);
        layout.setPadding(new Insets(20));
        primaryStage.setScene(new Scene(layout, 400, 200));
    }

    /**
     * Scene to input names and minimum bids for each item across all houses.
     */
    private void showItemConfigScene() {
        GridPane grid = new GridPane();
        grid.setVgap(10);
        grid.setHgap(10);
        grid.setPadding(new Insets(20));
        houseNameFields.clear();
        configs.clear();
        int row = 0;

        for (int i = 0; i < houseCount; i++) {
            Label nameLbl = new Label("Auction House " + (i+1) + " Name:");
            TextField nameField = new TextField();
            nameField.setPromptText("Enter name");
            grid.add(nameLbl, 0, row);
            grid.add(nameField, 1, row++);
            houseNameFields.add(nameField);
            for (int j = 0; j < houseItemCounts.get(i); j++) {
                TextField name = new TextField();
                name.setPromptText("Item name");
                TextField min = new TextField();
                min.setPromptText("Min bid");
                grid.add(new Label("Item " + (j + 1) + " Name:"), 0, row);
                grid.add(name, 1, row++);
                grid.add(new Label("Min Bid:"), 0, row);
                grid.add(min, 1, row++);
                configs.add(new ItemConfig(name, min));
            }
            row++;
        }

        ScrollPane sp = new ScrollPane(grid);
        sp.setFitToWidth(true);
        Button registerBtn = new Button("Register & Show Summary");
        registerBtn.setOnAction(e -> processConfigs());
        VBox root = new VBox(15, sp, registerBtn);
        root.setPadding(new Insets(20));
        root.setAlignment(Pos.CENTER);
        primaryStage.setScene(new Scene(root, 700, 600));
    }

    /**
     * Processes all collected configurations, registers each AuctionHouse,
     * launches monitoring windows, and then shows a summary table.
     */
    private void processConfigs() {
//        houseNames.clear();
        Iterator<ItemConfig> it = configs.iterator();
        for (int i = 0; i < houseItemCounts.size(); i++) {
            int itemsCount = houseItemCounts.get(i);
            String houseName = houseNameFields.get(i).getText().trim();
            if (houseName.isEmpty()) houseName = "House " + (i+1);
            houseNames.add(houseName);
            int port = nextPort++;
            try {
                AuctionHouse ah = new AuctionHouse(bankHost, bankPort, port, houseName);
                ah.clearItems();
                for (int k = 0; k < itemsCount; k++) {
                    ItemConfig ic = it.next();
                    double min = Double.parseDouble(ic.min.getText());
                    ah.addItem(new auctionhouse.Item(
                            UUID.randomUUID().toString(), ic.name.getText(), min, 0)
                    );
                }
                createdHouses.add(ah);
                ah.addListener(this);
                launchMonitorWindow(ah);
            } catch (IOException ex) {
                showErrorAlert("House registration failed: " + ex.getMessage());
            }
        }

        TableView<Summary> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        TableColumn<Summary, String> colHouse = new TableColumn<>("Auction House");
        colHouse.setCellValueFactory(d -> d.getValue().houseProperty());
        TableColumn<Summary, String> colItem = new TableColumn<>("Item Name");
        colItem.setCellValueFactory(d -> d.getValue().itemProperty());
        table.getColumns().addAll(colHouse, colItem);

        for (int idx = 0; idx < createdHouses.size(); idx++) {
            String hn = houseNames.get(idx);
            for (auctionhouse.Item item : createdHouses.get(idx).getItemsList()) {
                table.getItems().add(new Summary(hn, item.getDescription()));
            }
        }

        Label title = new Label("Registration Summary:");
        title.setStyle("-fx-font-size:16px;-fx-font-weight:bold;");
        Button addMore = new Button("Add More Auction Houses");
        addMore.setOnAction(e -> showHouseCountScene());
        Button close = new Button("Close");
        close.setOnAction(e -> primaryStage.close());
        HBox btnBar = new HBox(10, addMore, close);
        btnBar.setAlignment(Pos.CENTER);

        VBox layout = new VBox(15, title, table, btnBar);
        layout.setPadding(new Insets(20));
        primaryStage.setTitle("Registration Summary");
        primaryStage.setScene(new Scene(layout, 700, 550));
    }

    /**
     * Displays an error alert with the specified message.
     * @param msg the error message to show
     */
    private void showErrorAlert(String msg) {
        Alert alert = new Alert(Alert.AlertType.ERROR, msg);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /**
     * Opens a monitoring window for the given AuctionHouse to display live updates.
     * @param house the AuctionHouse to monitor
     */
    private void launchMonitorWindow(AuctionHouse house) {
        HouseMonitor monitor = new HouseMonitor();
        Label houseLabel = new Label("Auction House " + house.getAccountNumber());
        houseLabel.setStyle("-fx-font-size:14px; -fx-font-weight:bold;");
        Label statusLabel = new Label("Status: Active");
        Label openItemsLabel = new Label("Open Items:");
        ListView<String> openItemsList = new ListView<>();
        List<String> activeItems = house.getItemsList().stream()
                .filter(it -> "active".equals(it.getStatus()))
                .map(Item::getDescription)
                .toList();
        openItemsList.getItems().addAll(activeItems);
        Label lastClosedLabel = new Label("Last Closed Item: (none)");
        VBox vbox = new VBox(10, houseLabel, statusLabel, openItemsLabel, openItemsList, lastClosedLabel);
        vbox.setPadding(new Insets(10));
        Stage monitorStage = new Stage();
        monitorStage.setTitle("Auction House " + house.getAccountNumber() + " Monitor");
        monitorStage.setScene(new Scene(vbox, 300, 250));
        monitorStage.show();
        monitor.stage = monitorStage;
        monitor.statusLabel = statusLabel;
        monitor.openItemsList = openItemsList;
        monitor.lastClosedLabel = lastClosedLabel;
        monitors.put(house, monitor);
    }

    /**
     * Callback when an item auction is closed; updates the corresponding monitor window.
     */
    @Override
    public void onItemClosed(AuctionHouse house, Item item) {
        Platform.runLater(() -> {
            HouseMonitor monitor = monitors.get(house);
            if (monitor == null) return;
            List<String> activeItems = house.getItemsList().stream()
                    .filter(it -> "active".equals(it.getStatus()))
                    .map(Item::getDescription)
                    .collect(Collectors.toList());
            monitor.openItemsList.getItems().setAll(activeItems);
            monitor.lastClosedLabel.setText("Last Closed Item: " + item.getDescription());
        });
    }

    /**
     * Callback when an auction house has no active items; marks the monitor as inactive.
     */
    @Override
    public void onHouseEmpty(AuctionHouse house) {
        Platform.runLater(() -> {
            HouseMonitor monitor = monitors.get(house);
            if (monitor == null) return;
            monitor.statusLabel.setText("Status: Inactive");
            monitor.openItemsList.getItems().clear();
            monitor.openItemsList.setDisable(true);
        });
    }

    /**
     * Internal helper for item configuration inputs.
     */
    private static class ItemConfig {
        final TextField name;
        final TextField min;

        ItemConfig(TextField name, TextField min) {
            this.name = name;
            this.min = min;
        }
    }

    /**
     * Summary row model for registration summary table.
     */
    public static class Summary {
        private final javafx.beans.property.SimpleStringProperty house;
        private final javafx.beans.property.SimpleStringProperty item;

        public Summary(String h, String i) {
            this.house = new javafx.beans.property.SimpleStringProperty(h);
            this.item  = new javafx.beans.property.SimpleStringProperty(i);
        }

        public javafx.beans.property.StringProperty houseProperty() { return house; }
        public javafx.beans.property.StringProperty itemProperty()  { return item;  }
    }

    /**
     * Internal holder for a house's monitor window components.
     */
    private static class HouseMonitor {
        Stage stage;
        Label statusLabel;
        ListView<String> openItemsList;
        Label lastClosedLabel;
    }

    /**
     * Launches the configuration GUI.
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        launch(args);
    }
}
