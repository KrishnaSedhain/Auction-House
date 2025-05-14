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

/**
 * Represents an auction agent which connects to a bank and multiple auction houses,
 * places bids on items, tracks balances, and updates the UI controller accordingly.
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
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

    /**
     * Constructs a new Agent, opens an account at the bank, and initializes the UI controller.
     *
     * @param bankIp         the IP address of the bank server
     * @param bankPort       the port number of the bank server
     * @param name           the name of the agent (used for the bank account)
     * @param initialBalance the starting balance to open the bank account with
     * @param controller     the UI controller to receive updates and notifications
     * @throws RuntimeException if unable to connect to the bank or open an account
     */
    public Agent(String bankIp, int bankPort, String name, double initialBalance, AgentController controller) {
        this.bankIp = bankIp;
        this.bankPort = bankPort;
        this.name = name;
        this.controller = controller;
        try {
            bankSocket = new Socket(bankIp, bankPort);
            bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
            bankIn  = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));
            bankOut.println("OPEN_ACCOUNT " + name + " " + initialBalance);
            String response = bankIn.readLine();
            if (response.startsWith("ACCOUNT_NUMBER")) {
                accountNumber = response.split(" ")[1];
                controller.showNotification("Connected to bank, account: " + accountNumber);
                this.availableBalance = initialBalance;
            } else {
                throw new IOException("Failed to open account");
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to connect to bank: " + e.getMessage());
        }
    }

    /**
     * Returns the display name of the auction house given its account identifier.
     *
     * @param account the auction house account identifier
     * @return the human-readable name of the auction house, or null if unknown
     */
    public String getHouseName(String account) {
        return houseNames.get(account);
    }

    /**
     * Returns this agent’s name.
     *
     * @return the agent’s name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the agent’s currently available balance.
     *
     * @return the available balance (funds not tied up in pending bids)
     */
    public double getAvailableBalance() {
        return availableBalance;
    }

    /**
     * Retrieves the list of auction house accounts from the bank.
     *
     * @return a list of auction house account identifiers
     * @throws IOException if communication with the bank fails or response is invalid
     */
    public List<String> getAuctionHouses() throws IOException {
        bankOut.println("GET_AUCTION_HOUSES");
        String response = bankIn.readLine();
        if (response.startsWith("AUCTION_HOUSES")) {
            String[] parts = response.split(" ");
            List<String> accounts = new ArrayList<>();
            auctionHouses.clear();
            for (int i = 1; i < parts.length; i += 3) {
                String account = parts[i];
                String host    = parts[i + 1];
                int port       = Integer.parseInt(parts[i + 2]);
                auctionHouses.put(account, new AuctionHouseInfo(host, port));
                accounts.add(account);
            }
            return accounts;
        } else {
            throw new IOException("Invalid response: " + response);
        }
    }

    /**
     * Connects to a specified auction house and begins listening for messages.
     * Skips connection if the house is marked inactive.
     *
     * @param auctionAccount the account identifier of the auction house
     * @throws IOException if the auction house info is missing or connection fails
     */
    public void connectToAuctionHouse(String auctionAccount) throws IOException {
        if (auctionConnections.containsKey(auctionAccount)) return;
        if (isHouseInactive(auctionAccount)) {
            controller.showNotification("Skipping connection: Auction house is inactive.");
            return;
        }
        AuctionHouseInfo info = auctionHouses.get(auctionAccount);
        if (info == null) throw new IOException("Unknown auction house");
        Socket socket = new Socket();
        System.out.println(info.host+" "+info.port);
        try {
            socket.connect(new InetSocketAddress(info.host, info.port), 5000);
        } catch (IOException e) {
            controller.showNotification("Failed to connect to auction house: " + e.getMessage());
            return;
        }
        PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out.println("AGENT " + accountNumber);
        AuctionHouseConnection conn = new AuctionHouseConnection(socket, out, in, this, auctionAccount);
        auctionConnections.put(auctionAccount, conn);
        new Thread(conn).start();
        out.println("GET_ITEMS");
    }

    /**
     * Places a bid on an item at the specified auction house.
     * Automatically refreshes the item list afterward.
     *
     * @param account the auction house account identifier
     * @param itemId  the identifier of the item to bid on
     * @param amount  the bid amount
     */
    public void placeBid(String account, String itemId, double amount) {
        if (isHouseInactive(account)) {
            controller.showNotification("Cannot place bid: Auction house is inactive.");
            return;
        }
        AuctionHouseConnection conn = auctionConnections.get(account);
        if (conn != null) {
            conn.out.println("BID " + itemId + " " + amount);
            activeBids.put(itemId, new Bid(account, itemId, null, amount, "pending"));
            conn.out.println("GET_ITEMS");
        }
    }

    /**
     * Requests and updates the agent’s balance from the bank.
     *
     * @throws IOException if communication with the bank fails
     */
    public void getBalance() throws IOException {
        bankOut.println("GET_BALANCE " + accountNumber);
        String response = bankIn.readLine();
        if (response.startsWith("BALANCE")) {
            String[] parts  = response.split(" ");
            double total    = Double.parseDouble(parts[1]);
            double available = Double.parseDouble(parts[2]);
            this.availableBalance = available;
            controller.updateBalance(total, available);
        }
    }

    /**
     * Indicates whether the agent has any bids still pending.
     *
     * @return true if there are active (pending) bids, false otherwise
     */
    public boolean hasActiveBids() {
        return !activeBids.isEmpty();
    }

    /**
     * Closes all bank and auction-house connections gracefully.
     */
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

    /**
     * Handles incoming messages from an auction house and updates state/UI accordingly.
     *
     * @param auctionAccount the account identifier of the sending auction house
     * @param message        the raw message string received
     */
    void handleMessage(String auctionAccount, String message) {
        String[] parts = message.split(" ");
        switch (parts[0]) {
            case "HOUSE_NAME":
                String houseName = message.substring("HOUSE_NAME ".length());
                houseNames.put(auctionAccount, houseName);
                controller.refreshAuctionHouseList();
                break;
            case "ITEMS":
                List<Item> items = parseItems(message);
                controller.updateItems(auctionAccount, items);
                break;
            case "ACCEPTED":
                String itemId   = parts[1];
                String bidId    = parts[2];
                Bid    bid      = activeBids.get(itemId);
                bid.setBidId(bidId);
                bid.setStatus("accepted");
                controller.showNotification("Bid accepted on item " + itemId + " (bid ID " + bidId + ")");
                controller.updateCurrentBid(auctionAccount, itemId, bid.getAmount());
                new Thread(() -> { try { getBalance(); } catch (IOException ignored) {} }).start();
                break;
            case "REJECTED":
                String itemIdRejected = parts[1];
                String reason         = String.join(" ", Arrays.copyOfRange(parts, 2, parts.length));
                activeBids.remove(itemIdRejected);
                controller.showNotification("Bid on item " + itemIdRejected + " rejected: " + reason);
                break;
            case "OUTBID":
                String outbidItemId = parts[1];
                activeBids.remove(outbidItemId);
                controller.showNotification("You were outbid on item " + outbidItemId);
                new Thread(() -> { try { getBalance(); } catch (IOException ignored) {} }).start();
                break;
            case "WINNER":
                String wonItemId = parts[1];
                activeBids.remove(wonItemId);
                controller.showNotification("Congratulations! You won item " + wonItemId);
                controller.closeItemInUI(auctionAccount, wonItemId, true);
                new Thread(() -> { try { getBalance(); } catch (IOException ignored) {} }).start();
                break;
            case "CLOSE":
                String closedItemId = parts[1];
                controller.closeItemInUI(auctionAccount, closedItemId, false);
                break;
            case "HOUSE_CLOSED":
                inactiveHouses.add(auctionAccount);
                controller.markHouseInactive(auctionAccount);
                controller.showNotification("Auction House " + getHouseName(auctionAccount) + " has closed");
                controller.updateItems(auctionAccount, Collections.emptyList());
                auctionConnections.remove(auctionAccount);
                break;
            case "REMOVE_ITEM":
                String removedItemId = parts[1];
                controller.removeItemFromUI(auctionAccount, removedItemId);
                controller.showNotification("Item " + removedItemId + " was removed from auction house " + auctionAccount);
                break;
        }
    }

    /**
     * Parses an "ITEMS" message into a list of Item objects.
     *
     * @param message the raw "ITEMS" message string
     * @return a list of Item instances parsed from the message
     */
    private List<Item> parseItems(String message) {
        List<Item> items = new ArrayList<>();
        String[] parts = message.substring(6).split("\\|");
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

    /**
     * Checks whether the specified auction house is marked inactive.
     *
     * @param account the auction house account identifier
     * @return true if inactive, false otherwise
     */
    public boolean isHouseInactive(String account) {
        return inactiveHouses.contains(account);
    }
}
