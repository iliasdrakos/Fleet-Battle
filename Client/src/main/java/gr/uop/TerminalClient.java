package gr.uop;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;

public class TerminalClient {

    //server's properties(ip,port)
    private static final String SERVER_IP = "localhost";
    private static final int SERVER_PORT = 7777;

    private Socket socket; // the socket that the client is in
    private Scanner in; // to server
    private PrintWriter out; //from server
    private Scanner console; // input console(System.in) to write our commands

    // Game State
    private int myPlayerId = -1;
    private int gridRows = 10;
    private int gridCols = 10;
    
    //map structure for better performance
    private Map<String, String> myGrid;    
    private Map<String, String> enemyGrid; 

    // Placement logic
    private int[] shipsToPlace = {5, 5, 3, 3, 3, 1, 1}; // Μεγέθη πλοίων
    private char[] shipLetters = {'A', 'A', 'D', 'D', 'D', 'S', 'S'}; // Γράμματα 
    private String[] shipNames = {"Carrier", "Carrier", "Destroyer", "Destroyer", "Destroyer", "Submarine", "Submarine"};
    private int[] shipPoints = {5, 5, 2, 2, 2, 3, 3};
    private int currentShipIndex = 0;
    private List<String> readyShipCommands = new ArrayList<>();

    // App State Flags
    private enum State { CONNECTING, NAME, SETUP, WAITING, PLACEMENT, BATTLE, GAME_OVER }
    private volatile State state = State.CONNECTING;
    private volatile boolean myTurn = false;

    public static void main(String[] args) {
        new TerminalClient().start();
    }

    public void start() {
        console = new Scanner(System.in);
        System.out.println("=== BATTLESHIP TERMINAL CLIENT ===");
        System.out.println("Connecting to server...");

        try {
            socket = new Socket(SERVER_IP, SERVER_PORT);
            in = new Scanner(socket.getInputStream());
            out = new PrintWriter(socket.getOutputStream(), true);

            // Thread to read Server Messages asynchronously
            Thread listenerThread = new Thread(this::listenToServer);
            listenerThread.setDaemon(true);
            listenerThread.start();

            // Main loop to read Console Input
            readConsoleInput();

        } catch (IOException e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
    }

    // reading if the user has something to type
    private void readConsoleInput() {
        while (state != State.GAME_OVER && console.hasNextLine()) {
            String input = console.nextLine().trim();

            if (input.equalsIgnoreCase("exit")) {
                System.out.println("Exiting game...");
                disconnect();
                System.exit(0);
            }

            switch (state) {
                case NAME:
                    if (!input.isEmpty()) {
                        out.println(input);
                        state = State.WAITING;
                    }
                    break;
                    
                case SETUP:
                    // if im the host i have the permission to sent update and submit changes
                    String[] parts = input.split(" ");
                    if (parts.length == 5 && parts[0].equalsIgnoreCase("UPDATE")) {
                        out.println("UPDATE_SETTINGS " + parts[1] + " " + parts[2] + " " + parts[3] + " " + parts[4]);
                        System.out.println("Settings sent to Lobby.");
                        System.out.print("> ");
                    } else if (parts.length == 5 && parts[0].equalsIgnoreCase("SUBMIT")) {
                        out.println(parts[1] + " " + parts[2] + " " + parts[3] + " " + parts[4]);
                        state = State.WAITING;
                    } else {
                        System.out.println("Invalid format.");
                        System.out.println("Use: UPDATE <Rows> <Cols> <Opponent> <EndGame> (to show guest)");
                        System.out.println("Use: SUBMIT <Rows> <Cols> <Opponent> <EndGame> (to lock settings)");
                        System.out.print("> ");
                    }
                    break;
                    
                case PLACEMENT:
                    if (input.equalsIgnoreCase("random")) { // if i want to place random my ships i type random
                        handleRandomPlacement();
                    } else {
                        handlePlacementInput(input); // else i choose where i put the ship
                    }
                    break;
                    
                case BATTLE:
                    if (input.equalsIgnoreCase("help")) {
                        printHelp();
                    } else if (myTurn) {
                        if (isValidCoordFormat(input)) {
                            out.println("FIRE " + input.toUpperCase());
                            myTurn = false; // its the opponents turn we wait for the server to give as the signal(signals and systems reference???)
                        } else {
                            System.out.print("Invalid coordinate format! Try again (e.g., A5): ");
                        }
                    } else {
                        System.out.println("It's not your turn! Please wait.");
                    }
                    break;
                    
                default:
                    //else we ignore inputs if we are in a waiting mode
                    break;
            }
        }
    }

    // reading from the server
    private void listenToServer() {
        try {
            while (in.hasNextLine()) {
                String msg = in.nextLine();
                processServerMessage(msg);
            }
        } catch (Exception e) {
            System.out.println("\nConnection to server lost.");
            System.exit(0);
        }
    }

    private void processServerMessage(String message) { // helper method to tell what the server message is actually about
        if (message.contains("REQUEST: Enter your name")) {
            System.out.print("\nEnter your name: ");
            state = State.NAME;
        } 
        else if (message.contains("HOST: Enter board dimensions")) {
            myPlayerId = 1;
            System.out.println("\nYou are Player 1 (HOST).");
            System.out.println("You can configure the game for a Human or PC opponent.");
            System.out.println("Format: UPDATE or SUBMIT <Rows> <Cols> <Opponent> <EndGame>");
            System.out.println("Example: SUBMIT 10 10 Human Until_End");
            System.out.println("Example: SUBMIT 12 12 PC 40");
            System.out.print("> ");
            state = State.SETUP;
        } 
        else if (message.contains("GUEST: Waiting for Player 1")) {
            myPlayerId = 2;
            System.out.println("\nYou are Player 2 (GUEST). Waiting for Host to set up the game...");
            state = State.WAITING;
        } 
        else if (message.startsWith("[SERVER] UPDATE_SETTINGS")) {
            if (myPlayerId == 2) {
                String[] parts = message.split(" ");
                if (parts.length >= 6) {
                    System.out.println("\n[LOBBY] Host changed settings to -> Rows: " + parts[2] + ", Cols: " + parts[3] + 
                                       ", Opponent: " + parts[4] + ", End Game: " + parts[5]);
                }
            }
        }
        else if (message.startsWith("[SERVER] ERROR:") || message.startsWith("[SERVER] REJECTED:")) {
            System.out.println("\n" + message);
            if (state == State.WAITING && myPlayerId == 1) { //if the host did a mistake in the setting tab(eg. out of bounds)
                state = State.SETUP;
                System.out.print("> ");
            } 
            // if we missed the shot we try again 
            else if (state == State.BATTLE && message.contains("Invalid shot")) {
                myTurn = true; 
                System.out.print("\nTry a different target (e.g. B4): ");
            }
        }
        else if (message.startsWith("[SERVER] PHASE: PLACEMENT")) { //placement phase
            String[] parts = message.split(" ");
            gridRows = Integer.parseInt(parts[3]); //getting the dimensions for the grids
            gridCols = Integer.parseInt(parts[4]);
            
            myGrid = new HashMap<>(); // constructing the hashmap for as and the opponent
            enemyGrid = new HashMap<>();
            
            state = State.PLACEMENT;
            System.out.println("\n=== PLACEMENT PHASE ===");
            promptNextShip();
        }
        else if (message.startsWith("[SERVER] INFO:")) { //just an info from the server(eg. waiting for opponent)
            System.out.println("\n" + message.replace("[SERVER] INFO:", "i"));
        }
        else if (message.startsWith("[SERVER] PHASE: BATTLE_START")) { // battle phase
            System.out.println("\n=== BATTLE PHASE STARTED ===");
            state = State.BATTLE;
        }
        else if (message.startsWith("[SERVER] TURN")) { // who turn is it
            int turnId = Integer.parseInt(message.split(" ")[2]);
            if (turnId == myPlayerId) {
                myTurn = true;
                printEnemyGrid();
                System.out.print("\nIT IS YOUR TURN! Enter target (e.g. B4), 'help', or 'exit': ");
            } else {
                myTurn = false;
                System.out.println("\nWaiting for opponent to play...");
            }
        }
        else if (message.startsWith("[SERVER] SHOT_RESULT")) {
            handleShotResult(message);
        }
        else if (message.startsWith("[SERVER] OPPONENT_SHOT")) {
            handleOpponentShot(message);
        }
        else if (message.startsWith("[SERVER] SHIP_MOVED")) {
            handleShipMoved(message);
        }
        else if (message.startsWith("[SERVER] REVEAL_BOARD")) {
            handleRevealBoard(message);
        }
        else if (message.startsWith("[SERVER] GAME_OVER")) {
            handleGameOver(message);
        }
    }

    private void promptNextShip() {
        if (currentShipIndex < shipsToPlace.length) {
            String name = shipNames[currentShipIndex];
            int size = shipsToPlace[currentShipIndex];
            System.out.println("\nYour Grid:");
            printMyGrid();
            System.out.print("Place " + name + " (Size: " + size + "). Enter Bow & Direction (e.g., A5 H) OR type 'random': ");
        } else {
            System.out.println("\nAll ships placed! Sending to server...");
            for (String cmd : readyShipCommands) out.println(cmd);
            out.println("SHIPS_READY");
            state = State.WAITING;
        }
    }

    private void handlePlacementInput(String input) {
        String[] parts = input.toUpperCase().split(" ");
        if (parts.length != 2) {
            System.out.print("Invalid format! Try again (e.g., A5 H): ");
            return;
        }
        String coord = parts[0];
        String dir = parts[1];
        
        if (!isValidCoordFormat(coord) || (!dir.equals("H") && !dir.equals("V"))) {
            System.out.print("Invalid format! Dir must be H or V. Try again: ");
            return;
        }

        int size = shipsToPlace[currentShipIndex];
        char letter = shipLetters[currentShipIndex];
        int points = shipPoints[currentShipIndex];
        String name = shipNames[currentShipIndex];
        boolean isHoriz = dir.equals("H");

        // try if we can place our ships
        if (tryPlaceLocally(name, letter, points, size, coord, isHoriz, false)) {
            currentShipIndex++;
            promptNextShip();
        }
    }

    private void handleRandomPlacement() {
        Random rand = new Random();
        
        //we start from the currentshipindex to tell if the player placed ship manually and then typed random so the rest of the ship go in a random order
        for(int i = currentShipIndex; i < shipNames.length; i++) {
            boolean placed = false;
            while (!placed) { 
                int r = rand.nextInt(gridRows); 
                int c = rand.nextInt(gridCols);
                boolean isHoriz = rand.nextBoolean();
                String coord = "" + (char)('A' + r) + (c + 1);
                
                //same method but now it does not print messages
                placed = tryPlaceLocally(shipNames[i], shipLetters[i], shipPoints[i], shipsToPlace[i], coord, isHoriz, true);
            }
        }
        
        // if we are dont with the placement senting to server
        System.out.println("\nYour Grid (Randomly Placed):");
        printMyGrid();
        System.out.println("\nAll ships placed! Sending to server...");
        
        for (String cmd : readyShipCommands) {
            out.println(cmd);
        }
        out.println("SHIPS_READY");
        state = State.WAITING;
    }

    /**
     * this method is to check if we can put the ship in that specific place 
     * if we cant we can give a parameter to the method if we want it to print what is wrong.
     * @param type the type of the ship (eg. aircraft,destroyer,submarine).
     * @param letter the letter of the ship to print at the end.
     * @param points how many points the ship has to give to the opponent
     * @param size how long is the ship(haha get it).
     * @param startCoord is the back of the ship coord that we choose to place it.
     * @param isHoriz do we place it horizontal or not
     * @param isSilent is the flag that we give to the method to tell it if we want to print if something did go wrong or not.
     */

    private boolean tryPlaceLocally(String type, char letter, int points, int size, String startCoord, boolean isHoriz, boolean isSilent) {
        int startR = startCoord.charAt(0) - 'A';
        int startC;
        try {
            startC = Integer.parseInt(startCoord.substring(1)) - 1;
        } catch (Exception e) {
            if (!isSilent) System.out.print("Invalid coordinate! Try again: "); 
            return false;
        }

        if (startR < 0 || startR >= gridRows || startC < 0 || startC >= gridCols) {
            if (!isSilent) System.out.print("Out of bounds! Try again: "); 
            return false;
        }
        if (isHoriz && (startC + size > gridCols)) {
            if (!isSilent) System.out.print("Doesn't fit horizontally! Try again: "); 
            return false;
        }
        if (!isHoriz && (startR + size > gridRows)) {
            if (!isSilent) System.out.print("Doesn't fit vertically! Try again: "); 
            return false;
        }

        //checking if we have put our ship in another ship place
        for (int i = 0; i < size; i++) {
            int r = isHoriz ? startR : startR + i;
            int c = isHoriz ? startC + i : startC;
            String testCoord = "" + (char)('A' + r) + (c + 1);
            if (myGrid.containsKey(testCoord)) {
                if (!isSilent) System.out.print("Overlaps another ship! Try again: "); 
                return false;
            }
        }

        // placing it in the map
        StringBuilder cmd = new StringBuilder("PLACE_SHIP " + type + " " + letter + " " + points);
        for (int i = 0; i < size; i++) {
            int r = isHoriz ? startR : startR + i;
            int c = isHoriz ? startC + i : startC;
            String placeCoord = "" + (char)('A' + r) + (c + 1);
            myGrid.put(placeCoord, String.valueOf(letter));
            cmd.append(" ").append(placeCoord);
        }
        readyShipCommands.add(cmd.toString());
        return true;
    }

    // --- Battle Actions & UI Updates ---

    private void handleShotResult(String message) { // checking if we hit or sunk a ship
        String[] parts = message.split(" ");
        String coord = parts[2];
        String result = parts[3];

        if (result.equals("MISS")) {
            enemyGrid.put(coord, "o");
            System.out.println("You missed at " + coord + "!");
        } else if (result.equals("HIT")) {
            enemyGrid.put(coord, "x");
            System.out.println("NICE! You hit a ship at " + coord + "!");
        } else if (result.equals("SUNK")) {
            if (parts.length >= 7) {
                String sunkLetter = parts[5];
                String[] sunkCoords = parts[6].split(",");
                for (String sCoord : sunkCoords) {
                    enemyGrid.put(sCoord, "x" + sunkLetter); // π.χ. xA
                }
                System.out.println("AWESOME! You SUNK the " + sunkLetter + " ship!");
            }
        }
    }

    private void handleOpponentShot(String message) { // same but for the opponent
        String[] parts = message.split(" ");
        String coord = parts[2];
        String result = parts[3];

        if (result.equals("MISS")) {
            myGrid.put(coord, "o"); // printing if the opponent miss an o
            System.out.println("\nOpponent missed at " + coord + "!");
        } else if (result.equals("HIT")) {
            myGrid.put(coord, "x"); // printing if the opponent hit an x
            System.out.println("\nOpponent HIT your ship at " + coord + "!");
        } else if (result.equals("SUNK")) {
            if (parts.length >= 6) {
                String sunkLetter = parts[4];
                String[] sunkCoords = parts[5].split(",");
                for (String sCoord : sunkCoords) {
                    myGrid.put(sCoord, "x" + sunkLetter); // printing if the opponent hit an x and the sunk ship letter
                }
                System.out.println("\nWARNING! Opponent SUNK your " + sunkLetter + " ship!");
            }
        }
        
        // printing our table
        System.out.println("Your grid status:");
        printMyGrid();
    }

    private void handleShipMoved(String message) { // to handle the ship move that the rules told as
        String[] parts = message.split(" ");
        String[] type = parts[2].split(":"); 
        String[] oldCoords = parts[3].split(",");
        String[] newCoords = parts[5].split(",");
        
        for (String oldC : oldCoords) {
            myGrid.remove(oldC); //removing the old coords
        }
        for (String newC : newCoords) {
            myGrid.put(newC, String.valueOf(type[1].charAt(0))); //putting our new coords
        }
        System.out.println("\nThreat detected! Your ship moved automatically to avoid danger.");
        
        //printing our grid to see where did it go
        System.out.println("Your grid status:");
        printMyGrid();
    }

    private void handleRevealBoard(String message) {
        String[] parts = message.split(" ");
        if (parts.length < 4) return;
        
        int boardOwnerId = Integer.parseInt(parts[2]);
        String shipsData = parts[3];

        if (boardOwnerId != myPlayerId && !shipsData.equals("EMPTY")) {
            String[] shipParts = shipsData.split(",");
            for (String part : shipParts) {
                String[] cl = part.split(":");
                String coord = cl[0];
                String letter = cl[1];
                
                String currentVal = enemyGrid.get(coord);
                if (currentVal != null && (currentVal.equals("x") || currentVal.startsWith("x"))) {
                    enemyGrid.put(coord, "x" + letter);
                } else if (currentVal == null || currentVal.equals(".") || currentVal.equals("o")) {
                    //if we did not sunk the ship we print it with the letter
                    enemyGrid.put(coord, letter);
                }
            }
        }
    }

    private void handleGameOver(String message) {
        state = State.GAME_OVER;
        System.out.println("\n============= GAME OVER =============");
        
        System.out.println("Final Enemy Grid Reveal:");
        printEnemyGrid();

        String[] parts = message.split(" ");
        int winnerId = Integer.parseInt(parts[2]);
        String reason = parts[3];
        
        if (winnerId == myPlayerId) {
            System.out.println("YOU WON! (" + reason + ")");
        } else if (winnerId == 0) {
            System.out.println("IT'S A TIE! (" + reason + ")");
        } else {
            System.out.println("YOU LOST! (" + reason + ")");
        }
        
        if (parts.length >= 6) {
            System.out.println("Scores: " + parts[4].replace("_", " ") + " vs " + parts[5].replace("_", " "));
        }
        
        System.out.println("=====================================\n");
        disconnect();
        System.exit(0);
    }

    // --- Grid Printing ---
    private void printEnemyGrid() {
        System.out.println("\n--- ENEMY GRID ---");
        printGrid(enemyGrid);
    }

    private void printMyGrid() {
        printGrid(myGrid);
    }

    private void printGrid(Map<String, String> grid) {
        System.out.print("    ");
        for (int c = 1; c <= gridCols; c++) {
            if (c < 10) System.out.print(c + "  ");
            else System.out.print(c + " ");
        }
        System.out.println();

        System.out.print("  --");
        for (int c = 1; c <= gridCols; c++) System.out.print("---");
        System.out.println();

        for (int r = 0; r < gridRows; r++) {
            char rowChar = (char)('A' + r);
            System.out.print(rowChar + " | ");
            for (int c = 1; c <= gridCols; c++) {
                String coord = "" + rowChar + c;
                String val = grid.getOrDefault(coord, "."); 
                System.out.printf("%-2s ", val);
            }
            System.out.println();
        }
    }

    private void printHelp() {
        System.out.println("\n--- HELP ---");
        System.out.println("• Rows are letters (A-O), Columns are numbers (1-15).");
        System.out.println("• Enter coordinates without spaces (e.g. A5, C10).");
        System.out.println("• Symbols on Enemy Board:");
        System.out.println("   '.' = Unknown (Fog of war)");
        System.out.println("   'o' = Missed shot");
        System.out.println("   'x' = Hit a ship");
        System.out.println("   'xA' = Sunk ship (e.g., Carrier A)");
        System.out.println("• Type 'exit' to quit the game.\n");
    }

    private boolean isValidCoordFormat(String coord) { // helper method to tell if the user give as a valid command for coords
        if (coord == null || coord.length() < 2) return false;
        char rowChar = Character.toUpperCase(coord.charAt(0));
        String colString = coord.substring(1);
        try {
            int col = Integer.parseInt(colString);
            int rowIndex = rowChar - 'A';
            return (rowIndex >= 0 && rowIndex < gridRows) && (col >= 1 && col <= gridCols);
        } catch (NumberFormatException e) {
            return false; 
        }
    }

    private void disconnect() {
        try { if (socket != null && !socket.isClosed()) socket.close(); } catch (IOException e) {}
    }
}