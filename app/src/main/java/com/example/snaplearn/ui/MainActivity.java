package com.example.snaplearn.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.example.snaplearn.R;
import com.example.snaplearn.data.CloudSync;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.snaplearn.util.UserUtils;

public class MainActivity extends AppCompatActivity {

    private DrawerLayout drawer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Chưa đăng nhập thì chuyển sang màn hình đăng nhập
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            goLogin();
            return;
        }

        setContentView(R.layout.activity_main);

        // Đã đăng nhập sẵn từ lần trước: đồng bộ với Firestore (1 lần mỗi lần mở app)
        CloudSync.syncOnce(this);

        // Tên hiển thị: ưu tiên tên đã đặt, không có thì dùng phần đầu email
        String email = user.getEmail() == null ? "" : user.getEmail();
        String name = user.getDisplayName();
        if (name == null || name.trim().isEmpty()) {
            name = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        }
        ((TextView) findViewById(R.id.tvWelcome)).setText(getString(R.string.welcome_user, name));

        drawer = findViewById(R.id.drawerLayout);
        NavigationView navView = findViewById(R.id.navView);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);

        // Phần đầu menu: tên và email người dùng
        View header = navView.getHeaderView(0);
        ((TextView) header.findViewById(R.id.tvNavName)).setText(name);
        ((TextView) header.findViewById(R.id.tvNavEmail)).setText(email);

        // Bấm biểu tượng ba gạch thì mở menu
        toolbar.setNavigationOnClickListener(v -> drawer.openDrawer(GravityCompat.START));

        // Chọn một mục trong menu
        navView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            drawer.closeDrawer(GravityCompat.START);
            if (id == R.id.nav_capture) {
                startActivity(new Intent(this, CameraActivity.class));
            } else if (id == R.id.nav_notebook) {
                startActivity(new Intent(this, NotebookActivity.class));
            } else if (id == R.id.nav_quiz) {
                startActivity(new Intent(this, QuizActivity.class));
            } else if (id == R.id.nav_history) {
                startActivity(new Intent(this, HistoryActivity.class));
            } else if (id == R.id.nav_stats) {                                   // <-- THÊM
                startActivity(new Intent(this, StatisticsActivity.class));       // <-- THÊM
            } else if (id == R.id.nav_settings) {
            } else if (id == R.id.nav_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
            } else if (id == R.id.nav_logout) {
                logout();
            }
            // nav_home: chỉ cần đóng menu
            return true;
        });

        // Nút Chụp ảnh lớn ở màn hình chính
        findViewById(R.id.btnCapture).setOnClickListener(v ->
                startActivity(new Intent(this, CameraActivity.class)));

        // Nút Back: nếu menu đang mở thì đóng menu trước, không thoát app
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawer.isDrawerOpen(GravityCompat.START)) {
                    drawer.closeDrawer(GravityCompat.START);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }
    @Override
    protected void onRestart() {
        super.onRestart();
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (drawer == null || u == null) return;
        String name = UserUtils.displayName(u);
        ((TextView) findViewById(R.id.tvWelcome)).setText(getString(R.string.welcome_user, name));
        View header = ((NavigationView) findViewById(R.id.navView)).getHeaderView(0);
        ((TextView) header.findViewById(R.id.tvNavName)).setText(name);
    }

    private void logout() {
        CloudSync.clearLocal(this);          // xóa dữ liệu trên máy (vẫn còn trên Firestore)
        FirebaseAuth.getInstance().signOut();
        Toast.makeText(this, R.string.logout_done, Toast.LENGTH_SHORT).show();
        goLogin();
    }

    private void goLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}