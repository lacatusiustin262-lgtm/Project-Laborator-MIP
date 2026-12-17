package org.example.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RailwayClient {
    private static final Pattern AUTH_OK_PATTERN = Pattern.compile("^OK: Autentificat ca (\\S+)\\b.*");
    private static final String LOGOUT_OK_MESSAGE = "OK: Te-ai delogat.";

    public static void main(String[] args) {
        String host = "localhost";
        int port = 5555;
        AtomicReference<String> currentUser = new AtomicReference<>(null);

        try (Socket socket = new Socket(host, port);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             Scanner scanner = new Scanner(System.in)) {

            Thread readerThread = new Thread(() -> {
                try {
                    String serverLine;
                    while ((serverLine = in.readLine()) != null) {
                        String trimmedLine = serverLine.trim();
                        Matcher matcher = AUTH_OK_PATTERN.matcher(trimmedLine);
                        if (matcher.matches()) {
                            currentUser.set(matcher.group(1));
                        } else if (LOGOUT_OK_MESSAGE.equals(trimmedLine)) {
                            currentUser.set(null);
                        }
                        System.out.println("\r[SERVER] " + serverLine);
                        printPrompt(currentUser.get());
                    }
                } catch (IOException ignored) {
                }
            });
            readerThread.setDaemon(true);
            readerThread.start();

            System.out.println("Conectat la " + host + ":" + port + ". Scrie comenzi (ex: LOGIN operator 1234, LOGOUT, TRAINS, EXIT):");
            printPrompt(currentUser.get());

            while (scanner.hasNextLine()) {
                String command = scanner.nextLine();
                out.println(command);
                if ("EXIT".equalsIgnoreCase(command.trim())) {
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("Eroare la conectarea/comunicarea cu serverul: " + e.getMessage());
        }
    }

    private static void printPrompt(String username) {
        if (username == null || username.isBlank()) {
            System.out.print("> ");
        } else {
            System.out.print(username + "@CFR: ");
        }
        System.out.flush();
    }
}
