package bank;

import java.util.*;

/**
 * Represents the central bank service managing user accounts and auction house registrations.
 * Provides thread-safe operations to open/close accounts, block/unblock funds, register/deregister auction houses,
 * transfer funds for completed bids, and query balances or available auction houses.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class Bank {
    private Map<Integer, Account> accounts = new HashMap<>();
    private Map<Integer, AuctionHouseInfo> auctionHouses = new HashMap<>();
    private int nextAccountNumber = 1;

    /**
     * Opens a new account with the given name and initial balance.
     *
     * @param name            the name of the account holder
     * @param initialBalance  the starting balance for the account
     * @return the assigned account number
     */
    public synchronized int openAccount(String name, double initialBalance) {
        int accountNumber = nextAccountNumber++;
        accounts.put(accountNumber, new Account(accountNumber, name, initialBalance));
        System.out.println("Account opened: " + accountNumber + " for " + name);
        return accountNumber;
    }

    /**
     * Registers an auction house endpoint in the bank's directory.
     *
     * @param accountNumber  the account number of the auction house
     * @param host           the host/IP where the auction house listens
     * @param port           the port where the auction house listens
     */
    public synchronized void registerAuctionHouse(int accountNumber, String host, int port) {
        auctionHouses.put(accountNumber, new AuctionHouseInfo(host, port));
        System.out.println("Auction House registered: " + accountNumber + " at " + host + ":" + port);
    }

    /**
     * Deregisters an auction house and closes its bank account.
     *
     * @param accountNumber  the auction house account number to remove
     */
    public synchronized void deregisterAuctionHouse(int accountNumber) {
        auctionHouses.remove(accountNumber);
        accounts.remove(accountNumber);
        System.out.println("Auction House deregistered: " + accountNumber);
    }

    /**
     * Closes and removes a user or auction house account.
     *
     * @param accountNumber  the account number to close
     */
    public synchronized void closeAccount(int accountNumber) {
        accounts.remove(accountNumber);
        System.out.println("Account closed: " + accountNumber);
    }

    /**
     * Retrieves the list of currently registered auction houses.
     *
     * @return list of strings in the format "account host port"
     */
    public synchronized List<String> getAuctionHouses() {
        List<String> list = new ArrayList<>();
        for (Map.Entry<Integer, AuctionHouseInfo> entry : auctionHouses.entrySet()) {
            list.add(entry.getKey() + " " + entry.getValue().host + " " + entry.getValue().port);
        }
        return list;
    }

    /**
     * Attempts to block funds for a pending bid.
     *
     * @param agentAccount   the account number of the bidder
     * @param amount         the amount to block
     * @param bidId          the unique identifier of the bid
     * @return true if sufficient available balance existed and funds were blocked; false otherwise
     */
    public synchronized boolean blockFunds(int agentAccount, double amount, String bidId) {
        Account account = accounts.get(agentAccount);
        if (account != null && account.getAvailableBalance() >= amount) {
            account.blockFunds(bidId, amount);
            return true;
        }
        return false;
    }

    /**
     * Unblocks previously blocked funds for a bid.
     *
     * @param agentAccount   the account number of the bidder
     * @param bidId          the identifier of the blocked bid
     */
    public synchronized void unblockFunds(int agentAccount, String bidId) {
        Account account = accounts.get(agentAccount);
        if (account != null) {
            account.unblockFunds(bidId);
        }
    }

    /**
     * Transfers blocked bid funds from one account to another when a bid succeeds.
     * Deducts from the source account and credits the destination account.
     *
     * @param fromAccount    the bidder's account number
     * @param bidId          the identifier of the bid
     * @param toAccount      the auction house's account number
     * @return true if transfer was successful; false otherwise
     */
    public synchronized boolean transferBlockedFunds(int fromAccount, String bidId, int toAccount) {
        Account from = accounts.get(fromAccount);
        Account to   = accounts.get(toAccount);
        if (from != null && to != null && from.getBlockedFunds().containsKey(bidId)) {
            double amount = from.getBlockedFunds().get(bidId);
            from.unblockFunds(bidId);
            from.deduct(amount);
            to.add(amount);
            System.out.println("Transferred " + amount + " from " + fromAccount + " to " + toAccount + " for bid " + bidId);
            return true;
        }
        return false;
    }

    /**
     * Retrieves the total and available balances for an account.
     *
     * @param accountNumber  the account number to query
     * @return string "total available", or "0 0" if account not found
     */
    public synchronized String getBalance(int accountNumber) {
        Account account = accounts.get(accountNumber);
        if (account != null) {
            return account.getTotalBalance() + " " + account.getAvailableBalance();
        }
        return "0 0";
    }

    /**
     * Internal class representing a bank account with blocking capabilities.
     */
    static class Account {
        private int accountNumber;
        private String name;
        private double balance;
        private Map<String, Double> blockedFunds = new HashMap<>();

        /**
         * Constructs an Account.
         *
         * @param accountNumber  the assigned account number
         * @param name           the account holder name or auction house name
         * @param balance        the starting balance
         */
        public Account(int accountNumber, String name, double balance) {
            this.accountNumber = accountNumber;
            this.name = name;
            this.balance = balance;
        }

        /**
         * Blocks a specified amount under a bid identifier.
         *
         * @param bidId    unique identifier for the bid
         * @param amount   amount to block
         */
        public void blockFunds(String bidId, double amount) {
            blockedFunds.put(bidId, amount);
        }

        /**
         * Unblocks funds associated with a bid.
         *
         * @param bidId    identifier of the bid to unblock
         */
        public void unblockFunds(String bidId) {
            blockedFunds.remove(bidId);
        }

        /**
         * @return map of bid IDs to blocked amounts
         */
        public Map<String, Double> getBlockedFunds() {
            return blockedFunds;
        }

        /**
         * @return total balance (including blocked funds)
         */
        public double getTotalBalance() {
            return balance;
        }

        /**
         * @return available balance after subtracting blocked funds
         */
        public double getAvailableBalance() {
            double blocked = blockedFunds.values().stream().mapToDouble(Double::doubleValue).sum();
            return balance - blocked;
        }

        /**
         * Deducts an amount from the balance.
         *
         * @param amount   amount to remove
         */
        public void deduct(double amount) {
            balance -= amount;
        }

        /**
         * Adds an amount to the balance.
         *
         * @param amount   amount to add
         */
        public void add(double amount) {
            balance += amount;
        }
    }
}
