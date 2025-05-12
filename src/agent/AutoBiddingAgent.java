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

    public static void main(String[] args) {
        launch(args);
    }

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
                    String host = parts[i + 1];
                    int port = Integer.parseInt(parts[i + 2]);
                    connections.put(account, new AuctionHouseConnection(account, host, port));
                    log("Connected to auction house " + account + " at " + host + ":" + port);
                }
            }

            // Start auto-bidding
            scheduler.scheduleAtFixedRate(this::autoBid, 10, 20, TimeUnit.SECONDS);
        } catch (Exception e) {
            log("Error connecting to bank: " + e.getMessage());
        }
    }

    private void autoBid() {
        for (AuctionHouseConnection connection : connections.values()) {
            if (inactiveHouses.contains(connection.getAccount())) continue;
            connection.requestItems();
            connection.placeRandomBid();
        }
    }

    private void markHouseInactive(String account) {
        inactiveHouses.add(account);
        log("Marked house as inactive: " + account);
        if (inactiveHouses.size() == connections.size()) {
            scheduler.shutdown();
            log("All houses inactive. Stopped auto-bidding.");
        }
    }

    private void log(String message) {
        Platform.runLater(() -> logArea.appendText(message + "\n"));
    }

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

        public String getAccount() {
            return account;
        }

        private void listenForMessages() {
            new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (line.startsWith("ITEMS")) {
                            items.clear();
                            String[] parts = line.substring(6).split("\\|");
                            for (int i = 0; i < parts.length; i += 5) {
                                String itemId = parts[i];
                                String description = parts[i + 1];
                                double minBid = Double.parseDouble(parts[i + 2]);
                                double currentBid = Double.parseDouble(parts[i + 3]);
                                String status = parts[i + 4];
                                if ("active".equals(status)) {
                                    items.add(new Item(itemId, description, minBid, currentBid, status));
                                }
                            }
                            log("Received " + items.size() + " active items from " + account);
                        } else if (line.startsWith("HOUSE_CLOSED")) {
                            String[] parts = line.split(" ");
                            if (parts.length >= 2) {
                                String closedAccount = parts[1];
                                markHouseInactive(closedAccount);
                            } else {
                                log("Ignored malformed HOUSE_CLOSED: " + line);
                            }
                        } else if (line.startsWith("WINNER")) {
                            String[] parts = line.split(" ");
                            String wonItemId = parts[1];
                            Double finalBid = myBids.get(wonItemId);
                            if (finalBid == null) finalBid = 0.0;
                            String desc = itemDescriptions.getOrDefault(wonItemId, "");
                            Double finalBid1 = finalBid;
                            Platform.runLater(() -> {
                                wonItemsData.add(new WonItem(wonItemId, desc, finalBid1));
                            });
                        }
                    }
                } catch (IOException e) {
                    log("Connection to " + account + " lost: " + e.getMessage());
                }
            }).start();
        }

        public void requestItems() {
            try {
                out.println("GET_ITEMS");
            } catch (Exception e) {
                log("Failed to get items from " + account + ": " + e.getMessage());
            }
        }

        public void placeRandomBid() {
            if (items.isEmpty()) return;
            if (inactiveHouses.contains(account)) {
                log("Skipping inactive house: " + account);
                return;
            }

            Item item = items.get(random.nextInt(items.size()));
            double bidAmount = item.getCurrentBid() + 1.0;
            if (bidAmount <= availableBalance) {
                out.println("BID " + item.getItemId() + " " + bidAmount);
                log("Placed bid of " + bidAmount + " on " + item.getDescription() + " (ID: " + item.getItemId() + ")");

                myBids.put(item.getItemId(), bidAmount);
                itemDescriptions.put(item.getItemId(), item.getDescription());

                // Start a 30 second timer for the bid
                String itemId = item.getItemId();
                String description = item.getDescription();
                new Thread(() -> {
                    try {
                        Thread.sleep(30000);  // Wait 30 seconds
                        if (myBids.containsKey(itemId) && myBids.get(itemId) == bidAmount) {
                            // No competing bid within 30 seconds, mark as won
                            Platform.runLater(() -> {
                                wonItemsData.add(new WonItem(itemId, description, bidAmount));
                                log("Auto-won item " + description + " for " + bidAmount);
                            });
                            // Remove the item from the auction house
                            out.println("REMOVE_ITEM " + itemId);
                        }
                    } catch (InterruptedException e) {
                        log("Bid timer interrupted for item " + itemId);
                    }
                }).start();
            }
        }
    }

    // Helper class for items won
    public static class WonItem {
        private final SimpleStringProperty itemId;
        private final SimpleStringProperty description;
        private final SimpleDoubleProperty finalBid;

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
