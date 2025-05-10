package bank;

import java.io.*;
import java.net.*;

public class BankClientHandler implements Runnable {
    private Socket socket;
    private Bank bank;
    private PrintWriter out;
    private BufferedReader in;

    public BankClientHandler(Socket socket, Bank bank) {
        this.socket = socket;
        this.bank = bank;
    }

    @Override
    public void run() {
        try {
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String line;
            while ((line = in.readLine()) != null) {
                String[] parts = line.split(" ");
                switch (parts[0]) {
                    case "OPEN_ACCOUNT":
                        int accountNumber = bank.openAccount(parts[1], Double.parseDouble(parts[2]));
                        out.println("ACCOUNT_NUMBER " + accountNumber);
                        break;
                    case "REGISTER_AUCTION_HOUSE":
                        bank.registerAuctionHouse(Integer.parseInt(parts[3]), parts[1], Integer.parseInt(parts[2]));
                        out.println("ACCOUNT_NUMBER " + parts[3]);
                        break;
                    case "DEREGISTER_AUCTION_HOUSE":
                        bank.deregisterAuctionHouse(Integer.parseInt(parts[1]));
                        out.println("SUCCESS");
                        break;
                    case "CLOSE_ACCOUNT":
                        bank.closeAccount(Integer.parseInt(parts[1]));
                        out.println("SUCCESS");
                        break;
                    case "GET_AUCTION_HOUSES":
                        java.util.List<String> houses = bank.getAuctionHouses();
                        out.println("AUCTION_HOUSES " + String.join(" ", houses));
                        break;
                    case "BLOCK_FUNDS":
                        boolean blocked = bank.blockFunds(Integer.parseInt(parts[1]), Double.parseDouble(parts[2]), parts[3]);
                        out.println(blocked ? "SUCCESS " + parts[3] : "FAILURE Insufficient funds");
                        break;
                    case "UNBLOCK_FUNDS":
                        bank.unblockFunds(Integer.parseInt(parts[1]), parts[2]);
                        out.println("SUCCESS");
                        break;
                    case "TRANSFER_BLOCKED_FUNDS":
                        boolean transferred = bank.transferBlockedFunds(Integer.parseInt(parts[1]), parts[2], Integer.parseInt(parts[3]));
                        out.println(transferred ? "SUCCESS" : "FAILURE Invalid bid or accounts");
                        break;
                    case "GET_BALANCE":
                        String balance = bank.getBalance(Integer.parseInt(parts[1]));
                        out.println("BALANCE " + balance);
                        break;
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}