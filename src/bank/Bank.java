package bank;

import java.util.*;

public class Bank {
    private Map<Integer, Account> accounts = new HashMap<>();
    private Map<Integer, AuctionHouseInfo> auctionHouses = new HashMap<>();
    private int nextAccountNumber = 1;

    public synchronized int openAccount(String name, double initialBalance) {
        int accountNumber = nextAccountNumber++;
        accounts.put(accountNumber, new Account(accountNumber, name, initialBalance));
        System.out.println("Account opened: " + accountNumber + " for " + name);
        return accountNumber;
    }

    public synchronized void registerAuctionHouse(int accountNumber, String host, int port) {
        auctionHouses.put(accountNumber, new AuctionHouseInfo(host, port));
        System.out.println("Auction House registered: " + accountNumber + " at " + host + ":" + port);
    }

    public synchronized void deregisterAuctionHouse(int accountNumber) {
        auctionHouses.remove(accountNumber);
        accounts.remove(accountNumber);
        System.out.println("Auction House deregistered: " + accountNumber);
    }

    public synchronized void closeAccount(int accountNumber) {
        accounts.remove(accountNumber);
        System.out.println("Account closed: " + accountNumber);
    }

    public synchronized List<String> getAuctionHouses() {
        List<String> list = new ArrayList<>();
        for (Map.Entry<Integer, AuctionHouseInfo> entry : auctionHouses.entrySet()) {
            list.add(entry.getKey() + " " + entry.getValue().host + " " + entry.getValue().port);
        }
        return list;
    }

    public synchronized boolean blockFunds(int agentAccount, double amount, String bidId) {
        Account account = accounts.get(agentAccount);
        if (account != null && account.getAvailableBalance() >= amount) {
            account.blockFunds(bidId, amount);
            return true;
        }
        return false;
    }

    public synchronized void unblockFunds(int agentAccount, String bidId) {
        Account account = accounts.get(agentAccount);
        if (account != null) {
            account.unblockFunds(bidId);
        }
    }

    public synchronized boolean transferBlockedFunds(int fromAccount, String bidId, int toAccount) {
        Account from = accounts.get(fromAccount);
        Account to = accounts.get(toAccount);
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

    public synchronized String getBalance(int accountNumber) {
        Account account = accounts.get(accountNumber);
        if (account != null) {
            return account.getTotalBalance() + " " + account.getAvailableBalance();
        }
        return "0 0";
    }
}

class Account {
    private int accountNumber;
    private String name;
    private double balance;
    private Map<String, Double> blockedFunds = new HashMap<>();

    public Account(int accountNumber, String name, double balance) {
        this.accountNumber = accountNumber;
        this.name = name;
        this.balance = balance;
    }

    public void blockFunds(String bidId, double amount) {
        blockedFunds.put(bidId, amount);
    }

    public void unblockFunds(String bidId) {
        blockedFunds.remove(bidId);
    }

    public Map<String, Double> getBlockedFunds() {
        return blockedFunds;
    }

    public double getTotalBalance() {
        return balance;
    }

    public double getAvailableBalance() {
        double blocked = blockedFunds.values().stream().mapToDouble(Double::doubleValue).sum();
        return balance - blocked;
    }

    public void deduct(double amount) {
        balance -= amount;
    }

    public void add(double amount) {
        balance += amount;
    }
}

