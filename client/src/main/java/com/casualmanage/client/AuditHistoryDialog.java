package com.casualmanage.client;

import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.casualmanage.shared.protocol.ResponseStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

final class AuditHistoryDialog extends JDialog {
    private static final int PAGE_SIZE = 100;
    private final String host;
    private final int port;
    private final String token;
    private final String requestType;
    private final JLabel status = new JLabel("Loading audit history...");
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID", "Time (UTC)", "Actor", "Action", "Entity", "Entity ID", "Details"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JButton loadMore = new JButton("Load more");
    private int offset;

    AuditHistoryDialog(
            Window owner,
            String host,
            int port,
            String token,
            String requestType,
            String title
    ) {
        super(owner, title, ModalityType.MODELESS);
        this.host = host;
        this.port = port;
        this.token = token;
        this.requestType = requestType;

        JButton refresh = new JButton("Refresh");
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        toolbar.add(refresh);
        toolbar.add(loadMore);
        add(toolbar, BorderLayout.NORTH);
        add(new JScrollPane(new JTable(tableModel)), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1100, 450);
        setLocationRelativeTo(owner);

        refresh.addActionListener(event -> {
            offset = 0;
            tableModel.setRowCount(0);
            loadPage();
        });
        loadMore.addActionListener(event -> loadPage());
        loadPage();
    }

    private void loadPage() {
        loadMore.setEnabled(false);
        status.setText("Loading audit history...");
        ObjectNode payload = JsonNodeFactory.instance.objectNode()
                .put("offset", offset)
                .put("limit", PAGE_SIZE);
        new SwingWorker<List<AuditRow>, Void>() {
            @Override
            protected List<AuditRow> doInBackground() throws Exception {
                ResponseEnvelope response;
                try (TcpClient client = new TcpClient()) {
                    response = client.send(host, port, requestType, token, payload);
                }
                if (response.status() != ResponseStatus.OK) {
                    throw new IllegalStateException(response.error().message());
                }
                List<AuditRow> rows = new ArrayList<>();
                for (JsonNode event : response.payload().path("events")) {
                    rows.add(new AuditRow(
                            event.path("auditId").asLong(),
                            event.path("occurredAt").asText(),
                            event.path("actorLoginName").asText(),
                            event.path("actionCode").asText(),
                            event.path("entityType").asText(),
                            event.path("entityId").asLong(),
                            event.path("details").toString()
                    ));
                }
                return List.copyOf(rows);
            }

            @Override
            protected void done() {
                try {
                    List<AuditRow> rows = get();
                    for (AuditRow row : rows) {
                        tableModel.addRow(new Object[]{
                                row.auditId(),
                                row.occurredAt(),
                                row.actor(),
                                row.action(),
                                row.entityType(),
                                row.entityId(),
                                row.details()
                        });
                    }
                    offset += rows.size();
                    loadMore.setEnabled(rows.size() == PAGE_SIZE);
                    status.setText(tableModel.getRowCount() + " audit event(s) loaded.");
                } catch (Exception exception) {
                    loadMore.setEnabled(true);
                    status.setText("Could not load audit history: " + errorMessage(exception));
                }
            }
        }.execute();
    }

    private static String errorMessage(Exception exception) {
        Throwable cause = exception.getCause() == null ? exception : exception.getCause();
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private record AuditRow(
            long auditId,
            String occurredAt,
            String actor,
            String action,
            String entityType,
            long entityId,
            String details
    ) {
    }
}
