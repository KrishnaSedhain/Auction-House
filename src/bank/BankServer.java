package bank;

import java.io.*;
import java.net.*;

/**
 * Entry point for the Bank server application. Listens for incoming client
 * connections and spawns a handler thread for each, using BankClientHandler
 * to process commands. Configures the server socket to reuse its address and
 * binds to the specified host and port.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class BankServer {

    /**
     * Main method to start the Bank server. Configures and opens a ServerSocket,
     * then continuously accepts new client connections until interrupted or closed.
     * Each connection is handled in its own thread using BankClientHandler.
     *
     * @param args command-line arguments (unused)
     */
    public static void main(String[] args) {
        String host = "0.0.0.0";
        int port = 5000;

        Bank bank = new Bank();
        ServerSocket serverSocket = null;

        try {
            serverSocket = new ServerSocket();
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(host, port), 50);
            System.out.println("Bank running on " + host + ":" + port);

            // Continuously accept client connections
            while (!Thread.currentThread().isInterrupted()
                    && !serverSocket.isClosed()) {
                Socket clientSocket = serverSocket.accept();
                new Thread(new BankClientHandler(clientSocket, bank)).start();
            }

        } catch (IOException e) {
            System.err.println("Server exception: " + e.getMessage());
            e.printStackTrace();

        } finally {
            // Ensure the server socket is closed on shutdown
            if (serverSocket != null && !serverSocket.isClosed()) {
                try {
                    serverSocket.close();
                } catch (IOException e) {
                    System.err.println("Error closing server socket: " + e.getMessage());
                }
            }
        }
    }
}
