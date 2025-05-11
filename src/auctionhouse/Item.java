package auctionhouse;

public class Item {
    private String itemId;
    private String description;
    private double minBid;
    public double currentBid;
    private int currentHighBidder;
    private String currentBidId;
    private String status;

    // Constructor for new items (defaults status to "active")
    public Item(String itemId, String description, double minBid, double currentBid) {
        this(itemId, description, minBid, currentBid, "active");
    }

    public Item(String itemId, String description, double minBid, double currentBid, String status) {
        this.itemId = itemId;
        this.description = description;
        this.minBid = minBid;
        this.currentBid = currentBid;
        this.status = status;
    }

    // Getter and setter for status
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getItemId() { return itemId; }
    public String getDescription() { return description; }
    public double getMinBid() { return minBid; }
    public double getCurrentBid() { return currentBid; }
    public int getCurrentHighBidder() { return currentHighBidder; }
    public String getCurrentBidId() { return currentBidId; }
    public void setCurrentBid(double bid) { this.currentBid = bid; }
    public void setCurrentHighBidder(int bidder) { this.currentHighBidder = bidder; }
    public void setCurrentBidId(String bidId) { this.currentBidId = bidId; }
}