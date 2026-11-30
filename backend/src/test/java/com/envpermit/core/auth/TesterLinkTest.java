package com.envpermit.core.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.envpermit.core.user.User;
import com.envpermit.core.user.UserRepository;
import com.envpermit.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/** /try#key logs the configured tester in with the normal tokens; anything else is a plain 404. */
@TestPropertySource(properties = {"app.tester-link.key=" + TesterLinkTest.KEY, "app.tester-link.email=Tester@Example.com"})
class TesterLinkTest extends IntegrationTest {

    static final String KEY = "test-link-key-0123456789abcdefghij";

    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    long testerId;

    @BeforeEach
    void seed() {
        truncateAll();
        users.save(new User(DemoReadOnly.EMAIL, encoder.encode("demo1234!"), "데모 사용자", User.Role.USER));
        testerId = users.save(new User("tester@example.com", encoder.encode("unused-pw"), "테스터", User.Role.ADMIN)).getId();
    }

    @Test
    void wrong_or_missing_key_is_404() throws Exception {
        link("{\"key\":\"" + KEY + "x\"}").andExpect(status().isNotFound());
        link("{\"key\":\"short\"}").andExpect(status().isNotFound());
        link("{}").andExpect(status().isNotFound());
    }

    @Test
    void right_key_issues_tester_tokens_that_can_write_while_demo_stays_read_only() throws Exception {
        ResultActions ok = link("{\"key\":\"" + KEY + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value(testerId))
                .andExpect(jsonPath("$.user.email").value("tester@example.com"));
        String access = field(ok, "accessToken");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
        mvc.perform(post("/api/projects").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()); // past the demo filter, at the controller's validation
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(field(ok, "refreshToken")))).andExpect(status().isOk());

        String demo = field(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"demo1234!\"}".formatted(DemoReadOnly.EMAIL))), "accessToken");
        mvc.perform(post("/api/projects").header("Authorization", "Bearer " + demo)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missing_or_disabled_account_is_404() throws Exception {
        jdbc.update("UPDATE users SET disabled_at = now() WHERE id = ?", testerId);
        link("{\"key\":\"" + KEY + "\"}").andExpect(status().isNotFound());
        jdbc.update("DELETE FROM users WHERE id = ?", testerId);
        link("{\"key\":\"" + KEY + "\"}").andExpect(status().isNotFound());
    }

    private ResultActions link(String body) throws Exception {
        return mvc.perform(post("/api/auth/tester-link").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String field(ResultActions res, String name) throws Exception {
        return JsonPath.read(res.andReturn().getResponse().getContentAsString(), "$." + name);
    }
}
