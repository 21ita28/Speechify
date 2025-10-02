package com.speechify;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

public class UserService {
    private static final String DB_FILE = "db.json";
    private static final String USERS_KEY = "users";
    private final ObjectMapper objectMapper;
    private ClientRepository clientRepository;

    public UserService() {
        this.objectMapper = new ObjectMapper();
        this.clientRepository = new ClientRepository(); // Initialize here or via DI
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
                System.err.println("Error reading database file: " + e.getMessage());
                return null;
            }
        });
    }

    /**
     * Writes the root ObjectNode to the database file asynchronously.
     */
    private CompletableFuture<Boolean> writeDatabaseRootAsync(ObjectNode root) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                objectMapper.writeValue(new File(DB_FILE), root);
                return true;
            } catch (IOException e) {
                System.err.println("Error writing to database file: " + e.getMessage());
                return false;
            }
        });
    }

    private void setCreditLimit(User user, String clientName) {
        switch (clientName) {
            case "VeryImportantClient":
                user.setHasCreditLimit(false);
                user.setCreditLimit(0); // Set 0 for consistency
                break;
            case "ImportantClient":
                user.setHasCreditLimit(true);
                user.setCreditLimit(20000); // 10000 * 2
                break;
            default: // Covers "Client" and any other client
                user.setHasCreditLimit(true);
                user.setCreditLimit(10000);
                break;
        }
    }

    public CompletableFuture<Boolean> addUser(
            String firstname,
            String surname,
            String email,
            LocalDate dateOfBirth,
            String clientId) {

        if (firstname == null || surname == null || email == null || dateOfBirth == null) {
            return CompletableFuture.completedFuture(false);
        }

        // Check age upfront (synchronous)
        int age = Period.between(dateOfBirth, LocalDate.now()).getYears();
        if (age < 21) {
            return CompletableFuture.completedFuture(false);
        }

        // 1. Read the DB file asynchronously
        return readDatabaseRootAsync().thenCompose(root -> {
            if (root == null) {
                return CompletableFuture.completedFuture(false);
            }

            JsonNode usersNode = root.get(USERS_KEY);
            if (usersNode == null || !usersNode.isArray()) {
                return CompletableFuture.completedFuture(false);
            }
            ArrayNode users = (ArrayNode) usersNode;

            // 2. Check for duplicate email (synchronous)
            for (int i = 0; i < users.size(); i++) {
                ObjectNode userNode = (ObjectNode) users.get(i);
                if (userNode.get("email").asText().equals(email)) {
                    return CompletableFuture.completedFuture(false);
                }
            }

            // 3. Get client asynchronously and proceed
            return clientRepository.getById(clientId).thenCompose(client -> {
                if (client == null) {
                    System.err.println("Client not found");
                    return CompletableFuture.completedFuture(false);
                }

                // 4. Create User and set credit limit
                User user = new User();
                user.setId(UUID.randomUUID().toString());
                user.setClient(client);
                user.setDateOfBirth(dateOfBirth);
                user.setEmail(email);
                user.setFirstname(firstname);
                user.setSurname(surname);
                
                setCreditLimit(user, client.getName());

                // 5. Add user to DB structure and write asynchronously
                users.add(objectMapper.valueToTree(user));
                return writeDatabaseRootAsync(root);
            });
        });
    }

    public CompletableFuture<Boolean> updateUser(User user) {
        if (user == null) {
            return CompletableFuture.completedFuture(false);
        }

        return readDatabaseRootAsync().thenCompose(root -> {
            if (root == null) {
                return CompletableFuture.completedFuture(false);
            }

            JsonNode usersNode = root.get(USERS_KEY);
            if (usersNode == null || !usersNode.isArray()) {
                return CompletableFuture.completedFuture(false);
            }
            ArrayNode users = (ArrayNode) usersNode;

            // Find and update user
            for (int i = 0; i < users.size(); i++) {
                ObjectNode userNode = (ObjectNode) users.get(i);
                if (userNode.get("id").asText().equals(user.getId())) {
                    users.set(i, objectMapper.valueToTree(user));
                    return writeDatabaseRootAsync(root);
                }
            }
            return CompletableFuture.completedFuture(false); // User not found
        });
    }

    public CompletableFuture<List<User>> getAllUsers() {
        return readDatabaseRootAsync().thenApply(root -> {
            if (root == null) {
                return new ArrayList<>();
            }

            JsonNode usersNode = root.get(USERS_KEY);
            if (usersNode == null || !usersNode.isArray()) {
                return new ArrayList<>();
            }
            ArrayNode users = (ArrayNode) usersNode;

            List<User> userList = new ArrayList<>();
            for (int i = 0; i < users.size(); i++) {
                try {
                    User user = objectMapper.treeToValue(users.get(i), User.class);
                    userList.add(user);
                } catch (IOException e) {
                    System.err.println("Error deserializing user in getAllUsers: " + e.getMessage());
                }
            }
            return userList;
        });
    }

    public CompletableFuture<User> getUserByEmail(String email) {
        return readDatabaseRootAsync().thenApply(root -> {
            if (root == null) {
                return null;
            }

            JsonNode usersNode = root.get(USERS_KEY);
            if (usersNode == null || !usersNode.isArray()) {
                return null;
            }
            ArrayNode users = (ArrayNode) usersNode;

            for (int i = 0; i < users.size(); i++) {
                ObjectNode userNode = (ObjectNode) users.get(i);
                if (userNode.get("email").asText().equals(email)) {
                    try {
                        return objectMapper.treeToValue(userNode, User.class);
                    } catch (IOException e) {
                        System.err.println("Error deserializing user by email: " + e.getMessage());
                        return null;
                    }
                }
            }
            return null;
        });
    }
}