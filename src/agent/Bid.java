package agent;

public class Bid {
    private String auctionHouseAccount;
    private String itemId;
    private String bidId;
    private double amount;
    private String status;

    public Bid(String auctionHouseAccount, String itemId, String bidId, double amount, String status) {
        this.auctionHouseAccount = auctionHouseAccount;
        this.itemId = itemId;
        this.bidId = bidId;
        this.amount = amount;
        this.status = status;
    }

    public void setBidId(String bidId) { this.bidId = bidId; }
    public void setStatus(String status) { this.status = status; }
    public double getAmount() {
        return amount;
    }
}