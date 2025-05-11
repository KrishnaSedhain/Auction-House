package agent;

import java.io.*;
import java.net.*;

public class AuctionHouseConnection implements Runnable {
    Socket socket;
    PrintWriter out;
    BufferedReader in;
    Agent agent;
    private final String auctionAccount;

    AuctionHouseConnection(Socket socket, PrintWriter out, BufferedReader in, Agent agent, String auctionAccount) {
        this.socket = socket;
        this.out = out;
        this.in = in;
        this.agent = agent;
        this.auctionAccount = auctionAccount;
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                agent.handleMessage(auctionAccount, line);
            }
        } catch (IOException e) {
            agent.controller.showNotification("Disconnected from auction house " + auctionAccount + ": " + e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                agent.controller.showNotification("Error closing connection to auction house " + auctionAccount);
            }
        }
    }
    public String getAuctionAccount() {
        return auctionAccount;
    }
}