package bank;

import java.io.*;
import java.net.*;

public class BankServer {
    public static void main(String[] args) {
        String host = "127.0.0.1";  // hard‐coded IP
        int port = 5000;

        Bank bank = new Bank();
        ServerSocket serverSocket = null;

        try {
            serverSocket = new ServerSocket(
                    port,
                    50,                             // backlog
                    InetAddress.getByName(host)
            );
            System.out.println("Bank running on " + host + ":" + port);

            // Loop *can* exit if the socket is closed (or the thread is interrupted)
            while (!Thread.currentThread().isInterrupted()
                    && !serverSocket.isClosed()) {

                Socket clientSocket = serverSocket.accept();
                new Thread(new BankClientHandler(clientSocket, bank)).start();
            }

        } catch (IOException e) {
            System.err.println("Server exception: " + e.getMessage());
            e.printStackTrace();

        } finally {
            // ensure the server socket is always closed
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
