package gr.uop;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;
import java.util.Set;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class Client extends Application {

    // Client-Server Communication Variables
    private static final String SERVER_IP = "localhost"; // localhost IP
    private static final int SERVER_PORT = 7777; // our lucky port
    private Socket socket; // our socket
    private Scanner in; // fromServer
    private PrintWriter out; // toServer
    private Stage mainStage; // our mainStage
    private int myPlayerId; // we keep the player id, so we know when it's our turn

    // Setup UI Trinkets
    private TextField nameField, rowsField, colsField, maxMovesField;
    private RadioButton humanRb, pcRb, untilEndRb, maxMovesRb;
    private Button actionButton;
    private Label statusLabel;
    private Label notificationLabel;
    private VBox settingsBox;

    // Placement UI Trinkets
    private int gridRows, gridCols;
    private Map<String, Button> placementGridButtons;
    private Set<String> isOccupied;
    
    private int carriersLeft = 2, destroyersLeft = 3, subsLeft = 2;
    private List<String> readyShipCommands = new ArrayList<>();
    private Label placementStatusLabel;
    private ComboBox<String> shipTypeBox;
    private TextField coordField;
    private RadioButton horizRb, vertRb;
    private Button placeBtn, randomBtn;

    // Battle UI Trinkets
    private Map<String, Button> myGridButtons;
    private Map<String, Button> enemyGridButtons;
    
    private Label turnLabel;
    private GridPane enemyGridPane;
    private Label myScoreLabel;
    private int myScore = 0;

    // Data model for the Leaderboard TableView
    public static class PlayerStat {
        private final String name;
        private final int score;
        public PlayerStat(String name, int score) { 
            this.name = name; 
            this.score = score; 
        }
        public String getName() { return name; }
        public int getScore() { return score; }
    }

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.mainStage = stage;
        buildSetupScene();
    }

    // Setup Window
    private void buildSetupScene() {
        // Name Input
        HBox nameBox = new HBox(10);
        nameBox.setAlignment(Pos.CENTER);
        nameField = new TextField(); nameField.setPromptText("Enter your name");
        nameBox.getChildren().addAll(new Label("Name:"), nameField);

        // Game Settings Box that is disabled if the player is not the game host
        settingsBox = new VBox(15);
        settingsBox.setAlignment(Pos.CENTER);
        settingsBox.setDisable(true); 
        settingsBox.setStyle("-fx-padding: 10; -fx-border-color: lightgray; -fx-border-width: 1;");

        // Game Table Dimensions Input
        HBox dimensionsBox = new HBox(10);
        dimensionsBox.setAlignment(Pos.CENTER);
        rowsField = new TextField("10"); rowsField.setPrefWidth(50);
        colsField = new TextField("10"); colsField.setPrefWidth(50);
        dimensionsBox.getChildren().addAll(new Label("Rows (10-15):"), rowsField, new Label("Cols (10-15):"), colsField);

        // Opponent Radio Buttons Input (Human or PC)
        HBox opponentBox = new HBox(10);
        opponentBox.setAlignment(Pos.CENTER);
        ToggleGroup opponentGroup = new ToggleGroup();
        humanRb = new RadioButton("Human Player"); humanRb.setToggleGroup(opponentGroup); 
        humanRb.setSelected(true);
        pcRb = new RadioButton("PC (Computer)"); pcRb.setToggleGroup(opponentGroup);
        opponentBox.getChildren().addAll(new Label("Opponent:"), humanRb, pcRb);

        // End Condition Radio Buttons Input (Until End or Max Moves)
        HBox endConditionBox = new HBox(10);
        endConditionBox.setAlignment(Pos.CENTER);
        ToggleGroup endGroup = new ToggleGroup();
        untilEndRb = new RadioButton("Until End"); untilEndRb.setToggleGroup(endGroup); 
        untilEndRb.setSelected(true);
        maxMovesRb = new RadioButton("Max Moves"); maxMovesRb.setToggleGroup(endGroup);
        
        // If Max Moves is selected a text field for the max moves is enabled
        maxMovesField = new TextField(); maxMovesField.setPrefWidth(50); maxMovesField.setDisable(true); 
        maxMovesRb.selectedProperty().addListener((obs, wasSelected, isNowSelected) -> maxMovesField.setDisable(!isNowSelected));
        endConditionBox.getChildren().addAll(new Label("End Game:"), untilEndRb, maxMovesRb, maxMovesField);

        settingsBox.getChildren().addAll(new Label("Game Settings"), dimensionsBox, opponentBox, endConditionBox);

        actionButton = new Button("Connect to Server");
        actionButton.setOnAction(e -> handleActionButton());

        statusLabel = new Label("Status: Not connected");
        statusLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold;");

        VBox root = new VBox(20, nameBox, settingsBox, actionButton, statusLabel);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(20));

        Scene scene = new Scene(root, 480, 350);
        mainStage.setMinWidth(480);
        mainStage.setMinHeight(350);
        mainStage.setTitle("Battleship - Setup");
        mainStage.setScene(scene);
        mainStage.setOnCloseRequest(e -> disconnect());

        //listeners for the other player to see the setting that the host does
        rowsField.textProperty().addListener((obs, oldVal, newVal) -> sendSetupUpdate());
        colsField.textProperty().addListener((obs, oldVal, newVal) -> sendSetupUpdate());
        maxMovesField.textProperty().addListener((obs, oldVal, newVal) -> sendSetupUpdate());
        opponentGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> sendSetupUpdate());
        endGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> sendSetupUpdate());
        mainStage.show();
    }

    private void sendSetupUpdate() {
        // Only the Host sends updates. Guest just listens.
        if (myPlayerId == 1 && out != null) {
            String r = rowsField.getText().trim();
            String c = colsField.getText().trim();
            String opp = humanRb.isSelected() ? "Human" : "PC";
            String endCond = untilEndRb.isSelected() ? "Until_End" : maxMovesField.getText().trim();

            try {
                if (!r.isEmpty()) Integer.parseInt(r);
                if (!c.isEmpty()) Integer.parseInt(c);
                if (!endCond.equals("Until_End") && !endCond.isEmpty()) Integer.parseInt(endCond);
            } catch (NumberFormatException ex) {
                return;
            }
            
            // Prevent sending empty text crashes
            if (r.isEmpty()) r = "10";
            if (c.isEmpty()) c = "10";
            
            out.println("UPDATE_SETTINGS " + r + " " + c + " " + opp + " " + endCond);
        }
    }

    // Action Button Handler
    private void handleActionButton() {
        if (socket == null || socket.isClosed()) { // is there a socket available on the server?
            if (nameField.getText().trim().isEmpty()) { // has the client(user) entered a username?
                statusLabel.setText("ERROR: Please enter a name first!");
                statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                return;
            }
            connectToServer();
        } else { // if all is good, send the settings to the server
            String r = rowsField.getText().trim();
            String c = colsField.getText().trim();
            String endCond = untilEndRb.isSelected() ? "Until_End" : maxMovesField.getText().trim();
            
            //check if the dimensions are empty
            if (r.isEmpty() || c.isEmpty()) {
                statusLabel.setText("ERROR: Dimensions cannot be empty!");
                statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                return;
            }

            //check the dimensions if they are correct
            try {
                int rVal = Integer.parseInt(r);
                int cVal = Integer.parseInt(c);
                if (rVal < 10 || rVal > 15 || cVal < 10 || cVal > 15) {
                    statusLabel.setText("ERROR: Dimensions must be between 10 and 15!");
                    statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                    return;
                }
            } catch (NumberFormatException e) {
                statusLabel.setText("ERROR: Dimensions must be valid numbers!");
                statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                return;
            }
            
            //to check if the max moves are correct
            if (maxMovesRb.isSelected()) {
                if (endCond.isEmpty()) {
                    statusLabel.setText("ERROR: Please enter Max Moves!");
                    statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                    return;
                }
                try {
                    int movesVal = Integer.parseInt(endCond);
                    if (movesVal <= 0) {
                        statusLabel.setText("ERROR: Max Moves must be greater than 0!");
                        statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                        return;
                    }
                } catch (NumberFormatException e) {
                    statusLabel.setText("ERROR: Max Moves must be a valid number!");
                    statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                    return;
                }
            }
            
            out.println(r + " " + c + " " + (humanRb.isSelected() ? "Human" : "PC") + " " + endCond);
            actionButton.setDisable(true); 
            statusLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold;");
        }
    }

    // Connection to the server
    private void connectToServer() {
        actionButton.setDisable(true);
        statusLabel.setText("Status: Connecting...");

        // Threads!!! <3<3<3
        Thread t = new Thread(() -> {
            try {
                socket = new Socket(SERVER_IP, SERVER_PORT);
                in = new Scanner(socket.getInputStream());
                out = new PrintWriter(socket.getOutputStream(), true);

                while (in.hasNextLine()) {
                    String msg = in.nextLine();
                    processServerMessage(msg);
                }
            } catch (IOException e) {
                Platform.runLater(() -> { statusLabel.setText("Status: Connection Lost"); actionButton.setDisable(false); });
            } finally { disconnect(); }
        });
        t.setDaemon(true);
        t.start();
    }

    // Processing server messages
    private void processServerMessage(String message) {
        Platform.runLater(() -> { //run after the UI is Generated
            if (message.contains("REQUEST: Enter your name")) { //if the server is requesting the username
                out.println(nameField.getText().trim()); // get the value (getText()) of the textField
            } 
            else if (message.contains("HOST: Enter board dimensions")) { // if the server is requesting the board dimensions
                myPlayerId = 1;
                statusLabel.setText("Status: You are Player 1 (Host). Choose settings.");
                statusLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold;");
                settingsBox.setDisable(false); nameField.setDisable(true); 
                actionButton.setText("Submit Settings"); actionButton.setVisible(true); actionButton.setDisable(false);
            } 
            else if (message.contains("GUEST: Waiting for Player 1")) { // else he is the second one and we disable the setting for him
                myPlayerId = 2;
                statusLabel.setText("Status: You are Player 2. Waiting for Host to setup...");
                statusLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold;");
                nameField.setDisable(true); 
                actionButton.setVisible(false); 
                settingsBox.setDisable(false); 
                rowsField.setDisable(true);
                colsField.setDisable(true);
                humanRb.setDisable(true);
                pcRb.setDisable(true);
                untilEndRb.setDisable(true);
                maxMovesRb.setDisable(true);
                maxMovesField.setDisable(true);
            } 
            else if (message.startsWith("[SERVER] UPDATE_SETTINGS")) {
                if (myPlayerId == 2) { // Only Guest processes this to update UI visually
                    String[] parts = message.split(" ");
                    if (parts.length >= 6) {
                        rowsField.setText(parts[2]);
                        colsField.setText(parts[3]);
                        
                        if (parts[4].equals("Human")) humanRb.setSelected(true);
                        else pcRb.setSelected(true);
                        
                        if (parts[5].equals("Until_End")) {
                            untilEndRb.setSelected(true);
                            maxMovesField.clear();
                        } else {
                            maxMovesRb.setSelected(true);
                            if (!parts[5].equals("EMPTY")) {
                                maxMovesField.setText(parts[5]);
                            } else {
                                maxMovesField.clear();
                            }
                        }
                    }
                }
            }
            else if (message.startsWith("[SERVER] ERROR:") || message.startsWith("[SERVER] REJECTED:")) { 
                if(statusLabel != null) { 
                    statusLabel.setText(message.replace("[SERVER]", "").trim());
                    statusLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                }
                if(actionButton != null) actionButton.setDisable(false);
            }
            else if (message.startsWith("[SERVER] PHASE: PLACEMENT")) { // we continue with the ship placement on the boards
                String[] parts = message.split(" ");
                this.gridRows = Integer.parseInt(parts[3]);
                this.gridCols = Integer.parseInt(parts[4]);
                carriersLeft = 2; destroyersLeft = 3; subsLeft = 2;
                readyShipCommands.clear();
                myScore = 0;
                buildPlacementScene(); // the Host and Guest are running this at the same time!
            }
            else if (message.startsWith("[SERVER] INFO:")) { //just an info from the server(eg. waiting for opponent)

                String infoMsg = message.replace("[SERVER] INFO:", "").trim(); // getting the info and placing it in a label
                
                if (turnLabel != null) {
                    turnLabel.setText(infoMsg);
                } else if (placementStatusLabel != null && placementStatusLabel.getScene() != null) {
                    placementStatusLabel.setText(infoMsg);
                } else if (statusLabel != null) {
                    statusLabel.setText(infoMsg);
                    statusLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold;");
                }
            }
            else if (message.startsWith("[SERVER] PHASE: BATTLE_START")) { //changing to battle phase
                String[] parts = message.split(" ");
                String p1Name = parts[3];
                String p2Name = parts[4];
                buildBattleScene(p1Name, p2Name); 
            }
            else if (message.startsWith("[SERVER] TURN")) { // it is a players turn
                int playingId = Integer.parseInt(message.split(" ")[2]);
                if (playingId == myPlayerId) {
                    turnLabel.setText("IT IS YOUR TURN! Select a target.");
                    turnLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 16px;");
                    enemyGridPane.setDisable(false); // we enable the enemy's gridpane
                } else {
                    turnLabel.setText("Waiting for opponent to play...");
                    turnLabel.setStyle("-fx-text-fill: orange; -fx-font-weight: bold; -fx-font-size: 16px;");
                    enemyGridPane.setDisable(true); // we disable the enemy's gridpane
                }
            }
            else if (message.startsWith("[SERVER] SHOT_RESULT")) { //my shot
                String[] parts = message.split(" ");
                String coord = parts[2];
                String result = parts[3];
                
                Button btn = enemyGridButtons.get(coord);
                
                if (result.equals("MISS")) {
                    if (btn != null) btn.setVisible(false); // if the shot misses, we make it non-visible
                    if (notificationLabel != null) {
                        notificationLabel.setText("You missed! Opponent's turn.");
                        notificationLabel.setStyle("-fx-text-fill: gray; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                    if (btn != null) btn.setDisable(true);
                } else if (result.equals("HIT")) { 
                    if (btn != null) {
                        btn.setStyle("-fx-background-color: red; -fx-text-fill: white; -fx-font-weight: bold;");
                        btn.setText("X"); //just a hit we give it a X
                        btn.setDisable(true); //cannot shot at the same spot
                    }
                    if (notificationLabel != null) {
                        notificationLabel.setText("NICE! YOU HIT A SHIP! Shoot again!");
                        notificationLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                } else if (result.equals("SUNK")) { 
                    myScore += Integer.parseInt(parts[4]);
                    myScoreLabel.setText("Score: " + myScore);
                    
                    //changing the letter from X to the Ships Letter
                   if (parts.length >= 7) {
                        String sunkLetter = parts[5];
                        String[] sunkCoords = parts[6].split(",");
                        
                        for (String sCoord : sunkCoords) {
                            Button sunkBtn = enemyGridButtons.get(sCoord);
                            if (sunkBtn != null) {
                                sunkBtn.setStyle("-fx-background-color: darkred; -fx-text-fill: white; -fx-font-weight: bold;");
                                sunkBtn.setText(sunkLetter);
                                sunkBtn.setDisable(true);
                            }
                        }
                    } else { // so we don't have our windows glitched
                        if (btn != null) {
                            btn.setStyle("-fx-background-color: red; -fx-text-fill: white; -fx-font-weight: bold;");
                            btn.setText("X");
                            btn.setDisable(true);
                        }
                    }
                    
                    if (notificationLabel != null) {
                        notificationLabel.setText("AWESOME! YOU SANK A SHIP! Shoot again!");
                        notificationLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                }
            }
            else if (message.startsWith("[SERVER] OPPONENT_SHOT")) { 
                String[] parts = message.split(" ");
                String coord = parts[2];
                String result = parts[3];
                
                Button btn = myGridButtons.get(coord);
                
                if (result.equals("MISS")) {
                    if (btn != null) btn.setVisible(false); // if the enemy misses then make it non-visible
                    if (notificationLabel != null) {
                        notificationLabel.setText("Opponent missed! Your turn.");
                        notificationLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                } else if (result.equals("HIT")) { 
                    if (btn != null) {
                        btn.setStyle("-fx-background-color: darkred; -fx-text-fill: white;");
                        btn.setText("X"); //just a hit we give it an X
                    }
                    if (notificationLabel != null) {
                        notificationLabel.setText("WARNING! Opponent hit your ship! They shoot again!");
                        notificationLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                } else if (result.equals("SUNK")) { 
                    
                   if (parts.length >= 6) {
                        String sunkLetter = parts[4];
                        String[] sunkCoords = parts[5].split(",");
                        
                        for (String sCoord : sunkCoords) {
                            Button sunkBtn = myGridButtons.get(sCoord);
                            if (sunkBtn != null) {
                                sunkBtn.setStyle("-fx-background-color: black; -fx-text-fill: red; -fx-font-weight: bold;");
                                sunkBtn.setText(sunkLetter);
                            }
                        }
                    } else {
                        if (btn != null) {
                            btn.setStyle("-fx-background-color: darkred; -fx-text-fill: white;");
                            btn.setText("X");
                        }
                    }
                    
                    if (notificationLabel != null) {
                        notificationLabel.setText("WARNING! Opponent SANK your ship! They shoot again!");
                        notificationLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold; -fx-font-size: 14px;");
                    }
                }
            }
            else if (message.startsWith("[SERVER] SHIP_MOVED")) { // if the ship has moved, e.g. SHIP_MOVED TYPE:Destroyer A1,A2 TO D4,D5
                String[] parts = message.split(" ");
                String[] type = parts[2].split(":"); // get the ship type
                String[] oldCoords = parts[3].split(",");
                String[] newCoords = parts[5].split(",");
                
                // we delete the old coordinates
                for (String oldC : oldCoords) {
                    Button oldBtn = myGridButtons.get(oldC);
                    if (oldBtn != null) {
                        oldBtn.setStyle("-fx-background-color: lightblue; -fx-border-color: darkblue;");
                        oldBtn.setText("");
                        isOccupied.remove(oldC);
                    }
                }
                // we draw the new coordinates
                for (String newC : newCoords) {
                    Button newBtn = myGridButtons.get(newC);
                    if (newBtn != null) {
                        newBtn.setStyle("-fx-background-color: darkgray;");
                        newBtn.setText(type[1].charAt(0) + ""); // secret letter because the ship moved
                        isOccupied.add(newC);
                    }
                }
                if (turnLabel != null) {
                    turnLabel.setText("Threat detected! A ship moved automatically.");
                }
            }
            else if (message.startsWith("[SERVER] GAME_OVER")) { // if the game ends
                try {
                    String[] parts = message.split(" ");
                    int winnerId = Integer.parseInt(parts[2]);
                    String reason = parts[3];
                    
                    String p1Name = "Player 1"; int p1Score = 0;
                    String p2Name = "Player 2"; int p2Score = 0;
                    
                    if (parts.length >= 6) {
                        String[] p1Stats = parts[4].split(":");
                        String[] p2Stats = parts[5].split(":");
                        p1Name = p1Stats[0].replace("_", " ");
                        p1Score = Integer.parseInt(p1Stats[1]);
                        p2Name = p2Stats[0].replace("_", " "); 
                        p2Score = Integer.parseInt(p2Stats[1]);
                    }

                    if (enemyGridPane != null) enemyGridPane.setDisable(true);
                    String reasonText = "";
                    if (reason.equals("WON_BY_MAX_MOVES")) reasonText = "(Max Moves Reached)";
                    else if (reason.equals("WON_BY_SINKING_ALL")) reasonText = "(All ships sunk)";
                    else if (reason.equals("DISCONNECT")) reasonText = "(Opponent Disconnected)";
                    String titleText;

                    if (winnerId == myPlayerId) { // if the current client has won
                        titleText = "GAME OVER! YOU WON! " + reasonText;
                        if (turnLabel != null) {
                            turnLabel.setText(titleText);
                            turnLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 20px;");
                        }
                    } else if (winnerId == 0) { // if it is a tie
                        titleText = "GAME OVER! IT'S A TIE! " + reasonText;
                        if (turnLabel != null) {
                            turnLabel.setText(titleText);
                            turnLabel.setStyle("-fx-text-fill: blue; -fx-font-weight: bold; -fx-font-size: 20px;");
                        }
                    } else { // if the enemy client won
                        titleText = "GAME OVER! YOU LOST! " + reasonText;
                        if (turnLabel != null) {
                            turnLabel.setText(titleText);
                            turnLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold; -fx-font-size: 20px;");
                        }
                    }

                    // Show the Leaderboard Dialog
                   UIHelper.showGameOverDialog(
                        mainStage, 
                        titleText, 
                        p1Name, 
                        p1Score, 
                        p2Name, 
                        p2Score, 
                        // what does "Play Again" button do:
                        () -> {
                            disconnect();
                            buildSetupScene();
                        }, 
                        //what does "Exit" button do:
                        () -> {
                            disconnect();
                            Platform.exit();
                        }
                    );
                } catch (Exception ex) {
                    System.err.println("Error showing GAME_OVER dialog: " + ex.getMessage());
                }
            }
            else if (message.startsWith("[SERVER] REVEAL_BOARD")) {
                String[] parts = message.split(" ");
                if (parts.length >= 4) {
                    int boardOwnerId = Integer.parseInt(parts[2]);
                    String shipsData = parts[3];

                    //we print ONLY the ship of our enemy
                    if (boardOwnerId != myPlayerId && !shipsData.equals("EMPTY")) {
                        String[] shipParts = shipsData.split(",");
                        
                        for (String part : shipParts) {
                            String[] coordAndLetter = part.split(":");
                            if (coordAndLetter.length == 2) {
                                String coord = coordAndLetter[0];
                                String letter = coordAndLetter[1];
                                
                                Button btn = enemyGridButtons.get(coord);
                                
                                if (btn != null) {
                                    // if we did not hit the spot
                                    // we make it green
                                    if (!btn.getText().equals("X") && !btn.getText().equals(letter)) {
                                        btn.setStyle("-fx-background-color: lightgreen; -fx-border-color: darkgreen; -fx-font-weight: bold;");
                                        btn.setText(letter);
                                        btn.setVisible(true); // if we missed it
                                    } else {
                                        btn.setText(letter);
                                        btn.setVisible(true);
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else {
                if(statusLabel != null) statusLabel.setText("Server: " + message.replace("[SERVER]", "").trim());
            }
        });
    }
    // Ship Placement Window:
    private void buildPlacementScene() { //building the Scenes for the UI
        isOccupied = new HashSet<>(); // set so we can se what is Occupied
        placementGridButtons = new HashMap<>();  // map for the grid so we dont get a lot of memory and have O(1) time complexity

        MenuBar menu = UIHelper.createCommonMenu(mainStage, "On your left you can see your empty grid.\nOn your right you can see certain options.\n\n1) Choose the type of ship you want to place from the combination menu.\n2) Type the coordinate you want it to be placed at or click with your mouse on the grid the coordinate you want.\n3) Choose if you want it placed horizontally or vertically\n4) Click the 'Place Ship' button\n\nOtherwise you can click the 'Random Placement' button and your ships will be placed for you randomly.");

        BorderPane root = new BorderPane();
        root.setTop(menu);

        GridPane grid = new GridPane(); // grid pane to display it as an array
        grid.setAlignment(Pos.CENTER);
        grid.setHgap(2); grid.setVgap(2);
        grid.setPadding(new Insets(15));
        
        //running for all the rows and columns and putting a button on each element of the map
        for (int r = 0; r < gridRows; r++) { 
            grid.add(new Label(String.valueOf((char)('A' + r))), 0, r + 1);
            for (int c = 0; c < gridCols; c++) {
                if (r == 0) grid.add(new Label(String.valueOf(c + 1)), c + 1, 0); 
                
                Button btn = new Button();
                btn.setPrefSize(35, 35);
                btn.setStyle("-fx-background-color: lightblue; -fx-border-color: darkblue;");
                
                final String coordStr = "" + (char)('A' + r) + (c + 1);
                btn.setOnAction(e -> coordField.setText(coordStr));
                
                placementGridButtons.put(coordStr, btn); // Put into Map
                grid.add(btn, c + 1, r + 1);
            }
        }
        root.setCenter(grid);

        VBox controls = new VBox(15);
        controls.setAlignment(Pos.CENTER);
        controls.setPadding(new Insets(10));
        
        // Ship Type Options Menu
        shipTypeBox = new ComboBox<>();
        updateShipDropdown(); 

        // Coordinates Input
        coordField = new TextField();
        coordField.setPromptText("e.g., A5");

        ToggleGroup dirGroup = new ToggleGroup();
        horizRb = new RadioButton("Horizontal (Right)"); 
        horizRb.setToggleGroup(dirGroup); 
        horizRb.setSelected(true);
        vertRb = new RadioButton("Vertical (Down)"); vertRb.setToggleGroup(dirGroup);

        placeBtn = new Button("Place Ship");
        placeBtn.setOnAction(e -> handleManualPlacement()); // placing the ship in the selected position that we pressed

        randomBtn = new Button("Random Placement");
        randomBtn.setOnAction(e -> handleRandomPlacement()); //placing the ships randomly

        placementStatusLabel = new Label("Place your 7 ships.");
        placementStatusLabel.setWrapText(true);
        placementStatusLabel.setStyle("-fx-font-weight: bold;");

        controls.getChildren().addAll(
            new Label("Select Ship:"), shipTypeBox, 
            new Label("Bow Coordinate:"), coordField, 
            horizRb, vertRb, placeBtn, randomBtn, placementStatusLabel
        );
        root.setRight(controls);

        Scene scene = new Scene(root, 900, 800);
        mainStage.setMinWidth(900);
        mainStage.setMinHeight(800);
        mainStage.setTitle("Battleship - Placement Phase");
        mainStage.setScene(scene);
    }

    private void updateShipDropdown() { //updating the dropdown menu to tell how many more ships are left to place
        shipTypeBox.getItems().clear();
        if (carriersLeft > 0) 
            shipTypeBox.getItems().add("Carrier (x" + carriersLeft + ")");

        if (destroyersLeft > 0) 
            shipTypeBox.getItems().add("Destroyer (x" + destroyersLeft + ")");

        if (subsLeft > 0) 
            shipTypeBox.getItems().add("Submarine (x" + subsLeft + ")");
        
        if (shipTypeBox.getItems().isEmpty()) { //if we are out of ships, we sent them to the server
            // and we disable the buttons
            placeBtn.setDisable(true);
            randomBtn.setDisable(true);
            coordField.setDisable(true);
            placementStatusLabel.setText("All ships placed! Sending to server...");
            sendShipsToServer();
        } else {
            shipTypeBox.getSelectionModel().selectFirst();
        }
    }

    private void handleManualPlacement() { // helper method for the manual placement
        String selection = shipTypeBox.getValue();
        if (selection == null) 
            return; //if we did not select anything we don't continue
        
        String type = selection.split(" ")[0]; //getting the type from the combo box
        String coord = coordField.getText().trim().toUpperCase(); //getting the coords from the textfield and making them uppercase so we can have the exact position(eg. A5)
        boolean isHoriz = horizRb.isSelected(); //do we have it horizontal??
        
        if (coord.length() < 2) { //we did something wrong returning
            placementStatusLabel.setText("Invalid coordinate format."); 
            return; 
        }
        //getting the details of the ships (size, letters, points)
        int size = type.equals("Carrier") ? 5 : (type.equals("Destroyer") ? 3 : 1);
        char letter = type.equals("Carrier") ? 'A' : (type.equals("Destroyer") ? 'D' : 'S');
        int points = type.equals("Carrier") ? 5 : (type.equals("Destroyer") ? 2 : 3);

        //trying to place the ship
        if (tryPlaceShip(type, letter, points, size, coord, isHoriz)) {
            if (type.equals("Carrier")) 
                carriersLeft--;
            else if (type.equals("Destroyer")) 
                destroyersLeft--;
            else 
                subsLeft--;

            coordField.clear(); 
            updateShipDropdown();
        }
    }

    private void handleRandomPlacement() { // helper method for the random placement
        Random rand = new Random();
        while (carriersLeft > 0 || destroyersLeft > 0 || subsLeft > 0) {
            String type = ""; int size = 0; char letter = ' '; int points = 0;

            //to know what ship we are placing
            if (carriersLeft > 0) { 
                type = "Carrier"; 
                size = 5; 
                letter = 'A';
                points = 5; 
            }
            else if (destroyersLeft > 0) { 
                type = "Destroyer";
                size = 3;
                letter = 'D';
                points = 2; 
            }
            else if (subsLeft > 0) { 
                type = "Submarine";
                size = 1;
                letter = 'S';
                points = 3; 
            }
            
            boolean placed = false;

            while (!placed) { //we need to place the ships while we have storage
                int r = rand.nextInt(gridRows); int c = rand.nextInt(gridCols);
                boolean isHoriz = rand.nextBoolean();
                String coord = "" + (char)('A' + r) + (c + 1);
                placed = tryPlaceShip(type, letter, points, size, coord, isHoriz);
            }

            //to know what ship we placed so we can decrement the total value
            if (type.equals("Carrier")) 
                carriersLeft--;
            else if (type.equals("Destroyer")) 
                destroyersLeft--;
            else 
                subsLeft--;
        }
        updateShipDropdown(); //updating the combobox (ship options menu)
    }

    private boolean tryPlaceShip(String type, char letter, int points, int size, String startCoord, boolean isHoriz) {
        char rowChar = startCoord.charAt(0); //getting the character of the row
        int startR = rowChar - 'A'; //we have it as ascii so with the - we are going to that specific start row as an int
        int startC;
        try { 
            startC = Integer.parseInt(startCoord.substring(1)) - 1; 
        } 
        catch (Exception e) { 
            return false; 
        }

        if (startR < 0 || startR >= gridRows || startC < 0 || startC >= gridCols) { //out of bounds
            placementStatusLabel.setText("Coordinate out of bounds!");
            return false;
        } 
            
        if (isHoriz && (startC + size > gridCols)) { //it can't fit horizontal
            placementStatusLabel.setText("Ship doesn't fit horizontally!");
            return false;
        }
            
        if (!isHoriz && (startR + size > gridRows)) { //it cant fit vertical
            placementStatusLabel.setText("Ship doesn't fit vertically!");
            return false;
        } 
            

        for (int i = 0; i < size; i++) {
            //getting the rows and columns
            int r = isHoriz ? startR : startR + i;
            int c = isHoriz ? startC + i : startC;
            String checkCoord = "" + (char)('A' + r) + (c + 1);
            
            // use of the Set
            if (isOccupied.contains(checkCoord)) //if there is another ship don't put it there
                return false; 
        }

        // the cmd is PLACE_SHIP <Type> <Letter> <Points> <Coord1> <Coord2> ...
        StringBuilder cmd = new StringBuilder("PLACE_SHIP " + type + " " + letter + " " + points); 
        for (int i = 0; i < size; i++) {
            //getting the rows and columns
            int r = isHoriz ? startR : startR + i;
            int c = isHoriz ? startC + i : startC;
            String placeCoord = "" + (char)('A' + r) + (c + 1);

            isOccupied.add(placeCoord); //taking the spot into Set
            
            Button btn = placementGridButtons.get(placeCoord);
            if(btn != null){
                btn.setStyle("-fx-background-color: darkgray;"); 
                btn.setText(String.valueOf(letter)); //placing the word
            }

            cmd.append(" ").append(placeCoord); //giving the coords to the message that we need to sent
        }
        readyShipCommands.add(cmd.toString());
        placementStatusLabel.setText(type + " placed successfully!");
        return true;
    }

    private void sendShipsToServer() { //sending the ships to the server with for each('for each' is the best 'for' ever :3)
        for (String cmd : readyShipCommands) out.println(cmd); 
        out.println("SHIPS_READY"); 
    }

    // Battle Window:
    private void buildBattleScene(String p1Name, String p2Name) {

        // Menu:
        MenuBar menu = UIHelper.createCommonMenu(mainStage, "• On your left you can see your grid in which you have placed your ships.\n• On your right you can see your enemy's grid, when it's your turn to play just click with your mouse at a certain coordinate (e.g. G4) and the game will let you know if you hit an enemy ship or you missed.\n• If a Destroyer or a Submarine is threatened they might move to a different position.\n• This goes on until either player sinks all the enemy's ships or (if enabled) your max moves run out.");

        BorderPane root = new BorderPane();
        root.setTop(menu);

        // Game Status Label (turns):
        VBox topBox = new VBox(10);
        topBox.setAlignment(Pos.CENTER);
        topBox.setPadding(new Insets(20,40,40,40));
        turnLabel = new Label("Initializing Battle...");
        turnLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 16px;");
        
        myScoreLabel = new Label("Score: 0");
        myScoreLabel.setStyle("-fx-font-size: 14px;");
        
        notificationLabel = new Label(""); 
        notificationLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-font-size: 14px;");
        
        topBox.getChildren().addAll(turnLabel, myScoreLabel, notificationLabel);
        

        HBox gridsBox = new HBox(50); // 50px spacing between gridpanes
        gridsBox.setAlignment(Pos.CENTER);

        // Initialize Maps
        myGridButtons = new HashMap<>();
        enemyGridButtons = new HashMap<>();

        // Current Client's ships (gridpane)
        VBox myBox = new VBox(10);
        myBox.setAlignment(Pos.CENTER);
        myBox.getChildren().add(new Label("My Grid (" + (myPlayerId == 1 ? p1Name : p2Name) + ")"));
        GridPane myGrid = new GridPane();
        myGrid.setHgap(2); myGrid.setVgap(2);
        
        for (int r = 0; r < gridRows; r++) {
            myGrid.add(new Label(String.valueOf((char)('A' + r))), 0, r + 1);
            for (int c = 0; c < gridCols; c++) {
                if (r == 0) 
                    myGrid.add(new Label(String.valueOf(c + 1)), c + 1, 0); 

                Button btn = new Button();
                btn.setPrefSize(35, 35);
                btn.setDisable(true); // disable the our buttons because we cannot shoot ourselves :(
                
                final String coordStr = "" + (char)('A' + r) + (c + 1);
                
                // we bring the ships for the previous window (ship placements)
                if (isOccupied.contains(coordStr)) {
                    btn.setStyle("-fx-background-color: darkgray;");
                    Button placementBtn = placementGridButtons.get(coordStr);
                    if(placementBtn != null) {
                        btn.setText(placementBtn.getText()); // copy the ship letter
                    }
                } else {
                    btn.setStyle("-fx-background-color: lightblue; -fx-border-color: darkblue;");
                }
                myGridButtons.put(coordStr, btn); //Put into Map
                myGrid.add(btn, c + 1, r + 1);
            }
        }
        myBox.getChildren().add(myGrid);

        // Enemy's ships (gridpane)
        VBox enemyBox = new VBox(10);
        enemyBox.setAlignment(Pos.CENTER);
        enemyBox.getChildren().add(new Label("Enemy Grid (" + (myPlayerId == 1 ? p2Name : p1Name) + ")"));
        enemyGridPane = new GridPane();
        enemyGridPane.setHgap(2); enemyGridPane.setVgap(2);
        
        for (int r = 0; r < gridRows; r++) {
            enemyGridPane.add(new Label(String.valueOf((char)('A' + r))), 0, r + 1);
            for (int c = 0; c < gridCols; c++) {
                if (r == 0) 
                    enemyGridPane.add(new Label(String.valueOf(c + 1)), c + 1, 0); 
                Button btn = new Button();
                btn.setPrefSize(35, 35);
                btn.setStyle("-fx-background-color: lightblue; -fx-border-color: darkblue; -fx-cursor: hand;");
                
                final String coord = "" + (char)('A' + r) + (c + 1);
                
                // the action of the shot
                btn.setOnAction(e -> {
                    out.println("FIRE " + coord);
                });
                
                enemyGridButtons.put(coord, btn); // put into Map
                enemyGridPane.add(btn, c + 1, r + 1);
            }
        }
        enemyBox.getChildren().add(enemyGridPane);

        gridsBox.getChildren().addAll(myBox, enemyBox);
        topBox.getChildren().addAll(gridsBox);
        root.setCenter(topBox);

        Scene scene = new Scene(root, 1350, 900);
        mainStage.setMinWidth(1350);
        mainStage.setMinHeight(900);
        mainStage.setTitle("Battleship - Battle Phase");
        mainStage.setScene(scene);
    }

    private void disconnect() { //handle the disconnect
        try { 
            if (socket != null && !socket.isClosed()) 
                socket.close(); 
        } 
        catch (IOException e) {

        }
    }
}