package com.example.snaplearn.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.snaplearn.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.ChatFutures;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.ThinkingConfig;
import com.google.firebase.ai.type.ThinkingLevel;
import com.google.firebase.ai.type.GenerativeBackend;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.Executor;

/**
 * Khung chat với AI (Gemini qua Firebase AI Logic) ngay trên màn hình kết quả nhận dạng.
 * Lần gửi đầu tiên đính kèm ảnh vừa chụp và danh sách vật đã nhận ra, các lần sau chỉ gửi chữ
 * (SDK tự nhớ lịch sử hội thoại).
 */
public class AiChatBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_PHOTO = "photo";
    private static final String ARG_WORDS = "words";

    /**
     * Tên mô hình Gemini. Tên mô hình thay đổi theo thời gian: hãy lấy tên hiện hành trong tài liệu
     * Firebase AI Logic hoặc Firebase console và dán vào đây nếu app báo không tìm thấy mô hình.
     */
    private static final String MODEL_NAME = "gemini-3.5-flash";

    /** Số lần tự thử lại khi Gemini báo quá tải, và thời gian chờ giữa các lần. */
    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 4000;

    public static AiChatBottomSheet newInstance(String photoPath, ArrayList<String> words) {
        AiChatBottomSheet f = new AiChatBottomSheet();
        Bundle b = new Bundle();
        b.putString(ARG_PHOTO, photoPath);
        b.putStringArrayList(ARG_WORDS, words);
        f.setArguments(b);
        return f;
    }

    private LinearLayout chatList;
    private ScrollView scrollChat;
    private EditText etMessage;
    private MaterialButton btnSend;
    private View groupChips;

    private ChatFutures chat;
    private Bitmap photo;
    private String wordsText = "";
    private boolean firstSent, waiting;

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog d = super.onCreateDialog(savedInstanceState);
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return d;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_ai_chat, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        chatList = view.findViewById(R.id.chatList);
        scrollChat = view.findViewById(R.id.scrollChat);
        etMessage = view.findViewById(R.id.etMessage);
        btnSend = view.findViewById(R.id.btnSend);
        groupChips = view.findViewById(R.id.groupChips);
        LinearLayout chipsRow = view.findViewById(R.id.chipsRow);

        Bundle args = getArguments();
        if (args != null) {
            String path = args.getString(ARG_PHOTO);
            if (path != null) photo = BitmapFactory.decodeFile(path);
            ArrayList<String> words = args.getStringArrayList(ARG_WORDS);
            if (words != null) {
                StringBuilder sb = new StringBuilder();
                for (String w : words) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(w);
                }
                wordsText = sb.toString();
            }
        }

        try {
            // Giảm mức "suy nghĩ" của mô hình để trả lời nhanh hơn (câu đơn giản không cần nghĩ sâu).
            // Dùng LOW chứ không dùng MINIMAL vì một số mô hình không hỗ trợ MINIMAL (sẽ báo lỗi 400).
            ThinkingConfig thinkingConfig = new ThinkingConfig.Builder()
                    .setThinkingLevel(ThinkingLevel.LOW)
                    .build();
            GenerationConfig generationConfig = GenerationConfig.builder()
                    .setThinkingConfig(thinkingConfig)
                    .build();
            GenerativeModel gm = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                    .generativeModel(MODEL_NAME, generationConfig);
            chat = GenerativeModelFutures.from(gm).startChat(Collections.<Content>emptyList());
        } catch (Exception e) {
            chat = null;
            addBubble(getString(R.string.ai_error, String.valueOf(e.getMessage())), false);
        }

        addBubble(getString(R.string.ai_intro), false);

        int[] chips = {R.string.ai_chip_1, R.string.ai_chip_2, R.string.ai_chip_3};
        for (int res : chips) {
            MaterialButton b = new MaterialButton(requireContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            final String text = getString(res);
            b.setText(text);
            b.setAllCaps(false);
            b.setTextSize(13);
            b.setOnClickListener(v -> send(text));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            chipsRow.addView(b, lp);
        }

        btnSend.setOnClickListener(v -> send(etMessage.getText().toString()));
        etMessage.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send(etMessage.getText().toString());
                return true;
            }
            return false;
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        // Mở sheet cao gần hết màn hình để đủ chỗ cho cuộc trò chuyện
        if (getDialog() instanceof BottomSheetDialog) {
            FrameLayout sheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.getLayoutParams().height =
                        (int) (getResources().getDisplayMetrics().heightPixels * 0.88f);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        }
    }

    // ------------------------------------------------------------------ Gửi / nhận

    private void send(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty() || waiting) return;
        if (chat == null) {
            addBubble(getString(R.string.ai_error, getString(R.string.ai_err_init)), false);
            return;
        }

        waiting = true;
        btnSend.setEnabled(false);
        groupChips.setVisibility(View.GONE);
        etMessage.setText("");
        addBubble(text, true);
        final TextView reply = addBubble(getString(R.string.ai_thinking), false);

        Content.Builder b = new Content.Builder();
        if (!firstSent) {
            // Lần đầu: gửi kèm ảnh và danh sách vật để AI hiểu "2 vật đó" là vật nào
            if (photo != null) b.addImage(photo);
            b.addText(getString(R.string.ai_context, wordsText) + "\n\n" + getString(R.string.ai_user_request) + ": " + text);
        } else {
            b.addText(text);
        }

        trySend(b.build(), reply, 0);
    }

    /** Gửi tin nhắn; nếu Gemini báo quá tải (503) thì tự thử lại vài lần trước khi báo lỗi. */
    private void trySend(final Content content, final TextView reply, final int attempt) {
        final Executor main = ContextCompat.getMainExecutor(requireContext());
        try {
            ListenableFuture<GenerateContentResponse> f = chat.sendMessage(content);
            Futures.addCallback(f, new FutureCallback<GenerateContentResponse>() {
                @Override
                public void onSuccess(GenerateContentResponse result) {
                    if (!isAdded()) return;
                    firstSent = true;
                    String t = result.getText();
                    reply.setText(t == null || t.trim().isEmpty()
                            ? getString(R.string.ai_empty) : cleanMarkdown(t));
                    done();
                }

                @Override
                public void onFailure(@NonNull Throwable t) {
                    if (!isAdded()) return;
                    if (attempt < MAX_RETRIES && isOverloaded(t)) {
                        reply.setText(getString(R.string.ai_retrying, attempt + 1, MAX_RETRIES));
                        reply.postDelayed(() -> {
                            if (isAdded()) trySend(content, reply, attempt + 1);
                        }, RETRY_DELAY_MS);
                        return;
                    }
                    reply.setText(getString(R.string.ai_error, String.valueOf(t.getMessage())));
                    done();
                }
            }, main);
        } catch (Exception e) {
            reply.setText(getString(R.string.ai_error, String.valueOf(e.getMessage())));
            done();
        }
    }

    private static boolean isOverloaded(Throwable t) {
        String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
        return m.contains("overloaded") || m.contains("503")
                || m.contains("unavailable") || m.contains("try again later");
    }

    private void done() {
        waiting = false;
        btnSend.setEnabled(true);
        scrollToBottom();
    }

    /** Gemini hay trả về markdown (**đậm**, * gạch đầu dòng); TextView không hiển thị nên dọn đi. */
    private static String cleanMarkdown(String s) {
        return s.replace("**", "").replace("__", "")
                .replaceAll("(?m)^\\s*[*-]\\s+", "• ")
                .replaceAll("(?m)^#+\\s*", "")
                .trim();
    }

    // ------------------------------------------------------------------ Giao diện

    private TextView addBubble(String text, boolean fromUser) {
        Context c = requireContext();
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(14), dp(10), dp(14), dp(10));
        int bg = MaterialColors.getColor(c, fromUser
                ? com.google.android.material.R.attr.colorPrimaryContainer
                : com.google.android.material.R.attr.colorSurfaceVariant, 0xFFE0E0E0);
        int fg = MaterialColors.getColor(c, fromUser
                ? com.google.android.material.R.attr.colorOnPrimaryContainer
                : com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(18));
        shape.setColor(bg);
        tv.setBackground(shape);
        tv.setTextColor(fg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = fromUser ? Gravity.END : Gravity.START;
        lp.setMargins(fromUser ? dp(48) : 0, dp(6), fromUser ? 0 : dp(48), dp(6));
        chatList.addView(tv, lp);
        scrollToBottom();
        return tv;
    }

    private void scrollToBottom() {
        scrollChat.post(() -> scrollChat.fullScroll(View.FOCUS_DOWN));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}