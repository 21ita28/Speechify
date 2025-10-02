package com.speechify;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

public class ClientRepository {
    private static final String DB_FILE = "db.json";
    private static final String CLIENTS_KEY = "clients";
    private final ObjectMapper objectMapper;

    public ClientRepository() {
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Reads the root ObjectNode from the database file asynchronously.
     */
    private CompletableFuture<ObjectNode> readDatabaseRootAsync() {
        return CompletableFuture.supplyAsync(() -> {
            File dbFile = new File(DB_FILE);
            if (!dbFile.exists()) {
                return null;
            }
            try {
                return (ObjectNode) objectMapper.readTree(dbFile);
            } catch (IOException e) {
                // Proper logging would be done here
                System.err.println("Error reading database file: " + e.getMessage());
                return null;
            }
        });
    }

    public CompletableFuture<Client> getById(String id) {
        return readDatabaseRootAsync().thenApply(root -> {
            if (root == null) {
                return null;
            }
            
            JsonNode clientsNode = root.get(CLIENTS_KEY);
            if (clientsNode == null || !clientsNode.isArray()) {
                return null;
            }
            ArrayNode clients = (ArrayNode) clientsNode;

            for (int i = 0; i < clients.size(); i++) {
                ObjectNode clientNode = (ObjectNode) clients.get(i);
                if (clientNode.get("id").asText().equals(id)) {
                    try {
                        // Use ObjectMapper to directly deserialize the node
                        return objectMapper.treeToValue(clientNode, Client.class);
                    } catch (IOException e) {
                        System.err.println("Error deserializing client: " + e.getMessage());
                        return null;
                    }
                }
            }
            return null;
        });
    }

    public CompletableFuture<List<Client>> getAll() {
        return readDatabaseRootAsync().thenApply(root -> {
            if (root == null) {
                return new ArrayList<>();
            }

            JsonNode clientsNode = root.get(CLIENTS_KEY);
            if (clientsNode == null || !clientsNode.isArray()) {
                return new ArrayList<>();
            }
            ArrayNode clients = (ArrayNode) clientsNode;
            
            List<Client> clientList = new ArrayList<>();
            for (int i = 0; i < clients.size(); i++) {
                ObjectNode clientNode = (ObjectNode) clients.get(i);
                try {
                    // Use ObjectMapper to directly deserialize the node
                    clientList.add(objectMapper.treeToValue(clientNode, Client.class));
                } catch (IOException e) {
                    System.err.println("Error deserializing client in getAll: " + e.getMessage());
                    // Skip bad object
                }
            }
            return clientList;
        });
    }
}