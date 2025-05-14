package auctionhouse;

/**
 * Represents an item in the auction house, including its identifiers, bid amounts,
 * current highest bidder, and status.
 *
 * Authors:
 *   Bivek Sharma Panthi
 *   Krishna Sedhain
 *   Roman Balayer
 */
public class Item {
    private String itemId;
    private String description;
    private double minBid;
    public double currentBid;
    private int currentHighBidder;
    private String currentBidId;
    private String status;

    /**
     * Constructs a new Item with active status.
     *
     * @param itemId      unique identifier for the item
     * @param description human-readable description of the item
     * @param minBid      minimum starting bid amount
     * @param currentBid  initial current bid amount
     */
    public Item(String itemId, String description, double minBid, double currentBid) {
        this(itemId, description, minBid, currentBid, "active");
    }

    /**
     * Constructs a new Item with specified status.
     *
     * @param itemId      unique identifier for the item
     * @param description human-readable description of the item
     * @param minBid      minimum starting bid amount
     * @param currentBid  initial current bid amount
     * @param status      current status ("active" or "closed")
     */
    public Item(String itemId, String description, double minBid, double currentBid, String status) {
        this.itemId = itemId;
        this.description = description;
        this.minBid = minBid;
        this.currentBid = currentBid;
        this.status = status;
    }

    /**
     * Returns the current status of the item.
     *
     * @return "active" if available for bidding, "closed" otherwise
     */
    public String getStatus() {
        return status;
    }

    /**
     * Updates the status of the item.
     *
     * @param status new status ("active" or "closed")
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * Returns the item identifier.
     *
     * @return item ID
     */
    public String getItemId() {
        return itemId;
    }

    /**
     * Returns the item description.
     *
     * @return description of the item
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns the minimum starting bid.
     *
     * @return minimum bid amount
     */
    public double getMinBid() {
        return minBid;
    }

    /**
     * Returns the current highest bid amount.
     *
     * @return current bid
     */
    public double getCurrentBid() {
        return currentBid;
    }

    /**
     * Sets the current highest bid amount.
     *
     * @param bid new current bid
     */
    public void setCurrentBid(double bid) {
        this.currentBid = bid;
    }

    /**
     * Returns the account number of the highest bidder.
     *
     * @return account number of the current high bidder
     */
    public int getCurrentHighBidder() {
        return currentHighBidder;
    }

    /**
     * Sets the account number of the highest bidder.
     *
     * @param bidder account number of the bidder
     */
    public void setCurrentHighBidder(int bidder) {
        this.currentHighBidder = bidder;
    }

    /**
     * Returns the server-assigned bid identifier.
     *
     * @return bid ID
     */
    public String getCurrentBidId() {
        return currentBidId;
    }

    /**
     * Sets the server-assigned bid identifier.
     *
     * @param bidId the bid ID
     */
    public void setCurrentBidId(String bidId) {
        this.currentBidId = bidId;
    }
}
