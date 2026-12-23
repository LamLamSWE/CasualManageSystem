package com.casualmanage.client;

import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.casualmanage.shared.protocol.ResponseStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public final class AdministratorApp {
    private AdministratorApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    private static ResponseEnvelope request(
            String host,
            int port,
            String type,
            String token,
            JsonNode payload
    ) throws Exception {
        try (TcpClient client = new TcpClient()) {
            return client.send(host, port, type, token, payload);
        }
    }

    private static void logout(String host, int port, String token) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                request(host, port, "LOGOUT", token, JsonNodeFactory.instance.objectNode());
                return null;
            }
        }.execute();
    }

    private static final class LoginFrame extends JFrame {
        private final JTextField host = new JTextField("127.0.0.1", 14);
        private final JTextField port = new JTextField("5050", 6);
        private final JTextField loginName = new JTextField(14);
        private final JPasswordField password = new JPasswordField(14);
        private final JLabel status = new JLabel("Sign in with an Admin account.");

        private LoginFrame() {
            super("Casual Manage - Admin sign in");
            JButton login = new JButton("Login");
            JPanel fields = new JPanel(new GridLayout(0, 1));
            JPanel server = new JPanel(new FlowLayout(FlowLayout.LEFT));
            server.add(new JLabel("Server:"));
            server.add(host);
            server.add(new JLabel("Port:"));
            server.add(port);
            JPanel credentials = new JPanel(new FlowLayout(FlowLayout.LEFT));
            credentials.add(new JLabel("Login:"));
            credentials.add(loginName);
            credentials.add(new JLabel("Password:"));
            credentials.add(password);
            credentials.add(login);
            fields.add(server);
            fields.add(credentials);
            add(fields, BorderLayout.NORTH);
            add(status, BorderLayout.SOUTH);
            setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            setSize(600, 150);
            setLocationRelativeTo(null);

            login.addActionListener(event -> signIn(login));
        }

        private void signIn(JButton button) {
            int serverPort;
            try {
                serverPort = Integer.parseInt(port.getText().trim());
                if (serverPort < 1 || serverPort > 65_535 || host.getText().isBlank()) {
                    throw new IllegalArgumentException("Enter a valid server address and port.");
                }
            } catch (IllegalArgumentException exception) {
                status.setText(exception.getMessage());
                return;
            }

            char[] passwordChars = password.getPassword();
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("loginName", loginName.getText().trim())
                    .put("password", new String(passwordChars));
            Arrays.fill(passwordChars, '\0');
            password.setText("");
            String serverHost = host.getText().trim();
            button.setEnabled(false);
            status.setText("Connecting...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    try {
                        return request(serverHost, serverPort, "LOGIN", null, payload);
                    } finally {
                        payload.remove("password");
                    }
                }

                @Override
                protected void done() {
                    button.setEnabled(true);
                    try {
                        ResponseEnvelope response = get();
                        if (response.status() != ResponseStatus.OK) {
                            status.setText(response.error().message());
                            return;
                        }
                        String token = response.payload().path("sessionToken").asText();
                        if (!containsRole(response.payload().path("roles"), "ADMIN")) {
                            logout(serverHost, serverPort, token);
                            status.setText("This account does not have the ADMIN role.");
                            return;
                        }
                        new AccountFrame(serverHost, serverPort, token).setVisible(true);
                        dispose();
                    } catch (Exception exception) {
                        status.setText("Login failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }
    }

    private static final class AccountFrame extends JFrame {
        private final String host;
        private final int port;
        private final String token;
        private final JLabel status = new JLabel("Loading accounts...");
        private final DefaultTableModel tableModel = new DefaultTableModel(
                new Object[]{"Login name", "Display name", "Status", "Roles", "Linked employee"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        private final JTable table = new JTable(tableModel);
        private List<AccountView> accounts = List.of();

        private AccountFrame(String host, int port, String token) {
            super("Casual Manage - Account management");
            this.host = host;
            this.port = port;
            this.token = token;
            JButton refresh = new JButton("Refresh");
            JButton create = new JButton("Create account");
            JButton toggleStatus = new JButton("Enable/disable");
            JButton roles = new JButton("Set roles");
            JButton audit = new JButton("Audit history");
            JButton logout = new JButton("Sign out");
            JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            toolbar.add(refresh);
            toolbar.add(create);
            toolbar.add(toggleStatus);
            toolbar.add(roles);
            toolbar.add(audit);
            toolbar.add(logout);
            add(toolbar, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
            add(status, BorderLayout.SOUTH);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            setSize(900, 500);
            setLocationRelativeTo(null);
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent event) {
                    AccountFrame.this.logout();
                }
            });

            refresh.addActionListener(event -> loadAccounts());
            create.addActionListener(event -> createAccount());
            toggleStatus.addActionListener(event -> updateSelectedAccountStatus());
            roles.addActionListener(event -> updateSelectedAccountRoles());
            audit.addActionListener(event ->
                    new AuditHistoryDialog(this, host, port, token, "ADMIN_AUDIT_LIST", "Audit history")
                            .setVisible(true));
            logout.addActionListener(event -> dispose());
            loadAccounts();
        }

        private void loadAccounts() {
            status.setText("Loading accounts...");
            new SwingWorker<List<AccountView>, Void>() {
                @Override
                protected List<AccountView> doInBackground() throws Exception {
                    ResponseEnvelope response = request(
                            host, port, "ADMIN_ACCOUNTS_LIST", token, JsonNodeFactory.instance.objectNode());
                    requireSuccess(response);
                    List<AccountView> result = new ArrayList<>();
                    for (JsonNode account : response.payload().path("accounts")) {
                        List<String> roles = new ArrayList<>();
                        account.path("roles").forEach(role -> roles.add(role.asText()));
                        JsonNode employeeId = account.get("employeeId");
                        result.add(new AccountView(
                                account.path("accountId").asLong(),
                                account.path("loginName").asText(),
                                account.path("displayName").asText(),
                                account.path("status").asText(),
                                List.copyOf(roles),
                                employeeId == null || employeeId.isNull() ? null : employeeId.asLong()
                        ));
                    }
                    return List.copyOf(result);
                }

                @Override
                protected void done() {
                    try {
                        accounts = get();
                        tableModel.setRowCount(0);
                        for (AccountView account : accounts) {
                            tableModel.addRow(new Object[]{
                                    account.loginName(),
                                    account.displayName(),
                                    account.status(),
                                    String.join(", ", account.roles()),
                                    account.employeeId() == null ? "" : account.employeeId()
                            });
                        }
                        status.setText(accounts.size() + " account(s) loaded.");
                    } catch (Exception exception) {
                        status.setText("Could not load accounts: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void createAccount() {
            CreateAccountDialog dialog = new CreateAccountDialog(this);
            dialog.setVisible(true);
            if (dialog.accountPayload != null) {
                submitAccountCreate(dialog.accountPayload);
            }
        }

        private void submitAccountCreate(ObjectNode payload) {
            status.setText("Creating account...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    try {
                        return request(host, port, "ADMIN_ACCOUNT_CREATE", token, payload);
                    } finally {
                        payload.remove("password");
                    }
                }

                @Override
                protected void done() {
                    try {
                        ResponseEnvelope response = get();
                        if (response.status() != ResponseStatus.OK) {
                            status.setText("Account creation failed: " + response.error().message());
                            return;
                        }
                        status.setText("Account created.");
                        loadAccounts();
                    } catch (Exception exception) {
                        status.setText("Account creation failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void updateSelectedAccountStatus() {
            AccountView account = selectedAccount();
            if (account == null) {
                return;
            }
            String newStatus = "ACTIVE".equals(account.status()) ? "DISABLED" : "ACTIVE";
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("accountId", account.accountId())
                    .put("status", newStatus);
            sendAccountUpdate("ADMIN_ACCOUNT_STATUS_UPDATE", payload, "Account status updated.");
        }

        private void updateSelectedAccountRoles() {
            AccountView account = selectedAccount();
            if (account == null) {
                return;
            }
            RoleDialog dialog = new RoleDialog(this, account.roles());
            dialog.setVisible(true);
            if (dialog.selectedRoles != null) {
                ArrayNode roleValues = JsonNodeFactory.instance.arrayNode();
                dialog.selectedRoles.stream().sorted().forEach(role -> roleValues.add(role));
                ObjectNode payload = JsonNodeFactory.instance.objectNode()
                        .put("accountId", account.accountId())
                        .set("roles", roleValues);
                sendAccountUpdate("ADMIN_ACCOUNT_ROLES_UPDATE", payload, "Account roles updated.");
            }
        }

        private void sendAccountUpdate(String type, ObjectNode payload, String successMessage) {
            status.setText("Saving account...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    return request(host, port, type, token, payload);
                }

                @Override
                protected void done() {
                    try {
                        ResponseEnvelope response = get();
                        if (response.status() != ResponseStatus.OK) {
                            status.setText("Account update failed: " + response.error().message());
                            return;
                        }
                        status.setText(successMessage);
                        loadAccounts();
                    } catch (Exception exception) {
                        status.setText("Account update failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private AccountView selectedAccount() {
            int row = table.getSelectedRow();
            if (row < 0 || row >= accounts.size()) {
                status.setText("Select an account first.");
                return null;
            }
            return accounts.get(row);
        }

        private void logout() {
            AdministratorApp.logout(host, port, token);
        }
    }

    private static final class CreateAccountDialog extends JDialog {
        private final JTextField loginName = new JTextField(20);
        private final JTextField displayName = new JTextField(20);
        private final JPasswordField password = new JPasswordField(20);
        private final JPasswordField confirmPassword = new JPasswordField(20);
        private final JList<String> roles = roleList();
        private ObjectNode accountPayload;

        private CreateAccountDialog(JFrame owner) {
            super(owner, "Create account", true);
            JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
            fields.add(new JLabel("Login name"));
            fields.add(loginName);
            fields.add(new JLabel("Display name"));
            fields.add(displayName);
            fields.add(new JLabel("Password"));
            fields.add(password);
            fields.add(new JLabel("Confirm password"));
            fields.add(confirmPassword);
            fields.add(new JLabel("Roles"));
            fields.add(new JScrollPane(roles));
            JButton save = new JButton("Create");
            JButton cancel = new JButton("Cancel");
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            buttons.add(cancel);
            buttons.add(save);
            add(fields, BorderLayout.CENTER);
            add(buttons, BorderLayout.SOUTH);
            cancel.addActionListener(event -> dispose());
            save.addActionListener(event -> save());
            pack();
            setLocationRelativeTo(owner);
        }

        private void save() {
            char[] passwordChars = password.getPassword();
            char[] confirmation = confirmPassword.getPassword();
            try {
                if (loginName.getText().isBlank() || displayName.getText().isBlank()) {
                    JOptionPane.showMessageDialog(this, "Login name and display name are required.");
                    return;
                }
                if (passwordChars.length == 0 || !Arrays.equals(passwordChars, confirmation)) {
                    JOptionPane.showMessageDialog(this, "Enter a non-empty password and confirm it exactly.");
                    return;
                }
                List<String> selectedRoles = roles.getSelectedValuesList();
                if (selectedRoles.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Select at least one role.");
                    return;
                }
                ArrayNode roleValues = JsonNodeFactory.instance.arrayNode();
                selectedRoles.forEach(roleValues::add);
                accountPayload = JsonNodeFactory.instance.objectNode()
                        .put("loginName", loginName.getText().trim())
                        .put("displayName", displayName.getText().trim())
                        .put("password", new String(passwordChars))
                        .set("roles", roleValues);
                dispose();
            } finally {
                Arrays.fill(passwordChars, '\0');
                Arrays.fill(confirmation, '\0');
                password.setText("");
                confirmPassword.setText("");
            }
        }
    }

    private static final class RoleDialog extends JDialog {
        private final JList<String> roles = roleList();
        private Set<String> selectedRoles;

        private RoleDialog(JFrame owner, List<String> currentRoles) {
            super(owner, "Set account roles", true);
            roles.setSelectedValue(null, false);
            for (int index = 0; index < roles.getModel().getSize(); index++) {
                if (currentRoles.contains(roles.getModel().getElementAt(index))) {
                    roles.addSelectionInterval(index, index);
                }
            }
            JButton save = new JButton("Save");
            JButton cancel = new JButton("Cancel");
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            buttons.add(cancel);
            buttons.add(save);
            add(new JScrollPane(roles), BorderLayout.CENTER);
            add(buttons, BorderLayout.SOUTH);
            cancel.addActionListener(event -> dispose());
            save.addActionListener(event -> {
                if (roles.isSelectionEmpty()) {
                    JOptionPane.showMessageDialog(this, "Select at least one role.");
                    return;
                }
                selectedRoles = Set.copyOf(roles.getSelectedValuesList());
                dispose();
            });
            setSize(260, 260);
            setLocationRelativeTo(owner);
        }
    }

    private static JList<String> roleList() {
        DefaultListModel<String> model = new DefaultListModel<>();
        for (String role : List.of("ADMIN", "HR", "HOD", "SECURITY", "CASUAL", "ACCOUNTING")) {
            model.addElement(role);
        }
        JList<String> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        return list;
    }

    private static boolean containsRole(JsonNode values, String expected) {
        for (JsonNode value : values) {
            if (expected.equals(value.asText())) {
                return true;
            }
        }
        return false;
    }

    private static void requireSuccess(ResponseEnvelope response) {
        if (response.status() != ResponseStatus.OK) {
            throw new IllegalStateException(response.error().message());
        }
    }

    private static String errorMessage(Exception exception) {
        Throwable cause = exception.getCause();
        return cause == null ? exception.getMessage() : cause.getMessage();
    }

    private record AccountView(
            long accountId,
            String loginName,
            String displayName,
            String status,
            List<String> roles,
            Long employeeId
    ) {
    }
}
