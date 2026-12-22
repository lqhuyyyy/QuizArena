package com.nt118.quizarena;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.model.UserProfile;

import org.junit.Test;

public class SessionPersistenceTest {

    @Test
    public void persistentAccount_allowsEmailPhoneGoogleFacebook() {
        assertTrue(SocialAuthHelper.isPersistentAccount(
                new UserProfile("uid_1", "a@uit.edu.vn", "Huy", "email", 0)));
        assertTrue(SocialAuthHelper.isPersistentAccount(
                new UserProfile("uid_2", "", "0912345678", "phone", 0)));
        assertTrue(SocialAuthHelper.isPersistentAccount(
                new UserProfile("uid_3", "g@gmail.com", "Google User", "google", 0)));
        assertTrue(SocialAuthHelper.isPersistentAccount(
                new UserProfile("uid_4", "fb@mail.com", "FB User", "facebook", 0)));
        assertTrue(SocialAuthHelper.isPersistentAccount(
                new UserProfile("mock_123", "a@b.com", "Fallback", "email_fallback", 0)));
    }

    @Test
    public void persistentAccount_rejectsGuestDevMockAndInvalidProfiles() {
        assertFalse(SocialAuthHelper.isPersistentAccount(null));
        assertFalse(SocialAuthHelper.isPersistentAccount(
                new UserProfile("", "a@b.com", "Empty", "email", 0)));
        assertFalse(SocialAuthHelper.isPersistentAccount(
                new UserProfile("guest_abcd1234", "", "Khách Quiz Arena", "guest", 0)));
        assertFalse(SocialAuthHelper.isPersistentAccount(
                new UserProfile("uid_5", "", "Khách", "guest", 0)));
        assertFalse(SocialAuthHelper.isPersistentAccount(
                new UserProfile("dev_sv1", "sv1@uit.edu.vn", "SV1", "dev_mock", 0)));
    }
}
