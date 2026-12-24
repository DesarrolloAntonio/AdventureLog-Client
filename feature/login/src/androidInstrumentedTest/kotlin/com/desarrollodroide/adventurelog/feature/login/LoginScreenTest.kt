package com.desarrollodroide.adventurelog.feature.login

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.desarrollodroide.adventurelog.core.model.SignInProvider
import com.desarrollodroide.adventurelog.feature.login.model.LoginFormState
import com.desarrollodroide.adventurelog.feature.login.model.LoginUiState
import com.desarrollodroide.adventurelog.feature.login.ui.screen.LoginScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sign-in as the canvas draws it: the headline, three labelled fields, one big button. */
@OptIn(ExperimentalTestApi::class)
class LoginScreenTest {

    private fun form(urlError: Boolean = false, passwordError: Boolean = false) = LoginFormState(
        userName = "claude", password = "secret", serverUrl = "https://example.test",
        rememberSession = false, userNameError = false, passwordError = passwordError, urlError = urlError,
    )

    @Test
    fun theFormIsLabelledAndSignsIn() = runComposeUiTest {
        var signIns = 0
        setContent {
            LoginScreen(
                loginUiState = LoginUiState.Empty, loginFormState = form(),
                onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                onCheckedRememberSessionChange = {}, onClickLoginButton = { signIns++ }, clearErrors = {},
            )
        }

        onNodeWithText("on your server", substring = true).assertIsDisplayed()
        onNodeWithText("Server").assertIsDisplayed()
        onNodeWithText("Username").assertIsDisplayed()
        onNodeWithText("Password").assertIsDisplayed()
        onNodeWithText("Sign in").performScrollTo().performClick()
        assertEquals(1, signIns)
        onNodeWithText("How do I set up a server?").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun thePasswordCanBeShown() = runComposeUiTest {
        setContent {
            LoginScreen(
                loginUiState = LoginUiState.Empty, loginFormState = form(),
                onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                onCheckedRememberSessionChange = {}, onClickLoginButton = {}, clearErrors = {},
            )
        }

        onNodeWithContentDescription("Show password").performScrollTo().performClick()
        onNodeWithText("secret").assertIsDisplayed()
        onNodeWithContentDescription("Hide password").assertIsDisplayed()
    }

    /**
     * With three-button navigation the system's bar is 48dp tall and all but opaque. The refusal
     * was said behind it, so pressing Sign in looked like it did nothing.
     */
    @Test
    fun aRefusedSignInIsSaidAboveTheNavigationBar() = runComposeUiTest {
        setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.WindowInsets(
                    WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, NAV_BAR_PX))
                        .build()
                )
            ) {
                Box(Modifier.fillMaxSize().testTag("page")) {
                    LoginScreen(
                        loginUiState = LoginUiState.Error("Invalid username or password"), loginFormState = form(),
                        onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                        onCheckedRememberSessionChange = {}, onClickLoginButton = {}, clearErrors = {},
                    )
                }
            }
        }

        // Unmerged: the page is one clickable (a tap outside a field closes the keyboard), and the
        // message's pane title cannot be merged into it.
        val said = onNodeWithText("Invalid username or password", useUnmergedTree = true)
        waitForIdle()
        val message = said.fetchSemanticsNode().boundsInRoot
        val screen = onNodeWithTag("page", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("$message is under the bar of $screen", message.bottom <= screen.bottom - NAV_BAR_PX)
    }

    @Test
    fun anErrorIsSaidUnderItsField() = runComposeUiTest {
        setContent {
            LoginScreen(
                loginUiState = LoginUiState.Empty, loginFormState = form(urlError = true, passwordError = true),
                onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                onCheckedRememberSessionChange = {}, onClickLoginButton = {}, clearErrors = {},
            )
        }

        onNodeWithText("Invalid server url").assertIsDisplayed()
        onNodeWithText("Required").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aServersProvidersAreOfferedUnderThePassword() = runComposeUiTest {
        val chosen = mutableListOf<SignInProvider>()
        val github = SignInProvider("github", "GitHub")
        val authelia = SignInProvider("oidc/authelia", "Authelia")
        setContent {
            LoginScreen(
                loginUiState = LoginUiState.Empty, loginFormState = form().copy(providers = listOf(github, authelia)),
                onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                onCheckedRememberSessionChange = {}, onClickLoginButton = {}, clearErrors = {},
                onProviderClick = { chosen += it },
            )
        }

        onNodeWithText("Continue with GitHub").performScrollTo().assertIsDisplayed()
        onNodeWithText("Continue with Authelia").performScrollTo().performClick()
        assertEquals(listOf(authelia), chosen)
    }

    @Test
    fun aServerWithoutProvidersOffersOnlyThePassword() = runComposeUiTest {
        setContent {
            LoginScreen(
                loginUiState = LoginUiState.Empty, loginFormState = form(),
                onNavigateToHome = {}, onUserNameChange = {}, onPasswordChange = {}, onServerUrlChange = {},
                onCheckedRememberSessionChange = {}, onClickLoginButton = {}, clearErrors = {},
            )
        }

        onNodeWithText("Continue with", substring = true).assertDoesNotExist()
        onNodeWithText("or").assertDoesNotExist()
    }
}

private const val NAV_BAR_PX = 300
