package com.envpermit.core.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.envpermit.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** No TESTER_LINK_* set (the default, like the public demo today): the endpoint does not exist. */
class TesterLinkOffTest extends IntegrationTest {

    @Test
    void feature_off_is_404_even_for_any_key() throws Exception {
        mvc.perform(post("/api/auth/tester-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"test-link-key-0123456789abcdefghij\"}"))
                .andExpect(status().isNotFound());
    }
}
