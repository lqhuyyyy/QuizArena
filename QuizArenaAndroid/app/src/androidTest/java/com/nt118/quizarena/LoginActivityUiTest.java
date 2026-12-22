package com.nt118.quizarena;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.nt118.quizarena.ui.auth.LoginActivity;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * UI Instrumented Test chay tren LDPlayer (.\gradlew.bat connectedDebugAndroidTest)
 */
@RunWith(AndroidJUnit4.class)
public class LoginActivityUiTest {

    private static Intent createForceLoginIntent() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), LoginActivity.class);
        intent.putExtra(LoginActivity.EXTRA_FORCE_LOGIN_SCREEN, true);
        intent.putExtra(LoginActivity.EXTRA_SKIP_ONBOARDING, true);
        return intent;
    }

    @Rule
    public ActivityScenarioRule<LoginActivity> activityRule =
            new ActivityScenarioRule<>(createForceLoginIntent());

    @Test
    public void loginScreen_displaysEmailAndSocialButtons() {
        onView(withId(R.id.edtLoginEmail)).check(matches(isDisplayed()));
        onView(withId(R.id.btnGoogleSignIn)).check(matches(isDisplayed()));
        onView(withId(R.id.btnFacebookSignIn)).check(matches(isDisplayed()));
    }
}
