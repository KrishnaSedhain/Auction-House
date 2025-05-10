import agent.AgentController;
import agent.AuctionHouseConnection;
import agent.Bid;
import auctionhouse.Item;
import bank.AuctionHouseInfo;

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
    private BufferedReader bankIn;
    private Map<String, AuctionHouseInfo> auctionHouses = new HashMap<>();
    private Map<String, AuctionHouseConnection> auctionConnections = new HashMap<>();
    private Map<String, Bid> activeBids = new HashMap<>();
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
            } else {
                throw new IOException("Failed to open account");
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to connect to bank: " + e.getMessage());
        }
    }

    public String getName() {
        return name;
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

    public void connectToAuctionHouse(String account) throws IOException {
        if (auctionConnections.containsKey(account)) return;
        AuctionHouseInfo info = auctionHouses.get(account);
        if (info == null) throw new IOException("Unknown auction house");
        Socket socket = new Socket(info.host, info.port);
        PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out.println("AGENT " + accountNumber);
        AuctionHouseConnection conn = new AuctionHouseConnection(socket, out, in, this, account);
        auctionConnections.put(account, conn);
        new Thread(conn).start();
        out.println("GET_ITEMS");
    }

    public void placeBid(String account, String itemId, double amount) {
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
            controller.updateBalance(total, available);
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

    void handleMessage(String account, String message) {
        String[] parts = message.split(" ");
        switch (parts[0]) {
            case "ITEMS":
                List<Item> items = parseItems(message);
                controller.updateItems(account, items);
                break;
            case "ACCEPTED":
                String itemId = parts[1];
                String bidId = parts[2];
                activeBids.get(itemId).setBidId(bidId);
                activeBids.get(itemId).setStatus("accepted");
                controller.showNotification("Bid accepted on " + itemId + ", bid ID: " + bidId);
                break;
            case "REJECTED":
                String reason = String.join(" ", Arrays.copyOfRange(parts, 2, parts.length));
                activeBids.remove(parts[1]);
                controller.showNotification("Bid rejected on " + parts[1] + ": " + reason);
                break;
            case "OUTBID":
                activeBids.remove(parts[1]);
                controller.showNotification("Outbid on " + parts[1]);
                break;
            case "WINNER":
                activeBids.remove(parts[1]);
                controller.showNotification("Won item " + parts[1]);
                break;
        }
    }

    private List<Item> parseItems(String message) {
        List<Item> items = new ArrayList<>();
        String[] parts = message.substring(6).split("\\|"); // Skip "ITEMS " and split by "|"
        for (int i = 0; i < parts.length; i += 4) {
            String itemId = parts[i];
            String description = parts[i + 1];
            double minBid = Double.parseDouble(parts[i + 2]);
            double currentBid = Double.parseDouble(parts[i + 3]);
            items.add(new Item(itemId, description, minBid, currentBid));
        }
        return items;
    }
}