package bank;

import java.io.*;
import java.net.*;

/**
 * Handles incoming client connections to the Bank server. Parses text-based commands
 * from clients (agents or auction houses) and invokes corresponding Bank operations.
 * Supports account management, auction house registration, fund blocking/unblocking,
 * and balance queries. Runs on its own thread per client connection.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class BankClientHandler implements Runnable {
    private Socket socket;
    private Bank bank;
    private PrintWriter out;
    private BufferedReader in;

    /**
     * Constructs a new handler for a connected client socket.
     *
     * @param socket the client socket
     * @param bank   the Bank instance to service commands
     */
    public BankClientHandler(Socket socket, Bank bank) {
        this.socket = socket;
        this.bank = bank;
    }

    /**
     * Entry point for the handler thread. Reads client commands line by line,
     * dispatches to the Bank methods, and returns responses over the socket.
     */
    @Override
    public void run() {
        try {
            out = new PrintWriter(socket.getOutputStream(), true);
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String line;
            while ((line = in.readLine()) != null) {
                String[] parts = line.split(" ");
                switch (parts[0]) {
                    case "OPEN_ACCOUNT":
                        // OPEN_ACCOUNT <name> <initialBalance>
                        int accountNumber = bank.openAccount(
                                parts[1],
                                Double.parseDouble(parts[2])
                        );
                        out.println("ACCOUNT_NUMBER " + accountNumber);
                        break;
                    case "REGISTER_AUCTION_HOUSE":
                        // REGISTER_AUCTION_HOUSE <host> <port> <accountNumber>
                        bank.registerAuctionHouse(
                                Integer.parseInt(parts[3]),
                                parts[1],
                                Integer.parseInt(parts[2])
                        );
                        out.println("ACCOUNT_NUMBER " + parts[3]);
                        break;
                    case "DEREGISTER_AUCTION_HOUSE":
                        // DEREGISTER_AUCTION_HOUSE <accountNumber>
                        bank.deregisterAuctionHouse(
                                Integer.parseInt(parts[1])
                        );
                        out.println("SUCCESS");
                        break;
                    case "CLOSE_ACCOUNT":
                        // CLOSE_ACCOUNT <accountNumber>
                        bank.closeAccount(
                                Integer.parseInt(parts[1])
                        );
                        out.println("SUCCESS");
                        break;
                    case "GET_AUCTION_HOUSES":
                        // GET_AUCTION_HOUSES
                        java.util.List<String> houses = bank.getAuctionHouses();
                        out.println("AUCTION_HOUSES " + String.join(" ", houses));
                        break;
                    case "BLOCK_FUNDS":
                        // BLOCK_FUNDS <agentAccount> <amount> <bidId>
                        boolean blocked = bank.blockFunds(
                                Integer.parseInt(parts[1]),
                                Double.parseDouble(parts[2]),
                                parts[3]
                        );
                        out.println(
                                blocked
                                        ? "SUCCESS " + parts[3]
                                        : "FAILURE Insufficient funds"
                        );
                        break;
                    case "UNBLOCK_FUNDS":
                        // UNBLOCK_FUNDS <agentAccount> <bidId>
                        bank.unblockFunds(
                                Integer.parseInt(parts[1]),
                                parts[2]
                        );
                        out.println("SUCCESS");
                        break;
                    case "TRANSFER_BLOCKED_FUNDS":
                        // TRANSFER_BLOCKED_FUNDS <fromAccount> <bidId> <toAccount>
                        boolean transferred = bank.transferBlockedFunds(
                                Integer.parseInt(parts[1]),
                                parts[2],
                                Integer.parseInt(parts[3])
                        );
                        out.println(
                                transferred
                                        ? "SUCCESS"
                                        : "FAILURE Invalid bid or accounts"
                        );
                        break;
                    case "GET_BALANCE":
                        // GET_BALANCE <accountNumber>
                        String balance = bank.getBalance(
                                Integer.parseInt(parts[1])
                        );
                        out.println("BALANCE " + balance);
                        break;
                    default:
                        // Unknown command: ignore or optionally log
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
