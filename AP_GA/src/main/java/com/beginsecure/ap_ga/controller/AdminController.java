package com.beginsecure.ap_ga.controller;

import com.beginsecure.ap_ga.MainApplication;
import com.beginsecure.ap_ga.model.Booking;
import com.beginsecure.ap_ga.model.Room;
import com.beginsecure.ap_ga.model.Session;
import com.beginsecure.ap_ga.model.User;
import com.beginsecure.ap_ga.service.BookingFileService;
import com.beginsecure.ap_ga.service.CancellationFileService;
import com.beginsecure.ap_ga.service.RoomFileService;
import com.beginsecure.ap_ga.service.UserFileService;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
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

public class AdminController implements Initializable {

    // ── Header ──────────────────────────────────────────────────────────
    @FXML private Label adminNameLabel;
    @FXML private Label bottomStatusLabel;

    // ── Manage Rooms tab ────────────────────────────────────────────────
    @FXML private TextField adminNewRoomIdField;
    @FXML private ComboBox<String> adminNewBuildingField;
    @FXML private ComboBox<String> adminNewCapacityField;
    @FXML private ComboBox<String> adminNewFacilitiesField;
    @FXML private TextField adminPhotoPathLabel;
    @FXML private Label     adminRoomFormStatus;
    @FXML private TableView<Room>          adminRoomTable;
    @FXML private TableColumn<Room,String> arColId;
    @FXML private TableColumn<Room,String> arColBuilding;
    @FXML private TableColumn<Room,Integer> arColCapacity;
    @FXML private TableColumn<Room,String> arColFacilities;
    @FXML private Label     adminRoomTableStatus;
    private File adminSelectedPhotoFile;

    // ── Manage Bookings tab ─────────────────────────────────────────────
    @FXML private TextField adminBookingSearchField;
    @FXML private VBox      adminBookingCardsBox;
    @FXML private Label     adminBookingCountLabel;
    private List<Booking> adminAllBookings = new java.util.ArrayList<>();
    private List<com.beginsecure.ap_ga.model.CancellationRecord> adminAllCancellations = new java.util.ArrayList<>();

    // ── Dashboard tab ───────────────────────────────────────────────────
    @FXML private Label statTotalRooms;
    @FXML private Label statTotalBookings;
    @FXML private Label statStudents;
    @FXML private Label statAgents;
    @FXML private Label statAdmins;

    @FXML private TableView<Booking>          recentBookingsTable;
    @FXML private TableColumn<Booking,String> rbColRef;
    @FXML private TableColumn<Booking,String> rbColStudent;
    @FXML private TableColumn<Booking,String> rbColRoom;
    @FXML private TableColumn<Booking,String> rbColDate;
    @FXML private TableColumn<Booking,String> rbColStart;
    @FXML private TableColumn<Booking,String> rbColEnd;

    // ── User management tab ─────────────────────────────────────────────
    @FXML private TextField     newUserNameField;
    @FXML private TextField     newUserEmailField;
    @FXML private PasswordField newUserPasswordField;
    @FXML private ComboBox<String> newUserRoleBox;
    @FXML private Label         addUserStatus;

    @FXML private TableView<User>          studentTable;
    @FXML private TableColumn<User,String> sColName;
    @FXML private TableColumn<User,String> sColEmail;
    @FXML private TableColumn<User,String> sColId;

    @FXML private TableView<User>          agentTable;
    @FXML private TableColumn<User,String> aColName;
    @FXML private TableColumn<User,String> aColEmail;
    @FXML private TableColumn<User,String> aColId;

    @FXML private TableView<User>          adminTable;
    @FXML private TableColumn<User,String> adColName;
    @FXML private TableColumn<User,String> adColEmail;
    @FXML private TableColumn<User,String> adColId;

    @FXML private TextField     editUserNameField;
    @FXML private TextField     editUserEmailField;
    @FXML private PasswordField editUserPasswordField;
    @FXML private Label         editUserStatus;

    // ── Services ────────────────────────────────────────────────────────
    private final UserFileService         userService         = new UserFileService();
    private final BookingFileService      bookingService      = new BookingFileService();
    private final RoomFileService         roomService         = new RoomFileService();
    private final CancellationFileService cancellationService = new CancellationFileService();

    private final ObservableList<Booking> recentBookings = FXCollections.observableArrayList();
    private final ObservableList<User>    studentData    = FXCollections.observableArrayList();
    private final ObservableList<User>    agentData      = FXCollections.observableArrayList();
    private final ObservableList<User>    adminData      = FXCollections.observableArrayList();

    // ════════════════════════════════════════════════════════════════════
    @Override
    public void initialize(URL url, ResourceBundle rb) {
        adminNameLabel.setText("Admin: " + Session.getInstance().getCurrentUser().getName());
        setupRecentBookingsTable();
        setupUserTables();
        setupAdminRoomTable();
        setupAdminRoomFormDropdowns();
        onAdminRefreshBookings();

        newUserRoleBox.setItems(FXCollections.observableArrayList("STUDENT", "AGENT", "ADMIN"));
        newUserRoleBox.setValue("STUDENT");

        // Fill edit fields when a student is selected
        studentTable.getSelectionModel().selectedItemProperty().addListener((obs, old, sel) -> {
            if (sel != null) {
                editUserNameField.setText(sel.getName());
                editUserEmailField.setText(sel.getEmail());
                editUserPasswordField.clear();
                editUserStatus.setText("");
            }
        });

        onRefreshDashboard();
    }

    // ════════════════════════════════════════════════════════════════════
    // Dashboard
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onRefreshDashboard() {
        List<User>    allUsers    = userService.loadAll();
        List<Booking> allBookings = bookingService.loadAll();
        int           totalRooms  = roomService.loadAll().size();

        long students = allUsers.stream().filter(u -> u.getRole() == User.Role.STUDENT).count();
        long agents   = allUsers.stream().filter(u -> u.getRole() == User.Role.AGENT).count();
        long admins   = allUsers.stream().filter(u -> u.getRole() == User.Role.ADMIN).count();

        statTotalRooms.setText(String.valueOf(totalRooms));
        statTotalBookings.setText(String.valueOf(allBookings.size()));
        statStudents.setText(String.valueOf(students));
        statAgents.setText(String.valueOf(agents));
        statAdmins.setText(String.valueOf(admins));

        // Show most recent 20 bookings (last in file = most recent)
        int from = Math.max(0, allBookings.size() - 20);
        List<Booking> recent = new java.util.ArrayList<>(allBookings.subList(from, allBookings.size()));
        java.util.Collections.reverse(recent);
        recentBookings.setAll(recent);

        // Refresh role tables
        studentData.setAll(allUsers.stream().filter(u -> u.getRole() == User.Role.STUDENT).collect(java.util.stream.Collectors.toList()));
        agentData.setAll(allUsers.stream().filter(u -> u.getRole() == User.Role.AGENT).collect(java.util.stream.Collectors.toList()));
        adminData.setAll(allUsers.stream().filter(u -> u.getRole() == User.Role.ADMIN).collect(java.util.stream.Collectors.toList()));
        bottomStatusLabel.setText("Dashboard refreshed.");
    }

    // ════════════════════════════════════════════════════════════════════
    // User management
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onAddUser() {
        String name  = newUserNameField.getText().strip();
        String email = newUserEmailField.getText().strip();
        String pass  = newUserPasswordField.getText();
        String roleStr = newUserRoleBox.getValue();

        if (name.isEmpty() || email.isEmpty() || pass.isEmpty()) {
            setAddUserStatus("Name, email and password are required.", false); return;
        }
        if (pass.length() < 6) {
            setAddUserStatus("Password must be at least 6 characters.", false); return;
        }
        try {
            User.Role role = User.Role.valueOf(roleStr);
            userService.register(name, email, pass, role);
            newUserNameField.clear();
            newUserEmailField.clear();
            newUserPasswordField.clear();
            setAddUserStatus("User " + email + " created.", true);
            onRefreshDashboard();
            showActionPopup("User Created", "Account for " + name + " (" + roleStr + ") has been created.", true);
        } catch (IllegalArgumentException ex) {
            setAddUserStatus(ex.getMessage(), false);
        }
    }

    @FXML
    private void onEditUser() {
        User sel = studentTable.getSelectionModel().getSelectedItem();
        if (sel == null) { setEditUserStatus("Select a user to edit.", false); return; }

        // Prevent editing own account role/email inadvertently
        String name  = editUserNameField.getText().strip();
        String email = editUserEmailField.getText().strip();
        String pass  = editUserPasswordField.getText();

        if (name.isEmpty() || email.isEmpty()) {
            setEditUserStatus("Name and email are required.", false); return;
        }
        try {
            userService.update(sel.getId(), name, email,
                    pass.isBlank() ? null : pass);
            setEditUserStatus("User updated.", true);
            onRefreshDashboard();
            showActionPopup("User Updated", "Account details for " + name + " have been saved.", true);
        } catch (IllegalArgumentException ex) {
            setEditUserStatus(ex.getMessage(), false);
        }
    }

    @FXML
    private void onDeleteUser() {
        User sel = studentTable.getSelectionModel().getSelectedItem();
        if (sel == null) { setEditUserStatus("Select a user to delete.", false); return; }

        // Prevent deleting self
        if (sel.getId().equals(Session.getInstance().getCurrentUser().getId())) {
            setEditUserStatus("You cannot delete your own account.", false); return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete user " + sel.getEmail() + "?\nThis cannot be undone.",
                ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Confirm Delete");
        confirm.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.YES) {
                String deletedName = sel.getName();
                userService.delete(sel.getId());
                setEditUserStatus("User deleted.", true);
                onRefreshDashboard();
                showActionPopup("User Deleted", "Account for " + deletedName + " has been removed.", false);
            }
        });
    }

    // ════════════════════════════════════════════════════════════════════
    // Room management
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onAdminBrowsePhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Room Photo");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png"));
        File file = chooser.showOpenDialog(adminPhotoPathLabel.getScene().getWindow());
        if (file != null) {
            adminSelectedPhotoFile = file;
            adminPhotoPathLabel.setText(file.getName());
        }
    }

    private void setupAdminRoomFormDropdowns() {
        adminNewBuildingField.setItems(FXCollections.observableArrayList(
                "Library Block A", "Library Block B", "Library Block C"));
        adminNewBuildingField.getSelectionModel().selectFirst();

        adminNewCapacityField.setItems(FXCollections.observableArrayList(
                "4", "6", "8", "10", "12", "15", "20"));
        adminNewCapacityField.getSelectionModel().selectFirst();

        adminNewFacilitiesField.setItems(FXCollections.observableArrayList(
                "Whiteboard",
                "Projector",
                "TV Screen",
                "Whiteboard; Projector",
                "Whiteboard; TV Screen",
                "Projector; TV Screen",
                "Whiteboard; Projector; TV Screen"));
        adminNewFacilitiesField.getSelectionModel().selectFirst();

        refreshAdminAutoRoomId();
    }

    private void refreshAdminAutoRoomId() {
        List<Room> existing = roomService.loadAll();
        int next = existing.stream()
                .filter(r -> r.getRoomId().startsWith("DR-"))
                .mapToInt(r -> { try { return Integer.parseInt(r.getRoomId().substring(3)); } catch (Exception e) { return 0; } })
                .max().orElse(0) + 1;
        adminNewRoomIdField.setText(String.format("DR-%02d", next));
    }

    @FXML
    private void onAdminAddRoom() {
        String id         = adminNewRoomIdField.getText().strip();
        String building   = adminNewBuildingField.getValue();
        String capStr     = adminNewCapacityField.getValue();
        String facilities = adminNewFacilitiesField.getValue();

        if (id.isEmpty() || building == null || capStr == null) {
            setAdminRoomFormStatus("Please select building and capacity.", false); return;
        }
        int cap = Integer.parseInt(capStr);

        try {
            roomService.add(new Room(id, building, cap, facilities == null ? "" : facilities));
            if (adminSelectedPhotoFile != null) {
                String ext = adminSelectedPhotoFile.getName().contains(".")
                        ? adminSelectedPhotoFile.getName().substring(adminSelectedPhotoFile.getName().lastIndexOf('.'))
                        : ".jpg";
                Path dest = Path.of("data", "rooms", id.replace(".", "_") + ext);
                Files.createDirectories(dest.getParent());
                Files.copy(adminSelectedPhotoFile.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
            }
            adminPhotoPathLabel.clear(); adminSelectedPhotoFile = null;
            setAdminRoomFormStatus("Room " + id + " added.", true);
            refreshAdminRooms();
            refreshAdminAutoRoomId();
            onRefreshDashboard();
        } catch (IllegalArgumentException ex) {
            setAdminRoomFormStatus(ex.getMessage(), false);
        } catch (IOException ex) {
            setAdminRoomFormStatus("Room added but photo failed: " + ex.getMessage(), false);
        }
    }

    @FXML
    private void onAdminDeleteRoom() {
        Room sel = adminRoomTable.getSelectionModel().getSelectedItem();
        if (sel == null) { adminRoomTableStatus.setText("Select a room to delete."); return; }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete room " + sel.getRoomId() + "?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Confirm Delete");
        confirm.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.YES) {
                roomService.delete(sel.getRoomId());
                refreshAdminRooms();
                onRefreshDashboard();
                adminRoomTableStatus.setText("Room deleted.");
            }
        });
    }

    private void setupAdminRoomTable() {
        arColId.setCellValueFactory(new PropertyValueFactory<>("roomId"));
        arColBuilding.setCellValueFactory(new PropertyValueFactory<>("building"));
        arColCapacity.setCellValueFactory(new PropertyValueFactory<>("capacity"));
        arColFacilities.setCellValueFactory(new PropertyValueFactory<>("facilities"));
        adminRoomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        adminRoomTable.setPlaceholder(new Label("No rooms yet."));
        refreshAdminRooms();
    }

    private void refreshAdminRooms() {
        List<Room> rooms = roomService.loadAll();
        adminRoomTable.setItems(FXCollections.observableArrayList(rooms));
        adminRoomTableStatus.setText(rooms.size() + " room(s).");
    }

    private void setAdminRoomFormStatus(String msg, boolean ok) {
        adminRoomFormStatus.setText(msg);
        adminRoomFormStatus.setStyle(ok ? "-fx-text-fill: #388e3c;" : "-fx-text-fill: #c62828;");
    }

    // ════════════════════════════════════════════════════════════════════
    // Booking management
    // ════════════════════════════════════════════════════════════════════

    @FXML
    private void onAdminRefreshBookings() {
        adminAllBookings = bookingService.loadAll();
        adminAllBookings.sort((a, b) -> b.getDate().compareTo(a.getDate()));
        adminAllCancellations = cancellationService.loadAll();
        renderAdminBookingCards(adminAllBookings, adminAllCancellations);
    }

    @FXML
    private void onAdminSearchBookings() {
        String q = adminBookingSearchField.getText().strip().toLowerCase();
        if (q.isBlank()) { renderAdminBookingCards(adminAllBookings, adminAllCancellations); return; }
        java.util.Map<String, String> nameMap = buildAdminUserNameMap();
        List<Booking> filtered = adminAllBookings.stream()
                .filter(b -> b.getStudentId().toLowerCase().contains(q)
                        || b.getRoomId().toLowerCase().contains(q)
                        || b.getBookingRef().toLowerCase().contains(q)
                        || nameMap.getOrDefault(b.getStudentId(), "").toLowerCase().contains(q))
                .collect(java.util.stream.Collectors.toList());
        List<com.beginsecure.ap_ga.model.CancellationRecord> filteredC = adminAllCancellations.stream()
                .filter(c -> c.getStudentId().toLowerCase().contains(q)
                        || c.getRoomId().toLowerCase().contains(q)
                        || c.getBookingRef().toLowerCase().contains(q)
                        || nameMap.getOrDefault(c.getStudentId(), "").toLowerCase().contains(q))
                .collect(java.util.stream.Collectors.toList());
        renderAdminBookingCards(filtered, filteredC);
    }

    private java.util.Map<String, String> buildAdminUserNameMap() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        for (User u : userService.loadAll()) map.put(u.getId(), u.getName());
        return map;
    }

    private void renderAdminBookingCards(List<Booking> bookings,
                                         List<com.beginsecure.ap_ga.model.CancellationRecord> cancellations) {
        adminBookingCardsBox.getChildren().clear();
        adminBookingCountLabel.setText(bookings.size() + " booking(s)");
        java.util.Map<String, String> nameMap = buildAdminUserNameMap();

        // ── Cancelled cards (yellow) ──
        for (com.beginsecure.ap_ga.model.CancellationRecord c : cancellations) {
            javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
            accent.setPrefWidth(4);
            accent.setStyle("-fx-background-color: #f57f17; -fx-background-radius: 4 0 0 4;");

            Label warnIcon = new Label("!");
            warnIcon.setStyle("-fx-background-color: #f57f17; -fx-text-fill: white; " +
                    "-fx-font-weight: bold; -fx-font-size: 13px; -fx-background-radius: 50; " +
                    "-fx-min-width: 24; -fx-min-height: 24; -fx-alignment: center; -fx-padding: 0 7 0 7;");

            Label ref = new Label(c.getBookingRef());
            ref.setStyle("-fx-background-color: #fff3e0; -fx-text-fill: #e65100; " +
                    "-fx-font-weight: bold; -fx-font-size: 11px; -fx-background-radius: 4; -fx-padding: 2 6 2 6;");
            Label cancelledTag = new Label("CANCELLED");
            cancelledTag.setStyle("-fx-background-color: #fff3e0; -fx-text-fill: #f57f17; " +
                    "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 4;");

            Label room = new Label("Room: " + c.getRoomId());
            room.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #757575;");
            String studentName = nameMap.getOrDefault(c.getStudentId(), "Unknown");
            Label student = new Label("Student: " + studentName + "  (" + c.getStudentId() + ")");
            student.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 12px;");
            Label datetime = new Label(c.getDate() + "   " + toAdminAmPm(c.getStartTime()) + " – " + toAdminAmPm(c.getEndTime()));
            datetime.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 12px;");
            Label reasonLbl = new Label("Reason: " + c.getReason());
            reasonLbl.setStyle("-fx-text-fill: #5d4037; -fx-font-size: 12px; -fx-font-style: italic;");

            VBox info = new VBox(4, new HBox(8, warnIcon, ref, cancelledTag), room, student, datetime, reasonLbl);
            HBox.setHgrow(info, Priority.ALWAYS);

            Button dismissBtn = new Button("Dismiss");
            dismissBtn.setStyle("-fx-background-color: #f57f17; -fx-text-fill: white; " +
                    "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 14 8 14;");
            dismissBtn.setOnAction(e -> {
                cancellationService.delete(c.getBookingRef());
                onAdminRefreshBookings();
            });

            HBox inner = new HBox(12, info, dismissBtn);
            inner.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            inner.setPadding(new Insets(12, 14, 12, 14));
            HBox.setHgrow(inner, Priority.ALWAYS);
            HBox card = new HBox(0, accent, inner);
            card.setStyle("-fx-background-color: #fffde7; -fx-background-radius: 8; " +
                    "-fx-border-color: #ffe082; -fx-border-radius: 8;");
            adminBookingCardsBox.getChildren().add(card);
        }

        // ── Active booking cards ──
        for (Booking b : bookings) {
            javafx.scene.layout.Region accent = new javafx.scene.layout.Region();
            accent.setPrefWidth(4);
            accent.setStyle("-fx-background-color: #c62828; -fx-background-radius: 4 0 0 4;");

            Label ref = new Label(b.getBookingRef());
            ref.setStyle("-fx-background-color: #fff0f0; -fx-text-fill: #c62828; " +
                    "-fx-font-weight: bold; -fx-font-size: 11px; -fx-background-radius: 4; -fx-padding: 2 6 2 6;");
            Label room = new Label("Room: " + b.getRoomId());
            room.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #212121;");
            String studentName = nameMap.getOrDefault(b.getStudentId(), "Unknown");
            Label student = new Label("Student: " + studentName + "  (" + b.getStudentId() + ")");
            student.setStyle("-fx-text-fill: #424242; -fx-font-size: 12px;");
            Label datetime = new Label(b.getDate() + "   " + toAdminAmPm(b.getStartTime()) + " – " + toAdminAmPm(b.getEndTime()));
            datetime.setStyle("-fx-text-fill: #757575; -fx-font-size: 12px;");

            VBox info = new VBox(4, ref, room, student, datetime);
            HBox.setHgrow(info, Priority.ALWAYS);

            Button cancelBtn = new Button("Cancel Booking");
            cancelBtn.setStyle("-fx-background-color: #c62828; -fx-text-fill: white; " +
                    "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 8 14 8 14;");
            cancelBtn.setOnAction(e -> showAdminCancelReasonDialog(b));

            HBox inner = new HBox(12, info, cancelBtn);
            inner.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            inner.setPadding(new Insets(12, 14, 12, 14));
            HBox.setHgrow(inner, Priority.ALWAYS);
            HBox card = new HBox(0, accent, inner);
            card.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                    "-fx-border-color: #e0e0e0; -fx-border-radius: 8;");
            adminBookingCardsBox.getChildren().add(card);
        }

        if (bookings.isEmpty() && cancellations.isEmpty()) {
            Label empty = new Label("No bookings found.");
            empty.setStyle("-fx-text-fill: #9e9e9e; -fx-font-size: 13px;");
            adminBookingCardsBox.getChildren().add(empty);
        }
    }

    private void showAdminCancelReasonDialog(Booking booking) {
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
        Button goBackBtn = new Button("Go Back");
        goBackBtn.setStyle("-fx-background-color: #eeeeee; -fx-text-fill: #424242; " +
                "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 9 18 9 18;");

        confirmBtn.setOnAction(ev -> {
            cancellationService.save(booking, "ADMIN", reasonField.getText().strip());
            bookingService.delete(booking.getBookingRef());
            dialog.close();
            onAdminRefreshBookings();
            onRefreshDashboard();
        });
        goBackBtn.setOnAction(ev -> dialog.close());

        javafx.scene.layout.HBox btns = new javafx.scene.layout.HBox(10, goBackBtn, confirmBtn);
        btns.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(12, title, sub, reasonLbl, reasonField, btns);
        root.setPadding(new Insets(24));
        root.setStyle("-fx-background-color: white;");
        dialog.setScene(new javafx.scene.Scene(root, 420, 260));
        dialog.showAndWait();
    }

    private String toAdminAmPm(String hhmm) {
        try {
            int h = Integer.parseInt(hhmm.split(":")[0]);
            int m = Integer.parseInt(hhmm.split(":")[1]);
            int dh = h % 12; if (dh == 0) dh = 12;
            return String.format("%02d:%02d %s", dh, m, h < 12 ? "AM" : "PM");
        } catch (Exception e) { return hhmm; }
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
            Stage stage = (Stage) adminNameLabel.getScene().getWindow();
            stage.setScene(scene);
            stage.setTitle("Discussion Room Booking System");
            stage.centerOnScreen();
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ════════════════════════════════════════════════════════════════════
    // Table setup
    // ════════════════════════════════════════════════════════════════════

    private void setupRecentBookingsTable() {
        rbColRef.setCellValueFactory(new PropertyValueFactory<>("bookingRef"));
        rbColStudent.setCellValueFactory(new PropertyValueFactory<>("studentId"));
        rbColRoom.setCellValueFactory(new PropertyValueFactory<>("roomId"));
        rbColDate.setCellValueFactory(new PropertyValueFactory<>("date"));
        rbColStart.setCellValueFactory(new PropertyValueFactory<>("startTime"));
        rbColEnd.setCellValueFactory(new PropertyValueFactory<>("endTime"));
        recentBookingsTable.setItems(recentBookings);
        recentBookingsTable.setPlaceholder(new Label("No bookings yet."));
        recentBookingsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    private void setupUserTables() {
        sColId.setCellValueFactory(new PropertyValueFactory<>("id"));
        sColName.setCellValueFactory(new PropertyValueFactory<>("name"));
        sColEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        studentTable.setItems(studentData);
        studentTable.setPlaceholder(new Label("No students found."));
        studentTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        aColId.setCellValueFactory(new PropertyValueFactory<>("id"));
        aColName.setCellValueFactory(new PropertyValueFactory<>("name"));
        aColEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        agentTable.setItems(agentData);
        agentTable.setPlaceholder(new Label("No agents found."));
        agentTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        adColId.setCellValueFactory(new PropertyValueFactory<>("id"));
        adColName.setCellValueFactory(new PropertyValueFactory<>("name"));
        adColEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        adminTable.setItems(adminData);
        adminTable.setPlaceholder(new Label("No admins found."));
        adminTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    // ════════════════════════════════════════════════════════════════════
    // Status helpers
    // ════════════════════════════════════════════════════════════════════

    private void showActionPopup(String title, String message, boolean success) {
        javafx.stage.Stage dialog = new javafx.stage.Stage();
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        dialog.setTitle(title);
        dialog.setResizable(false);

        String iconChar  = success ? "✓" : "✕";
        String color     = success ? "#388e3c" : "#c62828";
        javafx.scene.control.Label icon = new javafx.scene.control.Label(iconChar);
        icon.setStyle("-fx-font-size: 34px; -fx-text-fill: white; -fx-font-weight: bold;");
        javafx.scene.layout.StackPane circle = new javafx.scene.layout.StackPane(icon);
        circle.setPrefSize(66, 66);
        circle.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 50;");

        javafx.scene.control.Label titleLbl = new javafx.scene.control.Label(title);
        titleLbl.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #212121;");
        javafx.scene.control.Label msgLbl = new javafx.scene.control.Label(message);
        msgLbl.setWrapText(true);
        msgLbl.setStyle("-fx-text-fill: #616161; -fx-font-size: 13px;");
        javafx.scene.layout.VBox text = new javafx.scene.layout.VBox(6, titleLbl, msgLbl);
        text.setAlignment(javafx.geometry.Pos.CENTER);

        javafx.scene.control.Button closeBtn = new javafx.scene.control.Button("OK");
        closeBtn.setPrefWidth(110);
        closeBtn.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white; " +
                "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 10 0 10 0;");
        closeBtn.setOnAction(e -> dialog.close());
        javafx.scene.layout.HBox btn = new javafx.scene.layout.HBox(closeBtn);
        btn.setAlignment(javafx.geometry.Pos.CENTER);

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(16, circle, text, btn);
        root.setAlignment(javafx.geometry.Pos.CENTER);
        root.setPadding(new javafx.geometry.Insets(36));
        root.setStyle("-fx-background-color: white;");
        dialog.setScene(new javafx.scene.Scene(root, 360, 250));
        dialog.showAndWait();
    }

    private void setAddUserStatus(String msg, boolean ok) {
        addUserStatus.setText(msg);
        addUserStatus.setStyle(ok ? "-fx-text-fill: #388e3c;" : "-fx-text-fill: #c62828;");
    }

    private void setEditUserStatus(String msg, boolean ok) {
        editUserStatus.setText(msg);
        editUserStatus.setStyle(ok ? "-fx-text-fill: #388e3c;" : "-fx-text-fill: #c62828;");
    }
}
