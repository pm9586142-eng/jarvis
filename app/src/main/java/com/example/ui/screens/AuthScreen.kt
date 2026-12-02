package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.JarvisViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

private enum class AndroidAuthStep {
    WELCOME,
    LOGIN,
    SIGNUP,
    VERIFY_EMAIL,
    FORGOT_PASSWORD
}

@Composable
fun AuthScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    val authState by viewModel.authState.collectAsState()

    var step by remember { mutableStateOf(AndroidAuthStep.WELCOME) }
    var rememberMe by remember { mutableStateOf(true) }

    // Login state
    var loginEmail by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var showLoginPassword by remember { mutableStateOf(false) }

    // Sign-up state
    var fullName by remember { mutableStateOf("") }
    var signupEmail by remember { mutableStateOf("") }
    var ageText by remember { mutableStateOf("") }
    var signupPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showSignupPassword by remember { mutableStateOf(false) }
    var showOptional by remember { mutableStateOf(false) }
    var phoneNumber by remember { mutableStateOf("") }
    var dateOfBirth by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }

    // Verification & reset state
    var verifyCode by remember { mutableStateOf("") }
    var resetEmail by remember { mutableStateOf("") }
    var resetCode by remember { mutableStateOf("") }
    var resetNewPw by remember { mutableStateOf("") }
    var resetConfirmPw by remember { mutableStateOf("") }
    var resetConfirmStage by remember { mutableStateOf(false) }

    LaunchedEffect(authState.pendingVerificationEmail) {
        if (!authState.pendingVerificationEmail.isNullOrBlank()) {
            step = AndroidAuthStep.VERIFY_EMAIL
            authState.previewCodeHint?.let { verifyCode = it }
        }
    }

    LaunchedEffect(authState.previewCodeHint) {
        if (step == AndroidAuthStep.FORGOT_PASSWORD && !authState.previewCodeHint.isNullOrBlank()) {
            resetCode = authState.previewCodeHint.orEmpty()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accentBright,
        unfocusedBorderColor = tokens.glassBorder,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accentBright,
        unfocusedLabelColor = tokens.textMuted
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBg)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("android_auth_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            IconButton(
                onClick = { viewModel.navigateBack() },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("auth_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.accentBright
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .size(68.dp)
                .background(tokens.accent.copy(alpha = 0.14f), CircleShape)
                .border(1.5.dp, tokens.accentBright, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "AM AI Identity",
                tint = tokens.accentBright,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "AM AI",
            color = tokens.accentBright,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = when (step) {
                AndroidAuthStep.WELCOME -> "Welcome to AM AI"
                AndroidAuthStep.LOGIN -> "Sign In to AM AI"
                AndroidAuthStep.SIGNUP -> "Create AM AI Account"
                AndroidAuthStep.VERIFY_EMAIL -> "Verify Your Email"
                AndroidAuthStep.FORGOT_PASSWORD -> "Reset Your Password"
            },
            color = tokens.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        authState.errorMessage?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AlertCrimson.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    .border(1.dp, AlertCrimson.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(text = err, color = AlertCrimson, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        authState.infoMessage?.let { info ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SentinelEmerald.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    .border(1.dp, SentinelEmerald.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Status",
                    tint = SentinelEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(text = info, color = SentinelEmerald, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        when (step) {
            AndroidAuthStep.WELCOME -> {
                Button(
                    onClick = { viewModel.signInWithGoogle(context, rememberMe) },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0F172A)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("auth_continue_google_btn")
                ) {
                    if (authState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = tokens.glassBorder)
                    Text("OR", color = tokens.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = tokens.glassBorder)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        viewModel.clearAuthNotices()
                        step = AndroidAuthStep.LOGIN
                    },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = Color(0xFF02050B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("auth_continue_email_btn")
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Continue with Email", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(16.dp))

                TextButton(
                    onClick = {
                        viewModel.clearAuthNotices()
                        step = AndroidAuthStep.LOGIN
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Existing Account? Sign In.", color = tokens.accentBright, fontSize = 13.sp)
                }

                TextButton(
                    onClick = {
                        viewModel.clearAuthNotices()
                        step = AndroidAuthStep.SIGNUP
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("New User? Create Account.", color = tokens.textPrimary, fontSize = 13.sp)
                }
            }

            AndroidAuthStep.LOGIN -> {
                OutlinedTextField(
                    value = loginEmail,
                    onValueChange = { loginEmail = it },
                    label = { Text("Email Address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_login_email_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = loginPassword,
                    onValueChange = { loginPassword = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showLoginPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showLoginPassword = !showLoginPassword }) {
                            Icon(
                                imageVector = if (showLoginPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility",
                                tint = tokens.textMuted
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_login_password_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = rememberMe, onCheckedChange = { rememberMe = it })
                        Text("Remember Me", color = tokens.textMuted, fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = {
                            resetEmail = loginEmail
                            resetConfirmStage = false
                            viewModel.clearAuthNotices()
                            step = AndroidAuthStep.FORGOT_PASSWORD
                        }
                    ) {
                        Text("Forgot Password?", color = tokens.accentBright, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { viewModel.loginWithEmail(loginEmail, loginPassword, rememberMe) },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = Color(0xFF02050B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("auth_login_submit_btn")
                ) {
                    Text(if (authState.isLoading) "Signing In…" else "Sign In", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { step = AndroidAuthStep.WELCOME }) {
                        Text("All Options", color = tokens.textMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { step = AndroidAuthStep.SIGNUP }) {
                        Text("Create Account", color = tokens.accentBright, fontSize = 12.sp)
                    }
                }
            }

            AndroidAuthStep.SIGNUP -> {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_signup_fullname_input")
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = signupEmail,
                        onValueChange = { signupEmail = it },
                        label = { Text("Email Address *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = fieldColors,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Age *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = signupPassword,
                    onValueChange = { signupPassword = it },
                    label = { Text("Password *") },
                    singleLine = true,
                    visualTransformation = if (showSignupPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSignupPassword = !showSignupPassword }) {
                            Icon(
                                imageVector = if (showSignupPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password",
                                tint = tokens.textMuted
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password *") },
                    singleLine = true,
                    visualTransformation = if (showSignupPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = { showOptional = !showOptional },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        if (showOptional) "Hide Optional Details" else "+ Add Optional Details (Phone, DOB, Gender)",
                        color = tokens.accentBright,
                        fontSize = 12.sp
                    )
                }

                if (showOptional) {
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        label = { Text("Phone Number (Optional)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dateOfBirth,
                        onValueChange = { dateOfBirth = it },
                        label = { Text("Date of Birth YYYY-MM-DD (Optional)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = gender,
                        onValueChange = { gender = it },
                        label = { Text("Gender (Optional)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val age = ageText.toIntOrNull() ?: 0
                        viewModel.registerWithEmail(
                            fullName = fullName,
                            email = signupEmail,
                            age = age,
                            password = signupPassword,
                            confirmPassword = confirmPassword,
                            phoneNumber = phoneNumber,
                            dateOfBirth = dateOfBirth,
                            gender = gender
                        )
                    },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = Color(0xFF02050B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("auth_signup_submit_btn")
                ) {
                    Text(if (authState.isLoading) "Creating Account…" else "Create AM AI Account", fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { step = AndroidAuthStep.WELCOME }) {
                        Text("Back", color = tokens.textMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { step = AndroidAuthStep.LOGIN }) {
                        Text("Already Registered? Sign In", color = tokens.accentBright, fontSize = 12.sp)
                    }
                }
            }

            AndroidAuthStep.VERIFY_EMAIL -> {
                val targetEmail = authState.pendingVerificationEmail ?: signupEmail
                Text(
                    text = "Enter the 6-digit verification code sent to $targetEmail",
                    color = tokens.textMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                authState.previewCodeHint?.let { code ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Verification Code: $code",
                        color = tokens.accentBright,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = verifyCode,
                    onValueChange = { verifyCode = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("6-Digit Verification Code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.verifyEmailCode(targetEmail, verifyCode, rememberMe) },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SentinelEmerald,
                        contentColor = Color(0xFF02050B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                ) {
                    Text("Verify & Launch AM AI", fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { viewModel.resendEmailVerification(targetEmail) }) {
                        Text("Resend Code", color = tokens.accentBright, fontSize = 12.sp)
                    }
                    TextButton(onClick = { step = AndroidAuthStep.LOGIN }) {
                        Text("Back to Sign In", color = tokens.textMuted, fontSize = 12.sp)
                    }
                }
            }

            AndroidAuthStep.FORGOT_PASSWORD -> {
                OutlinedTextField(
                    value = resetEmail,
                    onValueChange = { resetEmail = it },
                    label = { Text("Registered Email Address") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (resetConfirmStage) {
                    OutlinedTextField(
                        value = resetCode,
                        onValueChange = { resetCode = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6-Digit Reset Code") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = resetNewPw,
                        onValueChange = { resetNewPw = it },
                        label = { Text("New Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = resetConfirmPw,
                        onValueChange = { resetConfirmPw = it },
                        label = { Text("Confirm New Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Button(
                    onClick = {
                        if (!resetConfirmStage) {
                            viewModel.forgotPassword(resetEmail) { ok ->
                                if (ok) resetConfirmStage = true
                            }
                        } else {
                            viewModel.resetPassword(resetEmail, resetCode, resetNewPw, resetConfirmPw) { ok ->
                                if (ok) {
                                    loginEmail = resetEmail
                                    step = AndroidAuthStep.LOGIN
                                }
                            }
                        }
                    },
                    enabled = !authState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = Color(0xFF02050B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                ) {
                    Text(
                        if (!resetConfirmStage) "Send Reset Code" else "Update Password",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { step = AndroidAuthStep.LOGIN },
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Back to Sign In", color = tokens.textMuted)
                }
            }
        }
    }
}
