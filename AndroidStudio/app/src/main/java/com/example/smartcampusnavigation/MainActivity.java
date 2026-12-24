package com.example.smartcampusnavigation;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

/**
 * Login page. Keeps the existing Firebase sign-in, admin routing, registration,
 * guest browsing and password recovery behavior.
 *
 * UI fixes:
 * 1. Sign in button text is white, not purple on purple.
 * 2. IME/status-bar insets are applied to the scrolling viewport.
 * 3. The focused input scrolls into view when the keyboard opens.
 * 4. The password's trailing eye icon toggles visibility without changing XML.
 */
public class MainActivity extends LanguageActivity {

    private FirebaseAuth mAuth;
    private boolean checkingRole = false;
    private boolean signingIn = false;
    private boolean passwordVisible = false;

    private EditText edtEmail, edtPassword;
    private Button btnLogin, btnRegister, btnExploreCampus;
    private TextView textForgotPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Own the system/keyboard insets; works on newer edge-to-edge Android versions.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsControllerCompat barController = WindowCompat.getInsetsController(
                getWindow(), getWindow().getDecorView());
        barController.setAppearanceLightStatusBars(true);
        barController.setAppearanceLightNavigationBars(true);

        setContentView(R.layout.activity_main);
        mAuth = FirebaseAuth.getInstance();

        edtEmail = findViewById(R.id.edtEmail);
        edtPassword = findViewById(R.id.edtPassword);
        btnLogin = findViewById(R.id.btnLogin);
        btnRegister = findViewById(R.id.btnRegister);
        btnExploreCampus = findViewById(R.id.btnExploreCampus);
        textForgotPassword = findViewById(R.id.textForgotPassword);

        installKeyboardSafeLayout();
        applyRoundedStyles();
        setupPasswordVisibility();
        addLanguageShortcut();

        btnLogin.setOnClickListener(v -> loginUser());
        btnRegister.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, RegisterActivity.class)));

        // Guest mode does not create or require a Firebase account.
        btnExploreCampus.setOnClickListener(v -> startActivity(
                new Intent(MainActivity.this, CampusMapBrowserActivity.class)
                        .putExtra("guest_mode", true)));

        // Preserve the email entered on this page when opening password recovery.
        textForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, ForgotPasswordActivity.class);
            intent.putExtra(ForgotPasswordActivity.EXTRA_EMAIL,
                    edtEmail.getText().toString().trim());
            startActivity(intent);
        });
    }

    /** A small top-right language chip so guests can choose a language too. */
    private void addLanguageShortcut() {
        FrameLayout content = findViewById(android.R.id.content);
        TextView language = new TextView(this);
        language.setText("🌐 " + AppLanguage.t(this, "Language"));
        language.setTextSize(13f);
        language.setTextColor(Color.rgb(91, 63, 164));
        language.setPadding(dp(12), dp(10), dp(12), dp(10));
        language.setBackgroundColor(0xEAF3EEFF);
        language.setContentDescription(AppLanguage.t(this, "Choose Language"));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.END);
        params.topMargin = dp(42);
        params.rightMargin = dp(14);
        content.addView(language, params);
        language.setOnClickListener(v -> AppLanguage.choose(this));
    }

    /** Ensure the login form scrolls above the software keyboard, not under it. */
    private void installKeyboardSafeLayout() {
        FrameLayout content = findViewById(android.R.id.content);
        View root = content.getChildAt(0);
        if (root == null) return;

        // Existing ScrollView/NestedScrollView layouts are reused unchanged.
        // For a non-scrolling layout, add a viewport without rewriting its XML.
        if (!hasScrollableParent(edtPassword)) {
            content.removeView(root);
            ScrollView wrapper = new ScrollView(this);
            wrapper.setFillViewport(true);
            wrapper.setClipToPadding(true);
            wrapper.setVerticalScrollBarEnabled(false);
            wrapper.addView(root, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(wrapper, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            root = wrapper;
        }

        final View viewport = root;
        viewport.setFitsSystemWindows(false);
        if (viewport instanceof ScrollView) {
            ((ScrollView) viewport).setFillViewport(true);
            ((ScrollView) viewport).setClipToPadding(true);
        } else if (viewport instanceof NestedScrollView) {
            ((NestedScrollView) viewport).setFillViewport(true);
            ((NestedScrollView) viewport).setClipToPadding(true);
        }

        final int left = viewport.getPaddingLeft();
        final int top = viewport.getPaddingTop();
        final int right = viewport.getPaddingRight();
        final int bottom = viewport.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(viewport, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime());

            // Keep the status/navigation bars clear, and reserve the keyboard's height.
            v.setPadding(left + safe.left, top + safe.top, right + safe.right,
                    bottom + Math.max(safe.bottom, keyboardVisible ? ime.bottom : 0));

            if (keyboardVisible) {
                v.post(() -> {
                    View focused = getCurrentFocus();
                    if (focused == edtEmail || focused == edtPassword) {
                        scrollFieldIntoView(focused);
                    }
                });
            }
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(viewport);

        edtEmail.setOnFocusChangeListener((v, focused) -> {
            if (focused) v.postDelayed(() -> scrollFieldIntoView(v), 180);
        });
        edtPassword.setOnFocusChangeListener((v, focused) -> {
            if (focused) v.postDelayed(() -> scrollFieldIntoView(v), 180);
        });
    }

    private boolean hasScrollableParent(View field) {
        ViewParent parent = field.getParent();
        while (parent instanceof View) {
            if (parent instanceof ScrollView || parent instanceof NestedScrollView) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    private void scrollFieldIntoView(View field) {
        if (!field.isAttachedToWindow() || !field.hasFocus()) return;
        Rect visible = new Rect(0, 0, field.getWidth(), field.getHeight() + dp(24));
        field.requestRectangleOnScreen(visible, false);
    }

    /** A small eye icon at the end of the password field; no layout XML changes. */
    private void setupPasswordVisibility() {
        showPasswordEye();
        edtPassword.setCompoundDrawablePadding(dp(10));
        edtPassword.setOnTouchListener((v, event) -> {
            if (event.getAction() != MotionEvent.ACTION_UP) return false;
            Drawable end = edtPassword.getCompoundDrawablesRelative()[2];
            if (end == null) return false;
            boolean rtl = ViewCompat.getLayoutDirection(edtPassword)
                    == View.LAYOUT_DIRECTION_RTL;
            boolean eyeTouched = rtl
                    ? event.getX() <= edtPassword.getPaddingStart() + end.getBounds().width() + dp(12)
                    : event.getX() >= edtPassword.getWidth() - edtPassword.getPaddingEnd()
                                      - end.getBounds().width() - dp(12);
            if (!eyeTouched) return false;

            passwordVisible = !passwordVisible;
            int cursor = Math.max(0, edtPassword.getSelectionStart());
            edtPassword.setTransformationMethod(passwordVisible
                    ? null : PasswordTransformationMethod.getInstance());
            edtPassword.setSelection(Math.min(cursor, edtPassword.length()));
            showPasswordEye();
            return true;
        });
    }

    private void showPasswordEye() {
        Drawable eye = new PasswordEyeDrawable(dp(24), passwordVisible);
        Drawable[] old = edtPassword.getCompoundDrawablesRelative();
        edtPassword.setCompoundDrawablesRelative(old[0], old[1], eye, old[3]);
    }

    private static final class PasswordEyeDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        private final boolean visible;

        PasswordEyeDrawable(int size, boolean visible) {
            this.size = size;
            this.visible = visible;
            setBounds(0, 0, size, size);
        }

        @Override public void draw(Canvas canvas) {
            float w = getBounds().width(), h = getBounds().height();
            float ox = getBounds().left, oy = getBounds().top;
            paint.setColor(Color.rgb(105, 76, 173));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, w * 0.075f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            Path outline = new Path();
            outline.moveTo(ox + w * 0.12f, oy + h * 0.50f);
            outline.cubicTo(ox + w * 0.30f, oy + h * 0.24f,
                    ox + w * 0.70f, oy + h * 0.24f,
                    ox + w * 0.88f, oy + h * 0.50f);
            outline.cubicTo(ox + w * 0.70f, oy + h * 0.76f,
                    ox + w * 0.30f, oy + h * 0.76f,
                    ox + w * 0.12f, oy + h * 0.50f);
            canvas.drawPath(outline, paint);
            canvas.drawCircle(ox + w * 0.5f, oy + h * 0.5f, w * 0.13f, paint);
            if (!visible) {
                canvas.drawLine(ox + w * 0.18f, oy + h * 0.83f,
                        ox + w * 0.82f, oy + h * 0.17f, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Preserve the original automatic routing for users already signed in.
        if (mAuth != null && mAuth.getCurrentUser() != null
                && !isFinishing() && !signingIn) {
            openAccount();
        }
    }

    private void busy(boolean value) {
        btnLogin.setEnabled(!value);
        btnRegister.setEnabled(!value);
        btnExploreCampus.setEnabled(!value);
        textForgotPassword.setEnabled(!value);
        edtEmail.setEnabled(!value);
        edtPassword.setEnabled(!value);
        btnLogin.setText(AppLanguage.t(this, value ? "Signing in..." : "Sign in"));
        btnLogin.setTextColor(Color.WHITE);
    }

    private void loginUser() {
        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            edtEmail.setError(AppLanguage.t(this, "Enter a valid email"));
            edtEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            edtPassword.setError(AppLanguage.t(this, "Enter your password"));
            edtPassword.requestFocus();
            return;
        }
        if (signingIn || checkingRole) return;

        signingIn = true;
        busy(true);
        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    signingIn = false;
                    if (isFinishing() || isDestroyed()) return;
                    if (task.isSuccessful()) {
                        openAccount();
                    } else {
                        busy(false);
                        Toast.makeText(this,AppLanguage.t(this, "Sign-in failed. Check your email, password and connection."),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void openAccount() {
        if (checkingRole || isFinishing() || isDestroyed()) return;
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        checkingRole = true;
        busy(true);
        FirebaseFirestore.getInstance().collection("admins")
                .document(user.getUid())
                .get(Source.SERVER)
                .addOnCompleteListener(this, task -> {
                    checkingRole = false;
                    if (isFinishing() || isDestroyed()) return;

                    if (!task.isSuccessful()) {
                        // Do not grant access if the server cannot verify the role.
                        mAuth.signOut();
                        busy(false);
                        Toast.makeText(this,AppLanguage.t(this, "Cannot verify account permissions. Check your connection " +
                                        "and Firestore rules, then sign in again."),
                                Toast.LENGTH_LONG).show();
                        return;
                    }

                    FirebaseUser now = mAuth.getCurrentUser();
                    if (now == null || !now.getUid().equals(user.getUid())) {
                        busy(false);
                        return;
                    }

                    boolean admin = task.getResult().exists()
                            && "admin".equals(task.getResult().getString("role"));
                    Intent intent = new Intent(MainActivity.this,
                            admin ? AdminActivity.class : HomeActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                });
    }

    // Rounded colors are applied in Java to preserve the existing XML layout.
    private void applyRoundedStyles() {
        View guestCard = findViewById(R.id.guestCard);
        View loginCard = findViewById(R.id.loginCard);

        guestCard.setBackground(rounded("#EFEAFE", 24, null, 0));
        loginCard.setBackground(rounded("#FFFFFF", 24, "#DDD8EC", 1));

        edtEmail.setBackground(rounded("#FFFFFF", 15, "#D4CFDF", 1));
        edtPassword.setBackground(rounded("#FFFFFF", 15, "#D4CFDF", 1));

        // FIX: original code used #704ACF for both background and foreground.
        setButtonBackground(btnLogin, "#704ACF", "#FFFFFF");
        btnLogin.setText(AppLanguage.t(this, "Sign in"));
        btnLogin.setAllCaps(false);
        setButtonBackground(btnRegister, "#EEE8FE", "#5B3AB6");
        setButtonBackground(btnExploreCampus, "#EEE8FE", "#593CB2");
    }

    private void setButtonBackground(Button button, String background, String textColor) {
        ViewCompat.setBackgroundTintList(button, (ColorStateList) null);
        button.setBackground(rounded(background, 50, null, 0));
        button.setTextColor(Color.parseColor(textColor));
    }

    private GradientDrawable rounded(String fill, int radiusDp, String stroke, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill));
        d.setCornerRadius(dp(radiusDp));
        if (stroke != null) d.setStroke(dp(strokeDp), Color.parseColor(stroke));
        return d;
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }
}
