package gr.uop;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;

public class UIHelper {

    //Creates the MenuBar and the Help Dialog to avoid code duplication
    public static MenuBar createCommonMenu(Stage mainStage, String helpText) {
        MenuBar menu = new MenuBar();
        Menu mMenu = new Menu("Menu");
        MenuItem helpMenuItem = new MenuItem("Help");
        SeparatorMenuItem separator = new SeparatorMenuItem();
        MenuItem exitMenuItem = new MenuItem("Exit");
        mMenu.getItems().addAll(helpMenuItem, separator, exitMenuItem);
        menu.getMenus().addAll(mMenu);

        exitMenuItem.setOnAction(e -> { // when the exit menu item is clicked
            mainStage.close(); // we close the game (window)
        });

        helpMenuItem.setOnAction(e -> { // when the help menu item is clicked
            Alert about = new Alert(Alert.AlertType.INFORMATION);
            
            // we show an information alert which explains to the client how he can play
            about.setTitle("Help");
            about.setContentText(helpText);
            about.setHeaderText(null);
            about.initModality(Modality.APPLICATION_MODAL);
            about.initOwner(mainStage);

            about.showAndWait();
        });

        return menu;
    }

    //Creates and shows the Game Over Leaderboard Dialog
    public static void showGameOverDialog(Stage mainStage, String header, String p1Name, int p1Score, String p2Name, int p2Score, Runnable onPlayAgain, Runnable onExit) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(mainStage); // we keep our mainstage as owner so we can go back
        dialog.setTitle("Game Over - Leaderboard");
        dialog.setHeaderText(header);

        TableView<Client.PlayerStat> table = new TableView<>();
        
        TableColumn<Client.PlayerStat, String> nameCol = new TableColumn<>("Player");
        nameCol.setCellValueFactory(new PropertyValueFactory<>("name"));
        nameCol.setPrefWidth(120);
        
        TableColumn<Client.PlayerStat, Integer> scoreCol = new TableColumn<>("Score");
        scoreCol.setCellValueFactory(new PropertyValueFactory<>("score"));
        scoreCol.setPrefWidth(80);
        
        table.getColumns().addAll(nameCol, scoreCol);
        table.getItems().addAll(new Client.PlayerStat(p1Name, p1Score), new Client.PlayerStat(p2Name, p2Score));
        table.setPrefHeight(100);

        dialog.getDialogPane().setContent(table);

        ButtonType playAgainBtn = new ButtonType("Play Again", ButtonBar.ButtonData.OK_DONE);
        ButtonType exitBtn = new ButtonType("Exit", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(playAgainBtn, exitBtn);

        dialog.showAndWait().ifPresent(response -> {
            if (response == playAgainBtn) {
                // If Play Again, disconnect from current session, clear variables, and return to Setup Menu
                onPlayAgain.run(); 
            } else {
                onExit.run();
            }
        });
    }
}