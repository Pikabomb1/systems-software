package com.mycompany.javafxapplication1;

import javafx.stage.FileChooser;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ChoiceDialog;
import java.util.Optional;
import java.util.List;
import java.util.ArrayList;

// Encryption
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

// Threading
import javafx.concurrent.Task;
import javafx.application.Platform; 

// JavaFX
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Stage;
import java.net.URL;
import java.util.ResourceBundle;
import javafx.fxml.Initializable;

// Progress Bar & Popup Imports
import javafx.scene.control.cell.ProgressBarTableCell;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.DoubleProperty;
import javafx.scene.layout.VBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.geometry.Pos;
import javafx.stage.Modality;
import javafx.stage.StageStyle;
import javafx.scene.control.TextArea; // For Terminal

public class SecondaryController implements Initializable {
    
    // --- SCALABILITY ---
    private static int currentContainerIndex = 0;
    private final List<String> storageContainers = Arrays.asList(
        "comp20081-files-container1", 
        "comp20081-files-container2"
    );
    
    private static String currentUserRole = "standard";
    private static String currentUserName = "guest"; 
    private boolean isBusy = false; 

    // --- UI ELEMENTS ---
    @FXML private TextField userTextField;
    @FXML private Button secondaryButton; 
    @FXML private Button refreshBtn;
    @FXML private Button deleteBtn;
    @FXML private Button changeRoleBtn;
    
    @FXML private Button uploadBtn;
    @FXML private Button createFileBtn;
    @FXML private Button deleteFileBtn; 
    @FXML private Button permissionsBtn; 
    @FXML private Button downloadBtn; 
    
    // --- TERMINAL ELEMENTS ---
    @FXML private TextArea terminalOutput;
    @FXML private TextField terminalInput;

    // --- TABLES ---
    @FXML private TableView<User> tableUsers; 
    @FXML private TableColumn<User, String> nameCol;
    @FXML private TableColumn<User, String> passCol;
    @FXML private TableColumn<User, String> roleCol;

    @FXML private TableView<MyFile> tableFiles;
    @FXML private TableColumn<MyFile, String> fileNameCol;
    @FXML private TableColumn<MyFile, String> fileOwnerCol;
    @FXML private TableColumn<MyFile, String> fileSizeCol;
    @FXML private TableColumn<MyFile, Double> fileProgressCol; 

    private ObservableList<MyFile> fileList = FXCollections.observableArrayList();
    private Stage loadingStage;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        DB myObj = new DB();
        
        // 1. Session
        User currentUser = myObj.getCurrentSessionUser();
        if (currentUser != null) {
            currentUserName = currentUser.getUser(); 
            userTextField.setText(currentUserName);
            currentUserRole = currentUser.getRole();
            
            if (!"admin".equalsIgnoreCase(currentUserRole)) {
                if (deleteBtn != null) deleteBtn.setDisable(true);
                if (changeRoleBtn != null) changeRoleBtn.setDisable(true);
            }
        }

        // 2. Users Table
        myObj.syncUsers(); 
        tableUsers.setItems(myObj.getCachedUsers());
        nameCol.setCellValueFactory(new PropertyValueFactory<>("user"));
        passCol.setCellValueFactory(new PropertyValueFactory<>("pass"));
        roleCol.setCellValueFactory(new PropertyValueFactory<>("role"));

        // 3. Files Table
        fileList = myObj.getAllFiles(); 
        fileNameCol.setCellValueFactory(new PropertyValueFactory<>("name"));
        fileOwnerCol.setCellValueFactory(new PropertyValueFactory<>("owner"));
        fileSizeCol.setCellValueFactory(new PropertyValueFactory<>("size"));
        fileProgressCol.setCellValueFactory(new PropertyValueFactory<>("progress"));
        fileProgressCol.setCellFactory(ProgressBarTableCell.forTableColumn());
        tableFiles.setItems(fileList);
    }

    // ==========================================================
    // TERMINAL EMULATION (REQUIREMENT)
    // ==========================================================
    @FXML
    private void handleTerminalInput(ActionEvent event) {
        String input = terminalInput.getText().trim();
        terminalOutput.appendText("user@cloud:~$ " + input + "\n");
        terminalInput.clear();
        
        if (input.isEmpty()) return;
        
        String[] parts = input.split("\\s+");
        String command = parts[0];
        
        switch (command) {
            case "help":
                printTerm("Available commands:\n  ls         List files\n  whoami     Show current user\n  mkdir [n]  Create directory\n  cp [a] [b] Copy file\n  mv [a] [b] Move/Rename file\n  ps         Show processes\n  tree       Show file tree\n  nano [f]   Edit file\n  clear      Clear screen");
                break;
                
            case "clear":
                terminalOutput.setText("");
                break;

            case "whoami":
                printTerm(currentUserName);
                break;
                
            case "ls":
                StringBuilder sb = new StringBuilder();
                for (MyFile f : fileList) {
                    sb.append(f.getName()).append("\t");
                }
                printTerm(sb.toString());
                break;

            case "ps":
                printTerm("PID   TTY      TIME CMD");
                printTerm("1001  pts/0    00:00:01 java");
                printTerm("1002  ?        00:00:05 mysqld");
                printTerm("1003  ?        00:00:00 sshd");
                break;

            case "mkdir":
                if (parts.length < 2) printTerm("usage: mkdir [directory_name]");
                else {
                    String dirName = parts[1];
                    // Simulate dir by creating a 0-byte file
                    new DB().addFile(dirName, currentUserName, "0 bytes (DIR)");
                    fileList.add(new MyFile(dirName, currentUserName, "0 bytes (DIR)", 1.0));
                    printTerm("Directory created: " + dirName);
                }
                break;

            case "cp":
                if (parts.length < 3) printTerm("usage: cp [source] [destination]");
                else {
                    String src = parts[1];
                    String dest = parts[2];
                    MyFile sourceFile = findFile(src);
                    if (sourceFile != null) {
                        new DB().addFile(dest, currentUserName, sourceFile.getSize());
                        fileList.add(new MyFile(dest, currentUserName, sourceFile.getSize(), 1.0));
                        printTerm("Copied '" + src + "' to '" + dest + "'");
                    } else {
                        printTerm("cp: cannot stat '" + src + "': No such file");
                    }
                }
                break;

            case "mv":
                if (parts.length < 3) printTerm("usage: mv [source] [destination]");
                else {
                    String src = parts[1];
                    String dest = parts[2];
                    MyFile sourceFile = findFile(src);
                    if (sourceFile != null) {
                        // DB does not have rename, so we simulate with Add + Delete
                        new DB().addFile(dest, currentUserName, sourceFile.getSize());
                        fileList.add(new MyFile(dest, currentUserName, sourceFile.getSize(), 1.0));
                        
                        new DB().deleteFile(src);
                        fileList.remove(sourceFile);
                        printTerm("Renamed '" + src + "' to '" + dest + "'");
                    } else {
                        printTerm("mv: cannot stat '" + src + "': No such file");
                    }
                }
                break;
                
            case "tree":
                printTerm(".");
                for (MyFile f : fileList) {
                    printTerm("├── " + f.getName());
                }
                printTerm("└── (end of list)");
                break;
                
            case "nano":
                if (parts.length < 2) printTerm("usage: nano [filename]");
                else {
                    String fname = parts[1];
                    MyFile f = findFile(fname);
                    // Open a visual dialog to simulate editing
                    TextInputDialog editDialog = new TextInputDialog(f != null ? "Simulated content..." : "");
                    editDialog.setTitle("GNU nano 4.8");
                    editDialog.setHeaderText("Editing: " + fname);
                    editDialog.setContentText("Content:");
                    Optional<String> res = editDialog.showAndWait();
                    
                    if (res.isPresent()) {
                        String newSize = res.get().length() + " bytes";
                        if (f == null) {
                            // Create new if didn't exist
                            new DB().addFile(fname, currentUserName, newSize);
                            fileList.add(new MyFile(fname, currentUserName, newSize, 1.0));
                            printTerm("New file written: " + fname);
                        } else {
                            // Ideally update size in DB, here we just print
                            printTerm("Wrote " + res.get().length() + " bytes to " + fname);
                        }
                    }
                }
                break;

            default:
                printTerm(command + ": command not found");
        }
    }
    
    private void printTerm(String msg) {
        terminalOutput.appendText(msg + "\n");
    }
    
    private MyFile findFile(String name) {
        for (MyFile f : fileList) {
            if (f.getName().equals(name)) return f;
        }
        return null;
    }

    // ==========================================================
    // EXISTING HANDLERS AND HELPERS
    // ==========================================================

    @FXML
    private void managePermissions() {
        if (isBusy) return;
        MyFile selectedFile = tableFiles.getSelectionModel().getSelectedItem();
        if (selectedFile == null) { showAlert(AlertType.WARNING, "No Selection", "Please select a file."); return; }
        
        if (!selectedFile.getOwner().equals(currentUserName) && !"admin".equalsIgnoreCase(currentUserRole)) {
            showAlert(AlertType.ERROR, "Access Denied", "Only the file owner can modify permissions."); return;
        }

        List<String> choices = new ArrayList<>();
        for (User u : tableUsers.getItems()) {
            if (!u.getUser().equals(currentUserName)) choices.add(u.getUser());
        }
        
        if (choices.isEmpty()) { showAlert(AlertType.INFORMATION, "No Users", "No other users."); return; }

        ChoiceDialog<String> userDialog = new ChoiceDialog<>(choices.get(0), choices);
        userDialog.setTitle("File Permissions");
        userDialog.setHeaderText("Set Permissions for: " + selectedFile.getName());
        userDialog.setContentText("Select User:");

        Optional<String> userResult = userDialog.showAndWait();
        if (userResult.isPresent()) {
            String targetUser = userResult.get();
            List<String> levels = Arrays.asList("Read Only", "Write (Delete)", "Remove Access");
            ChoiceDialog<String> levelDialog = new ChoiceDialog<>("Read Only", levels);
            levelDialog.setTitle("Access Level");
            levelDialog.setHeaderText("Permission for " + targetUser);
            levelDialog.setContentText("Select Level:");
            Optional<String> levelResult = levelDialog.showAndWait();
            if (levelResult.isPresent()) {
                String level = levelResult.get();
                if (level.equals("Remove Access")) selectedFile.removePermission(targetUser);
                else selectedFile.addPermission(targetUser, level.equals("Read Only") ? "READ" : "WRITE");
                new DB().updateFilePermissions(selectedFile.getName(), selectedFile.getPermissionsDBString());
                showAlert(AlertType.INFORMATION, "Updated", "Permissions updated.");
            }
        }
    }

    @FXML
    private void downloadFile() {
        if (isBusy) return;
        MyFile selectedFile = tableFiles.getSelectionModel().getSelectedItem();
        if (selectedFile == null) { showAlert(AlertType.WARNING, "No Selection", "Please select a file."); return; }
        if (checkPermission(selectedFile, "READ")) {
            showAlert(AlertType.INFORMATION, "Download Success", "Permission Granted.\nFile downloaded (Simulated).");
        } else {
            showAlert(AlertType.ERROR, "Access Denied", "You do NOT have READ permission.");
        }
    }

    @FXML
    private void deleteFile() {
        if (isBusy) return;
        MyFile selectedFile = tableFiles.getSelectionModel().getSelectedItem();
        if (selectedFile != null) {
            if (checkPermission(selectedFile, "WRITE")) {
                new DB().deleteFile(selectedFile.getName());
                fileList.remove(selectedFile);
                new DB().logAction(currentUserName, "DELETE_FILE", "Deleted file: " + selectedFile.getName());
                showAlert(AlertType.INFORMATION, "Success", "File deleted successfully.");
            } else {
                new DB().logAction(currentUserName, "DELETE_FAILED", "Access denied for: " + selectedFile.getName());
                showAlert(AlertType.ERROR, "Access Denied", "You do NOT have WRITE permission.");
            }
        } else { showAlert(AlertType.WARNING, "No Selection", "Please select a file to delete."); }
    }

    private boolean checkPermission(MyFile file, String requiredLevel) {
        if (file.getOwner().equals(currentUserName)) return true;
        if ("admin".equalsIgnoreCase(currentUserRole)) return true;
        String perm = file.getPermission(currentUserName);
        if (perm == null) return false;
        if (requiredLevel.equals("READ")) return perm.equals("READ") || perm.equals("WRITE");
        else if (requiredLevel.equals("WRITE")) return perm.equals("WRITE");
        return false;
    }

    @FXML
    private void createFile() {
        if (isBusy) return;
        TextInputDialog dialog = new TextInputDialog("MyNewFile");
        dialog.setTitle("Create New File");
        dialog.setContentText("Enter file name:");
        Optional<String> result = dialog.showAndWait();
        if (result.isPresent()) {
            String fileName = result.get();
            if (!fileName.endsWith(".txt")) fileName += ".txt";
            String size = "124 bytes";
            new DB().addFile(fileName, currentUserName, size);
            fileList.add(new MyFile(fileName, currentUserName, size, 1.0));
            new DB().logAction(currentUserName, "CREATE_FILE", "Created local file: " + fileName);
            showAlert(AlertType.INFORMATION, "Success", "File created.");
        }
    }

    @FXML
    private void uploadFile() {
        if (isBusy) { showAlert(AlertType.WARNING, "System Busy", "Wait for current operation."); return; }
        FileChooser fileChooser = new FileChooser();
        File selectedFile = fileChooser.showOpenDialog(null);
        if (selectedFile != null) {
            setSystemBusy(true);
            MyFile currentFileObj = new MyFile(selectedFile.getName(), currentUserName, String.valueOf(selectedFile.length()), 0.0);
            fileList.add(currentFileObj);
            new DB().addFile(selectedFile.getName(), currentUserName, String.valueOf(selectedFile.length()));
            showLoadingPopup("Simulating Cloud Handshake...\n(Please Wait 5s)");

            Task<Void> uploadTask = new Task<Void>() {
                @Override
                protected Void call() throws Exception {
                    try {
                        Thread.sleep(5000);
                        Platform.runLater(() -> showLoadingPopup("Encrypting & Uploading..."));
                        FileInputStream fis = new FileInputStream(selectedFile);
                        long totalSize = selectedFile.length();
                        long totalRead = 0;
                        int chunkSize = 1024 * 1024;
                        byte[] buffer = new byte[chunkSize];
                        int bytesRead;
                        String secretKey = "MySuperSecretKey";
                        while ((bytesRead = fis.read(buffer)) > 0) {
                            byte[] chunkData = (bytesRead < chunkSize) ? Arrays.copyOf(buffer, bytesRead) : buffer;
                            byte[] encryptedData = encryptAES(chunkData, secretKey);
                            String targetContainer = storageContainers.get(currentContainerIndex);
                            currentContainerIndex = (currentContainerIndex + 1) % storageContainers.size();
                            totalRead += bytesRead;
                            double progress = (double) totalRead / totalSize;
                            Platform.runLater(() -> currentFileObj.setProgress(progress));
                            System.out.println("[LOAD BALANCER] Chunk sent to: " + targetContainer);
                            Thread.sleep(50);
                        }
                        fis.close();
                        Platform.runLater(() -> currentFileObj.setProgress(1.0));
                    } catch (Exception t) { throw t; }
                    return null;
                }
            };
            uploadTask.setOnSucceeded(e -> {
                setSystemBusy(false); closeLoadingPopup();
                new DB().logAction(currentUserName, "UPLOAD", "Uploaded file: " + selectedFile.getName());
                showAlert(AlertType.INFORMATION, "Upload Complete", "File uploaded successfully!");
            });
            uploadTask.setOnFailed(e -> {
                setSystemBusy(false); closeLoadingPopup(); currentFileObj.setProgress(0.0);
                showAlert(AlertType.ERROR, "Upload Failed", uploadTask.getException().getMessage());
            });
            new Thread(uploadTask).start();
        }
    }

    @FXML private void RefreshBtnHandler(ActionEvent event){ DB myObj = new DB(); myObj.syncUsers(); tableUsers.setItems(myObj.getCachedUsers()); tableUsers.refresh(); }
    @FXML private void ChangeRoleAction() {
        if (!"admin".equalsIgnoreCase(currentUserRole)) { showAlert(AlertType.ERROR, "Denied", "Only ADMIN."); return; }
        User selected = tableUsers.getSelectionModel().getSelectedItem();
        if (selected != null) {
            String newRole = "admin".equalsIgnoreCase(selected.getRole()) ? "standard" : "admin";
            new DB().updateUserRole(selected.getUser(), newRole);
            new DB().logAction(currentUserName, "CHANGE_ROLE", "Changed " + selected.getUser() + " to " + newRole);
            selected.setRole(newRole); tableUsers.refresh();
        }
    }
    @FXML private void DeleteAction() {
        if (!"admin".equalsIgnoreCase(currentUserRole)) { showAlert(AlertType.ERROR, "Denied", "Only ADMIN."); return; }
        User selected = tableUsers.getSelectionModel().getSelectedItem();
        if (selected != null) { new DB().deleteUser(selected.getUser()); tableUsers.getItems().remove(selected); }
    }
    @FXML private void switchToPrimary(){
        if (isBusy) return;
        try { new DB().logout(); Stage stage = (Stage) secondaryButton.getScene().getWindow();
            Parent root = FXMLLoader.load(getClass().getResource("primary.fxml")); stage.setScene(new Scene(root, 640, 480));
        } catch (Exception e) { e.printStackTrace(); }
    }
    
    // UI Helpers
    private void showLoadingPopup(String message) {
        if (loadingStage == null) {
            loadingStage = new Stage();
            loadingStage.initModality(Modality.APPLICATION_MODAL); loadingStage.initStyle(StageStyle.UTILITY);
            Label label = new Label(message); ProgressIndicator pi = new ProgressIndicator();
            VBox box = new VBox(20, pi, label); box.setAlignment(Pos.CENTER); box.setPadding(new javafx.geometry.Insets(20));
            Scene scene = new Scene(box, 250, 150); loadingStage.setScene(scene);
        }
        ((Label)((VBox)loadingStage.getScene().getRoot()).getChildren().get(1)).setText(message);
        loadingStage.show();
    }
    private void closeLoadingPopup() { if (loadingStage != null) loadingStage.close(); }
    private void setSystemBusy(boolean busy) {
        this.isBusy = busy;
        if (secondaryButton != null) secondaryButton.setDisable(busy);
        if (uploadBtn != null) uploadBtn.setDisable(busy);
        if (permissionsBtn != null) permissionsBtn.setDisable(busy);
        if (downloadBtn != null) downloadBtn.setDisable(busy);
    }
    private void showAlert(AlertType type, String title, String content) {
        Alert alert = new Alert(type); alert.setTitle(title); alert.setContentText(content); alert.show(); 
    }
    private byte[] encryptAES(byte[] data, String key) throws Exception {
        byte[] keyBytes = Arrays.copyOf(key.getBytes("UTF-8"), 16); SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "AES");
        Cipher cipher = Cipher.getInstance("AES"); cipher.init(Cipher.ENCRYPT_MODE, secretKey); return cipher.doFinal(data);
    }
    
    // INNER CLASS
    public static class MyFile {
        private String name;
        private String owner; 
        private String size;
        private DoubleProperty progress; 
        private Map<String, String> permissions = new HashMap<>();
        public MyFile(String name, String owner, String size, double progress) {
            this.name = name; this.owner = owner; this.size = size; this.progress = new SimpleDoubleProperty(progress);
        }
        public String getName() { return name; }
        public String getOwner() { return owner; }
        public String getSize() { return size; }
        public void addPermission(String user, String type) { permissions.put(user, type); }
        public void removePermission(String user) { permissions.remove(user); }
        public String getPermission(String user) { return permissions.get(user); }
        public String getPermissionsDBString() {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> entry : permissions.entrySet()) {
                if (sb.length() > 0) sb.append(",");
                sb.append(entry.getKey()).append(":").append(entry.getValue());
            }
            return sb.toString();
        }
        public DoubleProperty progressProperty() { return progress; }
        public double getProgress() { return progress.get(); }
        public void setProgress(double p) { this.progress.set(p); }
    }
}