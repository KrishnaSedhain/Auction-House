package auctionhouse;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.util.Enumeration;
/**
 * Represents an auction house that registers with a bank, manages a list of items,
 * accepts bids from connected agents, handles fund blocking/unblocking, schedules
 * auction end timers, and notifies agents of auction events.
 * <p>
 * On construction, this class connects to the bank, registers itself, initializes
 * default items, and starts listening for incoming agent connections.
 * </p>
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AuctionHouse {
    private int accountNumber;
    private String bankHost;
    private int bankPort;
    private String myHost; // This will be the IP address registered with the bank
    private List<Item> items = new ArrayList<>();
    private Map<Integer, PrintWriter> agentOutputs = new ConcurrentHashMap<>(); // Use ConcurrentHashMap for thread safety
    private Map<String, ScheduledFuture<?>> timers = new ConcurrentHashMap<>(); // Use ConcurrentHashMap
    private ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(10);
    private Socket bankSocket;
    private PrintWriter bankOut;
    private BufferedReader bankIn;
    private String name;
    private Map<Integer, Socket> agentSockets = new ConcurrentHashMap<>(); // Use ConcurrentHashMap
    private List<AuctionHouseListener> listeners = new CopyOnWriteArrayList<>(); // Use CopyOnWriteArrayList for thread-safe listener iteration

    /**
     * Constructs and registers an auction house with the bank and assigns it a name.
     * Then initializes items and starts the server socket on the specified port.
     *
     * @param bankHost the bank server hostname or IP
     * @param bankPort the bank server port number
     * @param myPort   the port on which this auction house will listen for agents
     * @param name     human-readable name to display to agents
     * @throws IOException if communication with the bank or server socket fails
     */
    public AuctionHouse(String bankHost, int bankPort, int myPort, String name) throws IOException {
        this(bankHost, bankPort, myPort);
        this.name = name;
    }

    /**
     * Constructs and registers an auction house with the bank.
     * Initializes default items and starts the server socket.
     *
     * @param bankHost the bank server hostname or IP
     * @param bankPort the bank server port number
     * @param myPort   the port on which this auction house will listen for agents
     * @throws IOException if communication with the bank or server socket fails
     */
    public AuctionHouse(String bankHost, int bankPort, int myPort) throws IOException {
        this.bankHost = bankHost;
        this.bankPort = bankPort;
        connectToBank(myPort); // This will now use the improved IP detection
        initializeItems();
        startServer(myPort);
    }

    /**
     * Connects to the bank, registers this auction house with a determined IP address,
     * and obtains an account number.
     *
     * @param myPort the port on which this auction house will listen for agent connections
     * @throws IOException if socket connection, IP determination, or registration fails
     */
    private void connectToBank(int myPort) throws IOException {
        try {
            System.out.println("INFO: AuctionHouse attempting to connect to Bank at " + bankHost + ":" + bankPort);
            bankSocket = new Socket(); // Create an unbound socket
            bankSocket.connect(new InetSocketAddress(bankHost, bankPort), 10000); // 10 second connection timeout
            System.out.println("INFO: Successfully connected to Bank.");

            bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
            bankIn  = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));

            InetAddress localAddressUsedForBankConnection = bankSocket.getLocalAddress();
            myHost = localAddressUsedForBankConnection.getHostAddress();

            if (localAddressUsedForBankConnection.isLoopbackAddress()) {
                System.out.println("INFO: AuctionHouse connected to Bank via loopback address (" + myHost + ").");
                System.out.println("INFO: Attempting to find a network-accessible IP for registration...");
                try {
                    String networkIp = findMyNetworkIp();
                    if (networkIp != null && !networkIp.equals(myHost) && !networkIp.equals("127.0.0.1") && !networkIp.equals("0.0.0.0")) {
                        System.out.println("INFO: Using auto-detected network IP for registration: " + networkIp);
                        myHost = networkIp;
                    } else if (networkIp == null) {
                        System.out.println("WARN: Could not automatically find a suitable network IP. Using " + myHost + " from bank connection.");
                        System.out.println("WARN: If Bank and Agents are on different machines, ensure '" + myHost + "' is reachable by them.");
                        System.out.println("WARN: Consider network configuration (firewalls, NAT) or manually specifying AuctionHouse IP if issues persist.");
                    } else {
                        System.out.println("INFO: Auto-detected IP ("+networkIp+") is same as loopback or not suitable. Using " + myHost + " from bank connection.");
                        System.out.println("WARN: If Bank and Agents are on different machines, ensure '" + myHost + "' is reachable by them.");
                    }
                } catch (SocketException e) {
                    System.err.println("ERROR: Error trying to find a network IP: " + e.getMessage() + ". Using " + myHost + " from bank connection.");
                }
            }

            System.out.println("INFO: AuctionHouse will register with Bank using IP: " + myHost + " and port: " + myPort);

            this.accountNumber = Integer.parseInt(
                    String.valueOf(System.currentTimeMillis()).substring(6)
            );
            bankOut.println("REGISTER_AUCTION_HOUSE " + myHost + " " + myPort + " " + this.accountNumber);
            String response = bankIn.readLine();

            if (response == null || !response.startsWith("ACCOUNT_NUMBER")) {
                String errorMsg = "Registration failed. Bank response: " + response;
                System.err.println("ERROR: " + errorMsg);
                if (bankSocket != null && !bankSocket.isClosed()) {
                    try { bankSocket.close(); } catch (IOException ex) { System.err.println("Error closing bank socket: " + ex.getMessage()); }
                }
                throw new IOException(errorMsg);
            }
            // Assuming bank confirms the account number or assigns a new one. The current protocol implies AH sends its desired number.
            System.out.println("INFO: AuctionHouse registered with Bank. Account Number used: " + this.accountNumber + ". Bank response: " + response);
        } catch (IOException e) {
            System.err.println("ERROR: Failed to connect to bank or register AuctionHouse: " + e.getMessage());
            if (bankSocket != null && !bankSocket.isClosed()) {
                try { bankSocket.close(); } catch (IOException ex) { System.err.println("Error closing bank socket during exception handling: " + ex.getMessage()); }
            }
            throw e;
        }
    }

    private static String findMyNetworkIp() throws SocketException {
        List<String> candidateSiteLocalIps = new ArrayList<>();
        List<String> candidateNonLoopbackIps = new ArrayList<>();

        Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
        while (networkInterfaces.hasMoreElements()) {
            NetworkInterface ni = networkInterfaces.nextElement();
            if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                continue;
            }
            Enumeration<InetAddress> inetAddresses = ni.getInetAddresses();
            while (inetAddresses.hasMoreElements()) {
                InetAddress ia = inetAddresses.nextElement();
                if (ia instanceof java.net.Inet4Address) {
                    if (!ia.isLoopbackAddress()) {
                        if (ia.isSiteLocalAddress()) {
                            candidateSiteLocalIps.add(ia.getHostAddress());
                        } else {
                            candidateNonLoopbackIps.add(ia.getHostAddress());
                        }
                    }
                }
            }
        }

        if (!candidateSiteLocalIps.isEmpty()) {
            System.out.println("INFO: Found site-local IPv4 address(es): " + candidateSiteLocalIps + ". Selecting first one: " + candidateSiteLocalIps.get(0));
            return candidateSiteLocalIps.get(0);
        }

        if (!candidateNonLoopbackIps.isEmpty()) {
            System.out.println("WARN: No site-local IPv4 address found. Using a general non-loopback IPv4 address: " + candidateNonLoopbackIps.get(0) + ". This may not be reachable by all clients on a private LAN.");
            return candidateNonLoopbackIps.get(0);
        }

        System.err.println("WARN: Could not find a suitable non-loopback IPv4 address automatically. Returning null.");
        return null;
    }

    private void initializeItems() {
        double currentBid = 0;
        items.add(new Item("1", "Painting",   50.0, currentBid));
        items.add(new Item("2", "Vase",       30.0, currentBid));
        items.add(new Item("3", "Sculpture",  70.0, currentBid));
    }

    public void addListener(AuctionHouseListener listener) {
        listeners.add(listener);
    }

    private void startServer(int port) throws IOException {
        ServerSocket serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0", port));
        System.out.println(
                "INFO: Auction House " + getName()
                        + " running on port " + port + " (bound to 0.0.0.0)"
        );
        new Thread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()
                        && !serverSocket.isClosed()) {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("INFO: New agent connected from " + clientSocket.getRemoteSocketAddress());
                    new Thread(new AgentHandler(clientSocket, this)).start(); // AgentHandler should handle unregistering agent on disconnect
                }
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    System.err.println("ERROR: IOException in AuctionHouse server accept loop: " + e.getMessage());
                } else {
                    System.out.println("INFO: AuctionHouse server socket closed.");
                }
            } finally {
                if (serverSocket != null && !serverSocket.isClosed()) {
                    try {
                        serverSocket.close();
                    } catch (IOException e) {
                        System.err.println("ERROR: Error closing auction house server socket: " + e.getMessage());
                    }
                }
            }
        }, "AuctionHouse-AcceptThread-" + port).start();
    }

    public synchronized void placeBid(int agentAccount, String itemId, double amount) {
        Item item = items.stream()
                .filter(i -> i.getItemId().equals(itemId))
                .findFirst().orElse(null);

        PrintWriter agentOut = agentOutputs.get(agentAccount);
        if (agentOut == null) {
            System.err.println("ERROR: No output stream found for agent account " + agentAccount + " during placeBid.");
            return;
        }

        if (item == null) {
            agentOut.println("REJECTED Item not found");
            return;
        }
        if (!"active".equals(item.getStatus())) { // Check if item is active before bidding
            agentOut.println("REJECTED Auction for item " + itemId + " is not active (status: " + item.getStatus() + ")");
            return;
        }
        if (amount <= item.getCurrentBid()) {
            agentOut.println("REJECTED Bid too low");
            return;
        }

        String bidId = this.accountNumber + "_" + System.currentTimeMillis();
        bankOut.println("BLOCK_FUNDS " + agentAccount + " " + amount + " " + bidId);
        try {
            String response = bankIn.readLine();
            if (response == null) {
                System.err.println("ERROR: Null response from bank while trying to BLOCK_FUNDS for agent " + agentAccount);
                agentOut.println("REJECTED Bank communication error");
                return;
            }

            if (response.startsWith("SUCCESS")) {
                if (item.getCurrentHighBidder() != 0) {
                    PrintWriter outbidAgentOut = agentOutputs.get(item.getCurrentHighBidder());
                    if (outbidAgentOut != null) {
                        outbidAgentOut.println("OUTBID " + itemId + " " + item.getCurrentBidId());
                    } else {
                        System.err.println("WARN: Could not find output stream for previously outbid agent " + item.getCurrentHighBidder());
                    }
                    bankOut.println("UNBLOCK_FUNDS " + item.getCurrentHighBidder() + " " + item.getCurrentBidId());
                    String unblockResponse = bankIn.readLine();
                    if (unblockResponse == null || !unblockResponse.startsWith("SUCCESS")) {
                        System.err.println("WARN: Failed to unblock funds for previous high bidder " + item.getCurrentHighBidder() + ". Bank response: " + unblockResponse);
                    }
                }
                item.setCurrentBid(amount);
                item.setCurrentHighBidder(agentAccount);
                item.setCurrentBidId(bidId);
                agentOut.println("ACCEPTED " + itemId + " " + bidId);
                String itemsStr = getItems();
                agentOutputs.values().forEach(out -> out.println(itemsStr));
                resetTimer(item);
            } else {
                agentOut.println("REJECTED " + response);
            }
        } catch (IOException e) {
            System.err.println("ERROR: IOException during placeBid communication with bank: " + e.getMessage());
            agentOut.println("REJECTED Bank communication error");
        }
    }

    private void resetTimer(Item item) {
        ScheduledFuture<?> oldTimer = timers.get(item.getItemId());
        if (oldTimer != null) {
            oldTimer.cancel(false);
        }
        if (scheduler.isShutdown()) {
            System.err.println("ERROR: Scheduler is shutdown. Cannot reset timer for item " + item.getItemId());
            return;
        }
        try {
            ScheduledFuture<?> timer = scheduler.schedule(
                    () -> endAuction(item), 30, TimeUnit.SECONDS
            );
            timers.put(item.getItemId(), timer);
        } catch (RejectedExecutionException e) {
            System.err.println("ERROR: Failed to schedule endAuction timer for item " + item.getItemId() + ": " + e.getMessage());
        }
    }

    public void saveItemsToDisk() {
        String fileName = "auction_items_" + this.accountNumber + ".csv";
        try (PrintWriter pw = new PrintWriter(new FileWriter(fileName))) {
            pw.println("ItemID,Description,MinBid,CurrentBid,Status,HighBidder,BidID");
            List<Item> itemsCopy = getItemsList(); // Get a synchronized copy
            for (Item it : itemsCopy) {
                pw.println(
                        escapeCsv(it.getItemId()) + "," + escapeCsv(it.getDescription()) + "," +
                                it.getMinBid() + "," + it.getCurrentBid() + "," +
                                escapeCsv(it.getStatus()) + "," + it.getCurrentHighBidder() + "," + escapeCsv(it.getCurrentBidId())
                );
            }
            System.out.println("INFO: Items saved to disk: " + fileName);
        } catch (IOException e) {
            System.err.println("ERROR: Failed to save items to disk (" + fileName + "): " + e.getMessage());
        }
    }

    private String escapeCsv(String data) {
        if (data == null) return "";
        String escapedData = data.replace("\"", "\"\"");
        if (data.contains(",") || data.contains("\"") || data.contains("\n") || data.contains("\r")) {
            return "\"" + escapedData + "\"";
        }
        return escapedData;
    }

    private synchronized void endAuction(Item item) {
        System.out.println("INFO: Ending auction for item: " + item.getItemId() + " (" + item.getDescription() + ")");
        if (!"active".equals(item.getStatus())) {
            System.out.println("INFO: Auction for item " + item.getItemId() + " already ended. Status: " + item.getStatus());
            timers.remove(item.getItemId());
            return;
        }

        if (item.getCurrentHighBidder() != 0) {
            item.setStatus("closed");
            System.out.println("INFO: Item " + item.getItemId() + " closed. Winner: " + item.getCurrentHighBidder() + " with bid ID " + item.getCurrentBidId());
            listeners.forEach(l -> l.onItemClosed(this, item));

            PrintWriter winnerOut = agentOutputs.get(item.getCurrentHighBidder());
            if (winnerOut != null) {
                winnerOut.println("WINNER " + item.getItemId() + " " + item.getCurrentBidId());
            } else {
                System.err.println("WARN: No output stream for winner agent " + item.getCurrentHighBidder() + " of item " + item.getItemId());
            }
            agentOutputs.values().forEach(out -> out.println("CLOSE " + item.getItemId()));

        } else {
            item.setStatus("unsold");
            System.out.println("INFO: Item " + item.getItemId() + " ended with no winner (unsold).");
            agentOutputs.values().forEach(out -> out.println("CLOSE " + item.getItemId()));
        }

        timers.remove(item.getItemId());
        saveItemsToDisk();

        boolean anyActive = items.stream()
                .anyMatch(it -> "active".equals(it.getStatus()));
        if (!anyActive) {
            System.out.println("INFO: All items in Auction House " + getName() + " are closed. House is now inactive.");
            agentOutputs.values().forEach(out -> out.println("HOUSE_CLOSED"));
            listeners.forEach(l -> l.onHouseEmpty(this));
        }
    }

    public String getName() {
        return (name != null && !name.isEmpty()) ? name : String.valueOf(this.accountNumber);
    }

    public synchronized void clearItems() {
        System.out.println("INFO: Clearing all items from Auction House " + getName());
        for (Item item : new ArrayList<>(items)) { // Iterate over a copy to safely remove timers
            ScheduledFuture<?> timer = timers.remove(item.getItemId());
            if (timer != null) {
                timer.cancel(true);
            }
        }
        items.clear();
        String itemsStr = getItems();
        agentOutputs.values().forEach(out -> out.println(itemsStr));
    }

    public synchronized void addItem(Item item) {
        items.add(item);
        System.out.println("INFO: Added item '" + item.getDescription() + "' to Auction House " + getName());
        String itemsStr = getItems();
        agentOutputs.values().forEach(out -> out.println(itemsStr));
    }

    public synchronized String getItems() {
        return "ITEMS " + items.stream()
                .filter(item -> "active".equals(item.getStatus()))
                .map(item ->
                        escapeCsv(item.getItemId()) + "|" + escapeCsv(item.getDescription()) + "|" +
                                item.getMinBid() + "|" + item.getCurrentBid() + "|" +
                                escapeCsv(item.getStatus())
                )
                .collect(Collectors.joining("|"));
    }

    public int getAccountNumber() {
        return this.accountNumber;
    }

    public synchronized List<Item> getItemsList() {
        return Collections.unmodifiableList(new ArrayList<>(items));
    }

    public synchronized void registerAgent(int agentAccount, PrintWriter out, Socket socket) {
        agentOutputs.put(agentAccount, out);
        agentSockets.put(agentAccount, socket);
        System.out.println("INFO: Agent " + agentAccount + " registered with Auction House " + getName());
        out.println("HOUSE_NAME " + getName());
        out.println(getItems());
    }

    public synchronized void unregisterAgent(int agentAccount) {
        agentOutputs.remove(agentAccount);
        Socket s = agentSockets.remove(agentAccount);
        if (s != null && !s.isClosed()) {
            try {
                s.close();
            } catch (IOException e) {
                System.err.println("Error closing socket for unregistered agent " + agentAccount + ": " + e.getMessage());
            }
        }
        System.out.println("INFO: Agent " + agentAccount + " unregistered from Auction House " + getName());
    }

    public synchronized void shutdown() {
        System.out.println("INFO: Shutting down Auction House " + getName());

        // The serverSocket in startServer() needs to be closed.
        // This requires a reference to it, or interrupting its thread and letting finally block handle it.
        // For now, this shutdown focuses on connected clients and internal state.

        agentOutputs.values().forEach(out -> {
            try { out.println("HOUSE_CLOSED"); } catch (Exception e) { /* ignore errors on already closed streams */}
        });

        for (Socket agentSocket : agentSockets.values()) {
            try {
                if (agentSocket != null && !agentSocket.isClosed()) {
                    agentSocket.close();
                }
            } catch (IOException e) {
                System.err.println("ERROR: Exception closing agent socket during shutdown: " + e.getMessage());
            }
        }
        agentOutputs.clear();
        agentSockets.clear();

        scheduler.shutdownNow();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                System.err.println("WARN: Scheduler did not terminate in 5 seconds.");
            }
        } catch (InterruptedException ie) {
            System.err.println("WARN: Interrupted while waiting for scheduler to terminate.");
            Thread.currentThread().interrupt();
        }
        timers.clear();

        if (bankSocket != null && !bankSocket.isClosed()) {
            try {
                bankSocket.close();
                System.out.println("INFO: Disconnected from Bank.");
            } catch (IOException e) {
                System.err.println("ERROR: Exception closing bank socket during shutdown: " + e.getMessage());
            }
        }
        System.out.println("INFO: Auction House " + getName() + " shutdown complete.");
    }
}

