package auctionhouse;

/**
 * Listener interface for AuctionHouse events.
 */
public interface AuctionHouseListener {
    /** Called when a single item is closed (sold). */
    void onItemClosed(AuctionHouse house, Item item);

    /** Called when the entire house becomes empty (no more items). */
    void onHouseEmpty(AuctionHouse house);
}
