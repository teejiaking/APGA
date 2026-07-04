package com.beginsecure.ap_ga.controller;

import com.beginsecure.ap_ga.MainApplication;
import com.beginsecure.ap_ga.model.Booking;
import com.beginsecure.ap_ga.model.FAQ;
import com.beginsecure.ap_ga.model.Room;
import com.beginsecure.ap_ga.model.Session;
import com.beginsecure.ap_ga.service.BookingFileService;
import com.beginsecure.ap_ga.service.CancellationFileService;
import com.beginsecure.ap_ga.service.FaqFileService;
import com.beginsecure.ap_ga.service.RoomFileService;
import com.beginsecure.ap_ga.service.UserFileService;
import com.beginsecure.ap_ga.model.User;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.ResourceBundle;

public class AgentController implements Initializable {

    // ── Header ──────────────────────────────────────────────────────────
    @FXML private Label agentNameLabel;
    @FXML private Label bottomStatusLabel;

    // ── Room tab ────────────────────────────────────────────────────────
    @FXML private TextField newRoomIdField;
    @FXML private ComboBox<String> newBuildingField;
    @FXML private ComboBox<String> newCapacityField;
    @FXML private ComboBox<String> newFacilitiesField;
    @FXML private TextField photoPathLabel;
    @FXML private Label     roomFormStatus;

    private File selectedPhotoFile;
    @FXML private TableView<Room>         roomTable;
    @FXML private TableColumn<Room,String> rColId;
    @FXML private TableColumn<Room,String> rColBuilding;
    @FXML private TableColumn<Room,Integer> rColCapacity;
    @FXML private TableColumn<Room,String> rColFacilities;
    @FXML private Label     roomTableStatus;

    // ── FAQ tab ─────────────────────────────────────────────────────────
    @FXML private TextField newFaqQuestionField;
    @FXML private TextArea  newFaqAnswerField;
    @FXML private Label     faqFormStatus;
    @FXML private VBox      faqCardsBox;
    @FXML private Label     faqTableStatus;

    // ── Booking tab ──────────────────────────────────────────────────────
    @FXML private TextField bookingSearchField;
    @FXML private VBox      bookingCardsBox;
    @FXML private Label     bookingCountLabel;

    private final RoomFileService         roomService         = new RoomFileService();
    private final FaqFileService          faqService          = new FaqFileService();
    private final BookingFileService      bookingService      = new BookingFileService();
    private final UserFileService         userService         = new UserFileService();
    private final CancellationFileService cancellationService = new CancellationFileService();

    private List<Booking> allBookings = new java.util.ArrayList<>();

    private final ObservableList<Room> roomData = FXCollections.observableArrayList();

    // ════════════════════════════════════════════════════════════════════
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        agentNameLabel.setText("Agent: " + Session.getInstance().getCurrentUser().getName());
        setupRoomFormDropdowns();
        setupRoomTable();
        refreshRooms();
        refreshFaqs();
        onRefreshBookings();
    }

    // ════════════════════════════════════════════════════════════════════
    // Room management
    // ════════════════════════════════════════════════════════════════════

    private void setupRoomFormDropdowns() {
        newBuildingField.setItems(FXCollections.observableArrayList(
                "Library Block A", "Library Block B", "Library Block C"));
        newBuildingField.getSelectionModel().selectFirst();

        newCapacityField.setItems(FXCollections.observableArrayList(
                "4", "6", "8", "10", "12", "15", "20"));
        newCapacityField.getSelectionModel().selectFirst();

        newFacilitiesField.setItems(FXCollections.observableArrayList(
                "Whiteboard",
                "Projector",
                "TV Screen",
                "Whiteboard; Projector",
                "Whiteboard; TV Screen",
                "Projector; TV Screen",
                "Whiteboard; Projector; TV Screen"));
        newFacilitiesField.getSelectionModel().selectFirst();

        refreshAutoRoomId();
    }

    private void refreshAutoRoomId() {
        List<Room> existing = roomService.loadAll();
        int next = existing.stream()
                .filter(r -> r.getRoomId().startsWith("DR-"))
                .mapToInt(r -> { try { return Integer.parseInt(r.getRoomId().substring(3)); } catch (Exception e) { return 0; } })
                .max().orElse(0) + 1;
        newRoomIdField.setText(String.format("DR-%02d", next));
    }

    @FXML
    private void onAddRoom() {
        String id         = newRoomIdField.getText().strip();
        String building   = newBuildingField.getValue();
        String capStr     = newCapacityField.getValue();
        String facilities = newFacilitiesField.getValue();

        if (id.isEmpty() || building == null || capStr == null) {
            setRoomFormStatus("Please select building and capacity.", false);
            return;
        }
        int cap = Integer.parseInt(capStr);

        try {
            roomService.add(new Room(id, building, cap, facilities == null ? "" : facilities));
            if (selectedPhotoFile != null) {
                String ext = selectedPhotoFile.getName().contains(".")
                        ? selectedPhotoFile.getName().substring(selectedPhotoFile.getName().lastIndexOf('.'))
                        : ".jpg";
                Path dest = Path.of("data", "rooms", id.replace(".", "_") + ext);
                Files.createDirectories(dest.getParent());
                Files.copy(selectedPhotoFile.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
            }
            photoPathLabel.clear();
            selectedPhotoFile = null;
            setRoomFormStatus("Room " + id + " added.", true);
            refreshRooms();
            refreshAutoRoomId();
        } catch (IllegalArgumentException ex) {
            setRoomFormStatus(ex.getMessage(), false);
        } catch (IOException ex) {
            setRoomFormStatus("Room added but photo failed: " + ex.getMessage(), false);
        }
    }

    @FXML
    private void onBrowsePhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Room Photo");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png"));
        File file = chooser.showOpenDialog(photoPathLabel.getScene().getWindow());
        if (file != null) {
            selectedPhotoFile = file;
            photoPathLabel.setText(file.getName());
        }
    }

    @FXML
    private void onDeleteRoom() {
        Room sel = roomTable.getSelectionModel().getSelectedItem();
        if (sel == null) { roomTableStatus.setText("Select a room to delete."); return; }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete room " + sel.getRoomId() + "?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Confirm Delete");
        confirm.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.YES) {
                roomService.delete(sel.getRoomId());
                refreshRooms();
                roomTableStatus.setText("Room deleted.");
            }
        });
    }

    // ════════════════════════════════════════════════════════════════════
    // FAQ management
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onAddFaq() {
        String question = newFaqQuestionField.getText().strip();
        String answer   = newFaqAnswerField.getText().strip();
        if (question.isEmpty() || answer.isEmpty()) {
            faqFormStatus.setText("Question and answer are required.");
            faqFormStatus.setStyle("-fx-text-fill: #c62828;");
            return;
        }
        faqService.add(question, answer);
        newFaqQuestionField.clear();
        newFaqAnswerField.clear();
        faqFormStatus.setText("FAQ added.");
        faqFormStatus.setStyle("-fx-text-fill: #388e3c;");
        refreshFaqs();
    }

    private void deleteFaq(FAQ faq) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete this FAQ?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText(faq.getQuestion());
        confirm.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.YES) {
                faqService.delete(faq.getId());
                refreshFaqs();
                faqTableStatus.setText("FAQ deleted.");
            }
        });
    }

    // ════════════════════════════════════════════════════════════════════
    // Booking management
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onRefreshBookings() {
        allBookings = bookingService.loadAll();
        // Sort: most recent date first
        allBookings.sort((a, b) -> b.getDate().compareTo(a.getDate()));
        renderBookingCards(allBookings);
    }

    @FXML
    private void onSearchBookings() {
        String q = bookingSearchField.getText().strip().toLowerCase();
        if (q.isBlank()) { renderBookingCards(allBookings); return; }
        java.util.Map<String, String> nameMap = buildUserNameMap();
        List<Booking> filtered = allBookings.stream()
                .filter(b -> b.getStudentId().toLowerCase().contains(q)
                        || b.getRoomId().toLowerCase().contains(q)
                        || b.getBookingRef().toLowerCase().contains(q)
                        || nameMap.getOrDefault(b.getStudentId(), "").toLowerCase().contains(q))
                .collect(java.util.stream.Collectors.toList());
        renderBookingCards(filtered);
    }

    private java.util.Map<String, String> buildUserNameMap() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        for (User u : userService.loadAll()) map.put(u.getId(), u.getName());
        return map;
    }

    private void renderBookingCards(List<Booking> bookings) {
        bookingCardsBox.getChildren().clear();
        bookingCountLabel.setText(bookings.size() + " booking(s)");
        java.util.Map<String, String> nameMap = buildUserNameMap();

        for (Booking b : bookings) {
            // Left accent bar
            javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
            accent.setPrefWidth(4);
            accent.setStyle("-fx-background-color: #c62828; -fx-background-radius: 4 0 0 4;");

            // Ref badge
            Label ref = new Label(b.getBookingRef());
            ref.setStyle("-fx-background-color: #fff0f0; -fx-text-fill: #c62828; " +
                    "-fx-font-weight: bold; -fx-font-size: 11px; -fx-background-radius: 4; -fx-padding: 2 6 2 6;");

            // Info labels
            Label room = new Label("Room: " + b.getRoomId());
            room.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #212121;");
            String studentName = nameMap.getOrDefault(b.getStudentId(), "Unknown");
            Label student = new Label("Student: " + studentName + "  (" + b.getStudentId() + ")");
            student.setStyle("-fx-text-fill: #424242; -fx-font-size: 12px;");
            Label datetime = new Label(b.getDate() + "   " + toAmPm(b.getStartTime()) + " – " + toAmPm(b.getEndTime()));
            datetime.setStyle("-fx-text-fill: #757575; -fx-font-size: 12px;");

            VBox info = new VBox(4, ref, room, student, datetime);
            HBox.setHgrow(info, Priority.ALWAYS);

            // Cancel button
            Button cancelBtn = new Button("Cancel Booking");
            cancelBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                    "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 14 8 14;");
            cancelBtn.setOnAction(e -> showCancelReasonDialog(b, "AGENT"));

            HBox card = new HBox(0, accent);
            HBox inner = new HBox(12, info, cancelBtn);
            inner.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            inner.setPadding(new javafx.geometry.Insets(12, 14, 12, 14));
            HBox.setHgrow(inner, Priority.ALWAYS);
            card.getChildren().add(inner);
            card.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                    "-fx-border-color: #e0e0e0; -fx-border-radius: 8;");
            bookingCardsBox.getChildren().add(card);
        }

        if (bookings.isEmpty()) {
            Label empty = new Label("No bookings found.");
            empty.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 13px;");
            bookingCardsBox.getChildren().add(empty);
        }
    }

    private String toAmPm(String hhmm) {
        try {
            int h = Integer.parseInt(hhmm.split(":")[0]);
            int m = Integer.parseInt(hhmm.split(":")[1]);
            int dh = h % 12; if (dh == 0) dh = 12;
            return String.format("%02d:%02d %s", dh, m, h < 12 ? "AM" : "PM");
        } catch (Exception e) { return hhmm; }
    }

    private void showCancelReasonDialog(Booking booking, String cancelledBy) {
        javafx.stage.Stage dialog = new javafx.stage.Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle("Cancel Booking");
        dialog.setResizable(false);

        Label title = new Label("Cancel Booking");
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        Label sub = new Label("Booking: " + booking.getBookingRef());
        sub.setStyle("-fx-text-fill: #616161; -fx-font-size: 12px;");

        Label reasonLbl = new Label("Reason for cancellation:");
        reasonLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121;");
        TextArea reasonField = new TextArea();
        reasonField.setPromptText("e.g. Room under maintenance, scheduling conflict…");
        reasonField.setPrefRowCount(3);
        reasonField.setWrapText(true);

        Button confirmBtn = new Button("Confirm Cancellation");
        confirmBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 9 18 9 18;");
        Button cancelBtn2 = new Button("Go Back");
        cancelBtn2.setStyle("-fx-background-color: #eeeeee; -fx-text-fill: #424242; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 9 18 9 18;");

        confirmBtn.setOnAction(ev -> {
            cancellationService.save(booking, cancelledBy, reasonField.getText().strip());
            bookingService.delete(booking.getBookingRef());
            dialog.close();
            onRefreshBookings();
        });
        cancelBtn2.setOnAction(ev -> dialog.close());

        javafx.scene.layout.HBox btns = new javafx.scene.layout.HBox(10, cancelBtn2, confirmBtn);
        btns.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(12, title, sub, reasonLbl, reasonField, btns);
        root.setPadding(new javafx.geometry.Insets(24));
        root.setStyle("-fx-background-color: white;");
        dialog.setScene(new javafx.scene.Scene(root, 420, 260));
        dialog.showAndWait();
    }

    // ════════════════════════════════════════════════════════════════════
    // Logout
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onLogout() {
        Session.getInstance().logout();
        try {
            FXMLLoader loader = new FXMLLoader(MainApplication.class.getResource("login-view.fxml"));
            Scene scene = new Scene(loader.load(), 500, 520);
            scene.getStylesheets().add(MainApplication.class.getResource("styles.css").toExternalForm());
            Stage stage = (Stage) agentNameLabel.getScene().getWindow();
            stage.setScene(scene);
            stage.setTitle("Discussion Room Booking System");
            stage.centerOnScreen();
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ════════════════════════════════════════════════════════════════════
    // Helpers
    // ════════════════════════════════════════════════════════════════════

    private void setupRoomTable() {
        rColId.setCellValueFactory(new PropertyValueFactory<>("roomId"));
        rColBuilding.setCellValueFactory(new PropertyValueFactory<>("building"));
        rColCapacity.setCellValueFactory(new PropertyValueFactory<>("capacity"));
        rColFacilities.setCellValueFactory(new PropertyValueFactory<>("facilities"));
        roomTable.setItems(roomData);
        roomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        roomTable.setPlaceholder(new Label("No rooms yet."));
    }

    private void refreshRooms() {
        roomData.setAll(roomService.loadAll());
        roomTableStatus.setText(roomData.size() + " room(s).");
    }

    private void refreshFaqs() {
        List<FAQ> faqs = faqService.loadAll();
        faqCardsBox.getChildren().clear();
        for (FAQ faq : faqs) {
            // Question + answer text
            Label q = new Label(faq.getQuestion());
            q.setStyle("-fx-font-weight: bold; -fx-text-fill: #212121; -fx-font-size: 13px;");
            q.setWrapText(true);
            Label a = new Label(faq.getAnswer());
            a.setWrapText(true);
            a.setStyle("-fx-text-fill: #616161; -fx-font-size: 12px;");
            VBox text = new VBox(4, q, a);
            HBox.setHgrow(text, Priority.ALWAYS);

            // Delete button
            Button del = new Button("Delete");
            del.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                    "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 7 14 7 14;");
            del.setOnAction(e -> deleteFaq(faq));

            HBox card = new HBox(12, text, del);
            card.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            card.setPadding(new javafx.geometry.Insets(14, 16, 14, 16));
            card.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                    "-fx-border-color: #e0e0e0; -fx-border-radius: 8;");
            faqCardsBox.getChildren().add(card);
        }
        faqTableStatus.setText(faqs.size() + " FAQ(s)");
    }

    private void setRoomFormStatus(String msg, boolean ok) {
        roomFormStatus.setText(msg);
        roomFormStatus.setStyle(ok ? "-fx-text-fill: #388e3c;" : "-fx-text-fill: #c62828;");
    }
}
