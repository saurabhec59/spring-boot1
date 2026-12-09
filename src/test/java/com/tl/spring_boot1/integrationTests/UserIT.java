package com.tl.spring_boot1.integrationTests;

import com.tl.spring_boot1.model.User;
import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.support.UserBuilder;
import io.restassured.response.ExtractableResponse;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

public class UserIT extends BaseIntegrationTest {
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private UserRepository userRepository;

    private final String TEST_EMAIL = "testemail@test.com";
    private final String TEST_PASSWORD = "testPassword";
    record LoginResponse(String accessToken, User user) {}

    // @BeforeEach is declared in Base class for cleanup and port

    @Test
    void shouldCreateUserSuccessfully(){
        Map<String, Object> payload = new HashMap<>();
        payload.put("name", "testUser");
        payload.put("age", 20);
        payload.put("email", "testuser@test.com");
        payload.put("city", "testCity");
        payload.put("password", "testPassword");

        given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/users")
                .then()
                .statusCode(201)
                .body("$.id", notNullValue())
                .body("$.name", equalTo("testUser"))
                .body("$.age", equalTo(20))
                .body("$.email", equalTo("testuser@test.com"))
                .body("$.city", equalTo("testCity"))
                .body("$.role", equalTo("USER"))
                .body("$", not(hasKey("password"))) // this checks only at root that filed is not exposed
                .body(not(containsString("testPassword")));

        // verify that user gets stored in db
        User user = userRepository.findByEmail("testuser@test.com").orElse(null);
        assertNotNull(user);
        assertTrue(passwordEncoder.matches("testPassword", user.getPassword())); // verify that correct & hashed password is stored in db, not the raw one
    }

    @Test
    void shouldReturn409OnDuplicateEmail(){
        // create a user with 'testuser@test.com' in db
        String hashedPassword1 = passwordEncoder.encode(TEST_PASSWORD);
        User testUser = UserBuilder.aUser().withId(null).withName("testUser").withAge(20).withEmail(TEST_EMAIL).withCity("testCity").withPassword(hashedPassword1).withRole("USER").build();
        userRepository.save(testUser);

        // now try to create another user through request with same email 'TEST_EMAIL'
        Map<String, Object> payload = new HashMap<>();
        payload.put("name", "testUser2");
        payload.put("age", 30);
        payload.put("email", TEST_EMAIL);
        payload.put("city", "testCity2");
        payload.put("password", "testPassword2");

        given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/users")
                .then()
                .statusCode(409) // CONFLICT
                .body("$.error", equalTo("Conflict"))
                .body("$.message", equalTo("Email already exists"));

    }

    @Test
    void shouldFindUserByIdSuccessfully(){
        // login and get access token
        LoginResponse loginResponse = loginAndReturnAccessToken();
        User testUser = loginResponse.user();

        // now send /users/{id}
        given()
                .header("Authorization", "Bearer " + loginResponse.accessToken())
                .when()
                .get("/users/{id}", testUser.getId())
                .then()
                .statusCode(200)
                .body("$.id", equalTo(testUser.getId()))
                .body("$.name", equalTo(testUser.getName()))
                .body("$.age", equalTo(testUser.getAge()))
                .body("$.email", equalTo(testUser.getEmail()))
                .body("$.city", equalTo(testUser.getCity()))
                .body("$.role", equalTo(testUser.getRole()))
                .body("$", not(hasKey("password")))
                .body(not(containsString(TEST_PASSWORD)));
    }

    @Test
    void shouldNotAllowNonAdminUserToFindAnotherUserById(){
        // login and get access token of non-admin user
        LoginResponse loginResponse = loginAndReturnAccessToken();
        // create another user in db
        String password2 = "testPassword2";
        String hashedPassword2 = passwordEncoder.encode(password2);
        User testUser2 = UserBuilder.aUser().withId(null).withName("testUser2").withAge(20).withEmail("testuser2@test.com").withCity("testCity").withPassword(hashedPassword2).withRole("USER").build();
        User user2 = userRepository.save(testUser2);

        // try accessing user2 details with user1's access token
        given()
                .header("Authorization", "Bearer " + loginResponse.accessToken())
                .when()
                .get("/users/{id}", user2.getId()) // finding 2nd user by its id
                .then()
                .statusCode(403);
    }

    @Test
    void shouldNotAllowUnauthenticatedUserToFindUserById(){
        given()
                .when()
                .get("/users/{id}", 1)
                .then()
                .statusCode(401);
    }

    @Test
    void shouldGetAllUsersSuccessfully(){
        // create 'ADMIN' in db
        String adminEmail = "admintestuser@test.com";
        String adminPassword = "testAdminPass";
        String adminHashedPassword = passwordEncoder.encode(adminPassword);
        User adminUser = UserBuilder.aUser().withId(null).withName("adminTestUser").withAge(20).withCity("testCity").withEmail(adminEmail).withPassword(adminHashedPassword).withRole("ADMIN").build();
        userRepository.save(adminUser);

        // create 'USER' in db
        String userEmail = "testuser@test.com";
        String testPassword = "testPassword";
        String hashedPassword = passwordEncoder.encode(testPassword);
        User testUser = UserBuilder.aUser().withId(null).withName("testUser").withAge(20).withCity("testCity").withEmail(userEmail).withPassword(hashedPassword).withRole("USER").build();
        userRepository.save(testUser);

        // admin login and get jwt access token
        Map<String, Object> payload = new HashMap<>();
        payload.put("email", adminEmail);
        payload.put("password", adminPassword);
        ExtractableResponse<Response> response = given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .extract();

        String accessToken = response.path("token");

        // now send /users
        given()
                .header("Authorization", "Bearer " + accessToken)
                .when()
                .get("/users")
                .then()
                .statusCode(200)
                .body("$.page",  equalTo(1))
                .body("$.size",  equalTo(10)) // by default set limit in controller in 10
                .body("$.totalElements",  equalTo(2))
                .body("$.totalPages",  equalTo(1))
                .body("$.hasNext",  equalTo(false))
                .body("$", hasKey("content"))
                .body("$.content", hasSize(2))
                .body("$.content[0]", hasKey("id"))
                .body("$.content[0]", hasKey("name"))
                .body("$.content[0]", hasKey("age"))
                .body("$.content[0]", hasKey("email"))
                .body("$.content[0]", hasKey("city"))
                .body("$.content[0]", hasKey("role"))
                .body("$.content[0]", not(hasKey("content.password")))
                .body(not(containsString(adminPassword)))
                .body(not(containsString(testPassword)));
    }

    @Test
    void shouldNotAllowUnauthenticatedUserToGetAllUsers(){
        given()
                .when()
                .get("/users")
                .then()
                .statusCode(401);
    }

    @Test
    void shouldNotAllowNonAdminUserToGetAllUsers() {
        // logic and get access token of a user with role 'USER'
        LoginResponse loginResponse = loginAndReturnAccessToken();

        // sending request to /users with 'USER' role access token
        given()
                .header("Authorization", "Bearer " + loginResponse.accessToken())
                .when()
                .get("/users")
                .then()
                .statusCode(403);
    }

    @Test
    void shouldPatchUserSuccessfully(){
        // login & get access token
        LoginResponse loginResponse = loginAndReturnAccessToken();
        User testUser = loginResponse.user();

        // send patch request
        Map<String, Object> patchPayload = new HashMap<>();
        patchPayload.put("id", 200);
        patchPayload.put("name", "patchedUserName");
        patchPayload.put("email", "patchedemail@test.com");
        patchPayload.put("age", 40);
        patchPayload.put("city", "patchedCity");
        patchPayload.put("password", "patchedPassword");
        patchPayload.put("role", "ADMIN");

        given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .header("Authorization", "Bearer " + loginResponse.accessToken())
                .body(patchPayload)
                .when()
                .patch("/users/{id}", testUser.getId())
                .then()
                .statusCode(200)
                .body("$.id", equalTo(testUser.getId())) // should not be changed
                .body("$.name", equalTo(patchPayload.get("name")))
                .body("$.age", equalTo(patchPayload.get("age")))
                .body("$.email", equalTo(patchPayload.get("email")))
                .body("$.city", equalTo(patchPayload.get("city")))
                .body("$.role", equalTo(testUser.getRole())) // should not be changed
                .body("$", not(hasKey("password")))
                .body(not(containsString(TEST_PASSWORD)))
                .body(not(containsString(patchPayload.get("password").toString())));

        // verify in db that password is not changed
        User savedUser = userRepository.findById(testUser.getId()).orElse(null);
        assertNotNull(savedUser);
        assertTrue(passwordEncoder.matches(TEST_PASSWORD, savedUser.getPassword()));
    }

    @Test
    void shouldNotAllowUnauthenticatedUserToPatchUser(){
        // NOTE: @PreAuthorize check on method is done when method is invoked and before that the method has 2 args as well
        // with @Valid so first request body will be validated and then @PreAuthorization. So if body & Authorization header
        // both are not correct then spring will throw 400 first.
        Map<String, Object> patchPayload = new HashMap<>();
        patchPayload.put("name", "patchedUserName");
        patchPayload.put("age", 40);

        given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(patchPayload)
                .when()
                .patch("/users/{id}", 1)
                .then()
                .statusCode(401);
    }

    @Test
    void shouldDeleteUserSuccessfully(){
        // login & get access token
        LoginResponse loginResponse = loginAndReturnAccessToken();
        User testUser = loginResponse.user();

        // send delete user request
        given()
                .header("Authorization", "Bearer " + loginResponse.accessToken())
                .when()
                .delete("/users/{id}", testUser.getId())
                .then()
                .statusCode(204);

        // verify that user does not exist in db
        User deletedUser = userRepository.findById(testUser.getId()).orElse(null);
        assertNull(deletedUser);
    }

    @Test
    void shouldNotAllowUnauthenticatedUserToDeleteUser(){
        given()
                .when()
                .delete("/users/{id}", 1)
                .then()
                .statusCode(401);
    }

    private LoginResponse loginAndReturnAccessToken(){
        // create a user in db
        String hashedPassword = passwordEncoder.encode(TEST_PASSWORD);
        User testUser = UserBuilder.aUser().withId(null).withName("testUser").withAge(20).withEmail(TEST_EMAIL).withCity("testCity").withPassword(hashedPassword).withRole("USER").build();
        User user = userRepository.save(testUser);

        Map<String, Object> payload = new HashMap<>();
        payload.put("email", TEST_EMAIL);
        payload.put("password", TEST_PASSWORD);

        // send login request to get refresh_token first
        ExtractableResponse<Response> loginResponse = given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .extract();

        return new LoginResponse(loginResponse.path("token"), user);
    }
}
