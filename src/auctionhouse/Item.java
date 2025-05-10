package auctionhouse;

public class Item {
    private String itemId;
    private String description;
    private double minBid;
    public  double currentBid;
    private int currentHighBidder;
    private String currentBidId;

    public Item(String itemId, String description, double minBid, double currentBid) {
        this.itemId = itemId;
        this.description = description;
        this.minBid = minBid;
        this.currentBid = currentBid;
    }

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