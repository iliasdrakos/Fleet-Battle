package gr.uop;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class Server {
    private static final int PORT = 7777; //port to listen
    private static final int MAX_PLAYERS = 2; //max players 
    private List<ClientHandler> players = new ArrayList<>(); //list with the clients
    private Set<String> SelectedCoords = new HashSet<>(); //set for the bot to not choose always the same coors
    private boolean isBattlePhase = false; // we have so if a player leaves in the middle of the game he wins
    
    // default variables if we get an error we have this variables
    private boolean dimensionsSet = false;
    private int rows = 10;
    private int cols = 10;
    private String opponent = "Human"; 
    private int maxMoves = -1; // -1 means Until End (MaxMoves has not been selected)
    
    private int readyPlayers = 0; //how many players are ready
    
    // Battle variables
    private Map<Integer, ServerBoard> playerBoards = new HashMap<>();
    private Map<Integer, Integer> playerScores = new HashMap<>();
    private int currentTurnId = 0;
    private int halfMovesPlayed = 0; // 2 half-moves = 1 full move (both players played)

    public static void main(String[] args) {
        new Server().startServer();
    }

    //starting the server
    public void startServer() {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) { //listening to that specific port
            System.out.println("BATTLESHIP SERVER");
            System.out.println("[SERVER] Listening for connections on port " + PORT + "...");

            while (true) { //while we are getting users
                Socket clientSocket = serverSocket.accept(); //accepting them
                System.out.println("\n[SERVER] New connection attempt from: " + clientSocket.getRemoteSocketAddress());
                
                if (players.size() >= MAX_PLAYERS || opponent.equals("PC")) { //if we are full or we have pc mode REJECT THE CLIENT AND CLOSE HIS SOCKET
                    System.out.println("[SERVER] Connection rejected (Game is full or PC mode is active).");
                    PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true);
                    out.println("[SERVER] REJECTED: The game is full or Host is playing vs PC.");
                    clientSocket.close();
                    continue;
                }

                //creating the client and adding him into a thread
                ClientHandler player = new ClientHandler(clientSocket, this);
                players.add(player);
                new Thread(player).start();
                
                System.out.println("[SERVER] Client accepted. Current players: " + players.size());
            }
        } catch (IOException e) {
            System.err.println("[SERVER] Fatal Error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public synchronized void assignRole(ClientHandler player) { //seeing if he is the first or the second client
        int index = players.indexOf(player);

        if (index == 0) {
            player.setPlayerId(1);
            System.out.println("[SERVER] Assigned ROLE HOST to Player 1 (" + player.getPlayerName() + ")");
            player.sendMessage("[SERVER] HOST: Enter board dimensions");
        } else {
            player.setPlayerId(2);
            System.out.println("[SERVER] Assigned ROLE GUEST to Player 2 (" + player.getPlayerName() + ")");
            player.sendMessage("[SERVER] GUEST: Waiting for Player 1");
            players.get(0).sendMessage("[SERVER] INFO: Player 2 joined! You can submit settings.");
            
            if (dimensionsSet) {
                broadcast("[SERVER] PHASE: PLACEMENT " + rows + " " + cols);
            }
        }
    }

    public synchronized void setGameDimensions(int r, int c, String opp, String movesStr) { //setting the game setting
        this.rows = r;
        this.cols = c;
        this.opponent = opp;
        this.maxMoves = movesStr.equals("Until_End") ? -1 : Integer.parseInt(movesStr);
        this.dimensionsSet = true;
        
        System.out.println("[SERVER] Settings applied -> Grid: " + r + "x" + c + " | Opponent: " + opp + " | Max Moves: " + ((maxMoves == -1) ? "Until_end" : maxMoves));
        
        String placementMsg = "[SERVER] PHASE: PLACEMENT " + r + " " + c;
        
        if (opp.equals("PC")) { // if the enemy is the PC
            if (players.size() > 1) { //and if the client is connected kick him lol :3
                ClientHandler p2 = players.get(1); 
                p2.sendMessage("[SERVER] ERROR: Host chose to play vs PC. You are disconnected.");
                try { p2.getSocket().close(); } catch(Exception e){}
            }
            players.get(0).sendMessage(placementMsg);
        } else { // human vs human mode
            if (players.size() == 2) {
                broadcast(placementMsg);
            } else {
                players.get(0).sendMessage("[SERVER] INFO: Settings saved. Waiting for Player 2...");
            }
        }
    }

    // Placement of the ship on the server table (array)
    public synchronized boolean placePlayerShip(int playerId, String shipType, char letter, int points, List<String> coords) {
        playerBoards.putIfAbsent(playerId, new ServerBoard(rows, cols));
        ServerShip ship = new ServerShip(shipType, letter, points);
        return playerBoards.get(playerId).placeShip(ship, coords);
    }
    
    public synchronized void playerIsReady(int playerId) { //we use this when the player has placed his ships
        readyPlayers++; //increment the ready players
        playerScores.put(playerId, 0); // initial score is 0
        System.out.println("[SERVER] Player " + playerId + " has locked in their ships.");
        
        int expectedPlayers = opponent.equals("PC") ? 1 : players.size();
        
        if (readyPlayers >= expectedPlayers) { //starting the game
            isBattlePhase = true;
            System.out.println("[SERVER] All required players are ready. Transitioning to BATTLE_START.");

            if (opponent.equals("PC")) {
                placePCShips();
            }
            
            // Choosing a player to start at random
            currentTurnId = Math.random() < 0.5 ? 1 : 2;
            
            String p1Name = players.get(0).getPlayerName();
            String p2Name = (players.size() > 1) ? players.get(1).getPlayerName() : "PC";
            
            broadcast("[SERVER] PHASE: BATTLE_START " + p1Name + " " + p2Name);
            broadcast("[SERVER] TURN " + currentTurnId);

            //if we have a bot for an opponent and he is his turn he plays
            if (opponent.equals("PC") && currentTurnId == 2) {
                triggerPCTurn();
            }
            
        } else { //waiting for the opponent to finish
            broadcast("[SERVER] INFO: Player " + playerId + " has placed their ships. Waiting for opponent...");
        }
    }

    private void placePCShips() { // Senting the ships that the bot need to place
        ServerBoard pcBoard = new ServerBoard(rows, cols);
        playerBoards.put(2, pcBoard);
        
        // 2 carrier, 3 Destroyer, 2 Submarine
        for (int i = 0; i < 2; i++) placeRandomPCShip(pcBoard, "Carrier", 'A', 5, 5);
        for (int i = 0; i < 3; i++) placeRandomPCShip(pcBoard, "Destroyer", 'D', 2, 3);
        for (int i = 0; i < 2; i++) placeRandomPCShip(pcBoard, "Submarine", 'S', 3, 1);
        
        playerScores.put(2, 0); 
        SelectedCoords.clear();
    }

    private void placeRandomPCShip(ServerBoard board, String type, char letter, int points, int size) { //placing the ships randomly
        Random rand = new Random();
        boolean placed = false;
        while (!placed) { //same logic as the random placement
            int startR = rand.nextInt(rows);
            int startC = rand.nextInt(cols);
            boolean isHoriz = rand.nextBoolean();
            
            List<String> coords = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                int r = isHoriz ? startR : startR + i;
                int c = isHoriz ? startC + i : startC;
                coords.add("" + (char)('A' + r) + (c + 1));
            }
            ServerShip ship = new ServerShip(type, letter, points);
            placed = board.placeShip(ship, coords);
        }
    }

    private void triggerPCTurn() {
        // we give a delay to PC turn so it is more realistic
        new Thread(() -> {
            try { Thread.sleep(1000); } catch (InterruptedException e) {}
            synchronized (this) {
                if (currentTurnId == 2 && opponent.equals("PC")) {
                    Random rand = new Random();
                    String coord = "";
                   do { // this loop is for the PC to not choose randomly again the same position so he more fast
                        int r = rand.nextInt(rows);
                        int c = rand.nextInt(cols);
                        coord = "" + (char)('A' + r) + (c + 1);
                    } while (SelectedCoords.contains(coord));

                    SelectedCoords.add(coord);
                    processShot(2, coord);
                }
            }
        }).start();
    }


    // Shooting logic (FIRE)
    public synchronized void processShot(int shooterId, String coord) {
        if (shooterId != currentTurnId) // IT'S NOT YOUR TURN!!!!!!!!! >:(
            return; 

        int enemyId = (shooterId == 1) ? 2 : 1;
        ServerBoard enemyBoard = playerBoards.get(enemyId);
        
        if (enemyBoard == null) 
            return;
        
        ServerBoard.ShotResult result = enemyBoard.receiveShot(coord); // receive the result of the shot
        
        if (result == ServerBoard.ShotResult.INVALID) { // if the shot is invalid
            if (shooterId == 2 && opponent.equals("PC")) { // and he is a bot
                triggerPCTurn();
            } else {
                ClientHandler shooterClient = getPlayerById(shooterId);
                if (shooterClient != null) shooterClient.sendMessage("[SERVER] ERROR: Invalid shot. Try again.");
            }
            return;
        }

        // we send the result
        int earnedPoints = 0;
        char sunkLetter = ' ';
        String sunkCoordsStr = "";
        if (result == ServerBoard.ShotResult.SUNK) {
            ServerShip sunkShip = enemyBoard.getShipAt(coord); 
            earnedPoints = sunkShip.getPoints();
            sunkLetter = sunkShip.getLetter(); //get the letters (eg. 'A', 'D', 'S')
            sunkCoordsStr = String.join(",", sunkShip.getOccupiedCoords()); //get the coords
            playerScores.put(shooterId, playerScores.get(shooterId) + earnedPoints);
        }

        ClientHandler shooterClient = getPlayerById(shooterId);
        if (shooterClient != null) {
            if (result == ServerBoard.ShotResult.SUNK) {
                shooterClient.sendMessage("[SERVER] SHOT_RESULT " + coord + " " + result + " " + earnedPoints + " " + sunkLetter + " " + sunkCoordsStr);
            } else {
                shooterClient.sendMessage("[SERVER] SHOT_RESULT " + coord + " " + result + " " + earnedPoints);
            }
        }
        
        ClientHandler enemyClient = getPlayerById(enemyId);
        if (enemyClient != null) {
            if (result == ServerBoard.ShotResult.SUNK) {
                enemyClient.sendMessage("[SERVER] OPPONENT_SHOT " + coord + " " + result + " " + sunkLetter + " " + sunkCoordsStr);
            } else {
                enemyClient.sendMessage("[SERVER] OPPONENT_SHOT " + coord + " " + result);
            }
        } else if (shooterId == 2 && opponent.equals("PC")) {
            ClientHandler p1 = getPlayerById(1);
            if (p1 != null) {
                if (result == ServerBoard.ShotResult.SUNK) {
                    p1.sendMessage("[SERVER] OPPONENT_SHOT " + coord + " " + result + " " + sunkLetter + " " + sunkCoordsStr);
                } else {
                    p1.sendMessage("[SERVER] OPPONENT_SHOT " + coord + " " + result);
                }
            }
        }

        // Process threats (if there are any...)
        List<String> moves = enemyBoard.processThreats(coord);
        for (String moveMsg : moves) {
            // We notify the owner of the ship, that his ship has moved
            if (enemyClient != null) {
                enemyClient.sendMessage("[SERVER] " + moveMsg);
            } else if (enemyId == 1) {  //if we play with a pc we just notify the human
                ClientHandler p1 = getPlayerById(1);
                if (p1 != null) p1.sendMessage("[SERVER] " + moveMsg);
            }
        }

        // End game check
        halfMovesPlayed++;
        if (enemyBoard.areAllShipsSunk()) {
            String p1Name = players.get(0).getPlayerName().replace(" ", "_");
            String p2Name = (players.size() > 1) ? players.get(1).getPlayerName().replace(" ", "_") : "PC";
            
            int p1Score = playerScores.getOrDefault(1, 0);
            int p2Score = playerScores.getOrDefault(2, 0);

            //senting to the clients their boats with REVEAL_BOARD <player_id> <Coords>
            if (playerBoards.containsKey(1)) broadcast("[SERVER] REVEAL_BOARD 1 " + playerBoards.get(1).getBoardStateString());
            if (playerBoards.containsKey(2)) broadcast("[SERVER] REVEAL_BOARD 2 " + playerBoards.get(2).getBoardStateString());

            broadcast("[SERVER] GAME_OVER " + shooterId + " WON_BY_SINKING_ALL " + p1Name + ":" + p1Score + " " + p2Name + ":" + p2Score);
            isBattlePhase = false;
            return;
        }

        if (maxMoves > 0 && (halfMovesPlayed / 2) >= maxMoves) {
            // maxMoves have been depleted, compare player scores
            int p1Score = playerScores.getOrDefault(1, 0);
            int p2Score = playerScores.getOrDefault(2, 0);
            int winner = (p1Score > p2Score) ? 1 : (p2Score > p1Score ? 2 : 0); // 0 means it is a TIE
            
            String p1Name = players.get(0).getPlayerName().replace(" ", "_");
            String p2Name = (players.size() > 1) ? players.get(1).getPlayerName().replace(" ", "_") : "PC";

            if (playerBoards.containsKey(1)) broadcast("[SERVER] REVEAL_BOARD 1 " + playerBoards.get(1).getBoardStateString());
            if (playerBoards.containsKey(2)) broadcast("[SERVER] REVEAL_BOARD 2 " + playerBoards.get(2).getBoardStateString());

            broadcast("[SERVER] GAME_OVER " + winner + " WON_BY_MAX_MOVES " + p1Name + ":" + p1Score + " " + p2Name + ":" + p2Score);
            isBattlePhase = false;
            return;
        }

        // Change turn
        if (result == ServerBoard.ShotResult.MISS) {
            currentTurnId = enemyId;
        }

        broadcast("[SERVER] TURN " + currentTurnId);

        //if its the bots turn we let him play
        if (opponent.equals("PC") && currentTurnId == 2) {
            triggerPCTurn();
        }
    }

    // get player by the id (it is in the name duh)
    private ClientHandler getPlayerById(int id) {
        for (ClientHandler p : players) if (p.getPlayerId() == id) return p;
        return null;
    }

    // removes the client (e.g. disconnection, closes the window)
    public synchronized void removePlayer(ClientHandler player) { 
        boolean wasHost = (player.getPlayerId() == 1); 
        players.remove(player);
        readyPlayers = 0; 
        
        System.out.println("\n[SERVER] Player " + player.getPlayerId() + " (" + player.getPlayerName() + ") disconnected!");

        if (isBattlePhase && !players.isEmpty()) { //if a player leaves in the middle of a game the opponent wins
            ClientHandler remaining = players.get(0);
            int winnerId = remaining.getPlayerId(); //assign his id to the winnerId so we know his is the winner
            
            String p1Name = "Player_1";
            String p2Name = opponent.equals("PC") ? "PC" : "Player_2";
            
            // finding the names for the leader board Leaderboard
            if (wasHost) { // player 1 left
                p1Name = player.getPlayerName().replace(" ", "_");
                p2Name = remaining.getPlayerName().replace(" ", "_");
            } else { // player 2 left
                p1Name = remaining.getPlayerName().replace(" ", "_");
                if (!opponent.equals("PC")) {
                    p2Name = player.getPlayerName().replace(" ", "_");
                }
            }
            
            int p1Score = playerScores.getOrDefault(1, 0);
            int p2Score = playerScores.getOrDefault(2, 0);
            
            //showing the ships if someone disconnects
            if (playerBoards.containsKey(1)) remaining.sendMessage("[SERVER] REVEAL_BOARD 1 " + playerBoards.get(1).getBoardStateString());
            if (playerBoards.containsKey(2)) remaining.sendMessage("[SERVER] REVEAL_BOARD 2 " + playerBoards.get(2).getBoardStateString());
            
            // ending the game
            remaining.sendMessage("[SERVER] GAME_OVER " + winnerId + " DISCONNECT " + p1Name + ":" + p1Score + " " + p2Name + ":" + p2Score);
            isBattlePhase = false; 

            return;
        }
        
        if (players.isEmpty()) { // if there are no players left in the lobby, reset EVERYTHING
            System.out.println("[SERVER] Lobby is empty. Resetting Server state entirely.");
            dimensionsSet = false;
            opponent = "Human";
            playerBoards.clear();
            playerScores.clear();
            SelectedCoords.clear();
            halfMovesPlayed = 0;
            isBattlePhase = false;
        } 
        else { // if there is 1 player left in the lobby
            ClientHandler remaining = players.get(0);
            if (wasHost) { // if the host disconnected, reset game options and promote the remaining player to host
                dimensionsSet = false;
                opponent = "Human"; 
                assignRole(remaining); 
                remaining.sendMessage("[SERVER] INFO: The Host left. You are now the Host!");
            } else { // wait for another client
                remaining.sendMessage("[SERVER] INFO: Player 2 disconnected. Waiting for new opponent.");
            }
        }
    }

    // broadcast the server message to the clients (IT'S IN THE NAME AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA!!!!! >:( )
    public synchronized void broadcast(String message) { 
        for (ClientHandler p : players) {
            p.sendMessage(message);
        }
    }
}