package com.peerpay.net;

import com.peerpay.storage.db.Jpa;
import com.peerpay.util.Config;
import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.*;
import java.util.Locale;




public class SqlServer {

    private final int port;
    private final Config cfg;
    private volatile boolean running = true;

    // ca să putem opri accept() din stop()
    private volatile ServerSocket serverSocket;

    public SqlServer(int port, Config cfg) {
        this.port = port;
        this.cfg = cfg;
    }

    public void stop() {
        running = false;
        // oprește accept() imediat
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
    }

    public void start() {
        try (ServerSocket server = new ServerSocket(port)) {
            this.serverSocket = server;
            System.out.println("[SqlServer] Listening on port " + port);

            while (running) {
                Socket client;
                try {
                    client = server.accept();
                } catch (IOException acceptEx) {
                    if (!running) break;
                    System.err.println("[SqlServer] ACCEPT ERROR: " + acceptEx.getMessage());
                    continue;
                }

                System.out.println("[SqlServer] Client connected: " + client.getInetAddress());

                Thread t = new Thread(
                        () -> handleClient(client),
                        "SqlClientHandler-" + client.getInetAddress() + ":" + client.getPort()
                );
                t.setDaemon(true);
                t.start();
            }

        } catch (IOException e) {
            if (running) {
                System.err.println("[SqlServer] ERROR: " + e.getMessage());
            } else {
                System.out.println("[SqlServer] Stopped.");
            }
        } finally {
            this.serverSocket = null;
        }
    }

    private void handleClient(Socket client) {
        try (Socket s = client;
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream()))) {
            String sql = in.readLine();
            if (sql == null || sql.trim().isEmpty()) {
                out.write("ERR\tEmpty SQL\n");
                out.write("END\n");
                out.flush();
                return;
            }
            runSqlAndWrite(sql, out);
        } catch (Exception e) {
            // best-effort response (dacă se poate)
            try {
                OutputStream os = client.getOutputStream();
                os.write(("ERR\t" + safeMsg(e) + "\nEND\n").getBytes());
                os.flush();
            } catch (Exception ignored) {
            }
        }
    }

    private void runSqlAndWrite(String sql, BufferedWriter out) throws Exception {
        try (Connection conn = Jpa.jdbc(cfg);
             Statement st = conn.createStatement()) {

            String trimmed = sql.trim().toLowerCase(Locale.ROOT);

            if (trimmed.startsWith("select") ||
                    trimmed.startsWith("show") ||
                    trimmed.startsWith("describe")) {

                try (ResultSet rs = st.executeQuery(sql)) {
                    ResultSetMetaData meta = rs.getMetaData();
                    int colCount = meta.getColumnCount();

                    out.write("OK\tSELECT\t0\n");

                    // header
                    for (int i = 1; i <= colCount; i++) {
                        out.write(meta.getColumnLabel(i));
                        out.write(i == colCount ? "\n" : "\t");
                    }

                    int rows = 0;
                    while (rs.next()) {
                        for (int i = 1; i <= colCount; i++) {
                            Object v = rs.getObject(i);
                            out.write(v == null ? "NULL" : String.valueOf(v));
                            out.write(i == colCount ? "\n" : "\t");
                        }
                        rows++;
                    }

                    out.write("ROWS\t" + rows + "\n");
                    out.write("END\n");
                    out.flush();
                }

            } else {
                int affected = st.executeUpdate(sql);
                out.write("OK\tUPDATE\t" + affected + "\n");
                out.write("AFFECTED\t" + affected + "\n");
                out.write("END\n");
                out.flush();
            }

        } catch (SQLException ex) {
            out.write("ERR\t" + ex.getMessage().replace("\n", " ") + "\n");
            out.write("END\n");
            out.flush();
        }
    }

    private String safeMsg(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isBlank()) return e.getClass().getSimpleName();
        return m.replace("\n", " ").replace("\r", " ");
    }
}
