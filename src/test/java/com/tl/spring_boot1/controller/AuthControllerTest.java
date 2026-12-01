package com.tl.spring_boot1.controller;

import com.tl.spring_boot1.config.UserConfig;
import com.tl.spring_boot1.dto.auth.*;
import com.tl.spring_boot1.dto.users.UserResponse;
import com.tl.spring_boot1.model.User;
import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.service.AuthService;
import com.tl.spring_boot1.support.UserBuilder;
import com.tl.spring_boot1.util.JwtUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/*
    We do not want that @WebMvcTest to execute default spring security filter so imported our UserConfig.class
    Refer to comments of 'UserControllerTest' class for more info.
 */
@WebMvcTest(value = AuthController.class)
@Import(UserConfig.class)
public class AuthControllerTest {
    @MockitoBean
    private JwtUtil jwtUtil;
    @MockitoBean
    private UserRepository userRepository;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private AuthService authService;

    @Nested
    class LoginTest{
        @Test
        void loginShouldReturnCorrectHeadersAndPayload() throws Exception{

            Map<String, Object> payload = payloadForLogin();
            LoginResponseRecord response = loginResponseRecord(); // This is returning a 'Record' containing 'LoginResponseDTO' as payload, refreshToken and exp time

            when(authService.login(any(LoginRequestDTO.class))).thenReturn(response);

            mockMvc.perform(post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=" + response.refreshToken()))) // verifying received header values
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/auth")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=" + response.expiresIn())))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(jsonPath("$.token").value(response.loginResponseDTO().getToken())) // verifying received payload
                    .andExpect(jsonPath("$.tokenType").value(response.loginResponseDTO().getTokenType()))
                    .andExpect(jsonPath("$.expiresIn").value(response.loginResponseDTO().getExpiresIn()))
                    .andExpect(jsonPath("$.user.id").value(response.loginResponseDTO().getUser().getId())) // userResponse is nested in payload
                    .andExpect(jsonPath("$.user.name").value(response.loginResponseDTO().getUser().getName()))
                    .andExpect(jsonPath("$.user.age").value(response.loginResponseDTO().getUser().getAge()))
                    .andExpect(jsonPath("$.user.email").value(response.loginResponseDTO().getUser().getEmail()))
                    .andExpect(jsonPath("$.user.city").value(response.loginResponseDTO().getUser().getCity()))
                    .andExpect(jsonPath("$.user.role").value(response.loginResponseDTO().getUser().getRole()))
                    .andExpect(jsonPath("$.refresh_token").doesNotExist()) // refresh token is sent in cookie header
                    .andExpect(content().string(not(containsString(response.refreshToken())))); // refresh token should not be present in response body

        }

        @Test
        void loginShouldPassCorrectDetailsToService() throws Exception{
            ArgumentCaptor<LoginRequestDTO> argumentCaptor = ArgumentCaptor.forClass(LoginRequestDTO.class);
            Map<String, Object> payload = payloadForLogin();
            LoginResponseRecord response = loginResponseRecord();

            // stubing this otherwise by default userService.login() will store null in 'responseRecord' in AuthController and
            // while building the cookie, responseRecord.refreshToken() will give NPE
            when(authService.login(any(LoginRequestDTO.class))).thenReturn(response);

            mockMvc.perform(post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isOk());

            verify(authService).login(argumentCaptor.capture());
            LoginRequestDTO request = argumentCaptor.getValue();
            assertEquals(payload.get("email"), request.getEmail());
            assertEquals(payload.get("password"), request.getPassword());
        }

        @Test
        void loginRequestShouldReturn400WhenEmailIsNotSent() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.remove("email");

            mockMvc.perform(post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenEmailIsNull() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.put("email", null);

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenEmailIsInvalid() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.put("email", "email-@Test .com");

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenPasswordIsNotSent() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.remove("password");

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenPasswordIsNull() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.put("password", null);

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenPasswordIsLessThan8() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.put("password", "1234567");

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

        @Test
        void loginRequestShouldReturn400WhenPasswordIsMoreThan16() throws Exception{
            Map<String, Object> payload = payloadForLogin();
            payload.put("password", "thisIsMoreThan16C");

            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(authService, never()).login(any(LoginRequestDTO.class));
        }

    }

    @Nested
    class RefreshTest{

        @Test
        void refreshShouldReturnCorrectHeadersAndPayload() throws Exception{
            RefreshResponseRecord response = refreshResponseRecord();

            when(authService.refresh(anyString())).thenReturn(response);

            mockMvc.perform(post("/auth/refresh")
                    /*
                        Below commented lines will not work because in controller we use @CookieValue to read the cookie value
                        @CookieValue reads request.getCookies(). A real server fills that list by parsing the "Cookie" header;
                        MockMvc's mock request does not, so .header(COOKIE, "...") leaves it empty → null → 401.
                        Use .cookie(new Cookie(...)), which fills the cookie list directly.
                        (.header(...) works for Authorization because the JWT filter reads request.getHeader(...)
                     */
                    //.header(HttpHeaders.COOKIE, "refresh_token=refreshTokenValue"))
                    .cookie(new Cookie("refresh_token", "refreshTokenValue")))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=" + response.newRefreshToken()))) // verifying received header values
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/auth")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=" + response.expiresIn())))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(jsonPath("$.token").value(response.refreshResponseDTO().getToken())) // verifying received payload (jwt access token), no user details in refresh
                    .andExpect(jsonPath("$.tokenType").value(response.refreshResponseDTO().getTokenType()))
                    .andExpect(jsonPath("$.expiresIn").value(response.refreshResponseDTO().getExpiresIn()))
                    .andExpect(jsonPath("$.refresh_token").doesNotExist()) // refresh token is sent in cookie header
                    .andExpect(content().string(not(containsString(response.newRefreshToken())))); // refresh token should not be present in response body
        }

        @Test
        void refreshShouldPassCorrectRefreshTokenToService() throws Exception{
            ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(String.class);
            RefreshResponseRecord response = refreshResponseRecord();

            when(authService.refresh(anyString())).thenReturn(response);

            mockMvc.perform(post("/auth/refresh")
                        .cookie(new Cookie("refresh_token", "refreshTokenValue")))
                    .andExpect(status().isOk());

            verify(authService).refresh(argumentCaptor.capture());
            String refreshTokenPassedToService = argumentCaptor.getValue();
            assertEquals("refreshTokenValue", refreshTokenPassedToService); // should be same as passed in header
        }

        @Test
        void refreshShouldReturn401WhenCookieHeaderIsNotPresent() throws Exception{
            mockMvc.perform(post("/auth/refresh"))
                    .andExpect(status().isUnauthorized());

            verify(authService, never()).refresh(anyString());
        }

    /*    THIS will throw NPE when spring will try to url decode the cookie
        @Test
        void refreshShouldReturn401WhenRefreshTokenInCookieHeaderIsNull() throws Exception{
            mockMvc.perform(post("/auth/refresh")
                            .cookie(new Cookie("refresh_token", null)))
                    .andExpect(status().isUnauthorized());

            verify(authService, never()).refresh(anyString());
        }
    */
    }

    @Nested
    class LogoutTest{

        @Test
        void logoutShouldReturnCorrectHeaders()  throws Exception{
            ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(String.class);
            String refreshToken = "testRefreshToken";

            mockMvc.perform(post("/auth/logout")
                    .cookie(new Cookie("refresh_token", refreshToken)))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=;"))) // verifying that server send no refresh token
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/auth")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0"))); // verify that max-age send by server is 0

            verify(authService).logout(argumentCaptor.capture());
            String refreshTokenPassedToService = argumentCaptor.getValue();
            assertEquals(refreshToken, refreshTokenPassedToService); // should be same as passed in
        }

        @Test
        void logoutShouldReturn204WhenNoCookieHeaderIsSend()  throws Exception{
            String refreshToken = "testRefreshToken";

            mockMvc.perform(post("/auth/logout"))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=;"))) // verifying that server send no refresh token
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/auth")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0"))); // verify that max-age send by server is 0

        }

        @Test
        void logoutShouldReturn204WhenNoRefreshTokenIsSend()  throws Exception{

            mockMvc.perform(post("/auth/logout")
                    .cookie(new Cookie("some_other_cookie", "otherTestCookie"))) // no refresh_token is sent
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=;"))) // verifying that server send no refresh token
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/auth")))
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0"))); // verify that max-age send by server is 0

        }
    }

    Map<String, Object> payloadForLogin(){
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("email","testuser1@test.com");
        map.put("password","passwordfor1");
        return map;
    }

    private LoginResponseRecord loginResponseRecord(){
        User user = UserBuilder.aUser().withId(1).withRole("USER").build();
        String jwtAccessToken = "testHeader.payload.signature";
        String refreshToken = "testrefreshtoken";
        LoginResponseDTO loginResponseDTO = LoginResponseDTO.from(jwtAccessToken, "Bearer", 3600, UserResponse.from(user));

        return new LoginResponseRecord(loginResponseDTO, refreshToken, 7200);
    }

    private RefreshResponseRecord refreshResponseRecord(){
        RefreshResponseDTO refreshResponseDTO = RefreshResponseDTO.from("testJwtHeader.payload.signature", "Bearer", 3600);
        return new RefreshResponseRecord(refreshResponseDTO, "newTestRefreshToken", 7200);
    }

}
