package com.beginsecure.ap_ga.controller;

import com.beginsecure.ap_ga.MainApplication;
import com.beginsecure.ap_ga.model.*;
import com.beginsecure.ap_ga.service.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class StudentController implements Initializable {

    // ── Header ──────────────────────────────────────────────────────────
    @FXML private Label  mcpStatusDot;
    @FXML private Label  userNameLabel;
    @FXML private Label  bottomStatusLabel;

    // ── Nav buttons ──────────────────────────────────────────────────────
    @FXML private Button navBookRoom;
    @FXML private Button navHistory;
    @FXML private Button navFaq;
    @FXML private Button navChatbot;
    @FXML private Button navSettings;

    // ── Book a Room ──────────────────────────────────────────────────────
    @FXML private DatePicker availDatePicker;
    @FXML private Label      availStatusLabel;
    @FXML private Label      bookingDateTitle;
    @FXML private VBox       roomCardsBox;

    // ── Booking History ──────────────────────────────────────────────────
    @FXML private VBox  bookingCardsBox;
    @FXML private Label historyStatusLabel;

    // ── Tab pane ─────────────────────────────────────────────────────────
    @FXML private TabPane mainTabs;

    // ── FAQ ──────────────────────────────────────────────────────────────
    @FXML private TextField     faqSearchField;
    @FXML private ListView<FAQ> faqListView;
    @FXML private Label         faqAnswerQuestion;
    @FXML private TextArea      faqAnswerText;

    // ── Chat ─────────────────────────────────────────────────────────────
    @FXML private ListView<ChatMessage> chatListView;
    @FXML private TextField chatInputField;
    @FXML private Button    sendChatBtn;
    @FXML private Label     chatStatusLabel;

    // ── Settings ─────────────────────────────────────────────────────────
    @FXML private TextField     settingsNameField;
    @FXML private TextField     settingsEmailField;
    @FXML private PasswordField settingsPasswordField;
    @FXML private Label         settingsStatusLabel;

    // ── Services ─────────────────────────────────────────────────────────
    private McpClientService     mcp;
    private final RagService         rag        = new RagService();
    private final LlmService         llm        = new LlmService(MainApplication.GEMINI_API_KEY);
    private final BookingFileService fileService = new BookingFileService();
    private final FaqFileService     faqService  = new FaqFileService();
    private final UserFileService    userService = new UserFileService();
    private final ObjectMapper       mapper      = new ObjectMapper();

    private String cachedSystemPrompt   = null;
    private String cachedFacilitiesText = null;

    private final ObservableList<FAQ>         faqData   = FXCollections.observableArrayList();
    private final ObservableList<ChatMessage> chatData  = FXCollections.observableArrayList();

    // ════════════════════════════════════════════════════════════════════
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupBookingsTable();
        setupFaqList();
        setupChatList();
        prefillSettings();

        availDatePicker.setValue(LocalDate.now());
        availDatePicker.valueProperty().addListener((obs, old, val) -> {
            if (val != null) updateBookingDateTitle(val);
            onCheckAvailability();
        });
        updateBookingDateTitle(LocalDate.now());

        User me = Session.getInstance().getCurrentUser();
userNameLabel.setText(me.getName());

        setNavActive(navBookRoom);

        setStatus("Connecting to MCP…", false);
        autoConnect();
    }

    private void setNavActive(Button active) {
        for (Button b : new Button[]{navBookRoom, navHistory, navFaq, navChatbot, navSettings}) {
            b.getStyleClass().removeAll("nav-tab-btn-active", "nav-tab-btn");
            b.getStyleClass().add(b == active ? "nav-tab-btn-active" : "nav-tab-btn");
        }
    }

    @FXML private void onNavBookRoom()  { mainTabs.getSelectionModel().select(0); setNavActive(navBookRoom); }
    @FXML private void onNavHistory()   { mainTabs.getSelectionModel().select(1); setNavActive(navHistory); }
    @FXML private void onNavFaq()       { mainTabs.getSelectionModel().select(2); setNavActive(navFaq); }
    @FXML private void onNavChatbot()   { mainTabs.getSelectionModel().select(3); setNavActive(navChatbot); }
    @FXML private void onNavSettings()  { mainTabs.getSelectionModel().select(4); setNavActive(navSettings); }

    // ════════════════════════════════════════════════════════════════════
    // MCP Connect
    // ════════════════════════════════════════════════════════════════════

    private void autoConnect() {

        Task<Void> task = new Task<>() {
            @Override protected Void call() throws Exception {
                mcp = new McpClientService(MainApplication.MCP_SERVER_URL);
                mcp.connect();
                MainApplication.activeMcp = mcp;
                try {
                    JsonNode pr = mcp.getPrompt("campus_assistant",
                            Map.of("topic", "room booking and campus facilities"));
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode msg : pr.path("messages"))
                        sb.append(msg.path("content").path("text").asText("")).append("\n");
                    cachedSystemPrompt = sb.toString().strip();
                } catch (Exception e) {
                    cachedSystemPrompt = "You are a helpful campus assistant.";
                }
                try {
                    JsonNode res = mcp.readResource("campus://facilities");
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode c : res.path("contents"))
                        sb.append(c.path("text").asText("")).append("\n");
                    cachedFacilitiesText = sb.toString().strip();
                } catch (Exception ignored) { cachedFacilitiesText = ""; }
                return null;
            }

            @Override protected void succeeded() {
                setStatus("MCP Connected — " + MainApplication.MCP_SERVER_URL, true);
                sendChatBtn.setDisable(false);
                chatStatusLabel.setText("RAG loaded: " + rag.chunkCount() + " chunks.");
                onCheckAvailability();
            }

            @Override protected void failed() {
                setStatus("MCP Connection failed — showing local data", false);
                loadTodayRoomsLocal();
            }
        };
        new Thread(task, "mcp-connect").start();
    }

    // ════════════════════════════════════════════════════════════════════
    // Book a Room
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void updateBookingDateTitle(LocalDate date) {
        boolean isToday = date.equals(LocalDate.now());
        String dayName = date.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
        String formatted = date.format(DateTimeFormatter.ofPattern("d/MM/yy"));
        bookingDateTitle.setText(isToday
                ? "Room Booking for Today, " + dayName + " " + formatted
                : "Room Booking for " + dayName + " " + formatted);
    }

    @FXML
    private void onPickAnotherDay() {
        availDatePicker.show();
    }

    @FXML
    private void onCheckAvailability() {
        LocalDate date = availDatePicker.getValue();
        if (date == null) { availStatusLabel.setText("Select a date."); return; }
        String dateStr = date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        availStatusLabel.setText("Loading…");
        roomCardsBox.getChildren().clear();

        if (mcp == null || !mcp.isConnected()) { loadTodayRoomsLocal(); return; }

        Task<List<RoomInfo>> task = new Task<>() {
            @Override protected List<RoomInfo> call() throws Exception {
                return parseFacilitiesText(cachedFacilitiesText);
            }
            @Override protected void succeeded() {
                showRoomCards(getValue());
                availStatusLabel.setText(getValue().size() + " room(s) for " + dateStr);
            }
            @Override protected void failed() {
                availStatusLabel.setText("MCP error — showing local rooms.");
                loadTodayRoomsLocal();
            }
        };
        new Thread(task, "check-avail").start();
    }

    private void loadTodayRoomsLocal() {
        RoomFileService roomService = new RoomFileService();
        List<RoomInfo> local = roomService.loadAll().stream()
                .filter(r -> BOOKABLE_TYPES.contains(r.getFacilities().toLowerCase()))
                .map(r -> new RoomInfo(r.getRoomId(),
                        formatType(r.getFacilities()),
                        r.getCapacity(),
                        buildingToLocation(r.getBuilding()),
                        "", "", "Free"))
                .toList();
        Platform.runLater(() -> {
            showRoomCards(local);
            availStatusLabel.setText(local.size() + " local rooms (MCP offline).");
        });
    }

    // ════════════════════════════════════════════════════════════════════
    // Booking History
    // ════════════════════════════════════════════════════════════════════

    private final CancellationFileService cancellationService = new CancellationFileService();

    @FXML
    private void onLoadBookings() {
        String sid = Session.getInstance().getCurrentUser().getId();
        Task<Void> task = new Task<>() {
            List<Booking> active;
            List<CancellationRecord> cancelled;
            @Override protected Void call() {
                active    = fileService.findByStudentId(sid);
                cancelled = cancellationService.findByStudentId(sid);
                return null;
            }
            @Override protected void succeeded() {
                Platform.runLater(() -> {
                    bookingCardsBox.getChildren().clear();
                    cancelled.forEach(c -> bookingCardsBox.getChildren().add(buildCancelledCard(c)));
                    active.forEach(b -> bookingCardsBox.getChildren().add(buildBookingCard(b)));
                    if (active.isEmpty() && cancelled.isEmpty()) {
                        Label empty = new Label("No bookings yet.");
                        empty.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 13px; -fx-padding: 20;");
                        bookingCardsBox.getChildren().add(empty);
                    }
                    historyStatusLabel.setText(active.size() + " booking(s).");
                });
            }
            @Override protected void failed() {
                Platform.runLater(() -> historyStatusLabel.setText("Error: " + getException().getMessage()));
            }
        };
        new Thread(task, "load-bookings").start();
    }

    private javafx.scene.layout.HBox buildCancelledCard(CancellationRecord c) {
        javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
        accent.setPrefWidth(5);
        accent.setStyle("-fx-background-color: #f57f17; -fx-background-radius: 4 0 0 4;");

        Label warnIcon = new Label("!");
        warnIcon.setStyle("-fx-background-color: #f57f17; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-font-size: 13px; -fx-background-radius: 50; " +
                "-fx-min-width: 24; -fx-min-height: 24; -fx-alignment: center; -fx-padding: 0 7 0 7;");

        Label roomLabel = new Label(c.getRoomId());
        roomLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #757575;");

        Label refBadge = new Label(c.getBookingRef());
        refBadge.setStyle("-fx-background-color: #fff3e0; -fx-text-fill: #e65100; " +
                "-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 10;");

        Label cancelledLbl = new Label("CANCELLED");
        cancelledLbl.setStyle("-fx-background-color: #fff3e0; -fx-text-fill: #f57f17; " +
                "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 4;");

        javafx.scene.layout.HBox topRow = new javafx.scene.layout.HBox(8, warnIcon, roomLabel, refBadge, cancelledLbl);
        topRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        Label details = new Label("Date: " + c.getDate() +
                "   |   Time: " + toAmPm(c.getStartTime()) + " – " + toAmPm(c.getEndTime()));
        details.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 12px;");

        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(6, topRow, details);
        content.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.HBox.setHgrow(content, javafx.scene.layout.Priority.ALWAYS);

        Button infoBtn = new Button("ℹ Info");
        infoBtn.setStyle("-fx-background-color: #f57f17; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 16 8 16;");
        infoBtn.setOnAction(e -> showCancellationInfoPopup(c));

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(8, infoBtn);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        javafx.scene.layout.HBox card = new javafx.scene.layout.HBox(0, accent, content, buttons);
        card.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        card.setSpacing(16);
        card.setPadding(new javafx.geometry.Insets(14, 16, 14, 0));
        card.setStyle("-fx-background-color: #fffde7; -fx-background-radius: 8; " +
                "-fx-border-color: #ffe082; -fx-border-radius: 8; " +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.06), 4, 0, 0, 2);");
        return card;
    }

    private void showCancellationInfoPopup(CancellationRecord c) {
        javafx.stage.Stage dialog = new javafx.stage.Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Booking Cancelled");
        dialog.setResizable(false);

        Label icon = new Label("!");
        icon.setStyle("-fx-font-size: 28px; -fx-text-fill: white; -fx-font-weight: bold;");
        javafx.scene.layout.StackPane circle = new javafx.scene.layout.StackPane(icon);
        circle.setPrefSize(60, 60);
        circle.setStyle("-fx-background-color: #f57f17; -fx-background-radius: 50;");

        Label title = new Label("Booking Cancelled");
        title.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #212121;");

        Label byLbl = new Label("Cancelled by: " + c.getCancelledBy());
        byLbl.setStyle("-fx-text-fill: #616161; -fx-font-size: 12px;");

        Label reasonTitle = new Label("Reason:");
        reasonTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121; -fx-font-size: 13px;");
        Label reasonText = new Label(c.getReason());
        reasonText.setWrapText(true);
        reasonText.setStyle("-fx-text-fill: #424242; -fx-font-size: 13px;");
        javafx.scene.layout.VBox reasonBox = new javafx.scene.layout.VBox(4, reasonTitle, reasonText);
        reasonBox.setStyle("-fx-background-color: #fff8e1; -fx-background-radius: 6; -fx-padding: 10;");

        Label refLbl = new Label("Ref: " + c.getBookingRef() + "   |   Room: " + c.getRoomId());
        refLbl.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 11px;");

        Button okBtn = new Button("OK");
        okBtn.setPrefWidth(110);
        okBtn.setStyle("-fx-background-color: #eeeeee; -fx-text-fill: #424242; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        okBtn.setOnAction(e -> dialog.close());

        Button dismissBtn = new Button("Dismiss");
        dismissBtn.setPrefWidth(110);
        dismissBtn.setStyle("-fx-background-color: #f57f17; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        dismissBtn.setOnAction(e -> {
            dialog.close();
            cancellationService.delete(c.getBookingRef());
            onLoadBookings();
        });

        javafx.scene.layout.HBox btnRow = new javafx.scene.layout.HBox(10, okBtn, dismissBtn);
        btnRow.setAlignment(javafx.geometry.Pos.CENTER);

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(14, circle, title, byLbl, reasonBox, refLbl, btnRow);
        root.setAlignment(javafx.geometry.Pos.CENTER);
        root.setPadding(new javafx.geometry.Insets(30));
        root.setStyle("-fx-background-color: white;");
        dialog.setScene(new javafx.scene.Scene(root, 400, 320));
        dialog.showAndWait();
    }

    private javafx.scene.layout.HBox buildBookingCard(Booking booking) {
        // ── Left accent bar ──
        javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
        accent.setPrefWidth(5);
        accent.setStyle("-fx-background-color: #c62828; -fx-background-radius: 4 0 0 4;");

        // ── Room ID ──
        Label roomLabel = new Label(booking.getRoomId());
        roomLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #212121;");

        // ── Ref badge ──
        Label refBadge = new Label(booking.getBookingRef());
        refBadge.setStyle("-fx-background-color: #fce4e4; -fx-text-fill: #c62828; " +
                "-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 3 8 3 8; " +
                "-fx-background-radius: 10;");

        javafx.scene.layout.HBox topRow = new javafx.scene.layout.HBox(10, roomLabel, refBadge);
        topRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        // ── Details ──
        // Convert HH:mm to AM/PM for display
        Label details = new Label(
                "Date: " + booking.getDate() +
                "   |   Time: " + toAmPm(booking.getStartTime()) + " – " + toAmPm(booking.getEndTime()));
        details.setStyle("-fx-text-fill: #616161; -fx-font-size: 12px;");

        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(6, topRow, details);
        content.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.HBox.setHgrow(content, javafx.scene.layout.Priority.ALWAYS);

        // ── Edit button ──
        Button editBtn = new Button("Edit");
        editBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #c62828; " +
                "-fx-font-weight: bold; -fx-border-color: #c62828; -fx-border-radius: 6; " +
                "-fx-background-radius: 6; -fx-padding: 8 16 8 16;");
        editBtn.setOnAction(e -> showEditBookingPopup(booking));

        // ── Delete button ──
        Button deleteBtn = new Button("Cancel Booking");
        deleteBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 16 8 16;");
        deleteBtn.setOnAction(e -> {
            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                    "Delete booking " + booking.getBookingRef() + "?", ButtonType.YES, ButtonType.NO);
            a.setHeaderText("Confirm Deletion");
            a.showAndWait().ifPresent(bt -> {
                if (bt == ButtonType.YES) {
                    fileService.delete(booking.getBookingRef());
                    onLoadBookings();
                    Platform.runLater(() -> showBookingActionResult("Booking Deleted",
                            "Your booking has been successfully cancelled.",
                            "Ref: " + booking.getBookingRef(), false));
                }
            });
        });

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(8, editBtn, deleteBtn);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        javafx.scene.layout.HBox card = new javafx.scene.layout.HBox(0, accent, content, buttons);
        card.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        card.setSpacing(16);
        card.setPadding(new javafx.geometry.Insets(14, 16, 14, 0));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                "-fx-border-color: #e0e0e0; -fx-border-radius: 8; " +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.06), 4, 0, 0, 2);");
        return card;
    }

    /** Converts "13:00" → "01:00 PM", "09:30" → "09:30 AM" */
    private String toAmPm(String hhmm) {
        try {
            int h = Integer.parseInt(hhmm.split(":")[0]);
            int m = Integer.parseInt(hhmm.split(":")[1]);
            String ampm = h < 12 ? "AM" : "PM";
            int dh = h % 12; if (dh == 0) dh = 12;
            return String.format("%02d:%02d %s", dh, m, ampm);
        } catch (Exception e) { return hhmm; }
    }

    private void showEditBookingPopup(Booking booking) {
        Stage dialog = new Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Edit Booking — " + booking.getBookingRef());
        dialog.setResizable(false);

        Label title = new Label("Edit Booking");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        javafx.scene.layout.HBox header = new javafx.scene.layout.HBox(title);
        header.setAlignment(javafx.geometry.Pos.CENTER);
        header.setPadding(new javafx.geometry.Insets(0, 0, 8, 0));
        header.setStyle("-fx-border-color: transparent transparent #e0e0e0 transparent; -fx-border-width: 0 0 1 0;");

        // ── Info ──
        javafx.scene.layout.GridPane info = new javafx.scene.layout.GridPane();
        info.setHgap(24); info.setVgap(10);
        String[][] rows = {
            { "Room", booking.getRoomId() },
            { "Date", booking.getDate() },
            { "Ref",  booking.getBookingRef() }
        };
        for (int i = 0; i < rows.length; i++) {
            Label l = new Label(rows[i][0]);
            l.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121; -fx-min-width: 60;");
            info.add(l, 0, i);
            info.add(new Label(rows[i][1]), 1, i);
        }

        // ── Time slots — look up open/close from cached facilities text ──
        String openTime = "08:00", closeTime = "21:00";
        List<RoomInfo> facilityRooms = parseFacilitiesText(cachedFacilitiesText != null ? cachedFacilitiesText : "");
        for (RoomInfo r : facilityRooms) {
            if (r.getRoomId().equals(booking.getRoomId())) {
                if (r.getOpenTime() != null && !r.getOpenTime().isBlank()) openTime = r.getOpenTime();
                if (r.getCloseTime() != null && !r.getCloseTime().isBlank()) closeTime = r.getCloseTime();
                break;
            }
        }
        List<Integer> allSlotMins = new ArrayList<>();
        int cur = Integer.parseInt(openTime.split(":")[0]) * 60 + Integer.parseInt(openTime.split(":")[1]);
        int end = Integer.parseInt(closeTime.split(":")[0]) * 60 + Integer.parseInt(closeTime.split(":")[1]);
        while (cur <= end) { allSlotMins.add(cur); cur += 30; }

        // Existing bookings excluding this one
        List<int[]> bookedRanges = new ArrayList<>();
        for (Booking b : fileService.loadAll()) {
            if (b.getRoomId().equals(booking.getRoomId()) && b.getDate().equals(booking.getDate())
                    && !b.getBookingRef().equals(booking.getBookingRef())) {
                try {
                    int bs = Integer.parseInt(b.getStartTime().split(":")[0]) * 60 + Integer.parseInt(b.getStartTime().split(":")[1]);
                    int be = Integer.parseInt(b.getEndTime().split(":")[0]) * 60 + Integer.parseInt(b.getEndTime().split(":")[1]);
                    bookedRanges.add(new int[]{bs, be});
                } catch (Exception ignored) {}
            }
        }

        java.util.function.Predicate<Integer> isBlocked = s ->
                bookedRanges.stream().anyMatch(r -> s < r[1] && s + 30 > r[0]);
        java.util.function.Function<Integer, String> toDisplay = mins -> {
            int h = mins / 60, m = mins % 60, dh = h % 12;
            if (dh == 0) dh = 12;
            return String.format("%02d:%02d %s", dh, m, h < 12 ? "AM" : "PM");
        };
        java.util.function.Function<Integer, String> toHHmm = mins ->
                String.format("%02d:%02d", mins / 60, mins % 60);

        javafx.util.Callback<javafx.scene.control.ListView<String>, javafx.scene.control.ListCell<String>> editColorCellFactory =
            lv -> new javafx.scene.control.ListCell<>() {
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) { setText(null); setStyle(""); return; }
                    setText(item);
                    if (item.endsWith("✕")) {
                        setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold; -fx-background-color: #fff5f5;");
                    } else {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold; -fx-background-color: #f1f8e9;");
                    }
                }
            };

        ComboBox<String> startCombo = new ComboBox<>();
        List<Integer> startSlots = allSlotMins.subList(0, Math.max(1, allSlotMins.size() - 1));
        for (int s : startSlots)
            startCombo.getItems().add(isBlocked.test(s) ? toDisplay.apply(s) + "  ✕" : toDisplay.apply(s));
        startCombo.setPrefWidth(180);
        startCombo.setCellFactory(editColorCellFactory);
        startCombo.setButtonCell(editColorCellFactory.call(null));

        ComboBox<String> endCombo = new ComboBox<>();
        endCombo.setPrefWidth(180);
        endCombo.setDisable(true);
        endCombo.setCellFactory(editColorCellFactory);
        endCombo.setButtonCell(editColorCellFactory.call(null));

        // Pre-select current times
        String curStart = toAmPm(booking.getStartTime());
        for (int i = 0; i < startSlots.size(); i++) {
            if (toDisplay.apply(startSlots.get(i)).equals(curStart)) { startCombo.getSelectionModel().select(i); break; }
        }

        startCombo.setOnAction(e -> {
            endCombo.getItems().clear();
            int idx = startCombo.getSelectionModel().getSelectedIndex();
            if (idx < 0) return;
            int sm = startSlots.get(idx);
            if (isBlocked.test(sm)) { endCombo.setDisable(true); return; }
            for (int slot : allSlotMins) {
                int diff = slot - sm;
                if (diff < 30 || diff > 120) continue;
                if (bookedRanges.stream().noneMatch(r -> sm < r[1] && slot > r[0]))
                    endCombo.getItems().add(toDisplay.apply(slot));
            }
            endCombo.setDisable(false);
            String curEnd = toAmPm(booking.getEndTime());
            if (endCombo.getItems().contains(curEnd)) endCombo.setValue(curEnd);
            else if (!endCombo.getItems().isEmpty()) endCombo.getSelectionModel().selectFirst();
        });
        startCombo.fireEvent(new javafx.event.ActionEvent());

        javafx.scene.layout.GridPane timeGrid = new javafx.scene.layout.GridPane();
        timeGrid.setHgap(16); timeGrid.setVgap(10);
        Label sl = new Label("Start Time"); sl.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121;");
        Label el = new Label("End Time");   el.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121;");
        Label hl = new Label("Min 30 min · Max 2 hours"); hl.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 11px;");
        timeGrid.add(sl, 0, 0); timeGrid.add(startCombo, 1, 0);
        timeGrid.add(el, 0, 1); timeGrid.add(endCombo,   1, 1);
        timeGrid.add(hl, 1, 2);

        Label statusLbl = new Label();
        statusLbl.setWrapText(true);
        statusLbl.setStyle("-fx-font-size: 12px;");

        Button saveBtn = new Button("Save Changes");
        saveBtn.setPrefWidth(160);
        saveBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        saveBtn.setOnAction(e -> {
            int idx = startCombo.getSelectionModel().getSelectedIndex();
            String endDisplay = endCombo.getValue();
            if (idx < 0 || endDisplay == null) { statusLbl.setText("Select start and end time."); return; }
            String newStart = toHHmm.apply(startSlots.get(idx));
            String newEnd   = allSlotMins.stream().filter(m -> toDisplay.apply(m).equals(endDisplay))
                    .findFirst().map(toHHmm::apply).orElse(null);
            if (newEnd == null) return;
            fileService.delete(booking.getBookingRef());
            Booking updated = fileService.save(booking.getStudentId(), booking.getRoomId(), booking.getDate(), newStart, newEnd, null);
            onLoadBookings();
            dialog.close();
            Platform.runLater(() -> showBookingActionResult("Booking Updated",
                    "Your booking time has been successfully changed.",
                    booking.getRoomId() + "  ·  " + toAmPm(newStart) + "  –  " + toAmPm(newEnd), true));
        });

        Button cancelBtn = new Button("Cancel");
        cancelBtn.setPrefWidth(100);
        cancelBtn.setStyle("-fx-background-color: #f5f5f5; -fx-text-fill: #424242; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        cancelBtn.setOnAction(e -> dialog.close());

        javafx.scene.layout.HBox btnRow = new javafx.scene.layout.HBox(10, cancelBtn, saveBtn);
        btnRow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        btnRow.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(14,
                header, info, new javafx.scene.control.Separator(), timeGrid, statusLbl, btnRow);
        root.setPadding(new javafx.geometry.Insets(28));
        root.setStyle("-fx-background-color: white;");
        root.setPrefWidth(400);

        dialog.setScene(new javafx.scene.Scene(root));
        dialog.showAndWait();
    }

    // ════════════════════════════════════════════════════════════════════
    // FAQ
    // ════════════════════════════════════════════════════════════════════

    @FXML private void onSearchFaq() {
        faqData.setAll(faqService.search(faqSearchField.getText().strip()));
        clearFaqAnswer();
    }
    @FXML private void onShowAllFaqs() {
        faqSearchField.clear();
        faqData.setAll(faqService.loadAll());
        clearFaqAnswer();
    }
    @FXML private void onStartLiveChat() {
        mainTabs.getSelectionModel().select(3);
        setNavActive(navChatbot);
        chatInputField.requestFocus();
    }
    private void clearFaqAnswer() {
        faqAnswerQuestion.setText("");
        faqAnswerText.setText("");
    }

    // ════════════════════════════════════════════════════════════════════
    // AI Chatbot
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onSendChat() {
        String question = chatInputField.getText().strip();
        if (question.isEmpty()) return;
        chatInputField.clear();
        addChatMessage(new ChatMessage(ChatMessage.Role.USER, question));
        sendChatBtn.setDisable(true);

        Task<String> task = new Task<>() {
            @Override protected String call() throws Exception {
                String localCtx = rag.retrieve(question, 3);
                String mcpCtx   = "";
                if (mcp != null && mcp.isConnected()) {
                    try {
                        JsonNode res = mcp.callTool("search_campus_info",
                                Map.of("query", question, "topK", 3));
                        mcpCtx = extractTextFromMcpResult(res);
                    } catch (Exception ignored) {}
                }
                String context = localCtx + (mcpCtx.isBlank() ? "" : "\n\n" + mcpCtx);
                if (cachedFacilitiesText != null && !cachedFacilitiesText.isBlank())
                    context = cachedFacilitiesText + "\n\n" + context;
                return llm.ask(cachedSystemPrompt, context, question);
            }
            @Override protected void succeeded() {
                addChatMessage(new ChatMessage(ChatMessage.Role.ASSISTANT, getValue()));
                sendChatBtn.setDisable(false);
                chatInputField.requestFocus();
            }
            @Override protected void failed() {
                addChatMessage(new ChatMessage(ChatMessage.Role.ASSISTANT,
                        "Error: " + getException().getMessage()));
                sendChatBtn.setDisable(false);
            }
        };
        new Thread(task, "llm-chat").start();
    }

    // ════════════════════════════════════════════════════════════════════
    // Settings
    // ════════════════════════════════════════════════════════════════════

    private void prefillSettings() {
        User me = Session.getInstance().getCurrentUser();
        settingsNameField.setText(me.getName());
        settingsEmailField.setText(me.getEmail());
    }

    @FXML
    private void onSaveSettings() {
        String name  = settingsNameField.getText().strip();
        String email = settingsEmailField.getText().strip();
        String pass  = settingsPasswordField.getText();
        if (name.isEmpty() || email.isEmpty()) {
            settingsStatusLabel.setText("Name and email are required.");
            settingsStatusLabel.setStyle("-fx-text-fill: #c62828;"); return;
        }
        try {
            User me = Session.getInstance().getCurrentUser();
            boolean passwordChanged = !pass.isBlank();
            userService.update(me.getId(), name, email, passwordChanged ? pass : null);
            me.setName(name); me.setEmail(email);
            userNameLabel.setText(name);
            settingsPasswordField.clear();
            settingsStatusLabel.setText("Changes saved.");
            settingsStatusLabel.setStyle("-fx-text-fill: #388e3c;");
            if (passwordChanged) {
                Platform.runLater(() -> showBookingActionResult(
                        "Password Updated",
                        "Your password has been changed successfully.",
                        "Please use your new password on next login.", true));
            }
        } catch (IllegalArgumentException ex) {
            settingsStatusLabel.setText(ex.getMessage());
            settingsStatusLabel.setStyle("-fx-text-fill: #c62828;");
        }
    }

    @FXML
    private void onLogout() {
        Session.getInstance().logout();
        try {
            FXMLLoader loader = new FXMLLoader(MainApplication.class.getResource("login-view.fxml"));
            Scene scene = new Scene(loader.load(), 500, 520);
            scene.getStylesheets().add(MainApplication.class.getResource("styles.css").toExternalForm());
            Stage stage = (Stage) bottomStatusLabel.getScene().getWindow();
            stage.setScene(scene);
            stage.setTitle("Discussion Room Booking System");
            stage.centerOnScreen();
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ════════════════════════════════════════════════════════════════════
    // Table / List setup
    // ════════════════════════════════════════════════════════════════════

    /** Builds one card per room and populates roomCardsBox. */
    private void showRoomCards(List<RoomInfo> rooms) {
        Platform.runLater(() -> {
            roomCardsBox.getChildren().clear();
            if (rooms.isEmpty()) {
                Label empty = new Label("No rooms available. Connect to MCP server first.");
                empty.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 13px; -fx-padding: 20;");
                roomCardsBox.getChildren().add(empty);
                return;
            }
            for (RoomInfo room : rooms) {
                roomCardsBox.getChildren().add(buildRoomCard(room));
            }
        });
    }

    private javafx.scene.layout.HBox buildRoomCard(RoomInfo room) {
        // ── Left accent bar ──
        javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
        accent.setPrefWidth(5);
        accent.setStyle("-fx-background-color: #c62828; -fx-background-radius: 4 0 0 4;");

        // ── Room ID ──
        Label roomIdLabel = new Label(room.getRoomId());
        roomIdLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #212121;");

        // ── Type badge ──
        Label typeBadge = new Label(room.getType());
        typeBadge.setStyle("-fx-background-color: #fce4e4; -fx-text-fill: #c62828; " +
                "-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 3 8 3 8; " +
                "-fx-background-radius: 10;");

        javafx.scene.layout.HBox topRow = new javafx.scene.layout.HBox(10, roomIdLabel, typeBadge);
        topRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        // ── Details row ──
        Label details = new Label(
                "Capacity: " + room.getCapacity() +
                "   |   Location: " + room.getLocation() +
                "   |   Hours: " + room.getOpenTime() + " – " + room.getCloseTime());
        details.setStyle("-fx-text-fill: #616161; -fx-font-size: 12px;");

        // ── Content VBox ──
        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(6, topRow, details);
        content.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.HBox.setHgrow(content, javafx.scene.layout.Priority.ALWAYS);

        // ── Details button ──
        Button detailsBtn = new Button("Details");
        detailsBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #c62828; " +
                "-fx-font-weight: bold; -fx-border-color: #c62828; -fx-border-radius: 6; " +
                "-fx-background-radius: 6; -fx-padding: 8 16 8 16;");
        detailsBtn.setOnAction(e -> showRoomDetails(room));

        // ── Book button ──
        Button selectBtn = new Button("Book");
        selectBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 20 8 20;");
        selectBtn.setOnAction(e -> showBookingPopup(room));

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(8, detailsBtn, selectBtn);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

        // ── Card HBox ──
        javafx.scene.layout.HBox card = new javafx.scene.layout.HBox(0, accent, content, buttons);
        card.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        card.setSpacing(16);
        card.setPadding(new javafx.geometry.Insets(14, 16, 14, 0));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                "-fx-border-color: #e0e0e0; -fx-border-radius: 8; " +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.06), 4, 0, 0, 2);");
        return card;
    }

    private void showBookingPopup(RoomInfo room) {
        Stage dialog = new Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Book Room — " + room.getRoomId());
        dialog.setResizable(false);

        // ── Date string (used throughout the popup) ──
        String dateStr = availDatePicker.getValue() != null
                ? availDatePicker.getValue().format(DateTimeFormatter.ISO_LOCAL_DATE) : "";

        // ── Header ──
        Label title = new Label("Book a Room");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        javafx.scene.layout.HBox header = new javafx.scene.layout.HBox(title);
        header.setAlignment(javafx.geometry.Pos.CENTER);
        header.setPadding(new javafx.geometry.Insets(0, 0, 8, 0));
        header.setStyle("-fx-border-color: transparent transparent #e0e0e0 transparent; -fx-border-width: 0 0 1 0;");

        // ── Room summary ──
        javafx.scene.layout.GridPane info = new javafx.scene.layout.GridPane();
        info.setHgap(24); info.setVgap(10);
        info.setPadding(new javafx.geometry.Insets(8, 0, 8, 0));
        String[][] rows = {
            { "Room",     room.getRoomId() },
            { "Type",     room.getType() },
            { "Location", room.getLocation() },
            { "Date",     !dateStr.isEmpty()
                          ? availDatePicker.getValue().format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
                          : "—" }
        };
        for (int i = 0; i < rows.length; i++) {
            Label l = new Label(rows[i][0]);
            l.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121; -fx-min-width: 80;");
            Label v = new Label(rows[i][1]);
            v.setStyle("-fx-text-fill: #424242;");
            info.add(l, 0, i); info.add(v, 1, i);
        }

        // ── Generate 30-min time slots (HH:mm internally) ──
        List<Integer> allSlotMins = new ArrayList<>();
        try {
            int openH  = Integer.parseInt(room.getOpenTime().split(":")[0]);
            int openM  = Integer.parseInt(room.getOpenTime().split(":")[1]);
            int closeH = Integer.parseInt(room.getCloseTime().split(":")[0]);
            int closeM = Integer.parseInt(room.getCloseTime().split(":")[1]);
            int cur = openH * 60 + openM, end = closeH * 60 + closeM;
            while (cur <= end) { allSlotMins.add(cur); cur += 30; }
        } catch (Exception ignored) {
            for (int h = 8; h <= 21; h++) { allSlotMins.add(h*60); allSlotMins.add(h*60+30); }
        }

        // ── Find already-booked ranges for this room on this date ──
        List<int[]> bookedRanges = new ArrayList<>();
        for (Booking b : fileService.loadAll()) {
            if (b.getRoomId().equals(room.getRoomId()) && b.getDate().equals(dateStr)) {
                try {
                    int bs = Integer.parseInt(b.getStartTime().split(":")[0]) * 60
                           + Integer.parseInt(b.getStartTime().split(":")[1]);
                    int be = Integer.parseInt(b.getEndTime().split(":")[0]) * 60
                           + Integer.parseInt(b.getEndTime().split(":")[1]);
                    bookedRanges.add(new int[]{bs, be});
                } catch (Exception ignored) {}
            }
        }

        // A start slot S is blocked if the minimum booking [S, S+30] overlaps any booked range
        java.util.function.Predicate<Integer> isBlocked = s ->
            bookedRanges.stream().anyMatch(r -> s < r[1] && s + 30 > r[0]);

        // ── Helper: convert minutes to "hh:mm AM/PM" display ──
        java.util.function.Function<Integer, String> toDisplay = mins -> {
            int h = mins / 60, m = mins % 60;
            String ampm = h < 12 ? "AM" : "PM";
            int display = h % 12; if (display == 0) display = 12;
            return String.format("%02d:%02d %s", display, m, ampm);
        };
        java.util.function.Function<Integer, String> toHHmm = mins ->
            String.format("%02d:%02d", mins / 60, mins % 60);

        // ── Shared cell factory: green = available, red = booked ──
        javafx.util.Callback<javafx.scene.control.ListView<String>, javafx.scene.control.ListCell<String>> colorCellFactory =
            lv -> new javafx.scene.control.ListCell<>() {
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) { setText(null); setStyle(""); return; }
                    setText(item);
                    if (item.endsWith("✕")) {
                        setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold; -fx-background-color: #fff5f5;");
                    } else {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold; -fx-background-color: #f1f8e9;");
                    }
                }
            };

        // ── Start time dropdown — exclude last slot and blocked slots ──
        ComboBox<String> startCombo = new ComboBox<>();
        List<Integer> startSlotMins = allSlotMins.subList(0, Math.max(1, allSlotMins.size() - 1));
        for (int s : startSlotMins) {
            String label = isBlocked.test(s) ? toDisplay.apply(s) + "  ✕" : toDisplay.apply(s);
            startCombo.getItems().add(label);
        }
        startCombo.setPromptText("Select start time");
        startCombo.setPrefWidth(180);
        startCombo.setCellFactory(colorCellFactory);
        startCombo.setButtonCell(colorCellFactory.call(null));

        // ── End time dropdown (updates when start changes) ──
        ComboBox<String> endCombo = new ComboBox<>();
        endCombo.setPromptText("Select end time");
        endCombo.setPrefWidth(180);
        endCombo.setDisable(true);
        endCombo.setCellFactory(colorCellFactory);
        endCombo.setButtonCell(colorCellFactory.call(null));

        startCombo.setOnAction(e -> {
            endCombo.getItems().clear();
            int idx = startCombo.getSelectionModel().getSelectedIndex();
            if (idx < 0) return;
            int startM = startSlotMins.get(idx);
            if (isBlocked.test(startM)) {
                endCombo.setDisable(true);
                return;
            }
            for (int slotM : allSlotMins) {
                int diff = slotM - startM;
                if (diff < 30 || diff > 120) continue;
                // End time is valid only if the range [startM, slotM] doesn't overlap a booking
                boolean rangeBlocked = bookedRanges.stream().anyMatch(r -> startM < r[1] && slotM > r[0]);
                if (!rangeBlocked) endCombo.getItems().add(toDisplay.apply(slotM));
            }
            endCombo.setDisable(endCombo.getItems().isEmpty());
            if (!endCombo.getItems().isEmpty()) endCombo.getSelectionModel().selectFirst();
        });

        javafx.scene.layout.GridPane timeGrid = new javafx.scene.layout.GridPane();
        timeGrid.setHgap(16); timeGrid.setVgap(10);
        timeGrid.setPadding(new javafx.geometry.Insets(4, 0, 4, 0));
        Label startLbl = new Label("Start Time");
        startLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121;");
        Label endLbl = new Label("End Time");
        endLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121;");
        Label hintLbl = new Label("Min 30 min · Max 2 hours");
        hintLbl.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 11px;");
        timeGrid.add(startLbl,  0, 0); timeGrid.add(startCombo, 1, 0);
        timeGrid.add(endLbl,    0, 1); timeGrid.add(endCombo,   1, 1);
        timeGrid.add(hintLbl,   1, 2);

        // ── Status label ──
        Label statusLbl = new Label();
        statusLbl.setWrapText(true);
        statusLbl.setStyle("-fx-font-size: 12px;");

        // ── Confirm button ──
        Button confirmBtn = new Button("Confirm Booking");
        confirmBtn.setPrefWidth(180);
        confirmBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        confirmBtn.setOnAction(e -> {
            int startIdx = startCombo.getSelectionModel().getSelectedIndex();
            String endDisplay = endCombo.getValue();
            if (startIdx < 0 || endDisplay == null) {
                statusLbl.setText("Please select start and end time.");
                statusLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 12px;"); return;
            }
            if (isBlocked.test(startSlotMins.get(startIdx))) {
                statusLbl.setText("That time slot is already booked. Please choose another.");
                statusLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 12px;"); return;
            }
            // Convert display back to HH:mm for storage
            String start = toHHmm.apply(startSlotMins.get(startIdx));
            // Find matching end slot from allSlotMins by display string
            String end = allSlotMins.stream()
                    .filter(m -> toDisplay.apply(m).equals(endDisplay))
                    .findFirst().map(toHHmm::apply).orElse(null);
            if (end == null) { statusLbl.setText("Invalid end time."); return; }
            String studentId = Session.getInstance().getCurrentUser().getId();
            confirmBtn.setDisable(true);
            statusLbl.setText("Submitting…");
            statusLbl.setStyle("-fx-text-fill: #424242; -fx-font-size: 12px;");
            Task<Booking> task = new Task<>() {
                @Override protected Booking call() throws Exception {
                    String ref = null;
                    if (mcp != null && mcp.isConnected()) {
                        Map<String, Object> args = new HashMap<>();
                        args.put("resourceId", room.getRoomId());
                        args.put("date",       dateStr);
                        args.put("startTime",  start);
                        args.put("endTime",    end);
                        args.put("studentId",  studentId);
                        ref = extractBookingRef(mcp.callTool("book_resource", args));
                    }
                    return fileService.save(studentId, room.getRoomId(), dateStr, start, end, ref);
                }
                @Override protected void succeeded() {
                    Booking confirmed = getValue();
                    onLoadBookings();
                    dialog.close();
                    Platform.runLater(() -> showBookingConfirmation(confirmed, room, start, end));
                }
                @Override protected void failed() {
                    statusLbl.setText("Failed: " + getException().getMessage());
                    statusLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 12px;");
                    confirmBtn.setDisable(false);
                }
            };
            new Thread(task, "book-room-popup").start();
        });

        // ── Cancel button ──
        Button cancelBtn = new Button("Cancel");
        cancelBtn.setPrefWidth(100);
        cancelBtn.setStyle("-fx-background-color: #f5f5f5; -fx-text-fill: #424242; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        cancelBtn.setOnAction(e -> dialog.close());

        javafx.scene.layout.HBox btnRow = new javafx.scene.layout.HBox(10, cancelBtn, confirmBtn);
        btnRow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        btnRow.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));

        javafx.scene.control.Separator sep = new javafx.scene.control.Separator();

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(14,
                header, info, sep, timeGrid, statusLbl, btnRow);
        root.setPadding(new javafx.geometry.Insets(28));
        root.setStyle("-fx-background-color: white;");
        root.setPrefWidth(400);

        dialog.setScene(new javafx.scene.Scene(root));
        dialog.showAndWait();
    }

    private void showBookingConfirmation(Booking booking, RoomInfo room, String start, String end) {
        Stage dialog = new Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Booking Confirmed");
        dialog.setResizable(false);

        // ── Checkmark icon ──
        Label icon = new Label("✓");
        icon.setStyle("-fx-font-size: 40px; -fx-text-fill: white; -fx-font-weight: bold;");
        javafx.scene.layout.StackPane iconCircle = new javafx.scene.layout.StackPane(icon);
        iconCircle.setPrefSize(72, 72);
        iconCircle.setStyle("-fx-background-color: #388e3c; -fx-background-radius: 50;");

        // ── Title ──
        Label title = new Label("Booking Confirmed!");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        Label subtitle = new Label("Your room has been successfully booked.");
        subtitle.setStyle("-fx-text-fill: #616161; -fx-font-size: 13px;");

        javafx.scene.layout.VBox titleBox = new javafx.scene.layout.VBox(4, title, subtitle);
        titleBox.setAlignment(javafx.geometry.Pos.CENTER);

        // ── Booking details card ──
        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(20); grid.setVgap(12);
        grid.setPadding(new javafx.geometry.Insets(16));
        grid.setStyle("-fx-background-color: #f9f9f9; -fx-background-radius: 8; " +
                "-fx-border-color: #e0e0e0; -fx-border-radius: 8;");

        String[][] details = {
            { "Booking Ref",  booking.getBookingRef() },
            { "Room",         booking.getRoomId() },
            { "Type",         room.getType() },
            { "Location",     room.getLocation() },
            { "Date",         booking.getDate() },
            { "Time",         toAmPm(start) + "  –  " + toAmPm(end) },
            { "Student ID",   booking.getStudentId() }
        };
        for (int i = 0; i < details.length; i++) {
            Label lbl = new Label(details[i][0]);
            lbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #424242; -fx-font-size: 12px; -fx-min-width: 100;");
            Label val = new Label(details[i][1]);
            val.setStyle("-fx-text-fill: #212121; -fx-font-size: 12px;");
            // Highlight the ref
            if (i == 0) val.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold; -fx-font-size: 12px;");
            grid.add(lbl, 0, i);
            grid.add(val, 1, i);
        }

        // ── Close button ──
        Button closeBtn = new Button("Close");
        closeBtn.setPrefWidth(140);
        closeBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        closeBtn.setOnAction(e -> dialog.close());
        javafx.scene.layout.HBox btnRow = new javafx.scene.layout.HBox(closeBtn);
        btnRow.setAlignment(javafx.geometry.Pos.CENTER);
        btnRow.setPadding(new javafx.geometry.Insets(4, 0, 0, 0));

        // ── Root ──
        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(16,
                iconCircle, titleBox, grid, btnRow);
        root.setAlignment(javafx.geometry.Pos.CENTER);
        root.setPadding(new javafx.geometry.Insets(32));
        root.setStyle("-fx-background-color: white;");
        root.setPrefWidth(420);

        dialog.setScene(new javafx.scene.Scene(root, 460, 480));
        dialog.showAndWait();
    }

    private void showBookingActionResult(String titleText, String subtitleText, String detail, boolean isUpdate) {
        Stage dialog = new Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle(titleText);
        dialog.setResizable(false);

        String iconChar  = isUpdate ? "✎" : "✓";
        String iconColor = isUpdate ? "#388e3c" : "#c62828";
        Label icon = new Label(iconChar);
        icon.setStyle("-fx-font-size: 34px; -fx-text-fill: white; -fx-font-weight: bold;");
        javafx.scene.layout.StackPane iconCircle = new javafx.scene.layout.StackPane(icon);
        iconCircle.setPrefSize(68, 68);
        iconCircle.setStyle("-fx-background-color: " + iconColor + "; -fx-background-radius: 50;");

        Label title = new Label(titleText);
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        Label subtitle = new Label(subtitleText);
        subtitle.setStyle("-fx-text-fill: #616161; -fx-font-size: 13px;");
        Label detailLbl = new Label(detail);
        detailLbl.setStyle("-fx-text-fill: " + iconColor + "; -fx-font-weight: bold; -fx-font-size: 13px;");

        javafx.scene.layout.VBox textBox = new javafx.scene.layout.VBox(6, title, subtitle, detailLbl);
        textBox.setAlignment(javafx.geometry.Pos.CENTER);

        Button closeBtn = new Button("Close");
        closeBtn.setPrefWidth(130);
        closeBtn.setStyle("-fx-background-color: " + iconColor + "; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        closeBtn.setOnAction(e -> dialog.close());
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

    private void showRoomDetails(RoomInfo room) {
        Stage dialog = new Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Room Details — " + room.getRoomId());
        dialog.setResizable(false);

        // ── Header bar ──
        Label title = new Label("Details");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        javafx.scene.layout.HBox header = new javafx.scene.layout.HBox(title);
        header.setAlignment(javafx.geometry.Pos.CENTER);
        header.setPadding(new javafx.geometry.Insets(0, 0, 8, 0));
        header.setStyle("-fx-border-color: transparent transparent #e0e0e0 transparent; -fx-border-width: 0 0 1 0;");

        // ── Info grid (2 columns) ──
        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(24);
        grid.setVgap(14);
        grid.setPadding(new javafx.geometry.Insets(8, 0, 8, 0));

        String[][] rows = {
            { "No.",           room.getRoomId() },
            { "Type",          room.getType() },
            { "Occupancy",     room.getCapacity() + " person(s)" },
            { "Location",      room.getLocation() },
            { "Booking Hours", room.getOpenTime() + " – " + room.getCloseTime() }
        };
        for (int i = 0; i < rows.length; i++) {
            Label lbl = new Label(rows[i][0]);
            lbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121; -fx-font-size: 13px; -fx-min-width: 120;");
            Label val = new Label(rows[i][1]);
            val.setStyle("-fx-text-fill: #424242; -fx-font-size: 13px;");
            grid.add(lbl, 0, i);
            grid.add(val, 1, i);
        }

        // ── Divider ──
        javafx.scene.control.Separator sep = new javafx.scene.control.Separator();

        // ── Photo ──
        Label photosLabel = new Label("Photos");
        photosLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #212121;");

        // Map room ID to photo filename: E7.01→E7_01.jpg, D9A.01→D9A01.jpg
        String photoName = switch (room.getRoomId()) {
            case "E7.01" -> "E7_01.jpg";
            case "E7.02" -> "E7_02.jpg";
            default -> room.getRoomId().replace(".", "") + ".jpg";
        };
        javafx.scene.image.Image img = null;
        try {
            // Check data/rooms/ first (agent-uploaded photos), then classpath
            java.io.File dataFile = new java.io.File("data/rooms/" + photoName);
            if (!dataFile.exists()) {
                // also try with underscore variant for IDs like D9A.01 → D9A_01
                String altName = photoName.replace(".", "_").replaceAll("_jpg$", ".jpg").replaceAll("_png$", ".png");
                dataFile = new java.io.File("data/rooms/" + altName);
            }
            if (dataFile.exists()) {
                img = new javafx.scene.image.Image(dataFile.toURI().toString());
            } else {
                var stream = getClass().getResourceAsStream("/com/beginsecure/ap_ga/rooms/" + photoName);
                if (stream != null) img = new javafx.scene.image.Image(stream);
            }
        } catch (Exception ignored) {}

        javafx.scene.Node photoNode;
        if (img != null) {
            javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(img);
            iv.setFitWidth(380);
            iv.setFitHeight(220);
            iv.setPreserveRatio(true);
            javafx.scene.layout.StackPane imgWrapper = new javafx.scene.layout.StackPane(iv);
            imgWrapper.setStyle("-fx-background-color: #f5f5f5; -fx-background-radius: 8;");
            imgWrapper.setPrefSize(380, 220);
            photoNode = imgWrapper;
        } else {
            javafx.scene.layout.StackPane ph = new javafx.scene.layout.StackPane();
            ph.setPrefSize(380, 200);
            ph.setStyle("-fx-background-color: #f5f5f5; -fx-border-color: #e0e0e0; " +
                    "-fx-border-radius: 8; -fx-background-radius: 8;");
            Label hint = new Label("Photo coming soon");
            hint.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 13px;");
            ph.getChildren().add(hint);
            photoNode = ph;
        }

        // ── Close button ──
        Button closeBtn = new Button("Close");
        closeBtn.setPrefWidth(120);
        closeBtn.setStyle("-fx-background-color: #424242; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        closeBtn.setOnAction(e -> dialog.close());
        javafx.scene.layout.HBox closeRow = new javafx.scene.layout.HBox(closeBtn);
        closeRow.setAlignment(javafx.geometry.Pos.CENTER);
        closeRow.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));

        // ── Root layout ──
        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(16,
                header, grid, sep, photosLabel, photoNode, closeRow);
        root.setPadding(new javafx.geometry.Insets(28));
        root.setAlignment(javafx.geometry.Pos.CENTER);
        root.setStyle("-fx-background-color: white;");
        root.setPrefWidth(440);

        dialog.setScene(new javafx.scene.Scene(root));
        dialog.showAndWait();
    }

    private void setupBookingsTable() {
        onLoadBookings();
    }

    private void setupFaqList() {
        faqListView.setItems(faqData);
        faqListView.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(FAQ faq, boolean empty) {
                super.updateItem(faq, empty);
                if (empty || faq == null) { setText(null); setGraphic(null); return; }
                Label q = new Label(faq.getQuestion());
                q.setWrapText(true);
                q.setStyle("-fx-text-fill: #212121; -fx-font-size: 13px;");
                q.setMaxWidth(220);
                setGraphic(q);
                setStyle("-fx-padding: 10 12 10 12; -fx-border-color: transparent transparent #f0f0f0 transparent; -fx-border-width: 0 0 1 0;");
            }
        });
        faqListView.getSelectionModel().selectedItemProperty().addListener((obs, old, sel) -> {
            if (sel != null) {
                faqAnswerQuestion.setText(sel.getQuestion());
                faqAnswerText.setText(sel.getAnswer());
            }
        });
        faqListView.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
        faqData.setAll(faqService.loadAll());
        if (!faqData.isEmpty()) {
            faqListView.getSelectionModel().selectFirst();
        }
    }

    private void setupChatList() {
        chatListView.setItems(chatData);
        chatListView.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(ChatMessage msg, boolean empty) {
                super.updateItem(msg, empty);
                setStyle("-fx-background-color: white; -fx-padding: 4 14 4 14;");
                if (empty || msg == null) { setGraphic(null); return; }

                boolean isUser = msg.getRole() == ChatMessage.Role.USER;

                Label bubble = new Label(msg.getContent());
                bubble.setWrapText(true);
                bubble.setMaxWidth(520);
                bubble.setStyle(isUser
                        ? "-fx-background-color: #c62828; -fx-text-fill: white; " +
                          "-fx-background-radius: 18 18 4 18; -fx-padding: 10 14 10 14; -fx-font-size: 13px;"
                        : "-fx-background-color: #eeeeee; -fx-text-fill: #212121; " +
                          "-fx-background-radius: 18 18 18 4; -fx-padding: 10 14 10 14; -fx-font-size: 13px;");

                HBox row = new HBox(bubble);
                row.setMaxWidth(Double.MAX_VALUE);
                if (isUser) {
                    row.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                } else {
                    row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                }
                setGraphic(row);
            }
        });
        // Welcome messages
        if (chatData.isEmpty()) {
            chatData.add(new ChatMessage(ChatMessage.Role.ASSISTANT, "👋  Hi! Welcome to the Room Booking Assistant."));
            chatData.add(new ChatMessage(ChatMessage.Role.ASSISTANT, "Ask me anything about booking a room, availability, facilities, or campus policies."));
        }
        chatInputField.setOnAction(e -> onSendChat());
    }

    // ════════════════════════════════════════════════════════════════════
    // Parsing helpers
    // ════════════════════════════════════════════════════════════════════

    private static final Set<String> BOOKABLE_TYPES = Set.of("discussion_room", "group_study_room");

    /**
     * Parses the full facilities.txt text (from campus://facilities resource) into RoomInfo rows,
     * keeping only discussion rooms and group study rooms.
     *
     * Lines look like: "D9A.01  | discussion_room  | 6  | D  | 08:00 | 21:00"
     */
    private List<RoomInfo> parseFacilitiesText(String text) {
        List<RoomInfo> rooms = new ArrayList<>();
        if (text == null || text.isBlank()) return rooms;
        Pattern p = Pattern.compile(
                "^([A-Za-z0-9.\\-]+)\\s*\\|\\s*(\\S+)\\s*\\|\\s*(\\d+)\\s*\\|\\s*(\\S+)\\s*\\|\\s*(\\S+)\\s*\\|\\s*(\\S+)");
        for (String line : text.split("\\r?\\n")) {
            Matcher m = p.matcher(line.strip());
            if (!m.find()) continue;
            String type = m.group(2).toLowerCase();
            if (!BOOKABLE_TYPES.contains(type)) continue;
            rooms.add(new RoomInfo(
                    m.group(1),
                    formatType(type),
                    Integer.parseInt(m.group(3)),
                    buildingToLocation(m.group(4)),
                    m.group(5),   // open time
                    m.group(6),   // close time
                    "Free"
            ));
        }
        return rooms;
    }

    /**
     * Parses the plain-text response from the MCP check_room_availability tool.
     *
     * Each room line looks like:
     *   "  KA-P1   study_pod        cap 2   LIB   -> free"
     */
    private List<RoomInfo> parseRoomAvailability(JsonNode result) {
        List<RoomInfo> rooms = new ArrayList<>();
        if (result == null) return rooms;

        // Extract the text block from content[0].text
        String text = "";
        JsonNode content = result.has("content") ? result.get("content") : result;
        if (content.isArray() && content.size() > 0) {
            text = content.get(0).path("text").asText("");
        } else if (content.isTextual()) {
            text = content.asText();
        }

        // Parse each room line: "  ID   TYPE   cap N   BLDG   -> STATUS"
        for (String line : text.split("\\r?\\n")) {
            line = line.strip();
            if (line.isBlank() || line.startsWith("Availability")) continue;

            // Split on "->"
            String[] parts = line.split("->", 2);
            if (parts.length < 2) continue;

            String statusRaw = parts[1].strip();
            String status = statusRaw.equalsIgnoreCase("free") ? "Free" : "Booked";

            // Left part: "ID   TYPE   cap N   BLDG"
            String left = parts[0].strip();
            // Find "cap N" to split out capacity and building
            Matcher m = Pattern.compile("^(\\S+)\\s+(.+?)\\s+cap\\s+(\\d+)\\s+(\\S+)\\s*$")
                    .matcher(left);
            if (!m.matches()) continue;

            String roomId   = m.group(1);
            String typeRaw  = m.group(2).strip();
            int    capacity = Integer.parseInt(m.group(3));
            String bldgCode = m.group(4);

            rooms.add(new RoomInfo(roomId, formatType(typeRaw), capacity,
                    buildingToLocation(bldgCode), "", "", status));
        }
        return rooms;
    }

    /** Converts underscore_type to Title Case (e.g. "study_pod" → "Study Pod"). */
    private String formatType(String raw) {
        if (raw == null || raw.isBlank()) return raw;
        StringBuilder sb = new StringBuilder();
        for (String word : raw.replace('_', ' ').split(" ")) {
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)))
                  .append(word.substring(1).toLowerCase())
                  .append(' ');
            }
        }
        return sb.toString().strip();
    }

    /** Maps MCP building codes to friendly location names. */
    private String buildingToLocation(String code) {
        if (code == null) return "";
        return switch (code.toUpperCase()) {
            case "LIB" -> "Library";
            case "OUT" -> "Outdoor";
            case "D"   -> "Block D";
            case "E"   -> "Block E";
            case "LAB" -> "Computer Lab";
            default    -> code;
        };
    }

    private String extractBookingRef(JsonNode result) {
        if (result == null) return null;
        JsonNode content = result.has("content") ? result.get("content") : result;
        if (content.isArray() && content.size() > 0) {
            String text = content.get(0).path("text").asText("");
            try {
                JsonNode p = mapper.readTree(text);
                if (p.has("bookingRef")) return p.get("bookingRef").asText();
                if (p.has("reference"))  return p.get("reference").asText();
                if (p.has("ref"))        return p.get("ref").asText();
            } catch (Exception ignored) {}
            if (!text.isBlank() && text.length() < 50) return text.strip();
        }
        return null;
    }

    private String extractTextFromMcpResult(JsonNode result) {
        if (result == null) return "";
        JsonNode content = result.has("content") ? result.get("content") : result;
        StringBuilder sb = new StringBuilder();
        if (content.isArray()) for (JsonNode item : content) sb.append(item.path("text").asText(""));
        return sb.toString().strip();
    }

    private void setStatus(String msg, boolean ok) {
        Platform.runLater(() -> {
            mcpStatusDot.setText(ok ? "●" : "○");
            mcpStatusDot.setStyle(ok ? "-fx-text-fill: #4caf50; -fx-font-size: 13px;"
                    : "-fx-text-fill: #c62828; -fx-font-size: 13px;");
            bottomStatusLabel.setText(msg);
        });
    }

    private void addChatMessage(ChatMessage msg) {
        Platform.runLater(() -> {
            chatData.add(msg);
            chatListView.scrollTo(chatData.size() - 1);
        });
    }
}
