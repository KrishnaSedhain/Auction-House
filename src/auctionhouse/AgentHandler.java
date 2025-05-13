package auctionhouse;

import java.io.*;
import java.net.*;

public class AgentHandler implements Runnable {
    private Socket socket;
    private AuctionHouse auctionHouse;
    private PrintWriter out;
    private BufferedReader in;

    public AgentHandler(Socket socket, AuctionHouse auctionHouse) {
        this.socket = socket;
        this.auctionHouse = auctionHouse;
    }

    @Override
    public void run() {
        try {
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String line = in.readLine();
            if (line == null) {
                System.out.println("Agent disconnected before sending ID.");
                return;
            }
            if (line.startsWith("AGENT")) {
                int agentAccount = Integer.parseInt(line.split(" ")[1]);
                auctionHouse.registerAgent(agentAccount, out, socket);
                out.println("HOUSE_NAME " + auctionHouse.getName());
                while ((line = in.readLine()) != null) {
                    String[] parts = line.split(" ");
                    switch (parts[0]) {
                        case "GET_ITEMS":
                            out.println(auctionHouse.getItems());
                            break;
                        case "BID":
                            auctionHouse.placeBid(agentAccount, parts[1], Double.parseDouble(parts[2]));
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