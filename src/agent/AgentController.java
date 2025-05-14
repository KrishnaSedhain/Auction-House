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

/**
 * JavaFX controller for the Auction Agent UI. Handles user interactions,
 * displays auction houses and items, validates bids, and updates notifications.
 * Communicates with the Agent backend to manage connections and balance.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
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

    /**
     * Sets the Agent instance that this controller will interact with.
     *
     * @param agent the Agent backend to send commands and retrieve data
     */
    public void setAgent(Agent agent) {
        this.agent = agent;
    }

    /**
     * Initializes the JavaFX UI components and layouts, configures event handlers,
     * and performs the initial load of auction houses.
     *
     * @param primaryStage the main application window stage
     */
    @FXML
    public void initialize(Stage primaryStage) {
        auctionHouseListView = new ListView<>();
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
                    System.out.println(newVal);
                    agent.connectToAuctionHouse(newVal);
                } catch (IOException e) {
                    showNotification("Failed to connect to auction house: " + e.getMessage());
                }
            }
        });

        itemTableView = new TableView<>();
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
                    if (amount < selectedItem.getMinBid()) {
                        showNotification("Bid must be at least the minimum bid ($"
                                + selectedItem.getMinBid() + ").");
                        return;
                    }
                    if (amount <= selectedItem.getCurrentBid()) {
                        showNotification("Your bid must be higher than the current bid ($"
                                + selectedItem.getCurrentBid() + ").");
                        return;
                    }
                    if (amount > agent.getAvailableBalance()) {
                        showNotification("Insufficient funds: bid exceeds your available balance.");
                        return;
                    }
                    agent.placeBid(selectedHouse, selectedItem.getItemId(), amount);
                    bidAmountField.clear();
                } catch (NumberFormatException ex) {
                    showNotification("Invalid bid amount.");
                }
            }
        });

        Button refreshButton = new Button("Refresh Auction Houses");
        refreshButton.setOnAction(e -> refreshAuctionHouses());
        Button checkBalanceButton = new Button("Check Balance");
        checkBalanceButton.setOnAction(e -> checkBalance());
        Button exitButton = new Button("Exit");
        exitButton.setOnAction(e -> exit());
        HBox topBar = new HBox(10, refreshButton, checkBalanceButton, exitButton);

        VBox activeItemsSection = new VBox(10, itemTableView, new HBox(5, new Label("Bid Amount:"), bidAmountField, placeBidButton));
        HBox centerLayout = new HBox(20, activeItemsSection, wonSection);

        BorderPane root = new BorderPane();
        root.setTop(topBar);
        root.setLeft(auctionHouseListView);
        root.setCenter(centerLayout);
        VBox bottom = new VBox(5, availableBalanceLabel, new ScrollPane(notificationArea = new TextArea()));
        notificationArea.setEditable(false);
        root.setBottom(bottom);

        Scene scene = new Scene(root, 800, 600);
        primaryStage.setScene(scene);
        primaryStage.setTitle("Auction Agent - " + agent.getName());
        primaryStage.show();

        refreshAuctionHouses();
    }

    /**
     * Refreshes the visual list of auction houses on the JavaFX Application Thread.
     */
    public void refreshAuctionHouseList() {
        Platform.runLater(() -> auctionHouseListView.refresh());
    }

    /**
     * Updates the displayed auction houses with the given list of account identifiers.
     * Clears the selection and items if the previously selected house is no longer present.
     *
     * @param houseNames list of auction house account strings to display
     */
    public void updateAuctionHouses(List<String> houseNames) {
        Platform.runLater(() -> {
            auctionHouseListView.getItems().setAll(houseNames);
            String prev = auctionHouseListView.getSelectionModel().getSelectedItem();
            if (prev != null && !houseNames.contains(prev)) {
                auctionHouseListView.getSelectionModel().clearSelection();
                itemTableView.getItems().clear();
                bidAmountField.clear();
            }
        });
    }

    /**
     * Updates the items table for a specific auction house. If that house is currently selected,
     * refreshes the TableView to show the new items.
     *
     * @param houseName the auction house account identifier
     * @param items     the list of Item objects to display
     */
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

    /**
     * Updates the available balance label in the UI.
     *
     * @param total     the total balance (unused currently)
     * @param available the available balance to display
     */
    public void updateBalance(double total, double available) {
        Platform.runLater(() -> availableBalanceLabel.setText("Available Balance: " + available));
    }

    /**
     * Handles marking an item as closed in the UI when bidding ends or the user wins.
     * Removes the item from active listings and, if won, adds it to the won items section.
     *
     * @param auctionAccount the auction house account
     * @param itemId         the ID of the item to close
     * @param wonByAgent     true if the agent won the item, false otherwise
     */
    public void closeItemInUI(String auctionAccount, String itemId, boolean wonByAgent) {
        Platform.runLater(() -> {
            ObservableList<Item> list = auctionItems.get(auctionAccount);
            if (list == null) return;
            Item itemToClose = list.stream()
                    .filter(it -> it.getItemId().equals(itemId))
                    .findFirst()
                    .orElse(null);
            if (itemToClose != null) {
                list.remove(itemToClose);
                if (wonByAgent) {
                    wonItems.add(itemToClose);
                }
            }
        });
    }

    /**
     * Appends a notification message to the notification area.
     *
     * @param message the text to append (will include a newline)
     */
    public void showNotification(String message) {
        Platform.runLater(() -> notificationArea.appendText(message + "\n"));
    }

    /**
     * Marks an auction house as inactive in the UI. Disables bidding and clears items
     * if the currently selected house becomes inactive.
     *
     * @param houseAccount the account identifier of the house being closed
     */
    public void markHouseInactive(String houseAccount) {
        Platform.runLater(() -> {
            auctionHouseListView.refresh();
            String selected = auctionHouseListView.getSelectionModel().getSelectedItem();
            if (selected != null && agent.isHouseInactive(selected)) {
                placeBidButton.setDisable(true);
                bidAmountField.setDisable(true);
                itemTableView.getItems().clear();
            }
        });
    }

    /**
     * Updates the current bid amount displayed for an item and shows a notification of the change.
     *
     * @param houseAccount the auction house account
     * @param itemId       the ID of the item whose bid changed
     * @param newBid       the new highest bid amount
     */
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

    /**
     * Removes an item from the UI when it is taken out of auction.
     *
     * @param houseAccount the auction house account
     * @param itemId       the ID of the item to remove
     */
    public void removeItemFromUI(String houseAccount, String itemId) {
        Platform.runLater(() -> {
            ObservableList<Item> items = auctionItems.get(houseAccount);
            if (items != null) {
                items.removeIf(item -> item.getItemId().equals(itemId));
                itemTableView.refresh();
            }
        });
    }

    /**
     * Starts a background thread to refresh the auction houses list from the agent.
     */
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

    /**
     * Starts a background thread to fetch and update the agent's balance.
     */
    private void checkBalance() {
        new Thread(() -> {
            try {
                agent.getBalance();
            } catch (IOException e) {
                showNotification("Failed to check balance: " + e.getMessage());
            }
        }).start();
    }

    /**
     * Exits the application if there are no active bids; otherwise shows a notification.
     */
    private void exit() {
        if (agent.hasActiveBids()) {
            showNotification("Cannot exit: Active bids pending");
        } else {
            agent.close();
            Platform.exit();
        }
    }
}
