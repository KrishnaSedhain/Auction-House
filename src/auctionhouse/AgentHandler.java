package auctionhouse;

import java.io.*;
import java.net.*;

/**
 * Handles communication with a connected Agent client. Runs on its own thread,
 * processes initial handshake to register the agent, and then listens for
 * "GET_ITEMS" and "BID" commands to interact with the AuctionHouse.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AgentHandler implements Runnable {
    private Socket socket;
    private AuctionHouse auctionHouse;
    private PrintWriter out;
    private BufferedReader in;

    /**
     * Constructs a handler for a new agent connection.
     *
     * @param socket        the socket connected to the agent
     * @param auctionHouse  the AuctionHouse instance managing auctions
     */
    public AgentHandler(Socket socket, AuctionHouse auctionHouse) {
        this.socket = socket;
        this.auctionHouse = auctionHouse;
    }

    /**
     * Entry point for the handler thread. Performs the handshake, registers the agent,
     * and processes incoming commands until the connection is closed.
     */
    @Override
    public void run() {
        try {
            out = new PrintWriter(socket.getOutputStream(), true);
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            // Initial handshake: expect "AGENT <account>"
            String line = in.readLine();
            if (line == null) {
                System.out.println("Agent disconnected before sending ID.");
                return;
            }

            if (line.startsWith("AGENT")) {
                int agentAccount = Integer.parseInt(line.split(" ")[1]);
                auctionHouse.registerAgent(agentAccount, out, socket);

                // Send the house name to the agent
                out.println("HOUSE_NAME " + auctionHouse.getName());

                // Process commands
                while ((line = in.readLine()) != null) {
                    String[] parts = line.split(" ");
                    switch (parts[0]) {
                        case "GET_ITEMS":
                            out.println(auctionHouse.getItems());
                            break;
                        case "BID":
                            String itemId = parts[1];
                            double amount = Double.parseDouble(parts[2]);
                            auctionHouse.placeBid(agentAccount, itemId, amount);
                            break;
                        default:
                            // Ignore unknown commands
                            break;
                    }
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
