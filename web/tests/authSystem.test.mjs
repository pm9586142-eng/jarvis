import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createAuthService } from '../server/authService.js';

function createTempAuthFixture(extraOptions = {}) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'amai-auth-test-'));
  const filePath = path.join(dir, 'auth-store.json');
  let clock = Date.UTC(2026, 5, 1, 10, 0, 0);
  const service = createAuthService({
    filePath,
    sessionSecret: 'test-session-secret-0123456789abcdef',
    googleClientId: 'test-google-client-id.apps.googleusercontent.com',
    nowFn: () => clock,
    ...extraOptions,
  });
  return {
    service,
    filePath,
    advanceMs: (ms) => {
      clock += ms;
    },
    cleanup: () => fs.rmSync(dir, { recursive: true, force: true }),
  };
}

test('AuthService: validates registration fields and enforces email verification before sign-in', async () => {
  const fixture = createTempAuthFixture();
  try {
    const badEmail = await fixture.service.registerWithEmail({
      fullName: 'Alex Mercer',
      email: 'not-an-email',
      age: 24,
      password: 'Password123',
      confirmPassword: 'Password123',
    });
    assert.equal(badEmail.ok, false);
    assert.equal(badEmail.status, 400);

    const weakPw = await fixture.service.registerWithEmail({
      fullName: 'Alex Mercer',
      email: 'alex@example.com',
      age: 24,
      password: 'weak',
      confirmPassword: 'weak',
    });
    assert.equal(weakPw.ok, false);

    const mismatch = await fixture.service.registerWithEmail({
      fullName: 'Alex Mercer',
      email: 'alex@example.com',
      age: 24,
      password: 'Password123',
      confirmPassword: 'Password456',
    });
    assert.equal(mismatch.ok, false);

    const underage = await fixture.service.registerWithEmail({
      fullName: 'Alex Mercer',
      email: 'alex@example.com',
      age: 10,
      password: 'Password123',
      confirmPassword: 'Password123',
    });
    assert.equal(underage.ok, false);

    const registered = await fixture.service.registerWithEmail({
      fullName: 'Alex Mercer',
      email: 'alex@example.com',
      age: 25,
      password: 'Password123',
      confirmPassword: 'Password123',
      gender: 'Prefer not to say',
    });
    assert.equal(registered.ok, true);
    assert.equal(registered.status, 201);
    assert.match(registered.previewCode, /^\d{6}$/);

    // Cannot log in before verifying 6-digit code
    const unverifiedLogin = await fixture.service.loginWithEmail({
      email: 'alex@example.com',
      password: 'Password123',
    });
    assert.equal(unverifiedLogin.ok, false);
    assert.equal(unverifiedLogin.status, 403);
    assert.equal(unverifiedLogin.code, 'EMAIL_NOT_VERIFIED');

    // Wrong code fails
    const badCode = fixture.service.verifyEmailCode({
      email: 'alex@example.com',
      code: '000000',
    });
    assert.equal(badCode.ok, false);

    // Valid code activates account and returns isNewUser=true
    const verified = fixture.service.verifyEmailCode({
      email: 'alex@example.com',
      code: registered.previewCode,
      rememberMe: true,
    });
    assert.equal(verified.ok, true);
    assert.equal(verified.isNewUser, true);
    assert.equal(verified.user.displayName, 'Alex Mercer');
    assert.equal(verified.user.email, 'alex@example.com');
    assert.ok(verified.user.joinedAt);
    assert.ok(verified.token);

    // Duplicate registration rejected
    const duplicate = await fixture.service.registerWithEmail({
      fullName: 'Alex Clone',
      email: 'alex@example.com',
      age: 28,
      password: 'Password123',
      confirmPassword: 'Password123',
    });
    assert.equal(duplicate.ok, false);
    assert.equal(duplicate.status, 409);

    // Returning user login sets isNewUser=false and issues valid token
    const login = await fixture.service.loginWithEmail({
      email: 'alex@example.com',
      password: 'Password123',
      rememberMe: false,
    });
    assert.equal(login.ok, true);
    assert.equal(login.isNewUser, false);
    assert.ok(Date.parse(login.expiresAt) - Date.UTC(2026, 5, 1, 10, 0, 0) <= 24 * 60 * 60 * 1000);
  } finally {
    fixture.cleanup();
  }
});

test('AuthService: updates profile name, resets password & revokes sessions, logs out, and deletes account', async () => {
  const fixture = createTempAuthFixture();
  try {
    const reg = await fixture.service.registerWithEmail({
      fullName: 'Mira Patel',
      email: 'mira@example.com',
      age: 29,
      password: 'Password123',
      confirmPassword: 'Password123',
    });
    const verified = fixture.service.verifyEmailCode({
      email: 'mira@example.com',
      code: reg.previewCode,
    });
    const token = verified.token;

    const updated = fixture.service.updateProfile(token, {
      displayName: 'Mira Quantum',
      phoneNumber: '+1-555-0199',
    });
    assert.equal(updated.ok, true);
    assert.equal(updated.user.displayName, 'Mira Quantum');
    assert.equal(updated.user.fullName, 'Mira Quantum');
    assert.equal(updated.user.phoneNumber, '+1-555-0199');
    assert.equal(updated.user.email, 'mira@example.com');
    assert.ok(updated.user.joinedAt);

    // Password reset revokes prior session token via tokenVersion increment
    const forgot = await fixture.service.forgotPassword({ email: 'mira@example.com' });
    assert.equal(forgot.ok, true);
    assert.match(forgot.previewCode, /^\d{6}$/);

    const reset = await fixture.service.resetPassword({
      email: 'mira@example.com',
      code: forgot.previewCode,
      newPassword: 'NewPassword456',
      confirmPassword: 'NewPassword456',
    });
    assert.equal(reset.ok, true);

    const oldAuth = fixture.service.authenticateToken(token);
    assert.equal(oldAuth.ok, false);

    // New password logs in cleanly
    const relogin = await fixture.service.loginWithEmail({
      email: 'mira@example.com',
      password: 'NewPassword456',
    });
    assert.equal(relogin.ok, true);
    assert.equal(relogin.user.displayName, 'Mira Quantum');

    // Logout revokes token
    fixture.service.logoutSession(relogin.token);
    assert.equal(fixture.service.authenticateToken(relogin.token).ok, false);

    // Re-login and test account deletion requires current password for email accounts
    const loginForDelete = await fixture.service.loginWithEmail({
      email: 'mira@example.com',
      password: 'NewPassword456',
    });
    const wrongDelete = await fixture.service.deleteAccount(loginForDelete.token, {
      password: 'WrongPassword1',
    });
    assert.equal(wrongDelete.ok, false);

    const deleted = await fixture.service.deleteAccount(loginForDelete.token, {
      password: 'NewPassword456',
    });
    assert.equal(deleted.ok, true);
    assert.equal(fixture.service.authenticateToken(loginForDelete.token).ok, false);
  } finally {
    fixture.cleanup();
  }
});

test('AuthService: Google Sign-In verifies ID token audience and blocks unverified email hijacking', async () => {
  const fixture = createTempAuthFixture({
    fetchImpl: async () => ({
      ok: true,
      async json() {
        return {
          aud: 'test-google-client-id.apps.googleusercontent.com',
          sub: 'google-sub-12345',
          email: 'victim@example.com',
          email_verified: 'true',
          name: 'Google User',
          picture: 'https://lh3.googleusercontent.com/a/avatar',
        };
      },
    }),
  });

  try {
    // Attacker pre-registers unverified email account
    const preReg = await fixture.service.registerWithEmail({
      fullName: 'Unverified Squatter',
      email: 'victim@example.com',
      age: 30,
      password: 'Password123',
      confirmPassword: 'Password123',
    });
    assert.equal(preReg.ok, true);

    // Google sign-in MUST return 409 rather than merging unverified account
    const blockedMerge = await fixture.service.signInWithGoogle({
      idToken: 'fake-jwt.token.signature',
    });
    assert.equal(blockedMerge.ok, false);
    assert.equal(blockedMerge.status, 409);
    assert.equal(blockedMerge.code, 'EMAIL_EXISTS_UNVERIFIED');

    // Fresh Google user succeeds
    const cleanFixture = createTempAuthFixture({
      fetchImpl: async () => ({
        ok: true,
        async json() {
          return {
            aud: 'test-google-client-id.apps.googleusercontent.com',
            sub: 'google-sub-999',
            email: 'nova@gmail.com',
            email_verified: 'true',
            name: 'Nova Stark',
            picture: 'https://lh3.googleusercontent.com/a/nova',
          };
        },
      }),
    });
    try {
      const gLogin = await cleanFixture.service.signInWithGoogle({ idToken: 'valid.google.jwt' });
      assert.equal(gLogin.ok, true);
      assert.equal(gLogin.isNewUser, true);
      assert.equal(gLogin.user.displayName, 'Nova Stark');
      assert.equal(gLogin.user.primaryProvider, 'google');

      const gReturn = await cleanFixture.service.signInWithGoogle({ idToken: 'valid.google.jwt' });
      assert.equal(gReturn.ok, true);
      assert.equal(gReturn.isNewUser, false);
    } finally {
      cleanFixture.cleanup();
    }
  } finally {
    fixture.cleanup();
  }
});

test('Web Auth & Profile UI: ProfileView, AuthScreen, HeaderHud, and DashboardView wire USER INFO cleanly', () => {
  const webRoot = path.resolve(import.meta.dirname, '..');
  const profileView = fs.readFileSync(path.join(webRoot, 'src/views/ProfileView.tsx'), 'utf8');
  const authScreen = fs.readFileSync(path.join(webRoot, 'src/components/AuthScreen.tsx'), 'utf8');
  const headerHud = fs.readFileSync(path.join(webRoot, 'src/components/HeaderHud.tsx'), 'utf8');
  const dashboardView = fs.readFileSync(path.join(webRoot, 'src/views/DashboardView.tsx'), 'utf8');
  const authClient = fs.readFileSync(path.join(webRoot, 'src/services/authClient.ts'), 'utf8');

  assert.match(profileView, /USER INFO/);
  assert.match(profileView, /profile-name-input/);
  assert.match(profileView, /Joined Date/);
  assert.match(authScreen, /Continue with Google/);
  assert.match(authScreen, /Continue with Email/);
  assert.match(authScreen, /Remember Me/);
  assert.match(authScreen, /Forgot Password/);

  assert.match(headerHud, /USER INFO/i);
  assert.match(dashboardView, /USER INFO/);
  assert.doesNotMatch(headerHud, /Operator Profile/i);
  assert.doesNotMatch(dashboardView, /OPERATOR PROFILE/);

  assert.match(
    authClient,
    /welcome to AM AI\. Your personal AI assistant is ready\./,
  );
  assert.match(authClient, /welcome back\. How are you today\?/);

  const apiService = fs.readFileSync(path.join(webRoot, 'src/services/api.ts'), 'utf8');
  const serverIndex = fs.readFileSync(path.join(webRoot, 'server/index.js'), 'utf8');
  assert.match(apiService, /am_ai_auth_session_v1/);
  assert.match(apiService, /X-AM-Auth-Token/);
  assert.match(apiService, /getStoredAmAiSessionToken/);
  assert.match(serverIndex, /authService\.authenticateToken\(token\)/);
  assert.match(serverIndex, /req\.amAiUser\?\.id/);
  assert.match(serverIndex, /AUTHENTICATION_REQUIRED/);
  assert.doesNotMatch(
    serverIndex.slice(serverIndex.indexOf('const resolveRequestNamespace'), serverIndex.indexOf('const nowFn')),
    /req\.headers\['x-jarvis-user-id'\]/
  );
});
