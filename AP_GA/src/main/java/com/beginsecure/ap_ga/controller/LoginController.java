package com.beginsecure.ap_ga.controller;

import com.beginsecure.ap_ga.MainApplication;
import com.beginsecure.ap_ga.model.Session;
import com.beginsecure.ap_ga.model.User;
import com.beginsecure.ap_ga.service.UserFileService;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.net.URL;
import java.util.Optional;
import java.util.ResourceBundle;

public class LoginController implements Initializable {

    @FXML private ToggleButton  loginToggle;
    @FXML private ToggleButton  registerToggle;
    @FXML private VBox          nameRow;
    @FXML private TextField    nameField;
    @FXML private TextField    emailField;
    @FXML private PasswordField passwordField;
    @FXML private Label        errorLabel;
    @FXML private Button       submitBtn;

    private final UserFileService userService = new UserFileService();
    private boolean isLoginMode = true;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        ToggleGroup group = new ToggleGroup();
        loginToggle.setToggleGroup(group);
        registerToggle.setToggleGroup(group);

        // Prevent deselecting both buttons
        group.selectedToggleProperty().addListener((obs, old, neu) -> {
            if (neu == null && old != null) old.setSelected(true);
        });

        loginToggle.setOnAction(e -> switchMode(true));
        registerToggle.setOnAction(e -> switchMode(false));
        passwordField.setOnAction(e -> onSubmit());
    }

    private void switchMode(boolean login) {
        isLoginMode = login;
        nameRow.setVisible(!login);
        nameRow.setManaged(!login);
        submitBtn.setText(login ? "Login" : "Register");
        hideError();
    }

    @FXML
    private void onSubmit() {
        hideError();
        printAllAccounts();
        String email    = emailField.getText().strip();
        String password = passwordField.getText();

        if (email.isEmpty() || password.isEmpty()) {
            showError("Email and password are required.");
            return;
        }

        if (isLoginMode) {
            doLogin(email, password);
        } else {
            doRegister(email, password);
        }
    }

    private void doLogin(String email, String password) {
        Optional<User> result = userService.authenticate(email, password);
        if (result.isEmpty()) {
            showError("Invalid email or password.");
            return;
        }
        User user = result.get();
        Session.getInstance().setCurrentUser(user);

        System.out.println("========================================");
        System.out.println("  LOGIN SUCCESSFUL");
        System.out.println("  ID    : " + user.getId());
        System.out.println("  Name  : " + user.getName());
        System.out.println("  Email : " + user.getEmail());
        System.out.println("  Role  : " + user.getRole());
        System.out.println("========================================");

        openRoleView(user.getRole());
    }

    private void doRegister(String email, String password) {
        String name = nameField.getText().strip();
        if (name.isEmpty()) { showError("Full name is required."); return; }
        if (!email.matches("^[\\w.+\\-]+@[\\w\\-]+\\.[a-zA-Z]{2,}$")) {
            showError("Please enter a valid email address."); return;
        }
        if (password.length() < 6) { showError("Password must be at least 6 characters."); return; }

        try {
            userService.register(name, email, password, User.Role.STUDENT);
            showRegistrationSuccess(name);
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        }
    }

    private void openRoleView(User.Role role) {
        try {
            String fxml = switch (role) {
                case STUDENT -> "student-view.fxml";
                case AGENT   -> "agent-view.fxml";
                case ADMIN   -> "admin-view.fxml";
            };
            FXMLLoader loader = new FXMLLoader(
                    MainApplication.class.getResource(fxml));
            Scene scene = new Scene(loader.load(), 1000, 700);
            scene.getStylesheets().add(
                    MainApplication.class.getResource("styles.css").toExternalForm());
            Stage stage = (Stage) submitBtn.getScene().getWindow();
            stage.setScene(scene);
            stage.setTitle(switch (role) {
                case STUDENT -> "Discussion Room Booking — Student";
                case AGENT   -> "Discussion Room Booking — Agent";
                case ADMIN   -> "Discussion Room Booking — Admin";
            });
            stage.centerOnScreen();
        } catch (Exception e) {
            showError("Failed to open view: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void printAllAccounts() {
        System.out.println("\nReading from: data/users.csv");
        for (com.beginsecure.ap_ga.model.User u : userService.loadAll()) {
            System.out.printf("Loaded: %-35s | %-15s | %s%n",
                    u.getEmail(),
                    u.getPlainPassword().isBlank() ? "(no password)" : u.getPlainPassword(),
                    u.getRole());
        }
        System.out.println();
    }

    private void showError(String msg) {
        errorLabel.setText(msg);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private void showRegistrationSuccess(String name) {
        javafx.stage.Stage dialog = new javafx.stage.Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Registration Successful");
        dialog.setResizable(false);

        javafx.scene.control.Label icon = new javafx.scene.control.Label("✓");
        icon.setStyle("-fx-font-size: 36px; -fx-text-fill: white; -fx-font-weight: bold;");
        javafx.scene.layout.StackPane iconCircle = new javafx.scene.layout.StackPane(icon);
        iconCircle.setPrefSize(66, 66);
        iconCircle.setStyle("-fx-background-color: #388e3c; -fx-background-radius: 50;");

        javafx.scene.control.Label title = new javafx.scene.control.Label("Account Created!");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        javafx.scene.control.Label subtitle = new javafx.scene.control.Label(
                "Welcome, " + name + "! Your account has been successfully registered.");
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-text-fill: #616161; -fx-font-size: 13px;");
        javafx.scene.control.Label hint = new javafx.scene.control.Label(
                "Please log in with your new credentials.");
        hint.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 12px;");

        javafx.scene.layout.VBox textBox = new javafx.scene.layout.VBox(6, title, subtitle, hint);
        textBox.setAlignment(javafx.geometry.Pos.CENTER);

        javafx.scene.control.Button closeBtn = new javafx.scene.control.Button("Go to Login");
        closeBtn.setPrefWidth(140);
        closeBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        closeBtn.setOnAction(e -> {
            dialog.close();
            switchMode(true);
        });
        javafx.scene.layout.HBox btnRow = new javafx.scene.layout.HBox(closeBtn);
        btnRow.setAlignment(javafx.geometry.Pos.CENTER);
        btnRow.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(16, iconCircle, textBox, btnRow);
        root.setAlignment(javafx.geometry.Pos.CENTER);
        root.setPadding(new javafx.geometry.Insets(36));
        root.setStyle("-fx-background-color: white;");

        dialog.setScene(new javafx.scene.Scene(root, 380, 280));
        dialog.showAndWait();
    }
}
