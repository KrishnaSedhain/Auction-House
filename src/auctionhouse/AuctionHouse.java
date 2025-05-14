package auctionhouse;

import bank.BankClientHandler;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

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
        connectToBank(myPort);
        initializeItems();
        startServer(myPort);
    }

    /**
     * Connects to the bank, registers this auction house, and obtains an account number.
     *
     * @param myPort the port on which this auction house will listen
     * @throws IOException if socket or registration fails
     */
    private void connectToBank(int myPort) throws IOException {
        bankSocket = new Socket(bankHost, bankPort);
        bankOut = new PrintWriter(bankSocket.getOutputStream(), true);
        bankIn  = new BufferedReader(new InputStreamReader(bankSocket.getInputStream()));
        try (Socket temp = new Socket(bankHost, bankPort)) {
            myHost = temp.getLocalAddress().getHostAddress();
            System.out.println(myHost);
        }
        accountNumber = Integer.parseInt(
                String.valueOf(System.currentTimeMillis()).substring(6)
        );
        bankOut.println("REGISTER_AUCTION_HOUSE " + myHost + " " + myPort + " " + accountNumber);
        String response = bankIn.readLine();
        if (!response.startsWith("ACCOUNT_NUMBER")) {
            throw new IOException("Registration failed: " + response);
        }
    }

    /**
     * Populates the item list with default sample items.
     */
    private void initializeItems() {
        double currentBid = 0;
        items.add(new Item("1", "Painting",   50.0, currentBid));
        items.add(new Item("2", "Vase",       30.0, currentBid));
        items.add(new Item("3", "Sculpture",  70.0, currentBid));
    }

    /**
     * Adds a listener for auction house events such as item closure or house empty.
     *
     * @param listener an implementation of AuctionHouseListener
     */
    public void addListener(AuctionHouseListener listener) {
        listeners.add(listener);
    }

    /**
     * Starts the server socket to accept incoming Agent connections.
     * Spins off a new thread to continuously accept sockets.
     *
     * @param port the port to listen on for agent connections
     * @throws IOException if the server socket cannot be created
     */
    private void startServer(int port) throws IOException {
        ServerSocket serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0",port));
        System.out.println(
                "Auction House " + (name != null && !name.isEmpty() ? name : accountNumber)
                        + " running on port " + port
        );
        new Thread(() -> {
            try {
//                while (true) {
//                    Socket clientSocket = serverSocket.accept();
//                    new Thread(new AgentHandler(clientSocket, this)).start();
//                }
                while (!Thread.currentThread().isInterrupted()
                        && !serverSocket.isClosed()) {
                    Socket clientSocket = serverSocket.accept();
                    new Thread(new AgentHandler(clientSocket, this)).start();
                }
            } catch (IOException e) {
                if (!serverSocket.isClosed()) e.printStackTrace();
            }
        }).start();
    }

    /**
     * Processes a bid from an agent: validates, blocks funds, updates state,
     * notifies outbid agents, broadcasts new item list, and resets auction timer.
     *
     * @param agentAccount the numeric ID of the agent placing the bid
     * @param itemId       the ID of the item being bid on
     * @param amount       the bid amount
     */
    public synchronized void placeBid(int agentAccount, String itemId, double amount) {
        Item item = items.stream()
                .filter(i -> i.getItemId().equals(itemId))
                .findFirst().orElse(null);
        if (item == null) {
            agentOutputs.get(agentAccount).println("REJECTED Item not found");
            return;
        }
        if ("closed".equals(item.getStatus())) {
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
                    agentOutputs.get(item.getCurrentHighBidder())
                            .println("OUTBID " + itemId + " " + item.getCurrentBidId());
                    bankOut.println("UNBLOCK_FUNDS "
                            + item.getCurrentHighBidder() + " " + item.getCurrentBidId());
                    bankIn.readLine();
                }
                item.setCurrentBid(amount);
                item.setCurrentHighBidder(agentAccount);
                item.setCurrentBidId(bidId);
                agentOutputs.get(agentAccount).println("ACCEPTED " + itemId + " " + bidId);
                String itemsStr = getItems();
                agentOutputs.values().forEach(out -> out.println(itemsStr));
                resetTimer(item);
            } else {
                agentOutputs.get(agentAccount)
                        .println("REJECTED Insufficient funds");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Cancels any existing timer for an item and schedules a new 30-second endAuction.
     *
     * @param item the Item whose auction timer to reset
     */
    private void resetTimer(Item item) {
        ScheduledFuture<?> oldTimer = timers.get(item.getItemId());
        if (oldTimer != null) oldTimer.cancel(false);
        ScheduledFuture<?> timer = scheduler.schedule(
                () -> endAuction(item), 30, TimeUnit.SECONDS
        );
        timers.put(item.getItemId(), timer);
    }

    /**
     * Persists the current item list to a CSV file, including statuses.
     */
    public void saveItemsToDisk() {
        try (PrintWriter pw = new PrintWriter("auction_items.csv")) {
            for (Item it : items) {
                pw.println(
                        it.getItemId() + "," + it.getDescription() + "," +
                                it.getMinBid() + "," + it.getCurrentBid() + "," +
                                it.getStatus()
                );
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Ends the auction for an item: closes status, notifies listeners and agents,
     * determines house empty, and persists state.
     *
     * @param item the Item whose auction is ending
     */
    private void endAuction(Item item) {
        if (item.getCurrentHighBidder() != 0) {
            item.setStatus("closed");
            listeners.forEach(l -> l.onItemClosed(this, item));
            int winnerAccount = item.getCurrentHighBidder();
            agentOutputs.get(winnerAccount)
                    .println("WINNER " + item.getItemId() + " " + item.getCurrentBidId());
            agentOutputs.values().forEach(out -> out.println("CLOSE " + item.getItemId()));
            boolean anyActive = items.stream()
                    .anyMatch(it -> "active".equals(it.getStatus()));
            if (!anyActive) {
                agentOutputs.values().forEach(out -> out.println("HOUSE_CLOSED"));
                listeners.forEach(l -> l.onHouseEmpty(this));
            }
            saveItemsToDisk();
        }
        timers.remove(item.getItemId());
    }

    /**
     * Returns the human-readable name of this auction house.
     *
     * @return the configured name, or null if not set
     */
    public String getName() {
        return name;
    }

    /**
     * Clears all items from this auction house (for testing or reset).
     */
    public void clearItems() {
        items.clear();
    }

    /**
     * Adds a new item to the auction.
     *
     * @param item the Item to be auctioned
     */
    public void addItem(Item item) {
        items.add(item);
    }

    /**
     * Returns a pipe-delimited string of active items to send to agents.
     *
     * @return formatted ITEMS message
     */
    public synchronized String getItems() {
        return "ITEMS " + items.stream()
                .filter(item -> "active".equals(item.getStatus()))
                .map(item ->
                        item.getItemId() + "|" + item.getDescription() + "|" +
                                item.getMinBid() + "|" + item.getCurrentBid() + "|" +
                                item.getStatus()
                )
                .collect(Collectors.joining("|"));
    }

    /**
     * Returns the bank-assigned account number for this auction house.
     *
     * @return integer account number
     */
    public int getAccountNumber() {
        return accountNumber;
    }

    /**
     * Provides a read-only view of the internal item list.
     *
     * @return unmodifiable list of all items
     */
    public List<Item> getItemsList() {
        return Collections.unmodifiableList(items);
    }

    /**
     * Registers an agent to receive updates and commands.
     *
     * @param agentAccount the numeric agent ID
     * @param out          the PrintWriter to send messages to the agent
     * @param socket       the agent's socket connection
     */
    public void registerAgent(int agentAccount, PrintWriter out, Socket socket) {
        agentOutputs.put(agentAccount, out);
        agentSockets.put(agentAccount, socket);
    }
}
