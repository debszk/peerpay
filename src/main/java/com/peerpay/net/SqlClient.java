package com.peerpay.net;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

public class SqlClient {

    public static class Response {
        public boolean ok;
        public String type;   // SELECT or UPDATE or ERR
        public String message;
        public List<String> header = new ArrayList<>();
        public List<List<String>> rows = new ArrayList<>();
        public int affected = 0;
    }

    private final String host;
    private final int port;

    public SqlClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public Response send(String sql) throws Exception {
        Response r = new Response();

        try (Socket s = new Socket(host, port);
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream()));
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()))) {

            out.write(sql.replace("\n", " ").trim());
            out.write("\n");
            out.flush();

            String first = in.readLine(); // OK\tSELECT\t0  or ERR\tmsg
            if (first == null) throw new IOException("No response from server.");

            String[] parts = first.split("\t", 3);
            if (parts.length >= 1 && "ERR".equals(parts[0])) {
                r.ok = false;
                r.type = "ERR";
                r.message = (parts.length >= 2 ? parts[1] : "Error");
                return r;
            }

            if (parts.length >= 2 && "OK".equals(parts[0])) {
                r.ok = true;
                r.type = parts[1];
            }

            if ("SELECT".equalsIgnoreCase(r.type)) {
                String headerLine = in.readLine();
                if (headerLine != null && !headerLine.equals("END")) {
                    for (String h : headerLine.split("\t")) r.header.add(h);
                }

                String line;
                while ((line = in.readLine()) != null) {
                    if (line.equals("END")) break;
                    if (line.startsWith("ROWS\t")) continue;

                    String[] cols = line.split("\t", -1);
                    List<String> row = new ArrayList<>();
                    for (String c : cols) row.add(c);
                    r.rows.add(row);
                }
                r.message = "OK (SELECT) rows: " + r.rows.size();
            } else {
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.equals("END")) break;
                    if (line.startsWith("AFFECTED\t")) {
                        try { r.affected = Integer.parseInt(line.split("\t")[1]); } catch (Exception ignore) {}
                    }
                }
                r.message = "OK (UPDATE) affected: " + r.affected;
            }

            return r;
        }
    }
}
