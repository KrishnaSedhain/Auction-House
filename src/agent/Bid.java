package agent;

/**
 * Represents a bid placed by the Agent on a specific item at an auction house.
 * Tracks the auction house account, item identifier, bid identifier assigned by the server,
 * bid amount, and current status of the bid (e.g., pending, accepted, rejected).
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class Bid {
    private String auctionHouseAccount;
    private String itemId;
    private String bidId;
    private double amount;
    private String status;

    /**
     * Constructs a new Bid instance.
     *
     * @param auctionHouseAccount the account identifier of the auction house
     * @param itemId              the identifier of the item being bid on
     * @param bidId               the server-assigned bid identifier (may be null initially)
     * @param amount              the bid amount
     * @param status              the current status of the bid ("pending", "accepted", etc.)
     */
    public Bid(String auctionHouseAccount,
               String itemId,
               String bidId,
               double amount,
               String status) {
        this.auctionHouseAccount = auctionHouseAccount;
        this.itemId = itemId;
        this.bidId = bidId;
        this.amount = amount;
        this.status = status;
    }

    /**
     * Updates the bid identifier after the server assigns one.
     *
     * @param bidId the new server-assigned bid identifier
     */
    public void setBidId(String bidId) {
        this.bidId = bidId;
    }

    /**
     * Updates the status of this bid.
     *
     * @param status the new status (e.g., "accepted", "rejected", "outbid")
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * Returns the amount of this bid.
     *
     * @return the bid amount
     */
    public double getAmount() {
        return amount;
    }
}
