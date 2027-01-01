package com.ysh.browser;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;

public class AboutActivity extends Activity {
    private static final String PROJECT_URL = "https://github.com/pcpcysh/ysh-browser";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        ImageButton backBtn = findViewById(R.id.backButton);
        if (backBtn != null) backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        Button openBtn = findViewById(R.id.openProjectButton);
        if (openBtn != null) openBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openProject();
            }
        });
    }

    private void openProject() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT_URL));
            startActivity(i);
        } catch (Exception e) {
            // 兜底：在浏览器内打开
            Intent i = new Intent(AboutActivity.this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            i.putExtra("load_url", PROJECT_URL);
            startActivity(i);
            finish();
        }
    }
}
