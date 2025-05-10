# CS351: Distributed Auction Project

## Overview
This project simulates a distributed auction system with a central Bank, multiple Auction Houses, and Agents
(both user-controlled and automated). Components communicate via sockets and can run on separate machines.
The Bank tracks accounts and auction house registrations, while Agents bid on items hosted by Auction Houses.
This project have been made by Bivek Sharma Panthi, Krishna Sedhain and Roman Balayar. The logic for agent,
auction house and bank has been made by Krishna, Bivek and Roman respectively.

## Features

###  Bank 
Central server managing accounts and auction house information.



### Agent
The Agent acts as a client that participates in auctions by bidding on items listed by Auction Houses. It exists 
in two variants: user-controlled (manual bidding) and autobidding (automated bidding). Both variants share core 
functionality but differ in how bids are initiated and managed.

The User-Controlled Agent enables manual bidding via a JavaFX interface, allowing users to view auction houses, 
place bids on items, and track balances. It validates funds before submission, handles bid status updates 
(e.g., accepted, rejected), and blocks exit during active bids.

The Autobidding Agent automates bidding by randomly selecting items within its budget, placing bids slightly above current 
highs or minimums. It runs background processes without a UI, polls for auction updates continuously, and exits only when 
funds are exhausted or no auctions remain active. Multiple instances can simulate competitive bidding environments.

