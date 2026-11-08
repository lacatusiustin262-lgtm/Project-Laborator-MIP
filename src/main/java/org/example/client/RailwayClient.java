package org.example.client;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.example.protocol.Protocol;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class RailwayClient {

    public static void main(String[] args) {
        try (Socket socket = new Socket("127.0.0.1", 5000);
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             Scanner scan = new Scanner(System.in)) {

            System.out.println("Client feroviar. LOGIN utilizator parola; HELP pentru comenzi.");

            while (true) {
                System.out.print("> ");
                if (!scan.hasNextLine()) {
                    break;
                }

                String line = scan.nextLine().trim();
                if (line.isEmpty()) {
                    continue;
                }

                ObjectNode request;

                if (line.startsWith("{")) {
                    request = (ObjectNode) Protocol.JSON.readTree(line);
                } else {
                    String[] parts = line.split("\\s+");
                    String op = parts[0].toUpperCase(Locale.ROOT);
                    request = Protocol.request(op);

                    switch (op) {
                        case "LOGIN":
                            if (parts.length < 3) {
                                System.out.println("LOGIN user parola");
                                continue;
                            }
                            request.put("username", parts[1]);
                            request.put("password", parts[2]);
                            break;

                        case "TRAIN":
                        case "DELETE_TRAIN":
                            if (parts.length < 2) {
                                System.out.println("Lipseste ID-ul");
                                continue;
                            }
                            request.put("id", parts[1]);
                            break;

                        case "DELETE_STATION":
                            if (parts.length < 2) {
                                System.out.println("DELETE_STATION id");
                                continue;
                            }
                            request.put("id", Integer.parseInt(parts[1]));
                            break;

                        case "ADD_STATION":
                            if (parts.length < 4) {
                                System.out.println("ADD_STATION id nume nrLinii");
                                continue;
                            }
                            request.put("id", Integer.parseInt(parts[1]));
                            request.put("name", parts[2]);
                            request.put("platformCount", Integer.parseInt(parts[3]));
                            break;

                        case "DELAY":
                            if (parts.length < 4) {
                                System.out.println("DELAY idTren idGara minute");
                                continue;
                            }
                            request.put("id", parts[1]);
                            request.put("stationId", Integer.parseInt(parts[2]));
                            request.put("minutes", Integer.parseInt(parts[3]));
                            break;

                        case "REPORT":
                            request.put("type", parts.length > 1 ? parts[1] : "DAILY");
                            break;

                        case "ADD_TRAIN":
                        case "ADD_USER":
                        case "EDIT_TRAIN":
                            System.out.println("Pentru aceasta operatie foloseste o cerere JSON pe o singura linie (vezi README).");
                            continue;

                        default:
                            break;
                    }
                }

                out.println(request);
                String reply = in.readLine();
                if (reply == null) {
                    System.out.println("Server deconectat");
                    break;
                }

                System.out.println(Protocol.JSON.readTree(reply).toPrettyString());

                if (request.path("op").asText().equalsIgnoreCase("EXIT")) {
                    break;
                }
            }
        } catch (Exception e) {
            System.err.println("Eroare client: " + e.getMessage());
        }
    }
}
