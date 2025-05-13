package auctionhouse;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class AuctionHouse {
    private int accountNumber;
    private String bankHost;
    private int bankPort;
    private String myHost;
    private List<Item> items = new ArrayList<>();
    private Map<Integer, PrintWriter> agentOutputs = new HashMap<>();
    private Map<String, ScheduledFuture<?>> timers = new HashMap<>();
    private ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(10);
    private Socket bankSocket;
    private PrintWriter bankOut;
    private BufferedReader bankIn;
    private String name;
    private Map<Integer, Socket> agentSockets = new HashMap<>();
    private List<AuctionHouseListener> listeners = new ArrayList<>();

    public AuctionHouse(String bankHost, int bankPort, int myPort, String name) throws IOException {
        this(bankHost, bankPort, myPort);
        this.name = name;
    }

    public AuctionHouse(String bankHost, int bankPort, int myPort) throws IOException {
        this.bankHost = bankHost;
        this.bankPort = bankPort;
        connectToBank(myPort);
        initializeItems();
        startServer(myPort);
    }

    private void connectToBank(int myPort) throws IOException {
        bankSocket = new Socket(bankHost, bankPort);
        bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
        bankIn = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));
        myHost = getLocalIpAddress();
        accountNumber = Integer.parseInt(String.valueOf(System.currentTimeMillis()).substring(6));
        bankOut.println("REGISTER_AUCTION_HOUSE " + myHost + " " + myPort + " " + accountNumber);
        String response = bankIn.readLine();
        if (!response.startsWith("ACCOUNT_NUMBER")) throw new IOException("Registration failed");
    }

    private void initializeItems() {
        double currentBid = 0;
        items.add(new Item("1", "Painting", 50.0, currentBid));
        items.add(new Item("2", "Vase", 30.0, currentBid));
        items.add(new Item("3", "Sculpture", 70.0, currentBid));
    }

    private String getLocalIpAddress() {
        try (final DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName("8.8.8.8"), 10002);
            return socket.getLocalAddress().getHostAddress();
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }

    public void addListener(AuctionHouseListener listener) {
        listeners.add(listener);
    }

    private void startServer(int port) throws IOException {
        ServerSocket serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0", port), 50);

        System.out.println("Auction House " + (name != null && !name.isEmpty() ? name : accountNumber)
                + " running on port " + port);
        new Thread(() -> {
            try {
                while (true) {  // will break when serverSocket is closed
                    Socket clientSocket = serverSocket.accept();
                    new Thread(new AgentHandler(clientSocket, this)).start();
                }
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    e.printStackTrace();
                }
            }
        }).start();
    }

    public synchronized void placeBid(int agentAccount, String itemId, double amount) {
        Item item = items.stream().filter(i ->
                i.getItemId().equals(itemId)).findFirst().orElse(null);
        if (item == null) {
            agentOutputs.get(agentAccount).println("REJECTED Item not found");
            return;
        }
        if ("closed".equals(item.getStatus())) {
            // Item’s auction is already closed
            agentOutputs.get(agentAccount).println("REJECTED Auction closed");
            return;
        }
        if (amount <= item.getCurrentBid()) {
            agentOutputs.get(agentAccount).println("REJECTED Bid too low");
            return;
        }
        String bidId = accountNumber + "_" + System.currentTimeMillis();
        bankOut.println("BLOCK_FUNDS " + agentAccount + " " + amount + " " + bidId);
        try {
            String response = bankIn.readLine();
            if (response.startsWith("SUCCESS")) {
                if (item.getCurrentHighBidder() != 0) {
                    agentOutputs.get(item.getCurrentHighBidder()).println("OUTBID " + itemId + " " +
                            item.getCurrentBidId());
                    bankOut.println("UNBLOCK_FUNDS " +
                            item.getCurrentHighBidder() + " " + item.getCurrentBidId());
                    bankIn.readLine();
                }
                item.setCurrentBid(amount);
                item.setCurrentHighBidder(agentAccount);
                item.setCurrentBidId(bidId);
                agentOutputs.get(agentAccount).println("ACCEPTED " + itemId + " " + bidId);
                String itemsStr = getItems();
                for (PrintWriter outStream : agentOutputs.values()) {
                    outStream.println(itemsStr);
                }
                resetTimer(item);
            } else {
                agentOutputs.get(agentAccount).println("REJECTED Insufficient funds");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void resetTimer(Item item) {
        ScheduledFuture<?> oldTimer = timers.get(item.getItemId());
        if (oldTimer != null) oldTimer.cancel(false);
        ScheduledFuture<?> timer = scheduler.schedule(() -> endAuction(item), 30, TimeUnit.SECONDS);
        timers.put(item.getItemId(), timer);
    }

    // AuctionHouse.java – Saving items to disk (e.g. on shutdown)
    public void saveItemsToDisk() {
        try (PrintWriter pw = new PrintWriter("auction_items.csv")) {
            for (Item it : items) {
                pw.println(it.getItemId() + "," + it.getDescription() + "," +
                        it.getMinBid() + "," + it.getCurrentBid() + "," +
                        it.getStatus());
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    // AuctionHouse.java – endAuction: mark item closed and notify agents
    private void endAuction(Item item) {
        if (item.getCurrentHighBidder() != 0) {
            // 1. Mark the item as closed
            item.setStatus("closed");
            for (AuctionHouseListener l : listeners) {
                l.onItemClosed(this, item);
            }
            int winnerAccount = item.getCurrentHighBidder();

            // 2. Notify the winning agent
            agentOutputs.get(winnerAccount).println("WINNER " + item.getItemId()
                    + " " + item.getCurrentBidId());

            // 3. Notify all agents that the auction is closed
            for (PrintWriter out : agentOutputs.values()) {
                out.println("CLOSE " + item.getItemId());
            }

            boolean anyActive = items.stream()
                    .anyMatch(it -> "active".equals(it.getStatus()));
            if (!anyActive) {
                for (PrintWriter out : agentOutputs.values()) {
                    out.println("HOUSE_CLOSED");
                }
                // Notify listeners that the house is empty
                for (AuctionHouseListener l : listeners) {
                    l.onHouseEmpty(this);
                }
            }

            // 6. Persist the updated item list (statuses changed)
            saveItemsToDisk();
        }
        timers.remove(item.getItemId());
    }

    public String getName() {
        return name;
    }
    public void removeItem(String itemId) {
        items.removeIf(item -> item.getItemId().equals(itemId));
        broadcastItems();  // Notify all agents about the updated item list
    }
    public void clearItems() {
        items.clear();
    }
    public void broadcastItems() {
        String itemsStr = getItems();
        for (PrintWriter outStream : agentOutputs.values()) {
            outStream.println(itemsStr);
        }
    }
    public void addItem(Item item) {
        items.add(item);
    }

    public synchronized String getItems() {
        return "ITEMS " + items.stream()
                .filter(item -> "active".equals(item.getStatus()))        // only active items
                .map(item -> item.getItemId() + "|" + item.getDescription() + "|" +
                        item.getMinBid() + "|" + item.getCurrentBid() + "|" +
                        item.getStatus())
                .collect(Collectors.joining("|"));
    }

    /**
     * @return the account number assigned by the bank
     */
    public int getAccountNumber() {
        return accountNumber;
    }

    /**
     * @return unmodifiable view of this house's items
     */
    public List<Item> getItemsList() {
        return Collections.unmodifiableList(items);
    }

    public void registerAgent(int agentAccount, PrintWriter out, Socket socket) {
        agentOutputs.put(agentAccount, out);
        agentSockets.put(agentAccount, socket);
        // (If using listeners, you could notify here that a new agent connected if needed)
    }
}
