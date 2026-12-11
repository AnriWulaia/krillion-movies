package com.krillion.player;

import com.krillion.auth.AuthService;
import com.krillion.common.BadRequestException;
import com.krillion.common.SignInRequiredException;
import com.krillion.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Who is playing, when nobody is logged in (the security context is empty in these tests). */
class PlayerResolverIntegrationTest extends IntegrationTestBase {

    @Autowired
    private PlayerResolver resolver;
    @Autowired
    private AuthService auth;

    @Test
    void anAnonymousUuidPlaysAsItself() {
        UUID id = UUID.randomUUID();

        assertThat(resolver.resolve(id)).isEqualTo(id);
    }

    @Test
    void aMissingHeaderIsRefused() {
        assertThatThrownBy(() -> resolver.resolve(null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void anAccountsUuidNeedsASignIn() {
        UUID id = UUID.randomUUID();
        resolver.resolve(id);                                   // played anonymously first
        auth.register("player@example.test", "password123", id);  // then registered: the UUID joins the account

        assertThatThrownBy(() -> resolver.resolve(id)).isInstanceOf(SignInRequiredException.class);
    }
}
