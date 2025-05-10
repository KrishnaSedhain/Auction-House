package auctionhouse;

import agent.Item;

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
        myHost = InetAddress.getLocalHost().getHostName();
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

    public String getBankHost(){
        return bankHost;
    }
    private void startServer(int port) throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("Auction House " + accountNumber + " running on port " + port);
        new Thread(() -> {
            try {
                while (true) {
                    Socket clientSocket = serverSocket.accept();
                    new Thread(new AgentHandler(clientSocket, this)).start();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    }

    public synchronized void placeBid(int agentAccount, String itemId, double amount) {
        Item item = items.stream().filter(i -> i.getItemId().equals(itemId)).findFirst().orElse(null);
        if (item == null) {
            agentOutputs.get(agentAccount).println("REJECTED Item not found");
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
                    agentOutputs.get(item.getCurrentHighBidder()).println("OUTBID " + itemId + " " + item.getCurrentBidId());
                    bankOut.println("UNBLOCK_FUNDS " + item.getCurrentHighBidder() + " " + item.getCurrentBidId());
                    bankIn.readLine();
                }
                item.setCurrentBid(amount);
                item.setCurrentHighBidder(agentAccount);
                item.setCurrentBidId(bidId);
                agentOutputs.get(agentAccount).println("ACCEPTED " + itemId + " " + bidId);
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

    private void endAuction(Item item) {
        if (item.getCurrentHighBidder() != 0) {
            agentOutputs.get(item.getCurrentHighBidder()).println("WINNER " + item.getItemId() + " " + item.getCurrentBidId());
            items.remove(item);
            items.add(new Item(String.valueOf(System.currentTimeMillis()).substring(8), "New Item", 20.0 + Math.random() * 80, item.currentBid));
        }
        timers.remove(item.getItemId());
    }
    public void clearItems() {
        items.clear();
    }
    public void addItem(Item item) {
        items.add(item);
    }
    public synchronized String getItems() {
        return "ITEMS " + items.stream()
                .map(i -> i.getItemId() + "|" + i.getDescription() + "|" + i.getMinBid() + "|" + i.getCurrentBid())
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
    public void registerAgent(int agentAccount, PrintWriter out) {
        agentOutputs.put(agentAccount, out);
    }
}