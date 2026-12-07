package com.musketeers.api;

import com.musketeers.api.vaults.VaultController;
import com.musketeers.domain.User;
import com.musketeers.domain.vault.Backlink;
import com.musketeers.domain.vault.FileType;
import com.musketeers.domain.vault.Folder;
import com.musketeers.domain.vault.Vault;
import com.musketeers.domain.vault.VaultFile;
import com.musketeers.repository.UserRepository;
import com.musketeers.service.TokenService;
import com.musketeers.service.vault.VaultService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@QuarkusTest
@TestHTTPEndpoint(VaultController.class)
public class VaultControllerDeletionIntegrationTests {
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final List<String> CREATE_REJECTING_TRIGGER = List.of(
            """
            CREATE FUNCTION reject_file_delete() RETURNS trigger AS $$
            BEGIN
                RAISE EXCEPTION 'file deletion rejected by test';
            END;
            $$ LANGUAGE plpgsql
            """,
            "CREATE TRIGGER reject_file_delete BEFORE DELETE ON files FOR EACH ROW EXECUTE FUNCTION reject_file_delete()"
    );
    private static final List<String> DROP_REJECTING_TRIGGER = List.of(
            "DROP TRIGGER IF EXISTS reject_file_delete ON files",
            "DROP FUNCTION IF EXISTS reject_file_delete()"
    );

    @Inject
    UserRepository userRepository;

    @Inject
    TokenService tokenService;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    void startFromAnEmptyDatabase() {
        QuarkusTransaction.requiringNew().run(() -> userRepository.deleteAll());
    }

    @Test
    void getContentCounts_ReturnsTheNoteAndCanvasCountsOfThatVaultOnly() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createFilledVault(user);
        createFilledVault(user);

        getContentCounts(tokenFor(user), vaultId).statusCode(200)
                .body("noteCount", is(2))
                .body("canvasCount", is(1));
    }

    @Test
    void getContentCounts_WhenVaultIsEmpty_ReturnsZeros() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createVault(user, "Empty");

        getContentCounts(tokenFor(user), vaultId).statusCode(200)
                .body("noteCount", is(0))
                .body("canvasCount", is(0));
    }

    @Test
    void getContentCounts_WhenVaultBelongsToAnotherUser_Returns404() {
        User owner = createUser("ada@example.com", Instant.now());
        User other = createUser("grace@example.com", Instant.now());
        UUID vaultId = createFilledVault(owner);

        getContentCounts(tokenFor(other), vaultId).statusCode(404)
                .contentType(PROBLEM_JSON)
                .body("detail", containsString(vaultId.toString()));
    }

    @Test
    void getContentCounts_WhenEmailIsNotVerified_Returns403() {
        User user = createUser("ada@example.com", null);
        UUID vaultId = createVault(user, "Personal");

        getContentCounts(tokenFor(user), vaultId).statusCode(403)
                .contentType(PROBLEM_JSON)
                .body("detail", equalTo(VaultService.UNVERIFIED_EMAIL_MESSAGE));
    }

    @Test
    void getContentCounts_WithoutToken_Returns401() {
        given().when().get(UUID.randomUUID() + "/content-counts").then().statusCode(401);
    }

    @Test
    void deleteVault_RemovesTheVaultAndEverythingInItAndKeepsOtherVaults() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createFilledVault(user);
        UUID keptVaultId = createFilledVault(user);

        deleteVault(tokenFor(user), vaultId).statusCode(204).body(emptyOrNullString());

        assertEquals(0L, countIn("vaults", "id", vaultId));
        assertEquals(0L, countIn("folders", "vault_id", vaultId));
        assertEquals(0L, countIn("files", "vault_id", vaultId));
        assertEquals(0L, countIn("backlinks", "vault_id", vaultId));
        assertEquals(1L, countIn("vaults", "id", keptVaultId));
        assertEquals(2L, countIn("folders", "vault_id", keptVaultId));
        assertEquals(3L, countIn("files", "vault_id", keptVaultId));
        assertEquals(1L, countIn("backlinks", "vault_id", keptVaultId));
    }

    @Test
    void deleteVault_WhenItIsTheLastOpenedVault_ClearsThePointer() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createVault(user, "Personal");
        setLastOpenedVault(user, vaultId);

        deleteVault(tokenFor(user), vaultId).statusCode(204);

        assertNull(lastOpenedVault(user));
    }

    @Test
    void deleteVault_WhenAnotherVaultIsTheLastOpened_KeepsThePointer() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createVault(user, "Old");
        UUID openVaultId = createVault(user, "Current");
        setLastOpenedVault(user, openVaultId);

        deleteVault(tokenFor(user), vaultId).statusCode(204);

        assertEquals(openVaultId, lastOpenedVault(user));
    }

    @Test
    void deleteVault_WhenVaultBelongsToAnotherUser_Returns404AndKeepsIt() {
        User owner = createUser("ada@example.com", Instant.now());
        User other = createUser("grace@example.com", Instant.now());
        UUID vaultId = createFilledVault(owner);

        deleteVault(tokenFor(other), vaultId).statusCode(404).contentType(PROBLEM_JSON);

        assertEquals(1L, countIn("vaults", "id", vaultId));
        assertEquals(3L, countIn("files", "vault_id", vaultId));
    }

    @Test
    void deleteVault_WhenVaultDoesNotExist_Returns404() {
        User user = createUser("ada@example.com", Instant.now());
        UUID missingId = UUID.randomUUID();

        deleteVault(tokenFor(user), missingId).statusCode(404)
                .contentType(PROBLEM_JSON)
                .body("detail", containsString(missingId.toString()));
    }

    @Test
    void deleteVault_WhenEmailIsNotVerified_Returns403AndKeepsIt() {
        User user = createUser("ada@example.com", null);
        UUID vaultId = createVault(user, "Personal");

        deleteVault(tokenFor(user), vaultId).statusCode(403)
                .contentType(PROBLEM_JSON)
                .body("detail", equalTo(VaultService.UNVERIFIED_EMAIL_MESSAGE));

        assertEquals(1L, countIn("vaults", "id", vaultId));
    }

    @Test
    void deleteVault_WhenAccountNoLongerExists_Returns404() {
        User user = createUser("ada@example.com", Instant.now());
        String token = tokenFor(user);
        QuarkusTransaction.requiringNew().run(() -> userRepository.deleteAll());

        deleteVault(token, UUID.randomUUID()).statusCode(404).contentType(PROBLEM_JSON);
    }

    @Test
    void deleteVault_WithoutToken_Returns401() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createVault(user, "Personal");

        given().when().delete(vaultId.toString()).then().statusCode(401);

        assertEquals(1L, countIn("vaults", "id", vaultId));
    }

    @Test
    void deleteVault_WhenTheDeleteFailsPartWay_Returns500AndLeavesEverythingIntact() {
        User user = createUser("ada@example.com", Instant.now());
        UUID vaultId = createFilledVault(user);
        setLastOpenedVault(user, vaultId);
        runSql(CREATE_REJECTING_TRIGGER);

        try {
            deleteVault(tokenFor(user), vaultId).statusCode(500).contentType(PROBLEM_JSON);
        } finally {
            runSql(DROP_REJECTING_TRIGGER);
        }

        assertEquals(1L, countIn("vaults", "id", vaultId));
        assertEquals(2L, countIn("folders", "vault_id", vaultId));
        assertEquals(3L, countIn("files", "vault_id", vaultId));
        assertEquals(1L, countIn("backlinks", "vault_id", vaultId));
        assertEquals(vaultId, lastOpenedVault(user));
    }

    private ValidatableResponse getContentCounts(String token, UUID vaultId) {
        return given().header("Authorization", "Bearer " + token)
                .when().get(vaultId + "/content-counts")
                .then();
    }

    private ValidatableResponse deleteVault(String token, UUID vaultId) {
        return given().header("Authorization", "Bearer " + token)
                .when().delete(vaultId.toString())
                .then();
    }

    private User createUser(String email, Instant verifiedAt) {
        return inTransaction(() -> {
            User user = new User();
            user.email = email;
            user.passwordHash = "not-a-real-hash";
            user.emailVerifiedAt = verifiedAt;
            userRepository.persist(user);
            return user;
        });
    }

    private String tokenFor(User user) {
        return tokenService.issue(user);
    }

    private UUID createVault(User user, String name) {
        return inTransaction(() -> {
            Vault vault = new Vault();
            vault.id = UUID.randomUUID();
            vault.userId = user.id;
            vault.name = name;
            vault.createdAt = Instant.now();
            vault.lastUpdatedAt = Instant.now();
            entityManager.persist(vault);
            return vault.id;
        });
    }

    private UUID createFilledVault(User user) {
        UUID vaultId = createVault(user, "Filled");
        inTransaction(() -> {
            Folder parent = folder(vaultId, null);
            Folder child = folder(vaultId, parent.id);
            VaultFile note = file(vaultId, child.id, FileType.NOTE);
            VaultFile otherNote = file(vaultId, null, FileType.NOTE);
            VaultFile canvas = file(vaultId, parent.id, FileType.CANVAS);
            entityManager.persist(parent);
            entityManager.persist(child);
            entityManager.persist(note);
            entityManager.persist(otherNote);
            entityManager.persist(canvas);
            entityManager.persist(backlink(vaultId, note.id, canvas.id));
            return null;
        });
        return vaultId;
    }

    private void setLastOpenedVault(User user, UUID vaultId) {
        runUpdate("UPDATE users SET last_opened_vault_id = :vault WHERE id = :user", vaultId, user.id);
    }

    private UUID lastOpenedVault(User user) {
        return inTransaction(() -> (UUID) entityManager
                .createNativeQuery("SELECT last_opened_vault_id FROM users WHERE id = :user")
                .setParameter("user", user.id)
                .getSingleResult());
    }

    private long countIn(String table, String column, UUID id) {
        String sql = "SELECT count(*) FROM " + table + " WHERE " + column + " = :id";
        return inTransaction(() -> ((Number) entityManager.createNativeQuery(sql)
                .setParameter("id", id)
                .getSingleResult()).longValue());
    }

    private void runUpdate(String sql, UUID vaultId, UUID userId) {
        inTransaction(() -> entityManager.createNativeQuery(sql)
                .setParameter("vault", vaultId)
                .setParameter("user", userId)
                .executeUpdate());
    }

    private void runSql(List<String> statements) {
        inTransaction(() -> {
            statements.forEach(sql -> entityManager.createNativeQuery(sql).executeUpdate());
            return null;
        });
    }

    private static <T> T inTransaction(Callable<T> work) {
        return QuarkusTransaction.requiringNew().call(work);
    }

    private static Folder folder(UUID vaultId, UUID parentId) {
        Folder folder = new Folder();
        folder.id = UUID.randomUUID();
        folder.vaultId = vaultId;
        folder.parentFolderId = parentId;
        folder.name = "Folder";
        folder.createdAt = Instant.now();
        folder.lastUpdatedAt = Instant.now();
        return folder;
    }

    private static VaultFile file(UUID vaultId, UUID folderId, FileType type) {
        VaultFile file = new VaultFile();
        file.id = UUID.randomUUID();
        file.vaultId = vaultId;
        file.folderId = folderId;
        file.type = type;
        file.name = type.name();
        file.content = "";
        file.createdAt = Instant.now();
        file.lastUpdatedAt = Instant.now();
        return file;
    }

    private static Backlink backlink(UUID vaultId, UUID sourceId, UUID targetId) {
        Backlink backlink = new Backlink();
        backlink.vaultId = vaultId;
        backlink.sourceFileId = sourceId;
        backlink.targetFileId = targetId;
        backlink.createdAt = Instant.now();
        return backlink;
    }
}
