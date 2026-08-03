package gr.uop;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * The ClientHandler class is responsible for managing the continuous two-way 
 * communication between the Server and a single connected Client (Player).
 * * Why it implements Runnable:
 * By implementing the Runnable interface, this class can be executed inside its 
 * own separate Thread. This allows the Server to handle multiple clients 
 * simultaneously (concurrently). If we didn't use threads, the server would 
 * "freeze" waiting for Player 1 to type something, and Player 2 would never 
 * be able to connect!
 *
 * @param socket The network Socket created by the Server specifically for this client.
 * @param server A reference to the main Server object, allowing the handler to 
 * call global methods like assigning roles or broadcasting messages.
 */

class ClientHandler implements Runnable {
    private Socket socket; //what socket is the client
    private int playerId; //his id (host,guest)
    private Server server; //what socket is the server
    private Scanner in; //client input
    private PrintWriter out; //client output
    private String playerName = "Unknown"; //his username

    public ClientHandler(Socket socket, Server server) { //constructor
        this.socket = socket;
        this.server = server;
        try {
            in = new Scanner(socket.getInputStream());
            out = new PrintWriter(socket.getOutputStream(), true); 
        } catch (IOException e) {
            System.err.println("[SERVER] Error setting up streams for client.");
        }
    }

    //getters and setters
    public int getPlayerId() { 
        return playerId; 
    }

    public void setPlayerId(int id) { 
        this.playerId = id; 
    }

    public Socket getSocket() { 
        return socket; 
    }

    public String getPlayerName() { 
        return playerName; 
    }

    @Override
    public void run() { //this is the main of the exact client and we handle the authentication, the event loop, command routing and the safe disconnection of the client
        try {
            out.println("[SERVER] REQUEST: Enter your name:");
            if (in.hasNextLine()) {
                this.playerName = in.nextLine().trim();
                System.out.println("[SERVER] Received Name: " + this.playerName);
                server.assignRole(this); 
            }

            while (in.hasNextLine()) { //while the server has something to sent as
                String command = in.nextLine().trim(); // we get the command
                String[] parts = command.split(" ");

                if (command.startsWith("UPDATE_SETTINGS") && this.playerId == 1) {
                    server.broadcast("[SERVER] " + command);
                }
                else if (parts.length == 4 && this.playerId == 1 && !command.startsWith("SETUP") && !command.startsWith("PLACE_SHIP")) { //handling the setup 
                    System.out.println("[SERVER] Received SETUP data from Host: " + command);

                    //checking if the settings are valid
                    try {
                        int r = Integer.parseInt(parts[0]);
                        int c = Integer.parseInt(parts[1]);
                        String opp = parts[2];
                        String moves = parts[3];
                        
                        if (r >= 10 && r <= 15 && c >= 10 && c <= 15) {
                            server.setGameDimensions(r, c, opp, moves);
                        } else { // invalid dimensions so send the correct input that we need
                            out.println("[SERVER] ERROR: Dimensions must be between 10 and 15.");
                        }
                    } catch (NumberFormatException e) {  //got an error sending it to the client
                        out.println("[SERVER] ERROR: Invalid numbers format.");
                    }
                } 
                else if (command.startsWith("PLACE_SHIP")) { // PLACE SHIP  (e.g. PLACE_SHIP Carrier A 5 A1 A2 A3)
                    String type = parts[1];
                    char letter = parts[2].charAt(0);
                    int points = Integer.parseInt(parts[3]);
                    List<String> coords = new ArrayList<>();

                    for (int i = 4; i < parts.length; i++) 
                        coords.add(parts[i]);
                    
                    server.placePlayerShip(this.playerId, type, letter, points, coords);
                }
                else if (command.equals("SHIPS_READY")) { //we give our ships so we make the user ready to play
                    server.playerIsReady(this.playerId);
                }
                else if (command.startsWith("FIRE")) { // fire the shot
                    server.processShot(this.playerId, parts[1]);
                }
                else {
                    System.out.println("[SERVER] Received from [" + playerName + "]: " + command);
                }
            }
        } 
        catch (Exception e) {
            System.err.println("[SERVER] Exception in ClientHandler for " + playerName + ": " + e.getMessage());
        } 
        finally {  
            server.removePlayer(this);
            try { 
                if (socket != null && !socket.isClosed()) 
                    socket.close(); 
            } 
            catch (IOException e) {

            }
        }
    }

    // send message to the client (I SAID IT'S IN THE NAME!!!!!! >:( )
    public void sendMessage(String msg) { 
        if (out != null) 
            out.println(msg);
    }
}