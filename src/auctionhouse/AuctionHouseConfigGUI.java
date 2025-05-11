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

public class AuctionHouseConfigGUI extends Application implements AuctionHouseListener{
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

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        primaryStage.setTitle("Auction House Configuration");
        showConnectionScene();
        primaryStage.show();
    }

    private void showConnectionScene() {
        Label hostLbl = new Label("Bank IP Address:");
        TextField hostField = new TextField();
        hostField.setPromptText("e.g. 192.168.1.100");

        Label portLbl = new Label("Bank Port:");
        TextField portField = new TextField();
        portField.setPromptText("e.g. 9625");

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
//                TextField curr = new TextField();
//                curr.setPromptText("Current amt");
                grid.add(new Label("Item " + (j + 1) + " Name:"), 0, row);
                grid.add(name, 1, row++);
                grid.add(new Label("Min Bid:"), 0, row);
                grid.add(min, 1, row++);
//                grid.add(new Label("Current Amt:"), 0, row);
//                grid.add(curr, 1, row++);
                configs.add(new ItemConfig(name, min, 0.0));
            }
            grid.getRowConstraints().add(new RowConstraints(15));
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

    private void processConfigs() {
        houseNames.clear();
        Iterator<ItemConfig> it = configs.iterator();
        for (int i = 0; i < houseItemCounts.size(); i++) {
            int itemsCount = houseItemCounts.get(i);
            String houseName = houseNameFields.get(i).getText().trim();
            if (houseName.isEmpty()) {
                houseName = "House " + (i+1);
            }
            houseNames.add(houseName);
            int port = nextPort++;
            try {
                AuctionHouse ah = new AuctionHouse(bankHost, bankPort, port, houseName);
                ah.clearItems();
                for (int k = 0; k < itemsCount; k++) {
                    ItemConfig ic = it.next();
                    double min = Double.parseDouble(ic.min.getText());
                    double curr = 0;
                    ah.addItem(new Item(UUID.randomUUID().toString(), ic.name.getText(), min, curr));
                }
                createdHouses.add(ah);
                ah.addListener(this);
                launchMonitorWindow(ah);
            } catch (IOException ex) {
                showErrorAlert("House registration failed: " + ex.getMessage());
            }
        }

        // summary of all created houses
        TableView<Summary> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        TableColumn<Summary, String> colHouse = new TableColumn<>("Auction House");
        colHouse.setCellValueFactory(d -> d.getValue().houseProperty());
        TableColumn<Summary, String> colItem = new TableColumn<>("Item Name");
        colItem.setCellValueFactory(d -> d.getValue().itemProperty());
        table.getColumns().addAll(colHouse, colItem);

        // Summary rows using creation order rather than account number
        for (int idx = 0; idx < createdHouses.size(); idx++) {
            String houseName = houseNames.get(idx);
            for (auctionhouse.Item item : createdHouses.get(idx).getItemsList()) {
                table.getItems().add(new Summary(houseName, item.getDescription()));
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

    private void showErrorAlert(String msg) {
        Alert alert = new Alert(Alert.AlertType.ERROR, msg);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private void launchMonitorWindow(AuctionHouse house) {
        HouseMonitor monitor = new HouseMonitor();
        // Create UI components for monitoring
        Label houseLabel = new Label("Auction House " + house.getAccountNumber());
        houseLabel.setStyle("-fx-font-size:14px; -fx-font-weight:bold;");
        Label statusLabel = new Label("Status: Active");
        Label openItemsLabel = new Label("Open Items:");
        ListView<String> openItemsList = new ListView<>();
        // populate list with currently active items
        List<String> activeItems = house.getItemsList().stream()
                .filter(it -> "active".equals(it.getStatus()))
                .map(Item::getDescription)
                .toList();
        openItemsList.getItems().addAll(activeItems);
        Label lastClosedLabel = new Label("Last Closed Item: (none)");
        // Assemble layout
        VBox vbox = new VBox(10, houseLabel, statusLabel, openItemsLabel, openItemsList, lastClosedLabel);
        vbox.setPadding(new Insets(10));
        // Set up the Stage
        Stage monitorStage = new Stage();
        monitorStage.setTitle("Auction House " + house.getAccountNumber() + " Monitor");
        monitorStage.setScene(new Scene(vbox, 300, 250));
        monitorStage.show();
        // Store references for updates
        monitor.stage = monitorStage;
        monitor.statusLabel = statusLabel;
        monitor.openItemsList = openItemsList;
        monitor.lastClosedLabel = lastClosedLabel;
        monitors.put(house, monitor);
    }

    @Override
    public void onItemClosed(AuctionHouse house, Item item) {
        // Called when an item auction is closed (sold). Update the house's monitor window.
        Platform.runLater(() -> {
            HouseMonitor monitor = monitors.get(house);
            if (monitor == null) return;  // in case the monitor window is not available
            // Update list of open items (remove the closed item, add any new item if one was added)
            List<String> activeItems = house.getItemsList().stream()
                    .filter(it -> "active".equals(it.getStatus()))
                    .map(Item::getDescription)
                    .collect(Collectors.toList());
            monitor.openItemsList.getItems().setAll(activeItems);
            // Show which item was closed
            monitor.lastClosedLabel.setText("Last Closed Item: " + item.getDescription());
        });
    }

    @Override
    public void onHouseEmpty(AuctionHouse house) {
        // Called when an auction house has no more active items. Mark as inactive.
        Platform.runLater(() -> {
            HouseMonitor monitor = monitors.get(house);
            if (monitor == null) return;
            // Update status and disable further updates
            monitor.statusLabel.setText("Status: Inactive");
            monitor.openItemsList.getItems().clear();
            monitor.openItemsList.setDisable(true);
            // (No further events expected for this house, it is now inactive)
        });
    }


    private static class ItemConfig {
        final TextField name, min;
        final double curr;

        ItemConfig(TextField name, TextField min, Double curr) {
            this.name = name;
            this.min = min;
            this.curr = curr;
        }
    }

    public static class Summary {
        private final javafx.beans.property.SimpleStringProperty house;
        private final javafx.beans.property.SimpleStringProperty item;

        public Summary(String h, String i) {
            this.house = new javafx.beans.property.SimpleStringProperty(h);
            this.item = new javafx.beans.property.SimpleStringProperty(i);
        }

        public javafx.beans.property.StringProperty houseProperty() {
            return house;
        }

        public javafx.beans.property.StringProperty itemProperty() {
            return item;
        }
    }
    // New helper class to hold monitor window components
    private static class HouseMonitor {
        Stage stage;
        Label statusLabel;
        ListView<String> openItemsList;
        Label lastClosedLabel;
    }
    public static void main(String[] args) {
        launch(args);
    }
}