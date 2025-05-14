package agent;

import auctionhouse.Item;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.SimpleDoubleProperty;

import java.io.*;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;

/**
 * JavaFX application that automatically connects to a bank and multiple auction houses,
 * periodically requests items, places random bids, and tracks won items.
 * Includes scheduling logic to handle auto-bidding and maintains UI for logs and won items.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AutoBiddingAgent extends Application {
    private TextArea logArea;
    private ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private PrintWriter bankOut;
    private BufferedReader bankIn;
    private String accountNumber;
    private double availableBalance;
    private Map<String, AuctionHouseConnection> connections = new HashMap<>();
    private Random random = new Random();
    private Set<String> inactiveHouses = new HashSet<>();
    private ObservableList<WonItem> wonItemsData;

    /**
     * Entry point. Launches the JavaFX application.
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Initializes the primary stage with UI for configuration and won items display.
     * @param primaryStage the main application window
     */
    @Override
    public void start(Stage primaryStage) {
        HBox mainLayout = new HBox(10);
        mainLayout.setStyle("-fx-padding: 20px;");

        // Left pane: input fields and log
        VBox leftPane = new VBox(10);
        leftPane.setStyle("-fx-padding: 10px;");

        TextField bankIpField = new TextField("localhost");
        TextField bankPortField = new TextField("5000");
        TextField agentNameField = new TextField("AutoBidder");
        TextField initialBalanceField = new TextField("1000");
        Button startButton = new Button("Start Auto Bidding");

        leftPane.getChildren().addAll(
                new Label("Bank IP:"), bankIpField,
                new Label("Bank Port:"), bankPortField,
                new Label("Agent Name:"), agentNameField,
                new Label("Initial Balance:"), initialBalanceField,
                startButton
        );

        logArea = new TextArea();
        logArea.setEditable(false);
        ScrollPane scrollPane = new ScrollPane(logArea);
        scrollPane.setFitToWidth(true);
        leftPane.getChildren().add(scrollPane);

        startButton.setOnAction(e -> {
            String bankIp = bankIpField.getText().trim();
            int bankPort = Integer.parseInt(bankPortField.getText().trim());
            String agentName = agentNameField.getText().trim();
            double initialBalance = Double.parseDouble(initialBalanceField.getText().trim());
            startAutoBidding(bankIp, bankPort, agentName, initialBalance);
        });

        // Right pane: items won
        VBox rightPane = new VBox(10);
        rightPane.setStyle("-fx-padding: 10px;");
        Label wonLabel = new Label("Items Won:");
        TableView<WonItem> wonTable = new TableView<>();
        wonItemsData = FXCollections.observableArrayList();
        wonTable.setItems(wonItemsData);

        TableColumn<WonItem, String> idColumn = new TableColumn<>("Item ID");
        idColumn.setCellValueFactory(data -> data.getValue().itemIdProperty());
        TableColumn<WonItem, String> descColumn = new TableColumn<>("Description");
        descColumn.setCellValueFactory(data -> data.getValue().descriptionProperty());
        TableColumn<WonItem, Number> bidColumn = new TableColumn<>("Final Bid");
        bidColumn.setCellValueFactory(data -> data.getValue().finalBidProperty());

        wonTable.getColumns().addAll(idColumn, descColumn, bidColumn);
        wonTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        rightPane.getChildren().addAll(wonLabel, wonTable);

        mainLayout.getChildren().addAll(leftPane, rightPane);
        Scene scene = new Scene(mainLayout, 800, 500);
        primaryStage.setScene(scene);
        primaryStage.setTitle("Auto Bidding Agent");
        primaryStage.show();
    }

    /**
     * Opens a bank account, fetches auction houses, and schedules periodic auto-bidding.
     * @param bankIp          the bank server IP
     * @param bankPort        the bank server port
     * @param agentName       the name for the agent account
     * @param initialBalance  starting balance for the account
     */
    private void startAutoBidding(String bankIp, int bankPort, String agentName, double initialBalance) {
        try {
            Socket bankSocket = new Socket(bankIp, bankPort);
            bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
            bankIn = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));

            bankOut.println("OPEN_ACCOUNT " + agentName + " " + initialBalance);
            String response = bankIn.readLine();
            if (response != null && response.startsWith("ACCOUNT_NUMBER")) {
                accountNumber = response.split(" ")[1];
                availableBalance = initialBalance;
                log("Account opened: " + accountNumber);
            } else {
                log("Failed to open account: " + response);
                return;
            }

            // Fetch auction houses
            bankOut.println("GET_AUCTION_HOUSES");
            String housesResponse = bankIn.readLine();
            if (housesResponse != null && housesResponse.startsWith("AUCTION_HOUSES")) {
                String[] parts = housesResponse.split(" ");
                for (int i = 1; i < parts.length; i += 3) {
                    String account = parts[i];
                    String host    = parts[i + 1];
                    int port       = Integer.parseInt(parts[i + 2]);
                    connections.put(account, new AuctionHouseConnection(account, host, port));
                    log("Connected to auction house " + account + " at " + host + ":" + port);
                }
            }

            // Schedule auto-bidding
            scheduler.scheduleAtFixedRate(this::autoBid, 10, 20, TimeUnit.SECONDS);
        } catch (Exception e) {
            log("Error connecting to bank: " + e.getMessage());
        }
    }

    /**
     * Iterates through active auction houses to request items and place random bids.
     */
    private void autoBid() {
        for (AuctionHouseConnection connection : connections.values()) {
            if (inactiveHouses.contains(connection.getAccount())) continue;
            connection.requestItems();
            connection.placeRandomBid();
        }
    }

    /**
     * Marks an auction house as inactive and stops auto-bidding when all are inactive.
     * @param account the auction house account to mark inactive
     */
    private void markHouseInactive(String account) {
        inactiveHouses.add(account);
        log("Marked house as inactive: " + account);
        if (inactiveHouses.size() == connections.size()) {
            scheduler.shutdown();
            log("All houses inactive. Stopped auto-bidding.");
        }
    }

    /**
     * Appends a message to the log area on the JavaFX Application Thread.
     * @param message the log message to display
     */
    private void log(String message) {
        Platform.runLater(() -> logArea.appendText(message + "\n"));
    }

    /**
     * Encapsulates a connection to an auction house for auto-bidding logic.
     */
    private class AuctionHouseConnection {
        private String account;
        private String host;
        private int port;
        private Socket socket;
        private PrintWriter out;
        private BufferedReader in;
        private List<Item> items = new ArrayList<>();
        private Map<String, Double> myBids = new HashMap<>();
        private Map<String, String> itemDescriptions = new HashMap<>();

        /**
         * Opens a socket to the auction house and begins listening for messages.
         * @param account the auction house account identifier
         * @param host    the auction house host address
         * @param port    the auction house port
         * @throws IOException if connection fails
         */
        public AuctionHouseConnection(String account, String host, int port) throws IOException {
            this.account = account;
            this.host = host;
            this.port = port;
            this.socket = new Socket(host, port);
            this.out = new PrintWriter(socket.getOutputStream(), true);
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out.println("AGENT " + accountNumber);
            listenForMessages();
        }

        /**
         * Returns the auction house account for this connection.
         * @return auction house account identifier
         */
        public String getAccount() {
            return account;
        }

        /**
         * Starts a background thread to process incoming messages from the auction house.
         */
        private void listenForMessages() {
            new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (line.startsWith("ITEMS")) {
                            items.clear();
                            String[] parts = line.substring(6).split("\\|");
                            for (int i = 0; i < parts.length; i += 5) {
                                String itemId      = parts[i];
                                String description = parts[i + 1];
                                double minBid      = Double.parseDouble(parts[i + 2]);
                                double currentBid  = Double.parseDouble(parts[i + 3]);
                                String status      = parts[i + 4];
                                if ("active".equals(status)) {
                                    items.add(new Item(itemId, description, minBid, currentBid, status));
                                }
                            }
                            log("Received " + items.size() + " active items from " + account);
                        } else if (line.startsWith("HOUSE_CLOSED")) {
                            String[] parts = line.split(" ");
                            if (parts.length >= 2) {
                                markHouseInactive(parts[1]);
                            } else {
                                log("Ignored malformed HOUSE_CLOSED: " + line);
                            }
                        } else if (line.startsWith("WINNER")) {
                            String[] parts = line.split(" ");
                            String wonItemId = parts[1];
                            Double finalBid  = myBids.getOrDefault(wonItemId, 0.0);
                            String desc      = itemDescriptions.getOrDefault(wonItemId, "");
                            Platform.runLater(() -> wonItemsData.add(new WonItem(wonItemId, desc, finalBid)));
                        }
                    }
                } catch (IOException e) {
                    log("Connection to " + account + " lost: " + e.getMessage());
                }
            }).start();
        }

        /**
         * Sends a GET_ITEMS request to the auction house.
         */
        public void requestItems() {
            out.println("GET_ITEMS");
        }

        /**
         * Places a random bid on one of the active items if funds allow.
         */
        public void placeRandomBid() {
            if (items.isEmpty() || inactiveHouses.contains(account)) return;
            Item item = items.get(random.nextInt(items.size()));
            double bidAmount = item.getCurrentBid() + 1.0;
            if (bidAmount <= availableBalance) {
                out.println("BID " + item.getItemId() + " " + bidAmount);
                log("Placed bid of " + bidAmount + " on " + item.getDescription() + " (ID: " + item.getItemId() + ")");
                myBids.put(item.getItemId(), bidAmount);
                itemDescriptions.put(item.getItemId(), item.getDescription());
                scheduleWinCheck(item.getItemId(), item.getDescription(), bidAmount);
            }
        }

        /**
         * Schedules a delayed check to auto-mark an item as won if unchallenged.
         * @param itemId      the item identifier
         * @param description the item description
         * @param bidAmount   the bid amount placed
         */
        private void scheduleWinCheck(String itemId, String description, double bidAmount) {
            scheduler.schedule(() -> {
                if (Objects.equals(myBids.get(itemId), bidAmount)) {
                    Platform.runLater(() -> {
                        wonItemsData.add(new WonItem(itemId, description, bidAmount));
                        log("Auto-won item " + description + " for " + bidAmount);
                    });
                    out.println("REMOVE_ITEM " + itemId);
                }
            }, 30, TimeUnit.SECONDS);
        }
    }

    /**
     * Represents an item that has been won by the auto-bidding agent.
     */
    public static class WonItem {
        private final SimpleStringProperty itemId;
        private final SimpleStringProperty description;
        private final SimpleDoubleProperty finalBid;

        /**
         * Constructs a WonItem for display in the UI table.
         * @param itemId      the item identifier
         * @param description the human-readable description
         * @param finalBid    the amount the agent won the item for
         */
        public WonItem(String itemId, String description, double finalBid) {
            this.itemId = new SimpleStringProperty(itemId);
            this.description = new SimpleStringProperty(description);
            this.finalBid = new SimpleDoubleProperty(finalBid);
        }

        public SimpleStringProperty itemIdProperty() { return itemId; }
        public SimpleStringProperty descriptionProperty() { return description; }
        public SimpleDoubleProperty finalBidProperty() { return finalBid; }
    }
}
