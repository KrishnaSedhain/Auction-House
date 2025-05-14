package agent;

import java.io.*;
import java.net.*;

/**
 * Manages a connection between the Agent and a specific Auction House.
 * Listens for messages from the Auction House server and dispatches them
 * to the Agent for handling. Runs on its own thread.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AuctionHouseConnection implements Runnable {
    Socket socket;
    PrintWriter out;
    BufferedReader in;
    Agent agent;
    private final String auctionAccount;

    /**
     * Constructs a new AuctionHouseConnection.
     *
     * @param socket         the socket connected to the auction house server
     * @param out            the PrintWriter to send messages to the server
     * @param in             the BufferedReader to receive messages from the server
     * @param agent          the Agent instance that will process incoming messages
     * @param auctionAccount the auction house account identifier
     */
    AuctionHouseConnection(Socket socket,
                           PrintWriter out,
                           BufferedReader in,
                           Agent agent,
                           String auctionAccount) {
        this.socket = socket;
        this.out = out;
        this.in = in;
        this.agent = agent;
        this.auctionAccount = auctionAccount;
    }

    /**
     * Continuously reads lines from the auction house server and forwards
     * each message to the Agent. Closes the connection on IOException or
     * when the server disconnects.
     */
    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                agent.handleMessage(auctionAccount, line);
            }
        } catch (IOException e) {
            agent.controller.showNotification(
                    "Disconnected from auction house " + auctionAccount + ": " + e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                agent.controller.showNotification(
                        "Error closing connection to auction house " + auctionAccount);
            }
        }
    }

    /**
     * Returns the auction house account identifier associated with this connection.
     *
     * @return the auction house account string
     */
    public String getAuctionAccount() {
        return auctionAccount;
    }
}
