package com.replime.user.security;

import com.replime.user.entity.Role;
import com.replime.user.entity.User;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomOAuth2UserTest {

    @Test
    void customOAuth2UserDelegatesOAuth2UserDataAndReturnsNullOidcPartsForPlainOAuthUser() {
        OAuth2User oauth2User = mock(OAuth2User.class);
        User domainUser = User.builder().email("user@example.com").role(Role.USER).build();
        when(oauth2User.getAttributes()).thenReturn(Map.of("email", "user@example.com"));
        when(oauth2User.getAuthorities()).thenReturn(List.of());
        when(oauth2User.getName()).thenReturn("oauth-name");
        CustomOAuth2User customUser = new CustomOAuth2User(oauth2User, domainUser);

        assertEquals(domainUser, customUser.getUser());
        assertEquals(Map.of("email", "user@example.com"), customUser.getAttributes());
        assertEquals("oauth-name", customUser.getName());
        assertTrue(customUser.getAuthorities().isEmpty());
        assertNull(customUser.getClaims());
        assertNull(customUser.getIdToken());
        assertNull(customUser.getUserInfo());
    }
}
