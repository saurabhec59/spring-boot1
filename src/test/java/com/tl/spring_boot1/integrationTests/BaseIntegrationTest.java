package com.tl.spring_boot1.integrationTests;

import com.tl.spring_boot1.config.TestcontainersConfig;
import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfig.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class BaseIntegrationTest {

    @LocalServerPort
    protected int port;
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    protected void setUp(){
        cleanTestDatabase();
        RestAssured.port = port;
    }

    private void cleanTestDatabase(){
        jdbcTemplate.execute("""
        TRUNCATE TABLE
            public.refresh_tokens,
            public.users
        RESTART IDENTITY CASCADE
        """);
    }
}

/*
    Because of @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    Any Integration test class which will extend it will ask spring to start full application context and start the
    embedded server on a random available port on machine.
    Because of @Import(TestcontainersConfig.class):
    it will connect to testcontainers postgres db.
    @LocalServerPort => will store the port no on which server started so that later REST assured can use that port to
    send requests.

    @BeforeEach section:
    Which ever class will extend this Base class will get the setUp() method and since it's @BeforeEach so
    this method will be executed before each test method of the extending class. Which will provide port to REST assured
    and clean the db.

    In short this class will create full application context, start embedded server on random port, connect to testcontainers
    db, provide port no to REST assured and clean the db before each test method of extending class.
    Note: Spring may cache the context if configurations are similar so does not mean that for each test class extending this
    spring will definitely create the new context each time.
 */
