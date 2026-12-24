package com.example.smartcampusnavigation;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;

/** Applies the selected presentation locale without changing original XML layouts. */
public abstract class LanguageActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override
    public void onContentChanged() {
        super.onContentChanged();
        refreshLanguage();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLanguage();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) refreshLanguage();
    }

    private void refreshLanguage() {
        View root = findViewById(android.R.id.content);
        if (root == null) return;
        root.post(() -> AppLanguage.translateTree(root));
    }
}
