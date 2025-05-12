package agent;

import auctionhouse.Item;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AgentController {
    private Agent agent;
    private ListView<String> auctionHouseListView;
    private TableView<Item> itemTableView;
    private TextField bidAmountField;
    private Button placeBidButton;
    private Label totalBalanceLabel;
    private Label availableBalanceLabel;
    private TextArea notificationArea;
    private Map<String, ObservableList<Item>> auctionItems = new HashMap<>();
    private ObservableList<Item> wonItems = FXCollections.observableArrayList();

    public void setAgent(Agent agent) {
        this.agent = agent;
    }

    @FXML
    public void initialize(Stage primaryStage) {
        auctionHouseListView = new ListView<>();
        auctionHouseListView.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String houseName, boolean empty) {
                super.updateItem(houseName, empty);
                setText((empty || houseName == null) ? null : houseName);
            }
        });
        auctionHouseListView.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String account, boolean empty) {
                super.updateItem(account, empty);
                if (empty || account == null) {
                    setText(null);
                    setDisable(false);
                } else {
                    String name = agent.getHouseName(account);
                    String display = (name != null ? name : account);
                    if (agent.isHouseInactive(account)) {
                        display += " (Inactive)";
                        setDisable(true);
                    } else {
                        setDisable(false);
                    }
                    setText(display);
                }
            }
        });
        auctionHouseListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                ObservableList<Item> items = auctionItems.getOrDefault(newVal, FXCollections.observableArrayList());
                itemTableView.setItems(items);
                try {
                    agent.connectToAuctionHouse(newVal);
                } catch (IOException e) {
                    showNotification("Failed to connect to auction house: " + e.getMessage());
                }
            }
        });

        itemTableView = new TableView<>();
        // Show only descriptive name, not ID
        TableColumn<Item, String> nameCol = new TableColumn<>("Item Name");
        nameCol.setCellValueFactory(new PropertyValueFactory<>("description"));
        TableColumn<Item, Double> minBidCol = new TableColumn<>("Min Bid");
        minBidCol.setCellValueFactory(new PropertyValueFactory<>("minBid"));
        TableColumn<Item, Double> currentBidCol = new TableColumn<>("Current Bid");
        currentBidCol.setCellValueFactory(new PropertyValueFactory<>("currentBid"));
        itemTableView.getColumns().addAll(nameCol, minBidCol, currentBidCol);

        TableView<Item> wonTableView = new TableView<>();
        TableColumn<Item, String> wonNameCol = new TableColumn<>("Won Item");
        wonNameCol.setCellValueFactory(new PropertyValueFactory<>("description"));
        TableColumn<Item, Double> wonPriceCol = new TableColumn<>("Final Price");
        wonPriceCol.setCellValueFactory(new PropertyValueFactory<>("currentBid"));
        wonTableView.getColumns().addAll(wonNameCol, wonPriceCol);
        wonTableView.setItems(wonItems);

        Label wonItemsLabel = new Label("Items You've Won:");
        VBox wonSection = new VBox(5, wonItemsLabel, wonTableView);
        availableBalanceLabel = new Label("Available Balance: 0");
        bidAmountField = new TextField();
        placeBidButton = new Button("Place Bid");
        placeBidButton.setOnAction(e -> {
            String selectedHouse = auctionHouseListView.getSelectionModel().getSelectedItem();
            Item selectedItem  = itemTableView.getSelectionModel().getSelectedItem();
            if (selectedHouse != null && selectedHouse.endsWith("(Inactive)")) {
                showNotification("Cannot place bid: Auction house is inactive.");
                return;
            }
            if (selectedItem != null && "closed".equals(selectedItem.getStatus())) {
                showNotification("Cannot place bid: Item auction is closed.");
                return;
            }
            if (selectedHouse != null && selectedItem != null) {
                try {
                    double amount = Double.parseDouble(bidAmountField.getText());
                    // 1. Ensure bid meets minimum bid requirement
                    if (amount < selectedItem.getMinBid()) {
                        showNotification("Bid must be at least the minimum bid ($"
                                + selectedItem.getMinBid() + ").");
                        return;
                    }
                    // 2. Ensure bid exceeds current highest bid
                    if (amount <= selectedItem.getCurrentBid()) {
                        showNotification("Your bid must be higher than the current bid ($"
                                + selectedItem.getCurrentBid() + ").");
                        return;
                    }
                    // 3. Ensure the bid does not exceed the agent’s available balance
                    if (amount > agent.getAvailableBalance()) {
                        showNotification("Insufficient funds: bid exceeds your available balance.");
                        return;
                    }
                    // All validations passed – place the bid
                    agent.placeBid(selectedHouse, selectedItem.getItemId(), amount);
                    bidAmountField.clear();
                } catch (NumberFormatException ex) {
                    showNotification("Invalid bid amount.");
                }
            }
        });

        availableBalanceLabel = new Label("Available Balance: 0");
        notificationArea = new TextArea();
        notificationArea.setEditable(false);

        BorderPane root = new BorderPane();
        HBox topBar = new HBox(10);
        Button refreshButton = new Button("Refresh Auction Houses");
        refreshButton.setOnAction(e -> refreshAuctionHouses());
        Button checkBalanceButton = new Button("Check Balance");
        checkBalanceButton.setOnAction(e -> checkBalance());
        Button exitButton = new Button("Exit");
        exitButton.setOnAction(e -> exit());
        topBar.getChildren().addAll(refreshButton, checkBalanceButton, exitButton);

        root.setTop(topBar);
        root.setLeft(auctionHouseListView);
        VBox center = new VBox(10);
        center.getChildren().add(itemTableView);
        HBox bidBox = new HBox(5, new Label("agent.Bid Amount:"), bidAmountField, placeBidButton);
        center.getChildren().add(bidBox);
        root.setCenter(center);
        VBox bottom = new VBox(5, availableBalanceLabel, notificationArea);
        root.setBottom(bottom);
        VBox activeItemsSection = new VBox(10, itemTableView, new HBox(5, new Label("Bid Amount:"), bidAmountField, placeBidButton));
        HBox centerLayout = new HBox(20, activeItemsSection, wonSection);
        root.setCenter(centerLayout);
        Scene scene = new Scene(root, 800, 600);
        primaryStage.setScene(scene);
        primaryStage.setTitle("Auction agent.Agent - " + agent.getName());
        primaryStage.show();

        refreshAuctionHouses(); // Initial load
    }
    public void refreshAuctionHouseList() {
        Platform.runLater(() -> auctionHouseListView.refresh());
    }
    public void updateAuctionHouses(List<String> houseNames) {
        Platform.runLater(() -> {
            auctionHouseListView.getItems().setAll(houseNames);
            // clear selection if the previously selected name no longer exists
            String prev = auctionHouseListView.getSelectionModel().getSelectedItem();
            if (prev != null && !houseNames.contains(prev)) {
                auctionHouseListView.getSelectionModel().clearSelection();
                itemTableView.getItems().clear();
                bidAmountField.clear();
            }
        });
    }

    public void updateItems(String houseName, List<Item> items) {
        ObservableList<Item> obs = FXCollections.observableArrayList(items);
        auctionItems.put(houseName, obs);
        String sel = auctionHouseListView.getSelectionModel().getSelectedItem();
        if (houseName.equals(sel)) {
            Platform.runLater(() -> {
                itemTableView.setItems(obs);
                itemTableView.refresh();
            });
        }
    }

    public void updateBalance(double total, double available) {
        Platform.runLater(() -> {
            // Removed updating totalBalanceLabel
            availableBalanceLabel.setText("Available Balance: " + available);
        });
    }
    // AgentController.java – helper to handle closed item in the UI
    public void closeItemInUI(String auctionAccount, String itemId, boolean wonByAgent) {
        Platform.runLater(() -> {
            // Find the item in the active items list for the given auction house
            ObservableList<Item> list = auctionItems.get(auctionAccount);
            if (list == null) return;
            Item itemToClose = list.stream()
                    .filter(it -> it.getItemId().equals(itemId))
                    .findFirst()
                    .orElse(null);
            if (itemToClose != null) {
                // Remove the item from the active items list (it’s no longer available for bidding)
                list.remove(itemToClose);
                // If this agent won the item, add it to the wonItems list
                if (wonByAgent) {
                    wonItems.add(itemToClose);
                }
            }
        });
    }

    public void showNotification(String message) {
        Platform.runLater(() -> notificationArea.appendText(message + "\n"));
    }

    private void refreshAuctionHouses() {
        new Thread(() -> {
            try {
                List<String> houses = agent.getAuctionHouses();
                updateAuctionHouses(houses);
            } catch (IOException e) {
                showNotification("Failed to refresh auction houses: " + e.getMessage());
            }
        }).start();
    }

    public void markHouseInactive(String houseAccount) {
        Platform.runLater(() -> {
            auctionHouseListView.refresh();
            String selected = auctionHouseListView.getSelectionModel().getSelectedItem();
            if (selected != null && agent.isHouseInactive(selected)) {
                placeBidButton.setDisable(true);
                bidAmountField.setDisable(true);
                itemTableView.getItems().clear();  // remove items for closed house
            }
        });
    }
    public void updateCurrentBid(String houseAccount, String itemId, double newBid) {
        Platform.runLater(() -> {
            ObservableList<Item> items = auctionItems.get(houseAccount);
            if (items != null) {
                for (Item item : items) {
                    if (item.getItemId().equals(itemId)) {
                        item.setCurrentBid(newBid);
                        itemTableView.refresh();
                        showNotification("Updated bid for " + item.getDescription() + " to $" + newBid);
                        break;
                    }
                }
            }
        });
    }
    public void removeItemFromUI(String houseAccount, String itemId) {
        Platform.runLater(() -> {
            ObservableList<Item> items = auctionItems.get(houseAccount);
            if (items != null) {
                items.removeIf(item -> item.getItemId().equals(itemId));
                itemTableView.refresh();
            }
        });
    }
    private void checkBalance() {
        new Thread(() -> {
            try {
                agent.getBalance();
            } catch (IOException e) {
                showNotification("Failed to check balance: " + e.getMessage());
            }
        }).start();
    }

    private void exit() {
        if (agent.hasActiveBids()) {
            showNotification("Cannot exit: Active bids pending");
        } else {
            agent.close();
            Platform.exit();
        }
    }
}
