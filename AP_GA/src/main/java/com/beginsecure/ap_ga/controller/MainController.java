package com.beginsecure.ap_ga.controller;

import com.beginsecure.ap_ga.MainApplication;
import com.beginsecure.ap_ga.model.Booking;
import com.beginsecure.ap_ga.model.ChatMessage;
import com.beginsecure.ap_ga.model.RoomInfo;
import com.beginsecure.ap_ga.service.BookingFileService;
import com.beginsecure.ap_ga.service.LlmService;
import com.beginsecure.ap_ga.service.McpClientService;
import com.beginsecure.ap_ga.service.RagService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * Main MVC controller — drives all four tabs (Availability, Booking, My Bookings, Campus AI).
 *
 * All network calls (MCP + LLM) run on background threads via {@link Task} so
 * the JavaFX UI thread is never blocked.
 */
public class MainController implements Initializable {

    // ---- Header -------------------------------------------------------
    @FXML private Label statusLabel;
    @FXML private Label mcpStatusDot;
    @FXML private Button connectBtn;

    // ---- Availability tab ---------------------------------------------
    @FXML private DatePicker availDatePicker;
    @FXML private TextField buildingField;
    @FXML private Button checkAvailBtn;
    @FXML private TableView<RoomInfo> availTable;
    @FXML private TableColumn<RoomInfo, String> colRoomId;
    @FXML private TableColumn<RoomInfo, String> colBuilding;
    @FXML private TableColumn<RoomInfo, Integer> colCapacity;
    @FXML private TableColumn<RoomInfo, String> colFacilities;
    @FXML private TableColumn<RoomInfo, String> colStatus;
    @FXML private Label availStatusLabel;

    // ---- Book Room tab ------------------------------------------------
    @FXML private TextField bookRoomIdField;
    @FXML private TextField bookStudentIdField;
    @FXML private DatePicker bookDatePicker;
    @FXML private TextField bookStartField;
    @FXML private TextField bookEndField;
    @FXML private Button bookBtn;
    @FXML private Label bookResultLabel;

    // ---- My Bookings tab ----------------------------------------------
    @FXML private TextField myStudentIdField;
    @FXML private Button loadBookingsBtn;
    @FXML private TableView<Booking> bookingsTable;
    @FXML private TableColumn<Booking, String> bColRef;
    @FXML private TableColumn<Booking, String> bColRoom;
    @FXML private TableColumn<Booking, String> bColDate;
    @FXML private TableColumn<Booking, String> bColStart;
    @FXML private TableColumn<Booking, String> bColEnd;

    // ---- Campus AI tab ------------------------------------------------
    @FXML private ListView<ChatMessage> chatListView;
    @FXML private TextField chatInputField;
    @FXML private Button sendChatBtn;
    @FXML private Label chatStatusLabel;

    // ---- Services (instantiated lazily after connect) -----------------
    private McpClientService mcp;
    private final RagService rag            = new RagService();
    private final LlmService llm            = new LlmService(MainApplication.GEMINI_API_KEY);
    private final BookingFileService fileService = new BookingFileService();
    private final ObjectMapper mapper        = new ObjectMapper();

    /** System prompt fetched from the campus_assistant MCP prompt (cached). */
    private String cachedSystemPrompt = null;

    /** Campus facilities text loaded from the MCP resource (cached). */
    private String cachedFacilitiesText = null;

    private final ObservableList<RoomInfo> availData  = FXCollections.observableArrayList();
    private final ObservableList<Booking>  bookings   = FXCollections.observableArrayList();
    private final ObservableList<ChatMessage> chatData = FXCollections.observableArrayList();

    // -------------------------------------------------------------------------
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupAvailabilityTable();
        setupBookingsTable();
        setupChatList();

        availDatePicker.setValue(LocalDate.now().plusDays(1));
        bookDatePicker.setValue(LocalDate.now().plusDays(1));

        setStatus("Not connected to MCP server.", false);
    }

    // =========================================================================
    // Header
    // =========================================================================

    @FXML
    private void onConnect() {
        connectBtn.setDisable(true);
        setStatus("Connecting to MCP server…", false);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                mcp = new McpClientService(MainApplication.MCP_SERVER_URL);
                mcp.connect();

                // Pre-load the campus_assistant system prompt
                try {
                    JsonNode pr = mcp.getPrompt("campus_assistant",
                            Map.of("topic", "room booking and campus facilities"));
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode msg : pr.path("messages")) {
                        sb.append(msg.path("content").path("text").asText("")).append("\n");
                    }
                    cachedSystemPrompt = sb.toString().strip();
                } catch (Exception e) {
                    cachedSystemPrompt = "You are a helpful campus assistant.";
                }

                // Pre-load campus facilities resource
                try {
                    JsonNode res = mcp.readResource("campus://facilities");
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode c : res.path("contents")) {
                        sb.append(c.path("text").asText("")).append("\n");
                    }
                    cachedFacilitiesText = sb.toString().strip();
                } catch (Exception e) {
                    cachedFacilitiesText = "";
                }

                return null;
            }

            @Override
            protected void succeeded() {
                setStatus("Connected to MCP server at " + MainApplication.MCP_SERVER_URL, true);
                connectBtn.setText("Reconnect");
                connectBtn.setDisable(false);
                checkAvailBtn.setDisable(false);
                bookBtn.setDisable(false);
                sendChatBtn.setDisable(false);
                chatStatusLabel.setText("RAG loaded: " + rag.chunkCount() + " chunks from knowledge base.");
            }

            @Override
            protected void failed() {
                setStatus("Connection failed: " + getException().getMessage(), false);
                connectBtn.setDisable(false);
            }
        };

        new Thread(task, "mcp-connect").start();
    }

    // =========================================================================
    // Availability Tab
    // =========================================================================

    @FXML
    private void onCheckAvailability() {
        if (!assertConnected()) return;

        LocalDate date = availDatePicker.getValue();
        if (date == null) {
            availStatusLabel.setText("Please select a date.");
            return;
        }

        String dateStr = date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        String building = buildingField.getText().strip();

        checkAvailBtn.setDisable(true);
        availStatusLabel.setText("Querying MCP server…");
        availData.clear();

        Task<List<RoomInfo>> task = new Task<>() {
            @Override
            protected List<RoomInfo> call() throws Exception {
                Map<String, Object> args = new HashMap<>();
                args.put("date", dateStr);
                if (!building.isEmpty()) args.put("building", building);

                JsonNode result = mcp.callTool("check_room_availability", args);
                return parseRoomAvailability(result);
            }

            @Override
            protected void succeeded() {
                List<RoomInfo> rooms = getValue();
                availData.setAll(rooms);
                availStatusLabel.setText("Found " + rooms.size() + " room(s) for " + dateStr + ".");
                checkAvailBtn.setDisable(false);
            }

            @Override
            protected void failed() {
                availStatusLabel.setText("Error: " + getException().getMessage());
                checkAvailBtn.setDisable(false);
            }
        };

        new Thread(task, "check-availability").start();
    }

    private List<RoomInfo> parseRoomAvailability(JsonNode result) {
        List<RoomInfo> rooms = new ArrayList<>();
        if (result == null) return rooms;

        // The MCP result content is usually an array of text/json items
        JsonNode content = result.has("content") ? result.get("content") : result;
        if (content.isArray()) {
            for (JsonNode item : content) {
                String text = item.path("text").asText("");
                if (!text.isBlank()) {
                    // Try to parse as JSON array first
                    try {
                        JsonNode parsed = mapper.readTree(text);
                        if (parsed.isArray()) {
                            for (JsonNode room : parsed) {
                                rooms.add(roomFromNode(room));
                            }
                        } else if (parsed.isObject()) {
                            rooms.add(roomFromNode(parsed));
                        }
                    } catch (Exception ignored) {
                        // Plain text fallback — create a descriptive RoomInfo
                        rooms.add(new RoomInfo("—", "—", 0, text.substring(0, Math.min(60, text.length())), "", "", "—"));
                    }
                }
            }
        } else if (content.isObject()) {
            rooms.add(roomFromNode(content));
        }
        return rooms;
    }

    private RoomInfo roomFromNode(JsonNode n) {
        return new RoomInfo(
                n.path("roomId").asText(n.path("id").asText("?")),
                n.path("building").asText("?"),
                n.path("capacity").asInt(0),
                n.path("facilities").asText(n.path("equipment").asText("")),
                "", "",
                n.path("status").asText(n.path("available").asBoolean(true) ? "Free" : "Booked")
        );
    }

    // =========================================================================
    // Book Room Tab
    // =========================================================================

    @FXML
    private void onBookRoom() {
        if (!assertConnected()) return;

        String roomId    = bookRoomIdField.getText().strip();
        String studentId = bookStudentIdField.getText().strip();
        LocalDate date   = bookDatePicker.getValue();
        String start     = bookStartField.getText().strip();
        String end       = bookEndField.getText().strip();

        // Validation
        if (roomId.isEmpty() || studentId.isEmpty() || date == null
                || start.isEmpty() || end.isEmpty()) {
            showBookResult("All fields are required.", false);
            return;
        }
        if (!start.matches("\\d{2}:\\d{2}") || !end.matches("\\d{2}:\\d{2}")) {
            showBookResult("Time must be in HH:MM format (e.g. 09:00).", false);
            return;
        }

        String dateStr = date.format(DateTimeFormatter.ISO_LOCAL_DATE);

        bookBtn.setDisable(true);
        showBookResult("Submitting booking…", false);

        Task<Booking> task = new Task<>() {
            @Override
            protected Booking call() throws Exception {
                Map<String, Object> args = new HashMap<>();
                args.put("resourceId", roomId);
                args.put("date",       dateStr);
                args.put("startTime",  start);
                args.put("endTime",    end);
                args.put("studentId",  studentId);

                JsonNode result = mcp.callTool("book_resource", args);

                // Extract booking reference from MCP response
                String ref = extractBookingRef(result);
                return fileService.save(studentId, roomId, dateStr, start, end, ref);
            }

            @Override
            protected void succeeded() {
                Booking saved = getValue();
                showBookResult("Booking confirmed! Reference: " + saved.getBookingRef(), true);
                bookBtn.setDisable(false);
                clearBookForm();
            }

            @Override
            protected void failed() {
                showBookResult("Booking failed: " + getException().getMessage(), false);
                bookBtn.setDisable(false);
            }
        };

        new Thread(task, "book-room").start();
    }

    private String extractBookingRef(JsonNode result) {
        if (result == null) return null;
        JsonNode content = result.has("content") ? result.get("content") : result;
        if (content.isArray() && content.size() > 0) {
            String text = content.get(0).path("text").asText("");
            try {
                JsonNode parsed = mapper.readTree(text);
                if (parsed.has("bookingRef")) return parsed.get("bookingRef").asText();
                if (parsed.has("reference"))  return parsed.get("reference").asText();
                if (parsed.has("ref"))        return parsed.get("ref").asText();
            } catch (Exception ignored) {}
            // Treat the whole text as ref if it looks like one
            if (!text.isBlank() && text.length() < 50) return text.strip();
        }
        return null;
    }

    private void showBookResult(String msg, boolean success) {
        bookResultLabel.setText(msg);
        bookResultLabel.getStyleClass().removeAll("success-label", "error-label");
        bookResultLabel.getStyleClass().add(success ? "success-label" : "error-label");
    }

    private void clearBookForm() {
        bookRoomIdField.clear();
        bookStudentIdField.clear();
        bookStartField.clear();
        bookEndField.clear();
    }

    // =========================================================================
    // My Bookings Tab
    // =========================================================================

    @FXML
    private void onLoadBookings() {
        String sid = myStudentIdField.getText().strip();
        Task<List<Booking>> task = new Task<>() {
            @Override
            protected List<Booking> call() {
                return fileService.findByStudentId(sid);
            }

            @Override
            protected void succeeded() {
                bookings.setAll(getValue());
                if (bookings.isEmpty()) {
                    bookingsTable.setPlaceholder(new Label("No bookings found."));
                }
            }

            @Override
            protected void failed() {
                bookingsTable.setPlaceholder(new Label("Error: " + getException().getMessage()));
            }
        };
        new Thread(task, "load-bookings").start();
    }

    // =========================================================================
    // Campus AI Chat Tab
    // =========================================================================

    @FXML
    private void onSendChat() {
        String question = chatInputField.getText().strip();
        if (question.isEmpty()) return;

        chatInputField.clear();
        addChatMessage(new ChatMessage(ChatMessage.Role.USER, question));
        sendChatBtn.setDisable(true);

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                // Step 1: local RAG retrieval
                String localContext = rag.retrieve(question, 3);

                // Step 2: augment with MCP search_campus_info if connected
                String mcpContext = "";
                if (mcp != null && mcp.isConnected()) {
                    try {
                        JsonNode res = mcp.callTool("search_campus_info",
                                Map.of("query", question, "topK", 3));
                        mcpContext = extractTextFromMcpResult(res);
                    } catch (Exception ignored) {}
                }

                // Combine contexts (local first, MCP second)
                String context = localContext
                        + (mcpContext.isBlank() ? "" : "\n\n" + mcpContext);

                // Append cached facilities text for richer grounding
                if (cachedFacilitiesText != null && !cachedFacilitiesText.isBlank()) {
                    context = cachedFacilitiesText + "\n\n" + context;
                }

                // Step 3: call LLM
                return llm.ask(cachedSystemPrompt, context, question);
            }

            @Override
            protected void succeeded() {
                addChatMessage(new ChatMessage(ChatMessage.Role.ASSISTANT, getValue()));
                sendChatBtn.setDisable(false);
                chatInputField.requestFocus();
            }

            @Override
            protected void failed() {
                addChatMessage(new ChatMessage(ChatMessage.Role.ASSISTANT,
                        "Error: " + getException().getMessage()));
                sendChatBtn.setDisable(false);
            }
        };

        new Thread(task, "llm-chat").start();
    }

    private String extractTextFromMcpResult(JsonNode result) {
        if (result == null) return "";
        JsonNode content = result.has("content") ? result.get("content") : result;
        StringBuilder sb = new StringBuilder();
        if (content.isArray()) {
            for (JsonNode item : content) {
                sb.append(item.path("text").asText(""));
            }
        }
        return sb.toString().strip();
    }

    private void addChatMessage(ChatMessage msg) {
        Platform.runLater(() -> {
            chatData.add(msg);
            chatListView.scrollTo(chatData.size() - 1);
        });
    }

    // =========================================================================
    // Table setup helpers
    // =========================================================================

    private void setupAvailabilityTable() {
        colRoomId.setCellValueFactory(new PropertyValueFactory<>("roomId"));
        colBuilding.setCellValueFactory(new PropertyValueFactory<>("building"));
        colCapacity.setCellValueFactory(new PropertyValueFactory<>("capacity"));
        colFacilities.setCellValueFactory(new PropertyValueFactory<>("facilities"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); return; }
                setText(item);
                setStyle("Available".equalsIgnoreCase(item)
                        ? "-fx-text-fill: #2e7d32; -fx-font-weight: bold;"
                        : "-fx-text-fill: #c62828; -fx-font-weight: bold;");
            }
        });
        availTable.setItems(availData);
        availTable.setPlaceholder(new Label("Select a date and click 'Check Availability'."));

        // Double-click an available room to pre-fill the Book Room tab
        availTable.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                RoomInfo sel = availTable.getSelectionModel().getSelectedItem();
                if (sel != null) bookRoomIdField.setText(sel.getRoomId());
            }
        });
    }

    private void setupBookingsTable() {
        bColRef.setCellValueFactory(new PropertyValueFactory<>("bookingRef"));
        bColRoom.setCellValueFactory(new PropertyValueFactory<>("roomId"));
        bColDate.setCellValueFactory(new PropertyValueFactory<>("date"));
        bColStart.setCellValueFactory(new PropertyValueFactory<>("startTime"));
        bColEnd.setCellValueFactory(new PropertyValueFactory<>("endTime"));
        bookingsTable.setItems(bookings);
        bookingsTable.setPlaceholder(new Label("Enter your Student ID and click 'Load Bookings'."));
    }

    private void setupChatList() {
        chatListView.setItems(chatData);
        chatListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(ChatMessage msg, boolean empty) {
                super.updateItem(msg, empty);
                if (empty || msg == null) { setGraphic(null); return; }

                boolean isUser = msg.getRole() == ChatMessage.Role.USER;
                Text prefix = new Text(msg.getDisplayPrefix());
                prefix.setStyle(isUser ? "-fx-fill: #1565c0; -fx-font-weight: bold;"
                        : "-fx-fill: #2e7d32; -fx-font-weight: bold;");
                Text body = new Text(msg.getContent());
                body.setWrappingWidth(700);
                body.setStyle(isUser ? "-fx-fill: #0d47a1;" : "-fx-fill: #1b5e20;");

                TextFlow tf = new TextFlow(prefix, body);
                tf.setMaxWidth(720);
                setGraphic(tf);
                setStyle(isUser ? "-fx-background-color: #e3f2fd; -fx-padding: 6 8 6 8;"
                        : "-fx-background-color: #e8f5e9; -fx-padding: 6 8 6 8;");
            }
        });

        // Enter key sends message
        chatInputField.setOnAction(e -> onSendChat());
    }

    // =========================================================================
    // Utility
    // =========================================================================

    private boolean assertConnected() {
        if (mcp == null || !mcp.isConnected()) {
            setStatus("Not connected — click 'Connect to MCP' first.", false);
            return false;
        }
        return true;
    }

    private void setStatus(String msg, boolean ok) {
        Platform.runLater(() -> {
            statusLabel.setText(msg);
            mcpStatusDot.setText(ok ? "●" : "○");
            mcpStatusDot.setStyle(ok ? "-fx-text-fill: #2e7d32;" : "-fx-text-fill: #c62828;");
        });
    }
}
