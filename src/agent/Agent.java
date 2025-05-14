package agent;

import auctionhouse.Item;
import bank.AuctionHouseInfo;
import java.net.InetSocketAddress;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.*;

public class Agent {
    private String bankIp;
    private int bankPort;
    private String name;
    private String accountNumber;
    private Socket bankSocket;
    private PrintWriter bankOut;
    private double availableBalance;
    private BufferedReader bankIn;
    private Map<String, AuctionHouseInfo> auctionHouses = new HashMap<>();
    private Map<String, AuctionHouseConnection> auctionConnections = new HashMap<>();
    private Map<String, Bid> activeBids = new HashMap<>();
    private Map<String, String> houseNames = new HashMap<>();
    private Set<String> inactiveHouses = new HashSet<>();
    AgentController controller;

    public Agent(String bankIp, int bankPort, String name, double initialBalance, AgentController controller) {
        this.bankIp = bankIp;
        this.bankPort = bankPort;
        this.name = name;
        this.controller = controller;
        try {
            bankSocket = new Socket(bankIp, bankPort);
            bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
            bankIn = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));
            bankOut.println("OPEN_ACCOUNT " + name + " " + initialBalance);
            String response = bankIn.readLine();
            if (response.startsWith("ACCOUNT_NUMBER")) {
                accountNumber = response.split(" ")[1];
                controller.showNotification("Connected to bank, account: " + accountNumber);
                this.availableBalance = initialBalance;  // initialize available balance
            } else {
                throw new IOException("Failed to open account");
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to connect to bank: " + e.getMessage());
        }
    }
    public String getHouseName(String account) {
        return houseNames.get(account);
    }
    public String getName() {
        return name;
    }
    public double getAvailableBalance() {
        return availableBalance;
    }
    public List<String> getAuctionHouses() throws IOException {
        bankOut.println("GET_AUCTION_HOUSES");
        String response = bankIn.readLine();
        if (response.startsWith("AUCTION_HOUSES")) {
            String[] parts = response.split(" ");
            List<String> accounts = new ArrayList<>();
            auctionHouses.clear();
            for (int i = 1; i < parts.length; i += 3) {
                String account = parts[i];
                String host = parts[i + 1];
                int port = Integer.parseInt(parts[i + 2]);
                auctionHouses.put(account, new AuctionHouseInfo(host, port));
                accounts.add(account);
            }
            return accounts;
        } else {
            throw new IOException("Invalid response: " + response);
        }
    }

    public void connectToAuctionHouse(String auctionAccount) throws IOException {
        if (auctionConnections.containsKey(auctionAccount)) return;
        if (isHouseInactive(auctionAccount)) {
            controller.showNotification("Skipping connection: Auction house is inactive.");
            return;
        }
        AuctionHouseInfo info = auctionHouses.get(auctionAccount);
        if (info == null) throw new IOException("Unknown auction house");
        Socket socket = new Socket();
        try {
            System.out.println(info.host);
            socket.connect(new InetSocketAddress(info.host, info.port), 5000); // 5 second timeout
        } catch (IOException e) {
            System.err.println("Connection to " + info.host + ":" + info.port + " failed: " + e.getMessage());
            controller.showNotification("Failed to connect to auction house: " + e.getMessage());
            return;
        }
        PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out.flush();
        out.println("AGENT " + accountNumber);
        AuctionHouseConnection conn = new AuctionHouseConnection(socket, out, in, this, auctionAccount);
        auctionConnections.put(auctionAccount, conn);
        new Thread(conn).start();
        out.println("GET_ITEMS");
    }

    public void placeBid(String account, String itemId, double amount) {
        if (isHouseInactive(account)) {
            controller.showNotification("Cannot place bid: Auction house is inactive.");
            return;
        }
        AuctionHouseConnection conn = auctionConnections.get(account);
        if (conn != null) {
            conn.out.println("BID " + itemId + " " + amount);
            activeBids.put(itemId, new Bid(account, itemId, null, amount, "pending"));
            // ← ADD THIS LINE:
            conn.out.println("GET_ITEMS");
        }
    }

    public void getBalance() throws IOException {
        bankOut.println("GET_BALANCE " + accountNumber);
        String response = bankIn.readLine();
        if (response.startsWith("BALANCE")) {
            String[] parts = response.split(" ");
            double total = Double.parseDouble(parts[1]);
            double available = Double.parseDouble(parts[2]);
            this.availableBalance = available;               // update stored available balance
            controller.updateBalance(total, available);      // refresh GUI label
        }
    }

    public boolean hasActiveBids() {
        return !activeBids.isEmpty();
    }

    public void close() {
        try {
            bankOut.println("CLOSE_ACCOUNT " + accountNumber);
            bankSocket.close();
            for (AuctionHouseConnection conn : auctionConnections.values()) {
                conn.socket.close();
            }
        } catch (IOException e) {
            controller.showNotification("Error closing connections: " + e.getMessage());
        }
    }

    void handleMessage(String auctionAccount, String message) {
        String[] parts = message.split(" ");
        switch (parts[0]) {
            case "HOUSE_NAME":
                // Extract the name (the rest of the message)
                String houseName = message.substring("HOUSE_NAME ".length());
                houseNames.put(auctionAccount, houseName);
                // Update GUI (refresh house list labels)
                controller.refreshAuctionHouseList();
                break;
            case "ITEMS":
                List<Item> items = parseItems(message);
                controller.updateItems(auctionAccount, items);
                break;
            case "ACCEPTED":
                String itemId = parts[1];
                String bidId  = parts[2];
                activeBids.get(itemId).setBidId(bidId);
                activeBids.get(itemId).setStatus("accepted");
                controller.showNotification("Bid accepted on item " + itemId + " (bid ID " + bidId + ")");

                double newBid = activeBids.get(itemId).getAmount();
                controller.updateCurrentBid(auctionAccount, itemId, newBid);

                new Thread(() -> {
                    try { getBalance(); } catch (IOException e) { /* handle error */ }
                }).start();
                break;

            case "REJECTED":
                String itemIdRejected = parts[1];
                String reason = String.join(" ", Arrays.copyOfRange(parts, 2, parts.length));
                activeBids.remove(itemIdRejected);
                controller.showNotification("Bid on item " + itemIdRejected
                        + " rejected: " + reason);
                break;
            case "OUTBID":
                String outbidItemId = parts[1];
                activeBids.remove(outbidItemId);
                controller.showNotification("You were outbid on item " + outbidItemId);
                new Thread(() -> {
                    try { getBalance(); } catch (IOException e) { /* handle error */ }
                }).start();
                break;
            case "WINNER":
                String wonItemId = parts[1];
                activeBids.remove(wonItemId);  // remove from pending bids tracking
                controller.showNotification("Congratulations! You won item " + wonItemId);
                controller.closeItemInUI(auctionAccount, wonItemId, /* won = */ true);
                new Thread(() -> {
                    try { getBalance(); } catch (IOException e) { /* handle error */ }
                }).start();
                break;
            case "CLOSE":
                String closedItemId = parts[1];
                // Update UI to mark this item as closed/removed
                controller.closeItemInUI(auctionAccount, closedItemId, /* won = */ false);
                break;
            case "HOUSE_CLOSED":
                inactiveHouses.add(auctionAccount);
                controller.markHouseInactive(auctionAccount);
                controller.showNotification("Auction House " +
                        getHouseName(auctionAccount) + " has closed");
                controller.updateItems(auctionAccount, new ArrayList<>());
                auctionConnections.remove(auctionAccount);
                break;
            case "REMOVE_ITEM":
                String removedItemId = parts[1];
                controller.removeItemFromUI(auctionAccount, removedItemId);
                controller.showNotification("Item " + removedItemId + " was removed from auction house " + auctionAccount);
                break;
        }
    }

    private List<Item> parseItems(String message) {
        List<Item> items = new ArrayList<>();
        String[] parts = message.substring(6).split("\\|"); // after "ITEMS "
        for (int i = 0; i < parts.length; i += 5) {
            String itemId      = parts[i];
            String description = parts[i + 1];
            double minBid      = Double.parseDouble(parts[i + 2]);
            double currentBid  = Double.parseDouble(parts[i + 3]);
            String status      = parts[i + 4];
            items.add(new Item(itemId, description, minBid, currentBid, status));
        }
        return items;
    }
    public boolean isHouseInactive(String account) {
        return inactiveHouses.contains(account);
    }
}