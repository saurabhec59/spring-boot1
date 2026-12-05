package com.tl.spring_boot1.integrationTests;

import com.tl.spring_boot1.model.RefreshToken;
import com.tl.spring_boot1.model.RefreshTokenStatus;
import com.tl.spring_boot1.model.User;
import com.tl.spring_boot1.repository.RefreshTokenRepository;
import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.support.UserBuilder;
import com.tl.spring_boot1.util.RefreshTokenUtil;
import io.restassured.response.ExtractableResponse;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

public class AuthIT extends BaseIntegrationTest {

    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    UserRepository userRepository;
    @Autowired
    RefreshTokenUtil refreshTokenUtil;
    @Autowired
    RefreshTokenRepository refreshTokenRepository;

    record LoginResponse(String refreshToken, User user) {}

    // BeforeEach is declared in Base class

    @Test
    void shouldLoginSuccessfully(){
        String email = "user@test.com";
        String password = "testPassword";
        // create a user in db
        String hashedPassword = passwordEncoder.encode(password);
        User testUser = UserBuilder.aUser().withId(null).withName("testUser").withAge(20).withEmail(email).withCity("testCity").withPassword(hashedPassword).withRole("USER").build();
        User user = userRepository.save(testUser);

        Map<String, Object> payload = new HashMap<>();
        payload.put("email", email);
        payload.put("password", password);

        given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .header("Set-Cookie", containsString("refresh_token"))
                .header("Set-Cookie", containsString("HttpOnly"))
                .header("Set-Cookie", containsString("Secure"))
                .header("Set-Cookie", containsString("SameSite=Strict"))
                .header("Set-Cookie", containsString("Path=/auth"))
                .header("Set-Cookie", containsString("Max-Age=604800"))
                .header("Cache-Control", equalTo("no-store"))
                .body("$.token", not(emptyString())) // check body
                .body("$.tokenType", equalTo("Bearer"))
                .body("$.expiresIn", equalTo(3600))
                .body("$.user.id", equalTo(user.getId()))
                .body("$.user.name", equalTo("testUser"))
                .body("$.user.age",  equalTo(20))
                .body("$.user.email", equalTo(email))
                .body("$.user.city", equalTo("testCity"))
                .body("$.user.role", equalTo("USER"))
                .body(not(containsString(password))) // check password or its hash not present in response
                .body(not(containsString(hashedPassword)));
    }

    @Test
    void shouldRefreshTokenSuccessfully(){
        // login and get refresh token
        String refreshToken = loginAndReturnRefreshToken().refreshToken();

        // now send refresh
        ExtractableResponse<Response> refreshResponse = given()
                .cookie("refresh_token", refreshToken)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(200)
                .header("Set-Cookie", containsString("refresh_token"))
                .header("Set-Cookie", containsString("HttpOnly"))
                .header("Set-Cookie", containsString("Secure"))
                .header("Set-Cookie", containsString("Path=/auth"))
                .header("Set-Cookie", containsString("Max-Age=604800"))
                .header("Cache-Control", equalTo("no-store"))
                .body("$.token", not(emptyString()))
                .body("$.tokenType", equalTo("Bearer"))
                .body("$.expiresIn", equalTo(3600))
                .extract();

        assertNotEquals(refreshToken, refreshResponse.cookie("refresh_token"));

        // check that old refresh_token is marked as 'ROTATED' in db
        String hashedRefreshToken = refreshTokenUtil.generateRefreshTokenHash(refreshToken);
        RefreshToken rotatedToken = refreshTokenRepository.findByTokenHash(hashedRefreshToken).orElse(null);
        assertNotNull(rotatedToken);
        assertEquals(RefreshTokenStatus.ROTATED, rotatedToken.getStatus());
    }

    @Test
    void shouldLogoutSuccessfully(){
        // get a refresh token
        String refreshToken = loginAndReturnRefreshToken().refreshToken();

        // send logout request
        ExtractableResponse<Response> logoutResponse = given()
                .cookie("refresh_token", refreshToken)
                .when()
                .post("/auth/logout")
                .then()
                .statusCode(204)
                .header("Set-Cookie", containsString("refresh_token"))
                .header("Set-Cookie", containsString("HttpOnly"))
                .header("Set-Cookie", containsString("Secure"))
                .header("Set-Cookie", containsString("SameSite=Strict"))
                .header("Set-Cookie", containsString("Path=/auth"))
                .header("Set-Cookie", containsString("Max-Age=0"))
                .extract();

        assertEquals("", logoutResponse.cookie("refresh_token")); // cookie should not be present

        // checking that token is marked as 'REVOKED' in db
        String hashedRefreshToken = refreshTokenUtil.generateRefreshTokenHash(refreshToken);
        RefreshToken revokedToken = refreshTokenRepository.findByTokenHash(hashedRefreshToken).orElse(null);
        assertNotNull(revokedToken);
        assertEquals(RefreshTokenStatus.REVOKED, revokedToken.getStatus());
    }

    @Test
    void shouldRevokeAllWhenRefreshTokenReuseDetected(){
        // get a refresh token with its user_id
        LoginResponse response = loginAndReturnRefreshToken();
        String refreshToken = response.refreshToken();
        User user = response.user();

        // refresh the existing token
        given()
                .cookie("refresh_token", refreshToken)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(200);

        // now the 'refreshToken' stored above is 'ROTATED'
        // sending again this already rotated token to refresh
        given()
                .cookie("refresh_token", refreshToken)
                .when()
                .post("/auth/refresh")
                .then()
                .statusCode(401); // should return 401 because token is already rotated

        // now verify that all refresh tokens of this 'user' are 'REVOKED' in db
        // 'REVOKE' is being done on @Modifying in 'REQUIRES_NEW' transaction so to avoid stale or cache jpa response we are directly querying db
        List<String> list = jdbcTemplate.queryForList("select status from refresh_tokens where user_id = ?", String.class, user.getId());
        assertEquals(2, list.size());
        assertTrue(list.stream().allMatch(s -> s.equals(RefreshTokenStatus.REVOKED.toString())));
    }

    private LoginResponse loginAndReturnRefreshToken(){
        String email = "user@test.com";
        String password = "testPassword";
        // create a user in db
        String hashedPassword = passwordEncoder.encode(password);
        User testUser = UserBuilder.aUser().withId(null).withName("testUser").withAge(20).withEmail(email).withCity("testCity").withPassword(hashedPassword).withRole("USER").build();
        User user = userRepository.save(testUser);

        Map<String, Object> payload = new HashMap<>();
        payload.put("email", email);
        payload.put("password", password);

        // send login request to get refresh_token first
        ExtractableResponse<Response> loginResponse = given()
                .contentType(MediaType.APPLICATION_JSON.toString())
                .body(payload)
                .when()
                .post("/auth/login")
                .then()
                .statusCode(200)
                .extract();

        return new LoginResponse(loginResponse.cookie("refresh_token"), user);
    }
}
