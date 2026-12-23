package com.casualmanage.client;

import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.casualmanage.shared.protocol.ResponseStatus;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Arrays;
import java.util.function.Consumer;

public final class ConnectionTestApp {
    private ConnectionTestApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(ConnectionTestApp::showWindow);
    }

    private static void showWindow() {
        JFrame frame = new JFrame("Casual Manage - TCP connection test");
        JTextField hostField = new JTextField("127.0.0.1", 14);
        JTextField portField = new JTextField("5050", 6);
        JTextField loginNameField = new JTextField(14);
        JPasswordField passwordField = new JPasswordField(14);
        JLabel statusLabel = new JLabel("Not connected");
        JButton pingButton = new JButton("Test TCP");
        JButton loginButton = new JButton("Login");
        JButton logoutButton = new JButton("Logout");
        String[] sessionToken = {null};

        JPanel settings = new JPanel(new GridLayout(0, 1));
        JPanel serverSettings = new JPanel(new FlowLayout(FlowLayout.LEFT));
        serverSettings.add(new JLabel("Server:"));
        serverSettings.add(hostField);
        serverSettings.add(new JLabel("Port:"));
        serverSettings.add(portField);
        serverSettings.add(pingButton);
        JPanel credentials = new JPanel(new FlowLayout(FlowLayout.LEFT));
        credentials.add(new JLabel("Login:"));
        credentials.add(loginNameField);
        credentials.add(new JLabel("Password:"));
        credentials.add(passwordField);
        credentials.add(loginButton);
        credentials.add(logoutButton);
        settings.add(serverSettings);
        settings.add(credentials);

        pingButton.addActionListener(event -> {
            runRequest(hostField, portField, pingButton, ProtocolMessages.PING, null,
                    JsonNodeFactory.instance.objectNode(), response -> {
                        if (response.status() == ResponseStatus.OK) {
                            statusLabel.setText("TCP connected. Server time: "
                                    + response.payload().path("serverTime").asText());
                        } else {
                            statusLabel.setText(response.error().message());
                        }
                    }, statusLabel);
        });

        loginButton.addActionListener(event -> {
            char[] password = passwordField.getPassword();
            var payload = JsonNodeFactory.instance.objectNode()
                    .put("loginName", loginNameField.getText().trim())
                    .put("password", new String(password));
            Arrays.fill(password, '\0');
            passwordField.setText("");
            runRequest(hostField, portField, loginButton, ProtocolMessages.LOGIN, null, payload, response -> {
                if (response.status() == ResponseStatus.OK) {
                    sessionToken[0] = response.payload().path("sessionToken").asText();
                    statusLabel.setText("Logged in as "
                            + response.payload().path("displayName").asText()
                            + " — roles: " + response.payload().path("roles"));
                } else {
                    statusLabel.setText(response.error().message());
                }
            }, statusLabel);
        });

        logoutButton.addActionListener(event -> {
            String token = sessionToken[0];
            runRequest(hostField, portField, logoutButton, ProtocolMessages.LOGOUT, token,
                    JsonNodeFactory.instance.objectNode(), response -> {
                        sessionToken[0] = null;
                        if (response.status() == ResponseStatus.OK) {
                            statusLabel.setText("Logged out.");
                        } else {
                            statusLabel.setText(response.error().message());
                        }
                    }, statusLabel);
        });

        frame.add(settings, BorderLayout.NORTH);
        frame.add(statusLabel, BorderLayout.CENTER);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(520, 140);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static void runRequest(
            JTextField hostField,
            JTextField portField,
            JButton button,
            String requestType,
            String sessionToken,
            com.fasterxml.jackson.databind.JsonNode payload,
            Consumer<ResponseEnvelope> onResponse,
            JLabel statusLabel
    ) {
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65_535) {
                throw new NumberFormatException("Port must be from 1 to 65535");
            }
        } catch (NumberFormatException exception) {
            statusLabel.setText("Invalid port: " + exception.getMessage());
            return;
        }
        String host = hostField.getText().trim();
        if (host.isBlank()) {
            statusLabel.setText("Server host is required.");
            return;
        }

        button.setEnabled(false);
        statusLabel.setText("Connecting...");
        new SwingWorker<ResponseEnvelope, Void>() {
            @Override
            protected ResponseEnvelope doInBackground() throws Exception {
                try (TcpClient client = new TcpClient()) {
                    return client.send(host, port, requestType, sessionToken, payload);
                } finally {
                    if (payload instanceof com.fasterxml.jackson.databind.node.ObjectNode objectPayload) {
                        objectPayload.remove("password");
                    }
                }
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                try {
                    onResponse.accept(get());
                } catch (Exception exception) {
                    Throwable cause = exception.getCause();
                    String message = cause == null ? exception.getMessage() : cause.getMessage();
                    statusLabel.setText("Request failed: " + message);
                }
            }
        }.execute();
    }
}
