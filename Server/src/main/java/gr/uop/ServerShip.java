package gr.uop;

import java.util.HashSet;
import java.util.Set;

public class ServerShip {
    private String type;         // e.g., "Carrier", "Destroyer", "Submarine"
    private char letter;         // e.g., 'A', 'D', 'S'
    private int points;          // Points awarded when sunk (5, 2, 3 respectively)
    
    // The coordinates the ship currently occupies (e.g., "A1", "A2")
    private Set<String> occupiedCoords; 
    
    // The coordinates where the ship has been hit
    private Set<String> hitCoords;      

    public ServerShip(String type, char letter, int points) {
        this.type = type;
        this.letter = letter;
        this.points = points;
        this.occupiedCoords = new HashSet<>();
        this.hitCoords = new HashSet<>();
    }

    /**
     * Adds a coordinate to the ship's footprint.
     */
    public void addCoordinate(String coord) {
        occupiedCoords.add(coord);
    }

    /**
     * Removes a coordinate (Useful for when the ship moves due to Threat).
     */
    public void removeCoordinate(String coord) {
        occupiedCoords.remove(coord);
    }

    /**
     * Clears all coordinates (Useful before moving the entire ship).
     */
    public void clearCoordinates() {
        occupiedCoords.clear();
    }

    /**
     * Registers a hit. Returns true if the ship is completely sunk.
     */
    public boolean registerHit(String coord) {
        if (occupiedCoords.contains(coord)) {
            hitCoords.add(coord);
        }
        return isSunk();
    }

    /**
     * Checks if all parts of the ship have been hit.
     */
    public boolean isSunk() {
        return hitCoords.size() == occupiedCoords.size();
    }
    
    /**
     * Checks if the ship is undamaged (Crucial for the Threat rule).
     * A ship can ONLY move due to a threat if it has 0 hits.
     */
    public boolean isPristine() {
        return hitCoords.isEmpty();
    }

    // --- Getters ---
    public Set<String> getOccupiedCoords() { 
        return occupiedCoords; 
    }
    
    public String getType() { 
        return type; 
    }
    
    public int getPoints() { 
        return points; 
    }
    
    public char getLetter() { 
        return letter; 
    }
}