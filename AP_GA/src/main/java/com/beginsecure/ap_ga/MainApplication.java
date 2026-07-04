package com.beginsecure.ap_ga;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class MainApplication extends Application {

    /** MCP server base URL — override with MCP_SERVER_URL env var. */
    public static final String MCP_SERVER_URL =
            System.getenv().getOrDefault("MCP_SERVER_URL", "http://localhost:8080");

    /** Anthropic API key — set via ANTHROPIC_API_KEY environment variable. */
    public static final String GEMINI_API_KEY =
            System.getenv().getOrDefault("ANTHROPIC_API_KEY", "");

    /** Active MCP client — set by StudentController on connect, closed on stop. */
    public static com.beginsecure.ap_ga.service.McpClientService activeMcp = null;

    @Override
    public void stop() {
        if (activeMcp != null) activeMcp.close();
    }

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                MainApplication.class.getResource("login-view.fxml"));
        Scene scene = new Scene(loader.load(), 500, 520);
        scene.getStylesheets().add(
                MainApplication.class.getResource("styles.css").toExternalForm());
        stage.setTitle("Discussion Room Booking System");
        stage.setMinWidth(420);
        stage.setMinHeight(460);
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }
}
