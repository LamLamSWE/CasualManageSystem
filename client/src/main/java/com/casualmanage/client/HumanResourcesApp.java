package com.casualmanage.client;

import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.casualmanage.shared.protocol.ResponseStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

public final class HumanResourcesApp {
    private HumanResourcesApp() {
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

    private static final class LoginFrame extends JFrame {
        private final JTextField host = new JTextField("127.0.0.1", 14);
        private final JTextField port = new JTextField("5050", 6);
        private final JTextField loginName = new JTextField(14);
        private final JPasswordField password = new JPasswordField(14);
        private final JLabel status = new JLabel("Sign in with an HR account.");

        private LoginFrame() {
            super("Casual Manage - HR sign in");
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
            java.util.Arrays.fill(passwordChars, '\0');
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
                        JsonNode roles = response.payload().path("roles");
                        boolean isHr = false;
                        for (JsonNode role : roles) {
                            isHr |= "HR".equals(role.asText());
                        }
                        String token = response.payload().path("sessionToken").asText();
                        if (!isHr) {
                            new SwingWorker<Void, Void>() {
                                @Override
                                protected Void doInBackground() throws Exception {
                                    request(serverHost, serverPort, "LOGOUT", token,
                                            JsonNodeFactory.instance.objectNode());
                                    return null;
                                }
                            }.execute();
                            status.setText("This account does not have the HR role.");
                            return;
                        }
                        new EmployeeFrame(serverHost, serverPort, token).setVisible(true);
                        dispose();
                    } catch (Exception exception) {
                        status.setText("Login failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }
    }

    private static final class EmployeeFrame extends JFrame {
        private final String host;
        private final int port;
        private final String token;
        private final JTextField query = new JTextField(20);
        private final JLabel status = new JLabel("Loading HR data...");
        private final DefaultTableModel tableModel = new DefaultTableModel(
                new Object[]{"Employee code", "Full name", "Department", "Position", "Status"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        private final JTable table = new JTable(tableModel);
        private List<EmployeeView> employees = List.of();
        private List<CatalogChoice> departments = List.of();
        private List<CatalogChoice> positions = List.of();

        private EmployeeFrame(String host, int port, String token) {
            super("Casual Manage - Human Resources");
            this.host = host;
            this.port = port;
            this.token = token;
            JButton search = new JButton("Search");
            JButton create = new JButton("New Casual");
            JButton edit = new JButton("Edit selected");
            JButton addDepartment = new JButton("Add department");
            JButton addPosition = new JButton("Add position");
            JButton manageDepartment = new JButton("Edit/deactivate department");
            JButton managePosition = new JButton("Edit/deactivate position");
            JButton linkAccount = new JButton("Link Casual account");
            JButton audit = new JButton("Audit history");
            JPanel toolbar = new JPanel(new GridLayout(0, 1));
            JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            searchRow.add(new JLabel("Code/name:"));
            searchRow.add(query);
            searchRow.add(search);
            JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            actionRow.add(create);
            actionRow.add(edit);
            actionRow.add(linkAccount);
            actionRow.add(audit);
            JPanel catalogRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            catalogRow.add(addDepartment);
            catalogRow.add(addPosition);
            catalogRow.add(manageDepartment);
            catalogRow.add(managePosition);
            toolbar.add(searchRow);
            toolbar.add(actionRow);
            toolbar.add(catalogRow);
            add(toolbar, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
            add(status, BorderLayout.SOUTH);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            setSize(900, 500);
            setLocationRelativeTo(null);

            search.addActionListener(event -> loadEmployees());
            query.addActionListener(event -> loadEmployees());
            create.addActionListener(event -> showEmployeeDialog(null));
            addDepartment.addActionListener(event -> addCatalog("HR_DEPARTMENT_SAVE", "Department name"));
            addPosition.addActionListener(event -> addCatalog("HR_POSITION_SAVE", "Position name"));
            manageDepartment.addActionListener(event ->
                    manageCatalog("HR_DEPARTMENT_SAVE", "Select department", departments));
            managePosition.addActionListener(event ->
                    manageCatalog("HR_POSITION_SAVE", "Select position", positions));
            linkAccount.addActionListener(event -> linkSelectedCasualAccount());
            audit.addActionListener(event ->
                    new AuditHistoryDialog(this, host, port, token, "HR_AUDIT_LIST", "My HR audit history")
                            .setVisible(true));
            edit.addActionListener(event -> {
                int row = table.getSelectedRow();
                if (row < 0 || row >= employees.size()) {
                    status.setText("Select an employee first.");
                    return;
                }
                showEmployeeDialog(employees.get(row));
            });
            loadCatalogs();
            loadEmployees();
        }

        private void loadCatalogs() {
            new SwingWorker<Catalogs, Void>() {
                @Override
                protected Catalogs doInBackground() throws Exception {
                    ResponseEnvelope departmentsResponse = request(
                            host, port, "HR_DEPARTMENTS_LIST", token, JsonNodeFactory.instance.objectNode());
                    ResponseEnvelope positionsResponse = request(
                            host, port, "HR_POSITIONS_LIST", token, JsonNodeFactory.instance.objectNode());
                    requireSuccess(departmentsResponse);
                    requireSuccess(positionsResponse);
                    return new Catalogs(
                            readCatalog(departmentsResponse.payload().path("departments")),
                            readCatalog(positionsResponse.payload().path("positions"))
                    );
                }

                @Override
                protected void done() {
                    try {
                        Catalogs catalogs = get();
                        departments = catalogs.departments();
                        positions = catalogs.positions();
                        status.setText("Departments and positions loaded.");
                    } catch (Exception exception) {
                        status.setText("Could not load catalogs: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void loadEmployees() {
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("query", query.getText().trim())
                    .put("offset", 0)
                    .put("limit", 100);
            setBusy(true, "Searching employees...");
            new SwingWorker<List<EmployeeView>, Void>() {
                @Override
                protected List<EmployeeView> doInBackground() throws Exception {
                    ResponseEnvelope response = request(host, port, "HR_EMPLOYEE_SEARCH", token, payload);
                    requireSuccess(response);
                    List<EmployeeView> result = new ArrayList<>();
                    for (JsonNode employee : response.payload().path("employees")) {
                        result.add(new EmployeeView(
                                employee.path("employeeId").asLong(),
                                employee.path("employeeCode").asText(),
                                employee.path("fullName").asText(),
                                employee.path("departmentId").asLong(),
                                employee.path("departmentName").asText(),
                                employee.path("positionId").asLong(),
                                employee.path("positionName").asText(),
                                employee.path("status").asText()
                        ));
                    }
                    return List.copyOf(result);
                }

                @Override
                protected void done() {
                    setBusy(false, "");
                    try {
                        employees = get();
                        tableModel.setRowCount(0);
                        for (EmployeeView employee : employees) {
                            tableModel.addRow(new Object[]{
                                    employee.employeeCode(),
                                    employee.fullName(),
                                    employee.departmentName(),
                                    employee.positionName(),
                                    employee.status()
                            });
                        }
                        status.setText(employees.size() + " employee(s) loaded.");
                    } catch (Exception exception) {
                        status.setText("Search failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void showEmployeeDialog(EmployeeView employee) {
            if (departments.isEmpty() || positions.isEmpty()) {
                status.setText("Create at least one active department and position before adding a Casual.");
                return;
            }
            EmployeeDialog dialog = new EmployeeDialog(this, employee, departments, positions);
            dialog.setVisible(true);
            if (dialog.savedPayload != null) {
                saveEmployee(employee, dialog.savedPayload);
            }
        }

        private void manageCatalog(String requestType, String prompt, List<CatalogChoice> catalog) {
            if (catalog.isEmpty()) {
                status.setText("There are no catalog entries to edit.");
                return;
            }
            CatalogChoice selected = (CatalogChoice) JOptionPane.showInputDialog(
                    this,
                    prompt,
                    "Manage catalog",
                    JOptionPane.PLAIN_MESSAGE,
                    null,
                    catalog.toArray(),
                    catalog.get(0)
            );
            if (selected == null) {
                return;
            }
            JTextField name = new JTextField(selected.name(), 20);
            JComboBox<String> entryStatus = new JComboBox<>(new String[]{"ACTIVE", "INACTIVE"});
            entryStatus.setSelectedItem(selected.status());
            JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
            fields.add(new JLabel("Name"));
            fields.add(name);
            fields.add(new JLabel("Status"));
            fields.add(entryStatus);
            if (JOptionPane.showConfirmDialog(
                    this,
                    fields,
                    "Edit/deactivate catalog entry",
                    JOptionPane.OK_CANCEL_OPTION
            ) != JOptionPane.OK_OPTION) {
                return;
            }
            if (name.getText().isBlank()) {
                status.setText("Catalog name is required.");
                return;
            }
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("id", selected.id())
                    .put("name", name.getText().trim())
                    .put("status", (String) entryStatus.getSelectedItem());
            saveCatalog(requestType, payload);
        }

        private void linkSelectedCasualAccount() {
            int row = table.getSelectedRow();
            if (row < 0 || row >= employees.size()) {
                status.setText("Select an employee first.");
                return;
            }
            String loginName = JOptionPane.showInputDialog(
                    this,
                    "Enter the login name of an existing account with the CASUAL role.",
                    "Link Casual account",
                    JOptionPane.PLAIN_MESSAGE
            );
            if (loginName == null || loginName.isBlank()) {
                return;
            }
            EmployeeView employee = employees.get(row);
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("employeeId", employee.employeeId())
                    .put("loginName", loginName.trim());
            setBusy(true, "Linking Casual account...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    return request(host, port, "HR_CASUAL_ACCOUNT_LINK", token, payload);
                }

                @Override
                protected void done() {
                    setBusy(false, "");
                    try {
                        ResponseEnvelope response = get();
                        status.setText(response.status() == ResponseStatus.OK
                                ? "Casual account linked."
                                : "Account link failed: " + response.error().message());
                    } catch (Exception exception) {
                        status.setText("Account link failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void saveCatalog(String requestType, ObjectNode payload) {
            status.setText("Saving catalog...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    return request(host, port, requestType, token, payload);
                }

                @Override
                protected void done() {
                    try {
                        ResponseEnvelope response = get();
                        if (response.status() != ResponseStatus.OK) {
                            status.setText("Catalog save failed: " + response.error().message());
                            return;
                        }
                        status.setText("Catalog saved.");
                        loadCatalogs();
                    } catch (Exception exception) {
                        status.setText("Catalog save failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void addCatalog(String requestType, String prompt) {
            String name = JOptionPane.showInputDialog(this, prompt);
            if (name == null || name.isBlank()) {
                return;
            }
            ObjectNode payload = JsonNodeFactory.instance.objectNode()
                    .put("name", name.trim())
                    .put("status", "ACTIVE");
            saveCatalog(requestType, payload);
        }

        private void saveEmployee(EmployeeView current, ObjectNode payload) {
            String type = current == null ? "HR_EMPLOYEE_CREATE" : "HR_EMPLOYEE_UPDATE";
            setBusy(true, "Saving employee...");
            new SwingWorker<ResponseEnvelope, Void>() {
                @Override
                protected ResponseEnvelope doInBackground() throws Exception {
                    return request(host, port, type, token, payload);
                }

                @Override
                protected void done() {
                    setBusy(false, "");
                    try {
                        ResponseEnvelope response = get();
                        if (response.status() != ResponseStatus.OK) {
                            status.setText("Save failed: " + response.error().message());
                            return;
                        }
                        status.setText("Employee saved.");
                        loadEmployees();
                    } catch (Exception exception) {
                        status.setText("Save failed: " + errorMessage(exception));
                    }
                }
            }.execute();
        }

        private void setBusy(boolean busy, String message) {
            query.setEnabled(!busy);
            table.setEnabled(!busy);
            status.setText(message);
        }
    }

    private static final class EmployeeDialog extends JDialog {
        private final JTextField employeeCode = new JTextField(20);
        private final JTextField fullName = new JTextField(20);
        private final JComboBox<CatalogChoice> department;
        private final JComboBox<CatalogChoice> position;
        private final JComboBox<String> status = new JComboBox<>(new String[]{"ACTIVE", "INACTIVE"});
        private ObjectNode savedPayload;

        private EmployeeDialog(
                JFrame owner,
                EmployeeView employee,
                List<CatalogChoice> departments,
                List<CatalogChoice> positions
        ) {
            super(owner, employee == null ? "New Casual profile" : "Edit Casual profile", true);
            this.department = new JComboBox<>(departments.toArray(CatalogChoice[]::new));
            this.position = new JComboBox<>(positions.toArray(CatalogChoice[]::new));
            JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
            fields.add(new JLabel("Employee code"));
            fields.add(employeeCode);
            fields.add(new JLabel("Full name"));
            fields.add(fullName);
            fields.add(new JLabel("Department"));
            fields.add(department);
            fields.add(new JLabel("Position"));
            fields.add(position);
            fields.add(new JLabel("Status"));
            fields.add(status);
            JButton save = new JButton("Save");
            JButton cancel = new JButton("Cancel");
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            buttons.add(cancel);
            buttons.add(save);
            add(fields, BorderLayout.CENTER);
            add(buttons, BorderLayout.SOUTH);
            if (employee != null) {
                employeeCode.setText(employee.employeeCode());
                fullName.setText(employee.fullName());
                status.setSelectedItem(employee.status());
                selectCatalog(department, employee.departmentId());
                selectCatalog(position, employee.positionId());
            }
            cancel.addActionListener(event -> dispose());
            save.addActionListener(event -> save(employee));
            pack();
            setLocationRelativeTo(owner);
        }

        private void save(EmployeeView employee) {
            if (employeeCode.getText().isBlank() || fullName.getText().isBlank()) {
                JOptionPane.showMessageDialog(this, "Employee code and full name are required.");
                return;
            }
            CatalogChoice selectedDepartment = (CatalogChoice) department.getSelectedItem();
            CatalogChoice selectedPosition = (CatalogChoice) position.getSelectedItem();
            if (selectedDepartment == null || selectedPosition == null) {
                JOptionPane.showMessageDialog(this, "Select a department and a position.");
                return;
            }
            savedPayload = JsonNodeFactory.instance.objectNode()
                    .put("employeeCode", employeeCode.getText().trim())
                    .put("fullName", fullName.getText().trim())
                    .put("departmentId", selectedDepartment.id())
                    .put("positionId", selectedPosition.id())
                    .put("status", (String) status.getSelectedItem());
            if (employee != null) {
                savedPayload.put("employeeId", employee.employeeId());
            }
            dispose();
        }

        private static void selectCatalog(JComboBox<CatalogChoice> combo, long id) {
            for (int index = 0; index < combo.getItemCount(); index++) {
                if (combo.getItemAt(index).id() == id) {
                    combo.setSelectedIndex(index);
                    return;
                }
            }
        }
    }

    private static List<CatalogChoice> readCatalog(JsonNode values) {
        List<CatalogChoice> result = new ArrayList<>();
        for (JsonNode value : values) {
            result.add(new CatalogChoice(
                    value.path("id").asLong(),
                    value.path("name").asText(),
                    value.path("status").asText()
            ));
        }
        return List.copyOf(result);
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

    private record EmployeeView(
            long employeeId,
            String employeeCode,
            String fullName,
            long departmentId,
            String departmentName,
            long positionId,
            String positionName,
            String status
    ) {
    }

    private record CatalogChoice(long id, String name, String status) {
        @Override
        public String toString() {
            return name + ("ACTIVE".equals(status) ? "" : " (inactive)");
        }
    }

    private record Catalogs(List<CatalogChoice> departments, List<CatalogChoice> positions) {
    }
}
