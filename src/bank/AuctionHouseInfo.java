package bank;

/**
 * Holds connection details for an Auction House as provided by the Bank.
 * Contains the hostname or IP address and port number where the auction house
 * server is listening.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class AuctionHouseInfo {
    /**
     * Hostname or IP address of the auction house server.
     */
    public String host;

    /**
     * Port number of the auction house server.
     */
    public int port;

    /**
     * Constructs a new AuctionHouseInfo with the given host and port.
     *
     * @param host the hostname or IP address of the auction house
     * @param port the port number on which the auction house listens
     */
    public AuctionHouseInfo(String host, int port) {
        this.host = host;
        this.port = port;
    }
}
