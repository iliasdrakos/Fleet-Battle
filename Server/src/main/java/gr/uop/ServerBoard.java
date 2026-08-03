package gr.uop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class ServerBoard {
    private int rows; 
    private int cols; 
    
    private Map<String, ServerShip> grid;
    private Map<String, ShotResult> previousShots;
    private Random rand = new Random();

    public enum ShotResult { // shot results enumeration
        MISS, HIT, SUNK, INVALID 
    }

    public ServerBoard(int rows, int cols) { 
        this.rows = rows;
        this.cols = cols;
        this.grid = new HashMap<>();
        this.previousShots = new HashMap<>();
    }

    // check if the coordinates are within the bounds of the table
    public boolean isWithinBounds(String coord) {
        if (coord == null || coord.length() < 2) return false;
        char rowChar = Character.toUpperCase(coord.charAt(0));
        String colString = coord.substring(1);

        try {
            int col = Integer.parseInt(colString);
            int rowIndex = rowChar - 'A';
            return (rowIndex >= 0 && rowIndex < rows) && (col >= 1 && col <= cols);
        } catch (NumberFormatException e) {
            return false; 
        }
    }

    // receive the client shot
    public ShotResult receiveShot(String targetCoord) {

        if (!isWithinBounds(targetCoord)) // if it is not within bounds
            return ShotResult.INVALID; // IT IS INVALID

        if (previousShots.containsKey(targetCoord)) // if it has been shot at before
            return ShotResult.INVALID; // IT IS INVALID

        ServerShip targetShip = grid.get(targetCoord); // get the targeted ships coords

        if (targetShip == null) { // if there is no ship at the coords
            previousShots.put(targetCoord, ShotResult.MISS);
            return ShotResult.MISS; // IT IS A MISS
        } else { // else JUST HIT IT
            boolean isSunk = targetShip.registerHit(targetCoord);
            if (isSunk) { // if it got sunk
                previousShots.put(targetCoord, ShotResult.SUNK);
                return ShotResult.SUNK; // IT IS SUNK
            } else { // else it just got hit or something
                previousShots.put(targetCoord, ShotResult.HIT);
                return ShotResult.HIT; // IT IS A HIT
            }
        }
    }

    // Processing threats (if there are any) and moving the ships 
    public List<String> processThreats(String targetCoord) {

        List<String> moveMessages = new ArrayList<>();
        char r = targetCoord.charAt(0);
        int c = Integer.parseInt(targetCoord.substring(1));
        
        // The 4 adjacent neighbors (left, right, up, down)
        String[] neighbors = {
            "" + (char)(r - 1) + c, "" + (char)(r + 1) + c,
            "" + r + (c - 1), "" + r + (c + 1)
        };

        // for each (<3) neighbor 
        for (String neighbor : neighbors) {
            if (isWithinBounds(neighbor) && grid.containsKey(neighbor)) { // if it is within bounds and is in the table
                ServerShip threatenedShip = grid.get(neighbor);
                
                // it will move ONLY IF THERE ARE NO PARTS THAT HAVE BEEN SHOT
                if (threatenedShip.isPristine() && !threatenedShip.getType().equals("Carrier")) {
                    String moveMsg = attemptMoveShip(threatenedShip);
                    if (moveMsg != null) {
                        moveMessages.add(moveMsg);
                    }
                }
            }
        }
        return moveMessages;
    }

    // gets the ship at the give coordinates (duh)
    public ServerShip getShipAt(String coord) {
        if (coord == null || coord.length() < 2) 
            return null;

        return grid.get(coord);
    }

    // attempt to move the ship
    private String attemptMoveShip(ServerShip ship) {
        int size = ship.getOccupiedCoords().size();
        List<String> oldCoords = new ArrayList<>(ship.getOccupiedCoords());
        
        // TEMPORARILY remove the ship from the grid
        for (String c : oldCoords) grid.remove(c);
        ship.clearCoordinates();

        boolean placed = false;
        List<String> newCoords = new ArrayList<>();
        
        int maxAttempts = ship.getType().equals("Destroyer") ? 1 : Integer.MAX_VALUE; // Destroyer: only 1 attempt , Submarine: CONTINUOUSLY attempt to move until it finds a new place
        
        // for "each" attempt try to move the ship
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            newCoords.clear();
            int startR = rand.nextInt(rows);
            int startC = rand.nextInt(cols);
            boolean isHoriz = rand.nextBoolean();
            
            boolean valid = true;
            for (int i = 0; i < size; i++) {
                int r = isHoriz ? startR : startR + i;
                int c = isHoriz ? startC + i : startC;
                String testCoord = "" + (char)('A' + r) + (c + 1);
                
                // check if it is within bound and that the opponent has not already shot at those coords
                if (!isWithinBounds(testCoord) || grid.containsKey(testCoord) || previousShots.containsKey(testCoord)) {
                    valid = false;
                    break;
                }
                newCoords.add(testCoord);
            }
            
            if (valid) { // if all is okay, place the ship at new location
                placed = true;
                break;
            }
        }

        if (placed) { // if it is placed, put the ship back into the grid
            for (String c : newCoords) {
                ship.addCoordinate(c);
                grid.put(c, ship);
            }
            return "SHIP_MOVED " + "TYPE:" + ship.getType() + " " + String.join(",", oldCoords) + " TO " + String.join(",", newCoords);
        } else {
            // if the placement failed, we return the ship to it's old coordinates
            for (String c : oldCoords) {
                ship.addCoordinate(c);
                grid.put(c, ship);
            }
            return null;
        }
    }

    // place the ship
    public boolean placeShip(ServerShip ship, List<String> coords) {
        for (String c : coords) {
            if (!isWithinBounds(c) || grid.containsKey(c)) // if it is not within bounds or it is not in the grid
                return false; 
        }
        for (String c : coords) { // add the coordinates and put the ship into the grid
            ship.addCoordinate(c);
            grid.put(c, ship);
        }
        return true;
    }

    // check if all the ships are sunk
    public boolean areAllShipsSunk() {
        for (ServerShip ship : grid.values()) { // for each (<3) ship in the grid
            if (!ship.isSunk()) // if a ship is not sunk
                return false; // then return false
        }
        return true; // return true if all the ships are sunk
    }

    public String getBoardStateString() { //getting the information of the boats of each client
        if (grid.isEmpty()) return "EMPTY";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ServerShip> entry : grid.entrySet()) {
            sb.append(entry.getKey()).append(":").append(entry.getValue().getLetter()).append(",");
        }
        if (sb.length() > 0) sb.setLength(sb.length() - 1); // delete the last comma
        return sb.toString();
    }
}