package com.example.snaplearn.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.R;
import com.example.snaplearn.data.SavedWord;
import com.example.snaplearn.util.Speaker;
import com.example.snaplearn.data.VocabRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ôn tập từ vựng, dùng các từ đã lưu trong sổ. Mỗi câu hỏi được chọn ngẫu nhiên trong 11 dạng:
 * trắc nghiệm (6 dạng), gõ từ (4 dạng) và sắp xếp chữ cái (1 dạng).
 */
public class QuizActivity extends AppCompatActivity {

    private static final int MAX_QUESTIONS = 10;
    private static final int OPTIONS = 4;

    // ---- Trắc nghiệm
    private static final int T_PHOTO_TO_WORD = 0;     // nhìn ảnh, chọn từ tiếng Anh
    private static final int T_WORD_TO_MEANING = 1;   // thấy từ tiếng Anh, chọn nghĩa tiếng Việt
    private static final int T_LISTEN_TO_WORD = 2;    // nghe phát âm, chọn từ tiếng Anh
    private static final int T_MEANING_TO_WORD = 3;   // thấy nghĩa tiếng Việt, chọn từ tiếng Anh
    private static final int T_FILL_SENTENCE = 4;     // điền từ còn thiếu vào câu ví dụ
    private static final int T_TRUE_FALSE = 5;        // nghĩa đã cho đúng hay sai
    // ---- Gõ từ
    private static final int T_TYPE_FROM_MEANING = 6; // thấy nghĩa, gõ từ tiếng Anh
    private static final int T_TYPE_FROM_PHOTO = 7;   // nhìn ảnh, gõ từ tiếng Anh
    private static final int T_TYPE_FROM_AUDIO = 8;   // nghe, gõ lại từ (chính tả)
    private static final int T_MISSING_LETTERS = 9;   // từ bị che bớt chữ cái, gõ lại cả từ
    // ---- Sắp xếp
    private static final int T_UNSCRAMBLE = 10;       // sắp xếp chữ cái bị xáo trộn

    /** Từ chỉ gồm chữ cái, dài 3-10: đủ điều kiện làm bài sắp xếp chữ cái. */
    private static final Pattern SINGLE_WORD = Pattern.compile("[A-Za-z]{3,10}");

    private static final int GREEN = Color.parseColor("#2E7D32");
    private static final int RED = Color.parseColor("#C62828");

    private static class Question {
        int type;
        SavedWord word;
        List<String> options = new ArrayList<>();
        int correctIndex;
        String sentence;   // T_FILL_SENTENCE: câu đã khoét chỗ trống
        String claim;      // T_TRUE_FALSE: nghĩa được đưa ra
        String pattern;    // T_TYPE_*, T_MISSING_LETTERS: mẫu chữ cái, vd "c _ a _ r"
        String scrambled;  // T_UNSCRAMBLE: chữ cái đã xáo trộn
    }

    private TextView tvProgress, tvQuestion, tvWordBig, tvPhonetic, tvFeedback, tvScore, tvResultMsg, tvEmoji;
    private TextView tvBuilt;
    private ImageView ivPhoto;
    private View layoutEmpty, groupQuiz, groupResult, groupType, groupScramble;
    private LinearProgressIndicator progressBar;
    private Button btnListen, btnNext, btnRetry, btnExit;
    private MaterialButton btnCheck, btnUndo, btnClearAll;
    private MaterialButton[] optionButtons;
    private EditText etAnswer;
    private GridLayout glLetters;
    private ColorStateList defaultTint, defaultTextColor, defaultStroke;

    private final Random random = new Random();
    private Speaker speaker;

    private List<SavedWord> saved = new ArrayList<>();
    private final List<String[]> commonPool = new ArrayList<>(); // {en, vi} từ COCO (đời thường)
    private final List<String[]> widePool = new ArrayList<>();   // {en, vi} từ ImageNet
    private List<Question> questions = new ArrayList<>();
    private int current, score;
    private boolean answered;

    // Trạng thái bài sắp xếp chữ cái
    private final StringBuilder built = new StringBuilder();
    private final List<Integer> usedLetters = new ArrayList<>();   // vị trí nút chữ cái đã bấm, theo thứ tự
    private final List<MaterialButton> letterButtons = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        tvProgress = findViewById(R.id.tvProgress);
        progressBar = findViewById(R.id.progressBar);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvQuestion = findViewById(R.id.tvQuestion);
        tvWordBig = findViewById(R.id.tvWordBig);
        tvPhonetic = findViewById(R.id.tvPhonetic);
        tvFeedback = findViewById(R.id.tvFeedback);
        tvScore = findViewById(R.id.tvScore);
        tvResultMsg = findViewById(R.id.tvResultMsg);
        tvEmoji = findViewById(R.id.tvEmoji);
        ivPhoto = findViewById(R.id.ivPhoto);
        groupQuiz = findViewById(R.id.groupQuiz);
        groupResult = findViewById(R.id.groupResult);
        groupType = findViewById(R.id.groupType);
        groupScramble = findViewById(R.id.groupScramble);
        tvBuilt = findViewById(R.id.tvBuilt);
        glLetters = findViewById(R.id.glLetters);
        etAnswer = findViewById(R.id.etAnswer);
        btnListen = findViewById(R.id.btnListen);
        btnNext = findViewById(R.id.btnNext);
        btnRetry = findViewById(R.id.btnRetry);
        btnExit = findViewById(R.id.btnExit);
        btnCheck = findViewById(R.id.btnCheck);
        btnUndo = findViewById(R.id.btnUndo);
        btnClearAll = findViewById(R.id.btnClearAll);
        optionButtons = new MaterialButton[]{
                findViewById(R.id.btnOpt1), findViewById(R.id.btnOpt2),
                findViewById(R.id.btnOpt3), findViewById(R.id.btnOpt4)};

        defaultTint = optionButtons[0].getBackgroundTintList();
        defaultTextColor = optionButtons[0].getTextColors();
        defaultStroke = optionButtons[0].getStrokeColor();

        speaker = Speaker.getInstance(this);

        for (int i = 0; i < optionButtons.length; i++) {
            final int index = i;
            optionButtons[i].setOnClickListener(v -> onAnswer(index));
        }
        btnListen.setOnClickListener(v -> {
            if (current < questions.size()) speaker.speak(questions.get(current).word.en);
        });
        btnNext.setOnClickListener(v -> {
            current++;
            if (current >= questions.size()) showResult(); else showQuestion();
        });
        btnRetry.setOnClickListener(v -> startQuiz());
        btnExit.setOnClickListener(v -> finish());

        // Nút Kiểm tra dùng chung cho dạng gõ từ và dạng sắp xếp chữ cái
        btnCheck.setOnClickListener(v -> {
            if (answered || current >= questions.size()) return;
            Question q = questions.get(current);
            submitText(q.type == T_UNSCRAMBLE ? built.toString() : etAnswer.getText().toString());
        });
        etAnswer.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                btnCheck.performClick();
                return true;
            }
            return false;
        });
        btnUndo.setOnClickListener(v -> undoLetter());
        btnClearAll.setOnClickListener(v -> {
            while (!usedLetters.isEmpty()) undoLetter();
        });

        // Đọc sổ từ vựng và kho từ làm đáp án gây nhiễu ở luồng nền
        AppDatabase.IO.execute(() -> {
            List<SavedWord> list = AppDatabase.get(this).savedWordDao().getAll();
            List<String[]> common = loadPool("coco_vocab.json", 10000);
            List<String[]> wide = loadPool("vocab.json", 0);
            runOnUiThread(() -> {
                saved = list;
                commonPool.addAll(common);
                widePool.addAll(wide);
                startQuiz();
            });
        });
    }

    private List<String[]> loadPool(String file, int keyOffset) {
        List<String[]> pool = new ArrayList<>();
        try {
            for (VocabRepository.Entry e : new VocabRepository(this, file, keyOffset).all()) {
                pool.add(new String[]{e.en, e.vi});
            }
        } catch (Exception ignored) {
            // thiếu file thì chỉ dùng từ trong sổ
        }
        return pool;
    }

    // ------------------------------------------------------------------ Tạo câu hỏi

    private void startQuiz() {
        groupResult.setVisibility(View.GONE);
        if (saved.isEmpty()) {
            groupQuiz.setVisibility(View.GONE);
            tvProgress.setVisibility(View.GONE);
            progressBar.setVisibility(View.GONE);
            layoutEmpty.setVisibility(View.VISIBLE);
            return;
        }
        layoutEmpty.setVisibility(View.GONE);
        tvProgress.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.VISIBLE);

        List<SavedWord> shuffled = new ArrayList<>(saved);
        Collections.shuffle(shuffled, random);
        int n = Math.min(MAX_QUESTIONS, shuffled.size());
        questions = new ArrayList<>();
        for (int i = 0; i < n; i++) questions.add(buildQuestion(shuffled.get(i)));
        current = 0;
        score = 0;
        progressBar.setMax(questions.size());
        progressBar.setProgressCompat(0, false);
        showQuestion();
    }

    private static boolean isChoice(int type) {
        return type != T_TYPE_FROM_MEANING && type != T_TYPE_FROM_PHOTO
                && type != T_TYPE_FROM_AUDIO && type != T_MISSING_LETTERS && type != T_UNSCRAMBLE;
    }

    private Question buildQuestion(SavedWord w) {
        String en = w.en == null ? "" : w.en.trim();
        boolean hasPhoto = w.imagePath != null && new File(w.imagePath).exists();
        String sentence = blankSentence(w);

        // Chỉ đưa vào các dạng mà từ này làm được
        List<Integer> types = new ArrayList<>(Arrays.asList(
                T_WORD_TO_MEANING, T_LISTEN_TO_WORD, T_MEANING_TO_WORD, T_TRUE_FALSE,
                T_TYPE_FROM_MEANING, T_TYPE_FROM_AUDIO));
        if (hasPhoto) {
            types.add(T_PHOTO_TO_WORD);
            types.add(T_TYPE_FROM_PHOTO);
        }
        if (sentence != null) types.add(T_FILL_SENTENCE);
        if (countLetters(en) >= 3) types.add(T_MISSING_LETTERS);
        if (SINGLE_WORD.matcher(en).matches()) types.add(T_UNSCRAMBLE);

        Question q = new Question();
        q.word = w;
        q.type = types.get(random.nextInt(types.size()));

        switch (q.type) {
            case T_TRUE_FALSE:
                buildTrueFalse(q);
                break;
            case T_FILL_SENTENCE:
                q.sentence = sentence;
                buildChoices(q, false);
                break;
            case T_TYPE_FROM_MEANING:
            case T_TYPE_FROM_PHOTO:
                q.pattern = mask(en, lettersOf(en));      // chỉ cho biết số chữ cái
                break;
            case T_MISSING_LETTERS:
                q.pattern = missingPattern(en);
                break;
            case T_UNSCRAMBLE:
                q.scrambled = scramble(en);
                break;
            case T_TYPE_FROM_AUDIO:
                break;
            default: // T_PHOTO_TO_WORD, T_WORD_TO_MEANING, T_LISTEN_TO_WORD, T_MEANING_TO_WORD
                buildChoices(q, q.type == T_WORD_TO_MEANING);
                break;
        }
        return q;
    }

    /** 4 đáp án: đáp án đúng là nghĩa tiếng Việt (answerIsMeaning) hoặc từ tiếng Anh. */
    private void buildChoices(Question q, boolean answerIsMeaning) {
        SavedWord w = q.word;
        String correct = answerIsMeaning ? w.vi : w.en;
        q.options.add(correct);
        Set<String> used = new HashSet<>();
        used.add(correct.toLowerCase(Locale.ROOT));

        // Đáp án gây nhiễu: ưu tiên từ khác trong sổ, rồi từ đời thường (COCO), cuối cùng từ ImageNet
        List<SavedWord> others = new ArrayList<>(saved);
        others.remove(w);
        Collections.shuffle(others, random);
        for (SavedWord o : others) {
            if (q.options.size() >= OPTIONS) break;
            addOption(q, used, answerIsMeaning ? o.vi : o.en);
        }
        fillFromPool(q, used, commonPool, answerIsMeaning);
        fillFromPool(q, used, widePool, answerIsMeaning);

        Collections.shuffle(q.options, random);
        q.correctIndex = q.options.indexOf(correct);
    }

    /** Đúng/Sai: một nửa số câu đưa nghĩa đúng, một nửa đưa nghĩa của từ khác. */
    private void buildTrueFalse(Question q) {
        SavedWord w = q.word;
        String wrong = random.nextBoolean() ? pickWrongMeaning(w) : null;
        boolean truth = wrong == null;
        q.claim = truth ? w.vi : wrong;
        q.options.add(getString(R.string.quiz_true));
        q.options.add(getString(R.string.quiz_false));
        q.correctIndex = truth ? 0 : 1;
    }

    private String pickWrongMeaning(SavedWord w) {
        List<String> cands = new ArrayList<>();
        for (SavedWord o : saved) if (o.id != w.id) cands.add(o.vi);
        Collections.shuffle(cands, random);
        List<String> poolMeanings = new ArrayList<>();
        for (String[] p : commonPool) poolMeanings.add(p[1]);
        for (String[] p : widePool) poolMeanings.add(p[1]);
        Collections.shuffle(poolMeanings, random);
        cands.addAll(poolMeanings);
        for (String c : cands) {
            if (c != null && !c.isEmpty() && !c.equalsIgnoreCase(w.vi)) return c;
        }
        return null;
    }

    private void fillFromPool(Question q, Set<String> used, List<String[]> pool, boolean meaning) {
        if (q.options.size() >= OPTIONS || pool.isEmpty()) return;
        List<String[]> copy = new ArrayList<>(pool);
        Collections.shuffle(copy, random);
        for (String[] p : copy) {
            if (q.options.size() >= OPTIONS) break;
            addOption(q, used, meaning ? p[1] : p[0]);
        }
    }

    private void addOption(Question q, Set<String> used, String text) {
        if (text == null || text.isEmpty()) return;
        if (used.add(text.toLowerCase(Locale.ROOT))) q.options.add(text);
    }

    // ------------------------------------------------------------------ Tiện ích chữ

    /** Câu ví dụ với từ cần học bị thay bằng chỗ trống; null nếu không có câu hoặc câu không chứa từ. */
    private String blankSentence(SavedWord w) {
        if (w.example == null || w.example.trim().isEmpty() || w.en == null || w.en.trim().isEmpty()) {
            return null;
        }
        Matcher m = Pattern.compile("(?i)\\b" + Pattern.quote(w.en.trim()) + "\\b").matcher(w.example);
        if (!m.find()) return null;
        return m.replaceAll("_____");
    }

    private static int countLetters(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) n++;
        return n;
    }

    private static Set<Integer> lettersOf(String s) {
        Set<Integer> set = new HashSet<>();
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) set.add(i);
        return set;
    }

    /** Thay các vị trí trong hidden bằng "_", các ký tự cách nhau một khoảng trắng. */
    private static String mask(String s, Set<Integer> hidden) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(hidden.contains(i) ? "_" : String.valueOf(s.charAt(i)));
        }
        return sb.toString();
    }

    /** Che khoảng một nửa số chữ cái (luôn giữ lại ít nhất một chữ). */
    private String missingPattern(String en) {
        List<Integer> pos = new ArrayList<>(lettersOf(en));
        Collections.shuffle(pos, random);
        int hide = Math.max(1, Math.min(pos.size() - 1, Math.round(pos.size() * 0.5f)));
        return mask(en, new HashSet<>(pos.subList(0, hide)));
    }

    /** Xáo trộn chữ cái, cố gắng không trùng với từ gốc. */
    private String scramble(String en) {
        char[] c = en.toLowerCase(Locale.ROOT).toCharArray();
        String original = new String(c);
        String result = original;
        for (int tries = 0; tries < 10 && result.equals(original); tries++) {
            for (int i = c.length - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                char t = c[i];
                c[i] = c[j];
                c[j] = t;
            }
            result = new String(c);
        }
        return result;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void setBigText(String text) {
        tvWordBig.setText(text);
        tvWordBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, text.length() > 14 ? 26 : 40);
        tvWordBig.setVisibility(View.VISIBLE);
    }

    private void showPhoto(Question q) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        Bitmap bmp = BitmapFactory.decodeFile(q.word.imagePath, o);
        ivPhoto.setImageBitmap(bmp);
        ivPhoto.setVisibility(View.VISIBLE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(etAnswer.getWindowToken(), 0);
    }

    // ------------------------------------------------------------------ Hiển thị

    private void showQuestion() {
        Question q = questions.get(current);
        answered = false;
        groupQuiz.setVisibility(View.VISIBLE);
        tvProgress.setText(getString(R.string.quiz_progress, current + 1, questions.size(), score));
        progressBar.setProgressCompat(current, true);
        tvFeedback.setVisibility(View.GONE);
        btnNext.setVisibility(View.GONE);
        hideKeyboard();

        boolean choice = isChoice(q.type);
        for (int i = 0; i < optionButtons.length; i++) {
            MaterialButton b = optionButtons[i];
            if (choice && i < q.options.size()) {
                b.setText(q.options.get(i));
                b.setVisibility(View.VISIBLE);
            } else {
                b.setVisibility(View.GONE);
            }
            b.setEnabled(true);
            b.setBackgroundTintList(defaultTint);
            b.setTextColor(defaultTextColor);
            b.setStrokeColor(defaultStroke);
        }

        ivPhoto.setVisibility(View.GONE);
        tvWordBig.setVisibility(View.GONE);
        tvPhonetic.setVisibility(View.GONE);
        btnListen.setVisibility(View.GONE);
        groupType.setVisibility(View.GONE);
        groupScramble.setVisibility(View.GONE);
        btnCheck.setVisibility(View.GONE);

        SavedWord w = q.word;
        switch (q.type) {
            case T_PHOTO_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_photo);
                showPhoto(q);
                break;
            case T_WORD_TO_MEANING:
                tvQuestion.setText(R.string.quiz_q_meaning);
                setBigText(w.en);
                if (w.phonetic != null && !w.phonetic.isEmpty()) {
                    tvPhonetic.setText(w.phonetic);
                    tvPhonetic.setVisibility(View.VISIBLE);
                }
                btnListen.setVisibility(View.VISIBLE);
                break;
            case T_LISTEN_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_listen);
                btnListen.setVisibility(View.VISIBLE);
                autoSpeak(w.en);
                break;
            case T_MEANING_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_meaning_to_word);
                setBigText(w.vi);
                break;
            case T_FILL_SENTENCE:
                tvQuestion.setText(R.string.quiz_q_fill);
                tvPhonetic.setText(q.sentence + "\n(" + w.vi + ")");
                tvPhonetic.setVisibility(View.VISIBLE);
                break;
            case T_TRUE_FALSE:
                tvQuestion.setText(getString(R.string.quiz_q_tf, q.claim));
                setBigText(w.en);
                btnListen.setVisibility(View.VISIBLE);
                break;
            case T_TYPE_FROM_MEANING:
                tvQuestion.setText(R.string.quiz_q_type_meaning);
                setBigText(w.vi);
                showPattern(q);
                setupTyping();
                break;
            case T_TYPE_FROM_PHOTO:
                tvQuestion.setText(R.string.quiz_q_type_photo);
                showPhoto(q);
                showPattern(q);
                setupTyping();
                break;
            case T_TYPE_FROM_AUDIO:
                tvQuestion.setText(R.string.quiz_q_type_audio);
                btnListen.setVisibility(View.VISIBLE);
                autoSpeak(w.en);
                setupTyping();
                break;
            case T_MISSING_LETTERS:
                tvQuestion.setText(R.string.quiz_q_missing);
                setBigText(q.pattern);
                tvPhonetic.setText(getString(R.string.quiz_meaning_prefix, w.vi));
                tvPhonetic.setVisibility(View.VISIBLE);
                setupTyping();
                break;
            default: // T_UNSCRAMBLE
                tvQuestion.setText(R.string.quiz_q_scramble);
                tvPhonetic.setText(getString(R.string.quiz_meaning_prefix, w.vi));
                tvPhonetic.setVisibility(View.VISIBLE);
                setupScramble(q);
                break;
        }
    }

    private void autoSpeak(String word) {
        btnListen.postDelayed(() -> speaker.speak(word), 600); // tự đọc 1 lần khi hiện câu hỏi
    }

    private void showPattern(Question q) {
        tvPhonetic.setText(q.pattern);
        tvPhonetic.setVisibility(View.VISIBLE);
    }

    private void setupTyping() {
        groupType.setVisibility(View.VISIBLE);
        etAnswer.setText("");
        etAnswer.setEnabled(true);
        btnCheck.setEnabled(true);
        btnCheck.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ Sắp xếp chữ cái

    private void setupScramble(Question q) {
        groupScramble.setVisibility(View.VISIBLE);
        built.setLength(0);
        usedLetters.clear();
        letterButtons.clear();
        glLetters.removeAllViews();

        for (int i = 0; i < q.scrambled.length(); i++) {
            final int index = i;
            final char ch = q.scrambled.charAt(i);
            MaterialButton b = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(String.valueOf(ch).toUpperCase(Locale.ROOT));
            b.setAllCaps(false);
            b.setTextSize(20);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setMinHeight(dp(56));
            b.setPadding(0, 0, 0, 0);
            b.setOnClickListener(v -> {
                if (answered) return;
                built.append(ch);
                usedLetters.add(index);
                b.setEnabled(false);
                refreshBuilt(q);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            glLetters.addView(b, lp);
            letterButtons.add(b);
        }
        btnUndo.setEnabled(true);
        btnClearAll.setEnabled(true);
        btnCheck.setVisibility(View.VISIBLE);
        refreshBuilt(q);
    }

    private void refreshBuilt(Question q) {
        int n = q.scrambled.length();
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < n; k++) {
            if (k > 0) sb.append(' ');
            sb.append(k < built.length() ? String.valueOf(built.charAt(k)).toUpperCase(Locale.ROOT) : "_");
        }
        tvBuilt.setText(sb.toString());
        btnCheck.setEnabled(built.length() == n);
    }

    private void undoLetter() {
        if (answered || usedLetters.isEmpty() || current >= questions.size()) return;
        int last = usedLetters.remove(usedLetters.size() - 1);
        built.deleteCharAt(built.length() - 1);
        letterButtons.get(last).setEnabled(true);
        refreshBuilt(questions.get(current));
    }

    // ------------------------------------------------------------------ Chấm điểm

    /** Trả lời bằng cách chọn đáp án (các dạng trắc nghiệm). */
    private void onAnswer(int chosen) {
        if (answered) return;
        answered = true;
        Question q = questions.get(current);
        boolean correct = chosen == q.correctIndex;

        for (MaterialButton b : optionButtons) b.setEnabled(false);
        paint(optionButtons[q.correctIndex], GREEN);
        if (!correct) paint(optionButtons[chosen], RED);

        finishQuestion(q, correct, q.options.get(q.correctIndex));
    }

    /** Trả lời bằng cách gõ hoặc xếp chữ (dạng gõ từ và dạng sắp xếp). */
    private void submitText(String text) {
        String given = normalize(text);
        if (given.isEmpty()) return;
        Question q = questions.get(current);
        answered = true;
        boolean correct = given.equals(normalize(q.word.en));

        etAnswer.setEnabled(false);
        btnCheck.setVisibility(View.GONE);
        btnUndo.setEnabled(false);
        btnClearAll.setEnabled(false);
        for (MaterialButton b : letterButtons) b.setEnabled(false);
        hideKeyboard();

        finishQuestion(q, correct, q.word.en);
    }

    private void finishQuestion(Question q, boolean correct, String correctText) {
        if (correct) score++;

        SavedWord w = q.word;
        String detail = w.en + (w.phonetic != null && !w.phonetic.isEmpty() ? "  " + w.phonetic : "") + "  -  " + w.vi;
        String head = correct ? getString(R.string.quiz_correct)
                : getString(R.string.quiz_wrong, correctText);

        // Dòng đầu in đậm, tô xanh nếu đúng, đỏ nếu sai; dòng sau là thông tin từ
        SpannableString fb = new SpannableString(head + "\n" + detail);
        fb.setSpan(new StyleSpan(Typeface.BOLD), 0, head.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        fb.setSpan(new ForegroundColorSpan(correct ? GREEN : RED), 0, head.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvFeedback.setText(fb);
        tvFeedback.setVisibility(View.VISIBLE);

        tvProgress.setText(getString(R.string.quiz_progress, current + 1, questions.size(), score));
        progressBar.setProgressCompat(current + 1, true);
        btnNext.setText(current + 1 >= questions.size() ? R.string.quiz_finish : R.string.quiz_next);
        btnNext.setVisibility(View.VISIBLE);
        speaker.speak(w.en); // đọc lại từ đúng để nhớ phát âm
    }

    private void paint(MaterialButton b, int color) {
        b.setBackgroundTintList(ColorStateList.valueOf(color));
        b.setStrokeColor(ColorStateList.valueOf(color));
        b.setTextColor(Color.WHITE);
    }

    private void showResult() {
        groupQuiz.setVisibility(View.GONE);
        groupResult.setVisibility(View.VISIBLE);
        tvProgress.setVisibility(View.GONE);
        progressBar.setVisibility(View.GONE);
        int total = questions.size();
        tvScore.setText(getString(R.string.quiz_score, score, total));
        double ratio = total == 0 ? 0 : (double) score / total;
        tvEmoji.setText(ratio >= 0.8 ? "🏆" : ratio >= 0.5 ? "👍" : "💪");
        tvResultMsg.setText(ratio >= 0.8 ? R.string.quiz_msg_great
                : ratio >= 0.5 ? R.string.quiz_msg_good : R.string.quiz_msg_try);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}