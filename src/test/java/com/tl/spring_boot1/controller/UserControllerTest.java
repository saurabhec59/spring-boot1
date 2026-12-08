package com.tl.spring_boot1.controller;

import com.tl.spring_boot1.config.UserConfig;
import com.tl.spring_boot1.dto.users.UserCreateRequest;
import com.tl.spring_boot1.dto.users.UserPatchRequest;
import com.tl.spring_boot1.dto.users.UserResponse;
import com.tl.spring_boot1.model.User;
import com.tl.spring_boot1.repository.UserRepository;
import com.tl.spring_boot1.service.UserService;
import com.tl.spring_boot1.support.UserBuilder;
import com.tl.spring_boot1.support.UserMother;
import com.tl.spring_boot1.util.JwtUtil;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/*
    @Import(UserConfig.class) because usually @WebMvcTest do not include custom config classes and in our case if we do not
    Then default spring security might kick in (I guess spring boot 4 don't) and our app may behave differently

    Removed '@Component' from 'JwtAuthenticationFilter' :
        Because @WebMvcTest imports @Component classes which are servlet filters. And our JwtAuthenticationFilter is also a
        servlet filter (extends OncePerRequestFilter). Additionally, 'JwtAuthenticationFilter' is also added as a
        filter inside the SecurityFilterChain defined in UserConfig so it will load this jwt filter again in context.
        So our filter will be registered twice.
        Although 'OncePerRequestFilter' make sure that our jwt filter runs only once. But if copy 1 ran first and set
        authentication and later copy 2 of same filter object from 'SecurityFilterChain' will clear the context first
        and 'OncePerRequestFilter' will skip it from running it again making finally authentication object for that
        request as empty even for authenticated user.

        That's why we removed @Component from 'JwtAuthenticationFilter' class and creating it as new JwtAuthenticationFilter(...)
        in the 'UserConfig' class.

    Imported 'UserConfig' class have dependency on 'JwtUtil and 'UserService' so Mocked them here as well.
 */
@WebMvcTest(UserController.class)
@Import(UserConfig.class)
public class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private JwtUtil jwtUtil;
    @MockitoBean
    private UserRepository userRepository;

    @Nested
    class CreateUserTest{

        @Test
        void createUserShouldReturn201AndCorrectResponse() throws Exception {
            // default fields of 'UserBuilder' and 'payload' are same
            Map<String, Object> payload = payloadForCreateUser();
            User user = UserBuilder.aUser().build();
            UserResponse response = UserResponse.from(user);

            when(userService.createUser(any(UserCreateRequest.class))).thenReturn(response);

            mockMvc.perform(post("/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(user.getId()))
                    .andExpect(jsonPath("$.name").value(user.getName()))
                    .andExpect(jsonPath("$.age").value(user.getAge()))
                    .andExpect(jsonPath("$.email").value(user.getEmail()))
                    .andExpect(jsonPath("$.city").value(user.getCity()))
                    .andExpect(jsonPath("$.role").value(user.getRole()))
                    .andExpect(jsonPath("$.password").doesNotExist()); // Important
        }

        @Test
        void createUserShouldPassCorrectValuesToService() throws Exception {
            Map<String, Object> payload = payloadForCreateUser();
            mockMvc.perform(post("/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)));

            // creating this instance locally because since this test class is not annotated with @ExtendWith(MockitoExtension.class)
            // so at class level it will give error
            ArgumentCaptor<UserCreateRequest> argumentCaptor = ArgumentCaptor.forClass(UserCreateRequest.class);
            verify(userService).createUser(argumentCaptor.capture());
            UserCreateRequest request = argumentCaptor.getValue();

            assertEquals(payload.get("name"), request.getName());
            assertEquals(payload.get("age"), request.getAge());
            assertEquals(payload.get("email"), request.getEmail());
            assertEquals(payload.get("city"), request.getCity());
            assertEquals(payload.get("password"), request.getPassword());
        }

        @Test
        void createUserShouldReturn400WhenNameFieldIsAbsent() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.remove("name");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.name").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenNameIsEmpty() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("name", "");
            mockMvc.perform(post("/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.name").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenNameIsNull() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("name", null);
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.name").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenAgeFieldIsAbsent() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.remove("age");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.age").exists());

            verify(userService, never()).findUserById(anyInt());

        }

        @Test
        void createUserShouldReturn400WhenAgeIsNull() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("age", null);
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.age").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenAgeNegative() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("age", -1);
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.age").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenEmailFieldIsAbsent() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.remove("email");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenEmailIsNull() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("email", null);
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenEmailIsInvalid() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("email", "user test@gmail.com");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenPasswordFieldIsAbsent() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.remove("password");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenPasswordIsEmpty() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("password", "");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenPasswordIsNull() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("password", null);
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenPasswordIsLessThan8() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("password", "12345");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void createUserShouldReturn400WhenPasswordIsMoreThan16() throws Exception{
            Map<String, Object> payload = payloadForCreateUser();
            payload.put("password", "testuserpass1dk@3");
            mockMvc.perform(post("/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.password").exists());

            verify(userService, never()).findUserById(anyInt());
        }


    }

    @Nested
    class FindUserByIdTest{

        @Test
        void findUserByIdShouldReturn200AndCorrectUserDetails() throws Exception {
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();
            UserResponse response = UserResponse.from(user);

            jwtAuthenticateStubHelper(testJwtToken, user);
            when(userService.findUserById(user.getId())).thenReturn(response);

            mockMvc.perform(get("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(user.getId()))
                    .andExpect(jsonPath("$.name").value(user.getName()))
                    .andExpect(jsonPath("$.age").value(user.getAge()))
                    .andExpect(jsonPath("$.email").value(user.getEmail()))
                    .andExpect(jsonPath("$.city").value(user.getCity()))
                    .andExpect(jsonPath("$.role").value("USER"))
                    .andExpect(jsonPath("$.password").doesNotExist());

            verify(userService).findUserById(user.getId());
        }

        @Test
        void findUserByIdShouldReturn200AndCorrectUserDetailsForAnyUserWhenSenderIsAdmin() throws Exception {
            // Here Sender is with id 1 and role "ADMIN" requesting for user with id 2
            String testJwtToken = "header.payload.signature";
            User admin = UserBuilder.aUser().withId(1).withRole("ADMIN").build();
            User user = UserBuilder.aUser().withId(2).withRole("USER").build();
            UserResponse response = UserResponse.from(user);

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(true);
            when(jwtUtil.getIdFromToken(testJwtToken)).thenReturn(admin.getId());
            when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
            when(userService.findUserById(user.getId())).thenReturn(response);

            mockMvc.perform(get("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(user.getId()))
                    .andExpect(jsonPath("$.name").value(user.getName()))
                    .andExpect(jsonPath("$.age").value(user.getAge()))
                    .andExpect(jsonPath("$.email").value(user.getEmail()))
                    .andExpect(jsonPath("$.city").value(user.getCity()))
                    .andExpect(jsonPath("$.role").value(user.getRole()))
                    .andExpect(jsonPath("$.password").doesNotExist());

            verify(userService).findUserById(2);
        }

        @Test
        void findUserByIdShouldReturn401WhenAuthorizationHeaderMissing() throws Exception {
            mockMvc.perform(get("/users/1"))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void findUserByIdShouldReturn401WhenSchemeIsNotBearer() throws Exception {
            String testJwtToken = "header.payload.signature";
            mockMvc.perform(get("/users/1")
                            .header("Authorization", "Basic " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void findUserByIdShouldReturn401WhenJwtAccessTokenIsMalformed() throws Exception {
            String testJwtToken = "header.payload...";

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(false);
            mockMvc.perform(get("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void findUserByIdShouldReturn401WhenRequestedUserNotFoundInDB() throws Exception {
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(true);
            when(jwtUtil.getIdFromToken(testJwtToken)).thenReturn(user.getId());
            when(userRepository.findById(user.getId())).thenReturn(Optional.empty());

            mockMvc.perform(get("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).findUserById(anyInt());
        }

        @Test
        void findUserByIdShouldReturn403WhenSenderIsNeitherAdminNorSelfUser() throws Exception {
            // Here Sender is with id 1 and role "USER" requesting for user with id 2
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(get("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isForbidden());

            verify(userService, never()).findUserById(anyInt());
        }

    }
    @Nested
    class PatchUserTest{

        @Test
        void patchUserShouldReturn200WithCorrectUserDetails() throws Exception {
            Map<String, Object> payload = payloadForPatchUser();
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();
            User responseUser = UserBuilder.aUser().build();
            UserResponse response = UserResponse.from(responseUser);

            jwtAuthenticateStubHelper(testJwtToken, user);
            when(userService.patchUser(eq(user.getId()), any(UserPatchRequest.class))).thenReturn(response);

            mockMvc.perform(patch("/users/1")
                    .header("Authorization", "Bearer " + testJwtToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(response.getId()))
                    .andExpect(jsonPath("$.name").value(response.getName()))
                    .andExpect(jsonPath("$.age").value(response.getAge()))
                    .andExpect(jsonPath("$.email").value(response.getEmail()))
                    .andExpect(jsonPath("$.city").value(response.getCity()))
                    .andExpect(jsonPath("$.role").value(response.getRole()))
                    .andExpect(jsonPath("$.password").doesNotExist());
        }

        @Test
        void patchUserShouldCallServiceWithCorrectUserDetails() throws Exception {
            ArgumentCaptor<Integer> argumentCaptorForId = ArgumentCaptor.forClass(Integer.class);
            ArgumentCaptor<UserPatchRequest> argumentCaptorForRequest = ArgumentCaptor.forClass(UserPatchRequest.class);
            Map<String, Object> payload = payloadForPatchUser();
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isOk());

            verify(userService).patchUser(argumentCaptorForId.capture(), argumentCaptorForRequest.capture());
            Integer id = argumentCaptorForId.getValue();
            UserPatchRequest request = argumentCaptorForRequest.getValue();

            assertEquals(1, id);
            assertEquals(payload.get("name"), request.getName());
            assertEquals(payload.get("age"), request.getAge());
            assertEquals(payload.get("email"), request.getEmail());
            assertEquals(payload.get("city"), request.getCity());
        }

        @Test
        void patchUserShouldUpdateSingleFieldAsWell() throws Exception {
            ArgumentCaptor<Integer> argumentCaptorForId = ArgumentCaptor.forClass(Integer.class);
            ArgumentCaptor<UserPatchRequest> argumentCaptorForRequest = ArgumentCaptor.forClass(UserPatchRequest.class);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("city", "PatchedCity"); // only city is sent
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)));

            verify(userService).patchUser(argumentCaptorForId.capture(), argumentCaptorForRequest.capture());
            Integer id = argumentCaptorForId.getValue();
            UserPatchRequest request = argumentCaptorForRequest.getValue();
            assertEquals(1, id);
            assertEquals(payload.get("city"), request.getCity());
            assertNull(request.getName());
            assertNull(request.getAge());
            assertNull(request.getEmail());
        }

        @Test
        void patchUserShouldReturn400WhenAgeIsNegative() throws Exception {
            Map<String, Object> payload = payloadForPatchUser();
            payload.put("age", -1);
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(patch("/users/1")
                    .header("Authorization", "Bearer " + testJwtToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.age").exists());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn400WhenEmailIsNotValid() throws Exception {
            Map<String, Object> payload = payloadForPatchUser();
            payload.put("email", "invalid-email");
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);
            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value("400"))
                    .andExpect(jsonPath("$.error").value("Bad Request"))
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.validationErrors.email").exists());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn401WhenAuthorizationHeaderMissing() throws Exception {
            mockMvc.perform(patch("/users/1"))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn401WhenSchemeIsNotBearer() throws Exception {
            String testJwtToken = "header.payload.signature";
            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Basic " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn401WhenJwtAccessTokenIsMalformed() throws Exception {
            String testJwtToken = "header.payload...";

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(false);
            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn401WhenRequestedUserNotFoundInDB() throws Exception {
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(true);
            when(jwtUtil.getIdFromToken(testJwtToken)).thenReturn(user.getId());
            when(userRepository.findById(user.getId())).thenReturn(Optional.empty());

            mockMvc.perform(patch("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserShouldReturn403WhenSenderIsNeitherAdminNorSelfUser() throws Exception {
            // Here Sender is with id 1 and role "USER" requesting for user with id 2
            /*
                patchUser() has @PreAuthorize check which spring boot does only when it invokes method
                Since this method has 2 args and so args are validated first. Then if args are valid, @PreAuthorize check
                executes.
                So let say if sender sends it's correct jwt, but he is neither self user nor ADMIN and sends an incorrect Request payload to patch.
                Now jwtFilter will run first and user will be authenticated. Now Spring will first try to invoke the method and will check it's arg.
                Since args are not valid so server will respond 400 instead of 401 or 403 because @PreAuthorize check is never executed here.
             */
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();
            Map<String, Object> payload = payloadForPatchUser(); // send a valid payload

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(patch("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isForbidden());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

        @Test
        void patchUserExecutesValidationOnRequestBodyBeforePreAuthorizeCheck() throws Exception {
            // here sender is trying to patch another user without ADMIN role by passing its correct jwt but incorrect payload
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();
            Map<String, Object> payload = payloadForPatchUser(); // send an invalid payload
            payload.put("email", "invalid-email");

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(patch("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest());

            verify(userService, never()).patchUser(anyInt(), any(UserPatchRequest.class));
        }

    }

    @Nested
    class DeleteUserTest{
        @Test
        void deleteUserShouldReturn204() throws Exception {
            ArgumentCaptor<Integer> argumentCaptor = ArgumentCaptor.forClass(Integer.class);
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(delete("/users/1")
                    .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isNoContent());

            verify(userService).deleteUser(argumentCaptor.capture());
            Integer id = argumentCaptor.getValue();
            assertEquals(1, id); // verify that correct user id passed to delete to service
        }

        @Test
        void deleteUserShouldReturn204ForAdmin() throws Exception {
            ArgumentCaptor<Integer> argumentCaptor = ArgumentCaptor.forClass(Integer.class);
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("ADMIN").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(delete("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isNoContent());

            verify(userService).deleteUser(argumentCaptor.capture());
            Integer id = argumentCaptor.getValue();
            assertEquals(2, id); // verify that correct user id passed to delete to service
        }

        @Test
        void deleteUserShouldReturn401WhenAuthorizationHeaderMissing() throws Exception {
            mockMvc.perform(delete("/users/1"))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).deleteUser(anyInt());
        }

        @Test
        void deleteUserShouldReturn401WhenSchemeIsNotBearer() throws Exception {
            String testJwtToken = "header.payload.signature";
            mockMvc.perform(delete("/users/1")
                            .header("Authorization", "Basic " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).deleteUser(anyInt());
        }

        @Test
        void deleteUserShouldReturn401WhenJwtAccessTokenIsMalformed() throws Exception {
            String testJwtToken = "header.payload...";

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(false);
            mockMvc.perform(delete("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).deleteUser(anyInt());
        }

        @Test
        void deleteUserShouldReturn401WhenRequestedUserNotFoundInDB() throws Exception {
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            when(jwtUtil.validateToken(testJwtToken)).thenReturn(true);
            when(jwtUtil.getIdFromToken(testJwtToken)).thenReturn(user.getId());
            when(userRepository.findById(user.getId())).thenReturn(Optional.empty());

            mockMvc.perform(delete("/users/1")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isUnauthorized());

            verify(userService, never()).deleteUser(anyInt());
        }

        @Test
        void deleteUserShouldReturn403WhenSenderIsNeitherAdminNorSelfUser() throws Exception {
            // Here Sender is with id 1 and role "USER" requesting for user with id 2
            String testJwtToken = "header.payload.signature";
            User user = UserBuilder.aUser().withId(1).withRole("USER").build();

            jwtAuthenticateStubHelper(testJwtToken, user);

            mockMvc.perform(delete("/users/2")
                            .header("Authorization", "Bearer " + testJwtToken))
                    .andExpect(status().isForbidden());

            verify(userService, never()).deleteUser(anyInt());
        }
    }

    private Map<String, Object> payloadForCreateUser(){
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", "TestUser1");
        map.put("age", 20);
        map.put("email", "user1@test.com");
        map.put("city", "Rome");
        map.put("password", "testuserpass1");
        return map;
    }

    private Map<String, Object> payloadForPatchUser() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", "PatchedTestUser1");
        map.put("age", 22);
        map.put("email", "patcheduser1@test.com");
        map.put("city", "RomePatched");
        return map;
    }

    private void jwtAuthenticateStubHelper(String testJwtToken, User user){
        when(jwtUtil.validateToken(testJwtToken)).thenReturn(true);
        when(jwtUtil.getIdFromToken(testJwtToken)).thenReturn(user.getId());
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
    }
}
