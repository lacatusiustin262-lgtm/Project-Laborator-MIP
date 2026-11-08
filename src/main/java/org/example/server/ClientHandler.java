package org.example.server;

import org.example.protocol.Protocol;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class ClientHandler implements Runnable {

    private final Socket socket;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    public void run() {
        CommandProcessor processor = new CommandProcessor();

        try (Socket c = socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(c.getOutputStream(), StandardCharsets.UTF_8), true)) {

            String line;
            while ((line = in.readLine()) != null) {
                if (line.length() > 65536) {
                    out.println(Protocol.response(false, "Mesaj prea mare"));
                    break;
                }

                try {
                    var req = Protocol.JSON.readTree(line);
                    if (req == null || !req.isObject()) {
                        out.println(Protocol.response(false, "Cerere JSON obiect necesara"));
                        continue;
                    }

                    if (req.path("op").asText().equalsIgnoreCase("EXIT")) {
                        out.println(Protocol.response(true, "La revedere"));
                        break;
                    }

                    out.println(processor.process(req));
                } catch (Exception e) {
                    out.println(Protocol.response(false, "JSON invalid"));
                }
            }
        } catch (IOException e) {
            System.err.println("Client deconectat: " + e.getMessage());
        }
    }
}
