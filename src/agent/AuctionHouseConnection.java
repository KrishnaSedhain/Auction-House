package agent;

import java.io.*;
import java.net.*;

public class AuctionHouseConnection implements Runnable {
    Socket socket;
    PrintWriter out;
    BufferedReader in;
    Agent agent;
    String account;

    AuctionHouseConnection(Socket socket, PrintWriter out, BufferedReader in, Agent agent, String account) {
        this.socket = socket;
        this.out = out;
        this.in = in;
        this.agent = agent;
        this.account = account;
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                agent.handleMessage(account, line);
            }
        } catch (IOException e) {
            agent.controller.showNotification("Disconnected from auction house " + account + ": " + e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                agent.controller.showNotification("Error closing connection to auction house " + account);
            }
        }
    }
}