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

    public void setAgent(Agent agent) {
        this.agent = agent;
    }

    @FXML
    public void initialize(Stage primaryStage) {
        auctionHouseListView = new ListView<>();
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
        TableColumn<Item, Double> minBidCol = new TableColumn<>("Min agent.Bid");
        minBidCol.setCellValueFactory(new PropertyValueFactory<>("minBid"));
        TableColumn<Item, Double> currentBidCol = new TableColumn<>("Current agent.Bid");
        currentBidCol.setCellValueFactory(new PropertyValueFactory<>("currentBid"));
        itemTableView.getColumns().addAll(nameCol, minBidCol, currentBidCol);

        bidAmountField = new TextField();
        placeBidButton = new Button("Place agent.Bid");
        placeBidButton.setOnAction(e -> {
            String selectedAccount = auctionHouseListView.getSelectionModel().getSelectedItem();
            Item selectedItem = itemTableView.getSelectionModel().getSelectedItem();
            if (selectedAccount != null && selectedItem != null) {
                try {
                    double amount = Double.parseDouble(bidAmountField.getText());
                    agent.placeBid(selectedAccount, selectedItem.getItemId(), amount);
                    bidAmountField.clear();
                } catch (NumberFormatException ex) {
                    showNotification("Invalid bid amount");
                }
            }
        });

        totalBalanceLabel = new Label("Total Balance: 0");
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
        VBox bottom = new VBox(5, totalBalanceLabel, availableBalanceLabel, notificationArea);
        root.setBottom(bottom);

        Scene scene = new Scene(root, 800, 600);
        primaryStage.setScene(scene);
        primaryStage.setTitle("Auction agent.Agent - " + agent.getName());
        primaryStage.show();

        refreshAuctionHouses(); // Initial load
    }

    public void updateAuctionHouses(List<String> accounts) {
        Platform.runLater(() -> auctionHouseListView.getItems().setAll(accounts));
    }

    public void updateItems(String account, List<Item> items) {
        ObservableList<Item> observableItems = FXCollections.observableArrayList(items);
        auctionItems.put(account, observableItems);
        String selected = auctionHouseListView.getSelectionModel().getSelectedItem();
        if (selected != null && selected.equals(account)) {
            Platform.runLater(() -> itemTableView.setItems(observableItems));
        }
    }

    public void updateBalance(double total, double available) {
        Platform.runLater(() -> {
            totalBalanceLabel.setText("Total Balance: " + total);
            availableBalanceLabel.setText("Available Balance: " + available);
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
